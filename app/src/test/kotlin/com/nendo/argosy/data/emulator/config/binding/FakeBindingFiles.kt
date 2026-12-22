package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.config.ConfigRead

internal class FakeBindingFiles : BindingFiles {
    val files = linkedMapOf<String, String>()
    val modes = mutableMapOf<String, String>()
    val dirs = mutableSetOf<String>()
    val unreadable = mutableSetOf<String>()
    var stops = 0
    var stopSucceeds = true

    fun text(path: String): String? = files[path]

    fun put(path: String, text: String) {
        files[path] = text
        addDirsOf(path)
    }

    fun addDir(dir: String) {
        var current = dir.trimEnd('/')
        while (current.isNotEmpty()) {
            dirs += current
            current = current.substringBeforeLast('/', "")
        }
    }

    private fun addDirsOf(path: String) = addDir(path.substringBeforeLast('/'))

    override suspend fun stop(packageName: String): Boolean {
        stops++
        return stopSucceeds
    }

    override fun read(path: String): ConfigRead = when {
        path in unreadable -> ConfigRead.Unreadable
        else -> files[path]?.let { ConfigRead.Found(it.toByteArray(Charsets.UTF_8)) } ?: ConfigRead.Missing
    }

    override fun list(dir: String, suffixes: Set<String>): List<String>? {
        if (dir in unreadable) return null
        val prefix = dir.trimEnd('/') + "/"
        return files.keys.filter { path -> path.startsWith(prefix) && suffixes.any { path.endsWith(it) } }
    }

    override fun ensureDir(dir: String): DirResult {
        if (dir in dirs) return DirResult.READY
        if (dir.substringBeforeLast('/') !in dirs) return DirResult.PARENT_MISSING
        dirs += dir
        return DirResult.READY
    }

    override fun replace(path: String, bytes: ByteArray): Boolean {
        if (path !in files) return false
        files[path] = bytes.toString(Charsets.UTF_8)
        return true
    }

    override fun create(path: String, bytes: ByteArray, mode: String): Boolean {
        if (path in files || path.substringBeforeLast('/') !in dirs) return false
        files[path] = bytes.toString(Charsets.UTF_8)
        modes[path] = mode
        return true
    }

    override fun delete(path: String): Boolean {
        files.remove(path)
        return true
    }
}
