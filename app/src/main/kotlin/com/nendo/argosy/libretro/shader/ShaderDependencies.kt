package com.nendo.argosy.libretro.shader

/**
 * The files a shader needs: starting at one .glslp, .slangp, .glsl or .slang path, every
 * `#reference` target, pass shader, lookup texture, image override, `#include` and
 * `#pragma include_optional`, followed transitively. Paths are normalized and relative to whatever
 * root the read function resolves; a path that climbs above that root keeps its leading `../`
 * segments.
 */
object ShaderDependencies {

    const val MAX_FILES = 256

    /**
     * [files] holds every file that was read, in discovery order with the start file first;
     * [missing] every required path the read function had no bytes for. A missing
     * `#pragma include_optional` target is in neither.
     */
    data class Closure(
        val files: Map<String, ByteArray>,
        val missing: List<String>
    )

    class TooManyFilesException(limit: Int) : Exception("Shader needs more than $limit files")

    private data class Reference(val path: String, val optional: Boolean)

    /**
     * Walks from [start], reading each file through [read], which returns null for a missing file.
     * Exceptions thrown by [read] propagate. Throws [TooManyFilesException] past [maxFiles].
     */
    fun collect(start: String, maxFiles: Int = MAX_FILES, read: (String) -> ByteArray?): Closure {
        val files = linkedMapOf<String, ByteArray>()
        val missing = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        val pending = ArrayDeque(listOf(Reference(GlslpParser.normalize(start), optional = false)))

        while (pending.isNotEmpty()) {
            val reference = pending.removeFirst()
            if (!visited.add(reference.path)) continue
            val bytes = read(reference.path)
            if (bytes == null) {
                if (!reference.optional) missing += reference.path
                continue
            }
            files[reference.path] = bytes
            if (files.size > maxFiles) throw TooManyFilesException(maxFiles)
            pending += referencesOf(reference.path, String(bytes, Charsets.UTF_8))
        }
        return Closure(files, missing)
    }

    private fun referencesOf(path: String, text: String): List<Reference> {
        val dir = GlslpParser.parentOf(path)
        return when (path.substringAfterLast('.', "").lowercase()) {
            "glslp", "slangp" -> GlslpParser.referencedFiles(path, text).map { Reference(it, optional = false) }
            "glsl" -> glslIncludes(dir, text)
            "slang" -> slangIncludes(dir, text)
            "inc", "h" -> (glslIncludes(dir, text) + slangIncludes(dir, text)).distinctBy { it.path }
            else -> emptyList()
        }
    }

    private fun glslIncludes(dir: String, text: String): List<Reference> =
        GlslParser.includePaths(text).map { Reference(GlslpParser.resolve(dir, it), optional = false) }

    private fun slangIncludes(dir: String, text: String): List<Reference> =
        SlangPreprocessor.includes(text).map { (target, optional) -> Reference(GlslpParser.resolve(dir, target), optional) }
}
