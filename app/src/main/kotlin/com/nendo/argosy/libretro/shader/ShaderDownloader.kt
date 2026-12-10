package com.nendo.argosy.libretro.shader

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ShaderDownloader(private val catalogDir: File) {

    data class SyncResult(
        val downloaded: Int,
        val failed: Int,
        val alreadyInstalled: Int
    )

    suspend fun downloadShader(entry: ShaderRegistry.ShaderEntry): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                catalogDir.mkdirs()
                val targetFile = File(catalogDir, "${entry.id}.glsl")
                targetFile.writeBytes(fetch(ShaderRegistry.downloadUrl(entry)))
                targetFile
            }
        }

    /**
     * Every path of libretro/glsl-shaders from one git trees API request, served from [cacheFile]
     * for [LIBRARY_TTL_MS] and from the cached copy whatever its age when the request fails.
     */
    suspend fun loadLibrary(cacheFile: File): Result<ShaderLibrary> =
        withContext(Dispatchers.IO) {
            runCatching {
                ShaderLibraryStore(
                    cacheFile = cacheFile,
                    ttlMillis = LIBRARY_TTL_MS,
                    now = System::currentTimeMillis,
                    fetchTree = { String(fetch(GITHUB_TREE_URL, accept = GITHUB_JSON), Charsets.UTF_8) }
                ).load()
            }
        }

    /**
     * Downloads the preset at [repoPath] and every file it needs, following `#reference` targets,
     * pass shaders, lookup textures and `#include`s, into [targetRoot] with the repository's layout.
     * With a [library], paths are matched against its tree (case included) and files are read from
     * that tree's commit; a path the tree lacks fails the download. Returns the downloaded preset file.
     */
    suspend fun downloadPreset(repoPath: String, targetRoot: File, library: ShaderLibrary? = null): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = targetRoot.canonicalFile
                val presetPath = GlslpParser.normalize(repoPath)
                val pending = ArrayDeque(listOf(presetPath))
                val downloaded = linkedMapOf<File, ByteArray>()
                val visited = mutableSetOf<String>()
                val rawBase = library?.let { "$GITHUB_RAW_ROOT${it.sha}/" } ?: GITHUB_RAW_BASE
                while (pending.isNotEmpty()) {
                    val requested = pending.removeFirst()
                    val path = if (library == null) {
                        requested
                    } else {
                        library.resolve(requested)
                            ?: throw ShaderDownloadException("Preset names a file the repository lacks: $requested")
                    }
                    if (!visited.add(path)) continue
                    if (visited.size > MAX_PRESET_FILES) throw ShaderDownloadException("Preset needs more than $MAX_PRESET_FILES files")
                    if (path.startsWith("../") || path.startsWith("/")) {
                        throw ShaderDownloadException("Preset names a file outside the repository: $path")
                    }

                    val target = File(root, path).canonicalFile
                    if (!target.path.startsWith(root.path + File.separator)) {
                        throw ShaderDownloadException("Preset names a file outside the repository: $path")
                    }
                    val bytes = fetch(rawBase + encodePath(path))
                    downloaded[target] = bytes

                    when (path.substringAfterLast('.', "").lowercase()) {
                        "glslp" -> pending += GlslpParser.referencedFiles(path, String(bytes, Charsets.UTF_8))
                        "glsl", "inc", "h" -> {
                            val dir = GlslpParser.parentOf(path)
                            pending += GlslParser.includePaths(String(bytes, Charsets.UTF_8))
                                .map { GlslpParser.resolve(dir, it) }
                        }
                    }
                }

                val presetFile = File(root, presetPath).canonicalFile
                for ((file, bytes) in downloaded.entries.reversed()) {
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                }
                presetFile
            }
        }

    suspend fun syncPreInstalls(
        registry: ShaderRegistry
    ): SyncResult = withContext(Dispatchers.IO) {
        val missing = registry.getMissingPreInstalls()
        val installed = registry.getPreInstalls().size - missing.size

        if (missing.isEmpty()) {
            return@withContext SyncResult(0, 0, installed)
        }

        var downloaded = 0
        var failed = 0

        for (entry in missing) {
            val result = downloadShader(entry)
            if (result.isSuccess) {
                downloaded++
            } else {
                failed++
                Log.w(TAG, "Failed to download ${entry.id}: ${result.exceptionOrNull()?.message}")
            }
        }

        SyncResult(downloaded, failed, installed)
    }

    fun isInstalled(shaderId: String): Boolean {
        return File(catalogDir, "$shaderId.glsl").exists()
    }

    private fun fetch(url: String, accept: String? = null): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        accept?.let { connection.setRequestProperty("Accept", it) }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw ShaderDownloadException("HTTP ${connection.responseCode} for $url")
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun encodePath(path: String): String =
        path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    class ShaderDownloadException(message: String) : Exception(message)

    companion object {
        private const val TAG = "ShaderDownloader"
        private const val GITHUB_RAW_BASE = ShaderRegistry.GITHUB_RAW_BASE
        private const val GITHUB_RAW_ROOT = "https://raw.githubusercontent.com/libretro/glsl-shaders/"
        private const val GITHUB_TREE_URL =
            "https://api.github.com/repos/libretro/glsl-shaders/git/trees/master?recursive=1"
        private const val GITHUB_JSON = "application/vnd.github+json"
        private const val LIBRARY_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_PRESET_FILES = 256
    }
}
