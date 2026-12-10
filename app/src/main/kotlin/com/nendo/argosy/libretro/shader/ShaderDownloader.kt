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
     * Every path of [source]'s repository at the head of its branch (the default branch when it
     * names none): one commits request for the commit, one git trees request for its tree. Served
     * from [cacheFile] for [LIBRARY_TTL_MS], and from the cached copy whatever its age when the
     * requests fail.
     */
    suspend fun loadLibrary(source: ShaderSource, cacheFile: File): Result<ShaderLibrary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val repoApi = "$GITHUB_API_REPOS${encodePath(source.owner)}/${encodePath(source.repo)}"
                ShaderLibraryStore(
                    cacheFile = cacheFile,
                    ttlMillis = LIBRARY_TTL_MS,
                    now = System::currentTimeMillis,
                    fetchRef = {
                        val branch = source.branch ?: DEFAULT_BRANCH_REF
                        String(fetch("$repoApi/commits/${encodePath(branch)}", accept = GITHUB_SHA), Charsets.UTF_8)
                    },
                    fetchTree = { ref ->
                        String(fetch("$repoApi/git/trees/$ref?recursive=1", accept = GITHUB_JSON), Charsets.UTF_8)
                    }
                ).load()
            }
        }

    /**
     * Downloads [source]'s preset at [repoPath] and every file it needs into [targetRoot] with the
     * repository's layout, each file under the path the preset names it by. With a [library],
     * names are matched against its tree ignoring case and read from its commit; a name the tree
     * lacks fails the download and nothing is written. Returns the downloaded preset file.
     */
    suspend fun downloadPreset(
        source: ShaderSource,
        repoPath: String,
        targetRoot: File,
        library: ShaderLibrary? = null
    ): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = targetRoot.canonicalFile
                val presetPath = GlslpParser.normalize(repoPath)
                val ref = library?.ref ?: source.branch ?: DEFAULT_BRANCH_REF
                val rawBase = "$GITHUB_RAW_ROOT${encodePath(source.owner)}/${encodePath(source.repo)}/$ref/"
                val closure = ShaderDependencies.collect(presetPath, MAX_PRESET_FILES) { path ->
                    if (path.startsWith("../") || path.startsWith("/")) {
                        throw ShaderDownloadException("Preset names a file outside the repository: $path")
                    }
                    val treePath = if (library == null) path else library.resolve(path) ?: return@collect null
                    fetch(rawBase + encodePath(treePath))
                }
                if (closure.missing.isNotEmpty()) {
                    throw ShaderDownloadException("Preset names files the repository lacks: ${closure.missing.joinToString()}")
                }

                val targets = closure.files.map { (path, bytes) ->
                    val target = File(root, path).canonicalFile
                    if (!target.path.startsWith(root.path + File.separator)) {
                        throw ShaderDownloadException("Preset names a file outside the repository: $path")
                    }
                    target to bytes
                }
                for ((file, bytes) in targets.asReversed()) {
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                }
                File(root, presetPath).canonicalFile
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
        private const val GITHUB_RAW_ROOT = "https://raw.githubusercontent.com/"
        private const val GITHUB_API_REPOS = "https://api.github.com/repos/"
        private const val DEFAULT_BRANCH_REF = "HEAD"
        private const val GITHUB_JSON = "application/vnd.github+json"
        private const val GITHUB_SHA = "application/vnd.github.sha"
        private const val LIBRARY_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_PRESET_FILES = 256
    }
}
