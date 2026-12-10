package com.nendo.argosy.libretro.shader

/**
 * The files a shader needs: starting at one .glslp or .glsl path, every `#reference` target,
 * pass shader, lookup texture, image override and `#include`, followed transitively. Paths are
 * normalized and relative to whatever root the read function resolves; a path that climbs above
 * that root keeps its leading `../` segments.
 */
object ShaderDependencies {

    const val MAX_FILES = 256

    /**
     * [files] holds every file that was read, in discovery order with the start file first;
     * [missing] every referenced path the read function had no bytes for.
     */
    data class Closure(
        val files: Map<String, ByteArray>,
        val missing: List<String>
    )

    class TooManyFilesException(limit: Int) : Exception("Shader needs more than $limit files")

    /**
     * Walks from [start], reading each file through [read], which returns null for a missing file.
     * Exceptions thrown by [read] propagate. Throws [TooManyFilesException] past [maxFiles].
     */
    fun collect(start: String, maxFiles: Int = MAX_FILES, read: (String) -> ByteArray?): Closure {
        val files = linkedMapOf<String, ByteArray>()
        val missing = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        val pending = ArrayDeque(listOf(GlslpParser.normalize(start)))

        while (pending.isNotEmpty()) {
            val path = pending.removeFirst()
            if (!visited.add(path)) continue
            val bytes = read(path)
            if (bytes == null) {
                missing += path
                continue
            }
            files[path] = bytes
            if (files.size > maxFiles) throw TooManyFilesException(maxFiles)
            pending += referencesOf(path, String(bytes, Charsets.UTF_8))
        }
        return Closure(files, missing)
    }

    private fun referencesOf(path: String, text: String): List<String> =
        when (path.substringAfterLast('.', "").lowercase()) {
            "glslp" -> GlslpParser.referencedFiles(path, text)
            "glsl", "inc", "h" -> {
                val dir = GlslpParser.parentOf(path)
                GlslParser.includePaths(text).map { GlslpParser.resolve(dir, it) }
            }
            else -> emptyList()
        }
}
