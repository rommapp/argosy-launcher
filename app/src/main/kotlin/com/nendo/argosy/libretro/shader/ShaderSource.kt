package com.nendo.argosy.libretro.shader

import org.json.JSONArray
import org.json.JSONObject

/**
 * A GitHub repository the shader picker lists presets from. [branch] null means the default
 * branch; [path] scopes the listing to one folder of the repository, empty for all of it.
 * libretro/glsl-shaders is the built-in [LIBRETRO] source; every other source is user-added.
 */
data class ShaderSource(
    val owner: String,
    val repo: String,
    val branch: String? = null,
    val path: String = ""
) {
    /**
     * The identity of the source: owner/repo in lower case. Two sources with the same key are the
     * same repository whatever their branch or path.
     */
    val key: String get() = "$owner/$repo".lowercase()

    val label: String get() = "$owner/$repo"

    val isLibretro: Boolean get() = key == LIBRETRO.key

    /**
     * Where this source's downloads live, relative to the custom shader folder. Every path below
     * it keeps the repository's layout.
     */
    val storageFolder: String
        get() = if (isLibretro) ShaderRegistry.REPO_FOLDER else "$USER_SOURCES_FOLDER/$owner/$repo"

    /**
     * The tree cache file name for this source, relative to the app cache's shader folder.
     */
    val cacheFileName: String
        get() = if (isLibretro) "${ShaderRegistry.REPO_FOLDER}-tree.json" else "$USER_SOURCES_FOLDER/$owner/$repo-tree.json"

    fun toJson(): JSONObject = JSONObject()
        .put(JSON_OWNER, owner)
        .put(JSON_REPO, repo)
        .put(JSON_BRANCH, branch ?: "")
        .put(JSON_PATH, path)

    companion object {
        val LIBRETRO = ShaderSource("libretro", "glsl-shaders", branch = "master")

        const val USER_SOURCES_FOLDER = "sources"

        private const val JSON_OWNER = "owner"
        private const val JSON_REPO = "repo"
        private const val JSON_BRANCH = "branch"
        private const val JSON_PATH = "path"

        private val OWNER = Regex("""[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})""")
        private val REPO = Regex("""[A-Za-z0-9._-]{1,100}""")
        private val HOST_PREFIX = Regex("""^(?:https://)?(?:www\.)?github\.com/""", RegexOption.IGNORE_CASE)

        /**
         * The source a GitHub URL names, or null when [input] is not one. Accepted forms:
         * `https://github.com/owner/repo`, `github.com/owner/repo` (either with `www.` and an
         * optional `.git` or trailing slash), and either followed by `/tree/<branch>/<path>`.
         * The first segment after `tree` is the branch.
         */
        fun parseUrl(input: String): ShaderSource? {
            val trimmed = input.trim()
            val match = HOST_PREFIX.find(trimmed) ?: return null
            val rest = trimmed.substring(match.range.last + 1)
            if (rest.isEmpty() || rest.any { it == '?' || it == '#' || it.isWhitespace() }) return null
            val segments = rest.trimEnd('/').split('/')
            if (segments.size < 2 || segments.any { it.isEmpty() }) return null
            val owner = segments[0]
            val repo = segments[1].removeSuffix(".git")
            if (!OWNER.matches(owner) || !REPO.matches(repo) || repo == "." || repo == "..") return null
            if (segments.size == 2) return ShaderSource(owner, repo)
            if (segments[2] != "tree" || segments.size < 4) return null
            val branch = segments[3]
            val path = segments.drop(4)
            if (path.any { it == "." || it == ".." }) return null
            return ShaderSource(owner, repo, branch, path.joinToString("/"))
        }

        fun listToJson(sources: List<ShaderSource>): String =
            JSONArray(sources.map { it.toJson() }).toString()

        /**
         * Sources read back from [listToJson] output; an unreadable value reads as no sources.
         */
        fun listFromJson(json: String): List<ShaderSource> {
            if (json.isBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                (0 until array.length()).mapNotNull { index ->
                    val item = array.getJSONObject(index)
                    val owner = item.optString(JSON_OWNER)
                    val repo = item.optString(JSON_REPO)
                    if (owner.isBlank() || repo.isBlank()) return@mapNotNull null
                    ShaderSource(
                        owner = owner,
                        repo = repo,
                        branch = item.optString(JSON_BRANCH).ifBlank { null },
                        path = item.optString(JSON_PATH)
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
