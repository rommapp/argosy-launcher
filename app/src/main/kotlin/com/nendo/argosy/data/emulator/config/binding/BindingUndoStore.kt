package com.nendo.argosy.data.emulator.config.binding

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal sealed interface BindingUndo {
    val path: String
}

internal data class KeyUndo(
    override val path: String,
    val key: String,
    val previous: String?,
    val written: String?
) : BindingUndo

internal data class CreatedFileUndo(
    override val path: String,
    val writtenSha256: String
) : BindingUndo

internal class BindingUndoStore(private val root: File) {

    fun load(packageName: String): List<BindingUndo> {
        val text = runCatching { file(packageName).readText() }.getOrNull() ?: return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(::decode) }
    }

    fun save(packageName: String, records: List<BindingUndo>): Boolean {
        if (records.isEmpty()) return clear(packageName)
        if (!root.isDirectory && !root.mkdirs()) return false
        val array = JSONArray().apply { records.forEach { put(encode(it)) } }
        val tmp = File(root, "$packageName$TMP_SUFFIX")
        return runCatching {
            tmp.writeText(array.toString())
            tmp.renameTo(file(packageName))
        }.getOrDefault(false)
    }

    fun clear(packageName: String): Boolean {
        val target = file(packageName)
        return !target.exists() || target.delete()
    }

    fun packages(): List<String> = root.listFiles()
        ?.filter { it.isFile && it.name.endsWith(SUFFIX) }
        ?.map { it.name.removeSuffix(SUFFIX) }
        .orEmpty()

    /**
     * [existing] with [added] folded in. A key Argosy already changed keeps the value it held
     * before Argosy's first write, so a restore returns it to the user's own value.
     */
    fun merge(existing: List<BindingUndo>, added: List<BindingUndo>): List<BindingUndo> {
        val merged = existing.toMutableList()
        added.forEach { record ->
            val index = merged.indexOfFirst { it.sameTarget(record) }
            if (index < 0) {
                merged += record
                return@forEach
            }
            val current = merged[index]
            merged[index] = if (current is KeyUndo && record is KeyUndo) record.copy(previous = current.previous) else record
        }
        return merged
    }

    private fun BindingUndo.sameTarget(other: BindingUndo): Boolean = when {
        this is KeyUndo && other is KeyUndo -> path == other.path && key == other.key
        this is CreatedFileUndo && other is CreatedFileUndo -> path == other.path
        else -> false
    }

    private fun file(packageName: String): File = File(root, "$packageName$SUFFIX")

    private fun encode(record: BindingUndo): JSONObject = when (record) {
        is KeyUndo -> JSONObject()
            .put(TYPE, TYPE_KEY)
            .put(PATH, record.path)
            .put(KEY, record.key)
            .put(PREVIOUS, record.previous ?: JSONObject.NULL)
            .put(WRITTEN, record.written ?: JSONObject.NULL)
        is CreatedFileUndo -> JSONObject()
            .put(TYPE, TYPE_CREATED)
            .put(PATH, record.path)
            .put(SHA256, record.writtenSha256)
    }

    private fun decode(json: JSONObject): BindingUndo? {
        val path = json.optString(PATH).takeIf { it.isNotEmpty() } ?: return null
        return when (json.optString(TYPE)) {
            TYPE_KEY -> KeyUndo(
                path = path,
                key = json.optString(KEY).takeIf { it.isNotEmpty() } ?: return null,
                previous = json.nullableString(PREVIOUS),
                written = json.nullableString(WRITTEN)
            )
            TYPE_CREATED -> CreatedFileUndo(path, json.optString(SHA256).takeIf { it.isNotEmpty() } ?: return null)
            else -> null
        }
    }

    private fun JSONObject.nullableString(name: String): String? = if (isNull(name)) null else optString(name)

    companion object {
        const val DIR = "emulator-binding-undo"
        private const val SUFFIX = ".json"
        private const val TMP_SUFFIX = ".json.tmp"
        private const val TYPE = "type"
        private const val TYPE_KEY = "key"
        private const val TYPE_CREATED = "created"
        private const val PATH = "path"
        private const val KEY = "key"
        private const val PREVIOUS = "previous"
        private const val WRITTEN = "written"
        private const val SHA256 = "sha256"
    }
}
