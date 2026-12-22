package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.config.ConfigBackupStore
import com.nendo.argosy.data.emulator.config.ConfigRead
import com.nendo.argosy.data.emulator.config.EmulatorEditLocks
import com.nendo.argosy.util.Logger

internal sealed interface BindOutcome {
    data object Bound : BindOutcome
    data class Written(val files: Int) : BindOutcome
    data object Pending : BindOutcome
    data class Failed(val reason: BindingFailure) : BindOutcome
}

internal sealed interface BindingCheck {
    data object Bound : BindingCheck
    data class Drifted(val files: Int, val neutralised: List<Neutralised>) : BindingCheck
    data object Pending : BindingCheck
    data class Blocked(val reason: BindingFailure) : BindingCheck
}

internal data class RestoreOutcome(val restored: Int, val userChanged: Int, val failure: BindingFailure?)

internal sealed interface FileChange {
    val path: String

    data class Edit(
        override val path: String,
        val before: String,
        val after: String,
        val written: Map<String, String?>,
        val undo: List<BindingUndo>
    ) : FileChange

    data class Create(
        override val path: String,
        val text: String,
        val mode: String,
        val written: Map<String, String?>,
        val undo: List<BindingUndo>
    ) : FileChange

    data class Pending(override val path: String) : FileChange
}

internal class ControllerBindingEngine(
    private val files: BindingFiles,
    private val store: BindingUndoStore,
    private val locks: EmulatorEditLocks
) {

    fun changesOf(format: BindingFormat, plan: BindingPlan.Ready): List<FileChange> = plan.files.mapNotNull { file ->
        val current = file.current
        if (current == null) {
            val created = file.values.filterValues { it != null }.mapValues { it.value!! }
            if (created.isEmpty()) return@mapNotNull null
            if (file.onMissing == MissingFilePolicy.BIND_AFTER_FIRST_EXIT) return@mapNotNull FileChange.Pending(file.path)
            val text = format.render(created)
            val undo = created.keys.map { KeyUndo(file.path, it, null, created[it]) } +
                CreatedFileUndo(file.path, sha(text))
            return@mapNotNull FileChange.Create(file.path, text, file.mode, created, undo)
        }
        val present = format.parse(current)
        val changed = file.values.filter { (key, value) -> !holds(format, present[key], value) }
        if (changed.isEmpty()) return@mapNotNull null
        val undo = changed.map { (key, value) -> KeyUndo(file.path, key, present[key], value) }
        FileChange.Edit(file.path, current, format.set(current, changed), changed, undo)
    }

    fun check(spec: ControllerBindingSpec, packageName: String): BindingCheck {
        val plan = when (val planned = spec.plan(files, packageName)) {
            is BindingPlan.Blocked -> return BindingCheck.Blocked(planned.reason)
            is BindingPlan.Ready -> planned
        }
        val changes = changesOf(spec.format, plan)
        if (changes.isEmpty()) return BindingCheck.Bound
        val writes = changes.filter { it !is FileChange.Pending }
        if (writes.isEmpty()) return BindingCheck.Pending
        return BindingCheck.Drifted(writes.size, spec.neutralised(plan))
    }

    suspend fun bind(spec: ControllerBindingSpec, packageName: String): BindOutcome = locks.withEdit(packageName) {
        when (val first = check(spec, packageName)) {
            BindingCheck.Bound -> return@withEdit BindOutcome.Bound
            BindingCheck.Pending -> return@withEdit BindOutcome.Pending
            is BindingCheck.Blocked -> return@withEdit BindOutcome.Failed(first.reason)
            is BindingCheck.Drifted -> Unit
        }
        if (!files.stop(packageName)) return@withEdit BindOutcome.Failed(BindingFailure.EMULATOR_RUNNING)
        val plan = when (val planned = spec.plan(files, packageName)) {
            is BindingPlan.Blocked -> return@withEdit BindOutcome.Failed(planned.reason)
            is BindingPlan.Ready -> planned
        }
        var written = 0
        var pending = false
        for (change in changesOf(spec.format, plan)) {
            val failure = when (change) {
                is FileChange.Pending -> {
                    pending = true
                    continue
                }
                is FileChange.Edit -> applyEdit(spec.format, change)
                is FileChange.Create -> when (applyCreate(spec.format, change)) {
                    CreateResult.CREATED -> null
                    CreateResult.PARENT_MISSING -> {
                        pending = true
                        continue
                    }
                    CreateResult.FAILED -> BindingFailure.WRITE_FAILED
                    CreateResult.UNVERIFIED -> BindingFailure.VERIFY_FAILED
                }
            }
            if (failure != null) {
                Logger.warn(TAG, "binding refused | pkg=$packageName file=${change.path} reason=${failure.token}")
                return@withEdit BindOutcome.Failed(failure)
            }
            if (!store.save(packageName, store.merge(store.load(packageName), undoOf(change)))) {
                Logger.warn(TAG, "binding undo record not saved | pkg=$packageName file=${change.path}")
            }
            written++
        }
        Logger.info(TAG, "binding written | pkg=$packageName files=$written pending=$pending")
        when {
            written > 0 -> BindOutcome.Written(written)
            pending -> BindOutcome.Pending
            else -> BindOutcome.Bound
        }
    }

    suspend fun restore(format: BindingFormat, packageName: String): RestoreOutcome = locks.withEdit(packageName) {
        val records = store.load(packageName)
        if (records.isEmpty()) return@withEdit RestoreOutcome(0, 0, null)
        if (!files.stop(packageName)) return@withEdit RestoreOutcome(0, 0, BindingFailure.EMULATOR_RUNNING)
        var restored = 0
        var userChanged = 0
        val kept = mutableListOf<BindingUndo>()
        var failure: BindingFailure? = null
        records.groupBy { it.path }.forEach { (path, group) ->
            when (val result = restoreFile(format, path, group)) {
                is FileRestore.Done -> {
                    restored += result.restored
                    userChanged += result.userChanged
                }
                is FileRestore.Kept -> {
                    kept += group
                    failure = result.reason
                }
            }
        }
        store.save(packageName, kept)
        Logger.info(TAG, "binding restored | pkg=$packageName keys=$restored userChanged=$userChanged failure=${failure?.token}")
        RestoreOutcome(restored, userChanged, failure)
    }

    private sealed interface FileRestore {
        data class Done(val restored: Int, val userChanged: Int) : FileRestore
        data class Kept(val reason: BindingFailure) : FileRestore
    }

    private enum class CreateResult { CREATED, PARENT_MISSING, FAILED, UNVERIFIED }

    private fun restoreFile(format: BindingFormat, path: String, group: List<BindingUndo>): FileRestore {
        val keys = group.filterIsInstance<KeyUndo>()
        val created = group.filterIsInstance<CreatedFileUndo>().firstOrNull()
        val current = when (val read = files.read(path)) {
            is ConfigRead.Found -> read.bytes
            ConfigRead.Missing -> return FileRestore.Done(0, if (created == null) keys.size else 0)
            ConfigRead.Unreadable -> return FileRestore.Kept(BindingFailure.UNREADABLE)
        }
        if (created != null && sha(current.toString(Charsets.UTF_8)) == created.writtenSha256) {
            return if (files.delete(path)) FileRestore.Done(keys.size, 0) else FileRestore.Kept(BindingFailure.WRITE_FAILED)
        }
        val text = current.toString(Charsets.UTF_8)
        val present = format.parse(text)
        val (ours, changedByUser) = keys.partition { holds(format, present[it.key], it.written) }
        if (ours.isEmpty()) return FileRestore.Done(0, changedByUser.size)
        val previous = ours.associate { it.key to it.previous }
        val after = format.set(text, previous)
        if (after == text) return FileRestore.Done(ours.size, changedByUser.size)
        if (!files.replace(path, after.toByteArray(Charsets.UTF_8))) return FileRestore.Kept(BindingFailure.WRITE_FAILED)
        if (!verified(format, path, previous)) {
            files.replace(path, current)
            return FileRestore.Kept(BindingFailure.VERIFY_FAILED)
        }
        return FileRestore.Done(ours.size, changedByUser.size)
    }

    private fun applyEdit(format: BindingFormat, change: FileChange.Edit): BindingFailure? {
        if (!files.replace(change.path, change.after.toByteArray(Charsets.UTF_8))) return BindingFailure.WRITE_FAILED
        if (verified(format, change.path, change.written)) return null
        files.replace(change.path, change.before.toByteArray(Charsets.UTF_8))
        return BindingFailure.VERIFY_FAILED
    }

    private fun applyCreate(format: BindingFormat, change: FileChange.Create): CreateResult {
        when (files.ensureDir(change.path.substringBeforeLast('/'))) {
            DirResult.READY -> Unit
            DirResult.PARENT_MISSING -> return CreateResult.PARENT_MISSING
            DirResult.FAILED -> return CreateResult.FAILED
        }
        if (!files.create(change.path, change.text.toByteArray(Charsets.UTF_8), change.mode)) return CreateResult.FAILED
        if (verified(format, change.path, change.written)) return CreateResult.CREATED
        files.delete(change.path)
        return CreateResult.UNVERIFIED
    }

    private fun verified(format: BindingFormat, path: String, values: Map<String, String?>): Boolean {
        val read = files.read(path) as? ConfigRead.Found ?: return values.values.all { it == null }
        val present = format.parse(read.bytes.toString(Charsets.UTF_8))
        return values.all { (key, value) -> holds(format, present[key], value) }
    }

    private fun holds(format: BindingFormat, present: String?, wanted: String?): Boolean = when {
        wanted == null -> present == null
        present == null -> false
        else -> format.normalize(present) == format.normalize(wanted)
    }

    private fun undoOf(change: FileChange): List<BindingUndo> = when (change) {
        is FileChange.Edit -> change.undo
        is FileChange.Create -> change.undo
        is FileChange.Pending -> emptyList()
    }

    private fun sha(text: String): String = ConfigBackupStore.sha256(text.toByteArray(Charsets.UTF_8))

    private companion object {
        const val TAG = "ControllerBinding"
    }
}
