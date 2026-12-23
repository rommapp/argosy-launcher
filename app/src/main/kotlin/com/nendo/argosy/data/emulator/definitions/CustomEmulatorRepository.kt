package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.platform.InstalledAppResolver
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

enum class CreateTemplateFailure {
    CANNOT_CREATE_DIR,
    CANNOT_WRITE_FILE,
    BUILTIN_PACKAGE_CONFLICT,
    VALIDATION_FAILED
}

sealed interface CreateTemplateOutcome {
    /**
     * [relativePath] is the file under shared storage, as `Argosy/emulators/<file>.json`.
     */
    data class Success(
        val relativePath: String,
        val emulatorDef: EmulatorDef,
        val alreadyExisted: Boolean
    ) : CreateTemplateOutcome

    /**
     * [detail] is a relative file path, or the built-in emulator's display name for
     * [CreateTemplateFailure.BUILTIN_PACKAGE_CONFLICT].
     */
    data class Failure(
        val reason: CreateTemplateFailure,
        val detail: String
    ) : CreateTemplateOutcome
}

@Singleton
class CustomEmulatorRepository @Inject constructor(
    private val fileStore: CustomEmulatorFileStore,
    private val trustedStore: TrustedDefinitionStore,
    private val installedAppResolver: InstalledAppResolver
) {
    private val mutex = Mutex()
    private val _report = MutableStateFlow(DefinitionLoadResult.EMPTY)
    val report: StateFlow<DefinitionLoadResult> = _report.asStateFlow()
    private val firstLoad = CompletableDeferred<Unit>()

    @Volatile
    private var trustedLayer: EmulatorDefinitionLayer? = null

    /**
     * Reads the user files under the rules that count the trusted definitions as built-in, and
     * publishes them with the trusted definitions already read in this process as one overlay.
     */
    suspend fun reload() = withContext(Dispatchers.IO) {
        mutex.withLock { loadLocked() }
    }

    /**
     * Reads the trusted definitions again, after the downloaded copy changed, then reloads the
     * user files against them.
     */
    suspend fun reloadTrusted() = withContext(Dispatchers.IO) {
        mutex.withLock {
            trustedLayer = null
            loadLocked()
        }
    }

    /**
     * Publishes the trusted definitions alone, on the calling thread, when nothing is published
     * yet. The app calls it from `Application.onCreate`, before any component reads a registry;
     * [reload] later publishes them again with the user's files.
     */
    fun publishTrustedAtStartup() {
        if (CustomEmulatorOverlays.current != null) return
        val started = System.nanoTime()
        CustomEmulatorOverlays.publish(CustomEmulatorOverlayBuilder.build(trusted(), DefinitionLoadResult.EMPTY))
        val layoutCount = CustomEmulatorOverlays.saveRules.layouts.size
        val elapsed = (System.nanoTime() - started) / 1_000_000
        Logger.info(TAG, "Trusted emulator definitions and $layoutCount save layouts published in $elapsed ms")
    }

    /**
     * Suspends until the trusted and user definitions have been read and published once in this
     * process, so a reader that runs before the startup load sees the same emulators as the rest
     * of the app.
     */
    suspend fun awaitFirstLoad() = firstLoad.await()

    @Synchronized
    private fun trusted(): EmulatorDefinitionLayer = trustedLayer
        ?: CustomEmulatorOverlayBuilder.buildLayer(trustedStore.load(), DefinitionTier.Trusted).also { trustedLayer = it }

    private fun loadLocked(): DefinitionLoadResult {
        val trusted = trusted()
        val result = when (val folder = fileStore.readAll()) {
            DefinitionFolder.Missing -> DefinitionLoadResult.EMPTY
            DefinitionFolder.Unreadable -> DefinitionLoadResult.EMPTY.copy(
                folderErrors = listOf(DefinitionLoadError(RELATIVE_DIR, DefinitionErrorCode.UNREADABLE_DIRECTORY))
            )
            is DefinitionFolder.Files -> EmulatorDefinitionLoader.load(folder.files, DefinitionTier.User(trusted))
        }
        result.errors.forEach { error ->
            val suffix = error.detail?.let { " ($it)" }.orEmpty()
            Logger.warn(TAG, "Custom emulator config error in ${error.fileName}: ${error.code}$suffix")
        }
        CustomEmulatorOverlays.publish(CustomEmulatorOverlayBuilder.build(trusted, result))
        _report.value = result
        firstLoad.complete(Unit)
        return result
    }

    /**
     * Writes a template profile for [packageName] on [platformSlug], or adds the platform to the
     * profile that already names the package, and loads it. A file that fails to load is put back
     * as it was.
     */
    suspend fun createTemplate(
        platformSlug: String,
        packageName: String,
        displayName: String
    ): CreateTemplateOutcome = withContext(Dispatchers.IO) {
        mutex.withLock { createTemplateLocked(platformSlug, packageName, displayName) }
    }

    private fun createTemplateLocked(
        platformSlug: String,
        packageName: String,
        displayName: String
    ): CreateTemplateOutcome {
        val userDefinitions = loadLocked().definitions
        UserTierRules.builtinOwnerOf(packageName)?.let { owner ->
            return CreateTemplateOutcome.Failure(CreateTemplateFailure.BUILTIN_PACKAGE_CONFLICT, owner)
        }
        val canonicalPlatform = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val existing = userDefinitions.firstOrNull { it.packageName == packageName }
        if (existing != null) return extendExisting(existing, canonicalPlatform)

        if (!fileStore.ensureDir()) {
            return CreateTemplateOutcome.Failure(CreateTemplateFailure.CANNOT_CREATE_DIR, RELATIVE_DIR)
        }
        val template = EmulatorTemplateGenerator.generate(
            platformSlug = platformSlug,
            packageName = packageName,
            displayName = displayName,
            uniqueViewActivity = installedAppResolver.resolveUniqueViewActivity(packageName, platformSlug)
        )
        val relativePath = fileStore.relativePathOf(template.fileName)
        val alreadyExisted = fileStore.exists(template.fileName)
        if (!alreadyExisted && !fileStore.write(template.fileName, template.json.toByteArray(Charsets.UTF_8))) {
            return CreateTemplateOutcome.Failure(CreateTemplateFailure.CANNOT_WRITE_FILE, relativePath)
        }

        val loaded = loadLocked().definitions.firstOrNull { it.id == template.id && it.packageName == packageName }
        if (loaded == null) {
            if (!alreadyExisted) {
                fileStore.delete(template.fileName)
                loadLocked()
            }
            return CreateTemplateOutcome.Failure(CreateTemplateFailure.VALIDATION_FAILED, relativePath)
        }
        return CreateTemplateOutcome.Success(relativePath, loaded.toEmulatorDef(), alreadyExisted)
    }

    private fun extendExisting(existing: EmulatorDefinition, canonicalPlatform: String): CreateTemplateOutcome {
        val fileName = _report.value.files.firstOrNull { existing.id in it.loadedIds }?.fileName
            ?: "${existing.id}.json"
        val relativePath = fileStore.relativePathOf(fileName)
        if (canonicalPlatform in existing.platforms) {
            return CreateTemplateOutcome.Success(relativePath, existing.toEmulatorDef(), alreadyExisted = true)
        }
        val original = fileStore.readBytes(fileName)
            ?: return CreateTemplateOutcome.Failure(CreateTemplateFailure.CANNOT_WRITE_FILE, relativePath)
        val updatedJson = EmulatorTemplateGenerator.addPlatformToJson(
            existingJson = original.toString(Charsets.UTF_8),
            emulatorId = existing.id,
            platformSlug = canonicalPlatform
        ) ?: return CreateTemplateOutcome.Failure(CreateTemplateFailure.VALIDATION_FAILED, relativePath)
        if (!fileStore.write(fileName, updatedJson.toByteArray(Charsets.UTF_8))) {
            return CreateTemplateOutcome.Failure(CreateTemplateFailure.CANNOT_WRITE_FILE, relativePath)
        }
        val updated = loadLocked().definitions.firstOrNull {
            it.id == existing.id && it.packageName == existing.packageName && canonicalPlatform in it.platforms
        }
        if (updated == null) {
            fileStore.write(fileName, original)
            loadLocked()
            return CreateTemplateOutcome.Failure(CreateTemplateFailure.VALIDATION_FAILED, relativePath)
        }
        return CreateTemplateOutcome.Success(relativePath, updated.toEmulatorDef(), alreadyExisted = true)
    }

    companion object {
        private const val TAG = "CustomEmulatorRepository"
        const val RELATIVE_DIR = "Argosy/emulators"
    }
}
