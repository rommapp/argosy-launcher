package com.nendo.argosy.libretro.shader

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Every file path of one shader source's tree, as returned by the GitHub git trees API. [ref] is
 * the commit the tree belongs to, which downloads are pinned to; [sha] names the tree itself;
 * [fetchedAt] is when it was read from the network, in epoch milliseconds.
 */
data class ShaderLibrary(
    val sha: String,
    val ref: String,
    val fetchedAt: Long,
    val files: List<String>
) {
    private val byLowercase: Map<String, String> by lazy { files.associateBy { it.lowercase() } }

    private val fileSet: Set<String> by lazy { files.toHashSet() }

    /**
     * The .glslp and .slangp presets [source] lists, sorted by path: those inside its scope path,
     * and for the built-in libretro source only those below a top-level folder.
     */
    fun presetsFor(source: ShaderSource): List<String> {
        val scope = source.path.trim('/')
        return files.filter { path ->
            path.substringAfterLast('.', "").lowercase() in PRESET_EXTENSIONS &&
                (scope.isEmpty() || path.startsWith("$scope/")) &&
                (!source.isLibretro || folderOf(path).isNotEmpty())
        }.sortedBy { it.lowercase() }
    }

    /**
     * The tree path for [path]: itself when the tree has it, else the tree path that matches it
     * ignoring case, else null.
     */
    fun resolve(path: String): String? =
        if (path in fileSet) path else byLowercase[path.lowercase()]

    fun toJson(): String = JSONObject()
        .put("sha", sha)
        .put("ref", ref)
        .put("fetchedAt", fetchedAt)
        .put("files", JSONArray(files))
        .toString()

    companion object {
        private val PRESET_EXTENSIONS = ShaderRegistry.PRESET_EXTENSIONS

        /**
         * The top-level folder of a repository path; empty for a file at the repository root.
         */
        fun folderOf(path: String): String = path.substringBefore('/', "")

        /**
         * The blob paths of a git trees API response for commit [ref]. Throws when the response is
         * truncated.
         */
        fun fromTreeJson(json: String, ref: String, fetchedAt: Long): ShaderLibrary {
            val root = JSONObject(json)
            if (root.optBoolean("truncated", false)) throw IllegalStateException("Shader tree listing is truncated")
            val tree = root.getJSONArray("tree")
            val files = (0 until tree.length())
                .map { tree.getJSONObject(it) }
                .filter { it.optString("type") == "blob" }
                .map { it.getString("path") }
            return ShaderLibrary(sha = root.getString("sha"), ref = ref, fetchedAt = fetchedAt, files = files)
        }

        fun fromJson(json: String): ShaderLibrary {
            val root = JSONObject(json)
            val files = root.getJSONArray("files")
            return ShaderLibrary(
                sha = root.getString("sha"),
                ref = root.getString("ref"),
                fetchedAt = root.getLong("fetchedAt"),
                files = (0 until files.length()).map { files.getString(it) }
            )
        }
    }
}

/**
 * One source's tree: [cacheFile] while it is younger than [ttlMillis], else the commit from
 * [fetchRef] and its tree from [fetchTree]. A failed fetch serves the cached tree at any age;
 * [load] throws only with no cache.
 */
class ShaderLibraryStore(
    private val cacheFile: File,
    private val ttlMillis: Long,
    private val now: () -> Long,
    private val fetchRef: () -> String,
    private val fetchTree: (ref: String) -> String
) {
    fun load(): ShaderLibrary {
        val cached = readCache()
        if (cached != null && isFresh(cached)) return cached
        return try {
            val ref = fetchRef().trim()
            val fetched = ShaderLibrary.fromTreeJson(fetchTree(ref), ref, now())
            writeCache(fetched)
            fetched
        } catch (e: Exception) {
            cached ?: throw e
        }
    }

    fun isFresh(library: ShaderLibrary): Boolean {
        val age = now() - library.fetchedAt
        return age in 0 until ttlMillis
    }

    private fun readCache(): ShaderLibrary? =
        try {
            if (cacheFile.isFile) ShaderLibrary.fromJson(cacheFile.readText()) else null
        } catch (_: Exception) {
            null
        }

    private fun writeCache(library: ShaderLibrary) {
        try {
            cacheFile.parentFile?.mkdirs()
            val staging = File(cacheFile.path + ".tmp")
            staging.writeText(library.toJson())
            if (!staging.renameTo(cacheFile)) staging.delete()
        } catch (_: Exception) {
            cacheFile.delete()
        }
    }
}
