package com.nendo.argosy.libretro.shader

import java.io.File

/**
 * Copies a shader file the user picked into the custom shader folder. A .zip unpacks into a folder
 * named after it; a .glsl is copied as a single-pass shader; a .glslp is copied with every file it
 * needs, keeping their layout relative to each other. Names already taken get a numbered suffix.
 */
object ShaderFileImporter {

    sealed interface Result {
        /**
         * [presetPaths] are the imported presets and shaders relative to the custom folder, the
         * first one the picker should focus.
         */
        data class Imported(val presetPaths: List<String>) : Result

        /**
         * The .glslp names files that do not exist next to it; nothing was copied.
         */
        data class MissingFiles(val paths: List<String>) : Result

        /**
         * The archive unpacked but holds no .glslp preset the picker can list.
         */
        data object NoPresets : Result

        data object Unsupported : Result
    }

    fun import(file: File, customDir: File): Result {
        customDir.mkdirs()
        return when (file.extension.lowercase()) {
            "zip" -> importArchive(file, customDir)
            ShaderRegistry.SHADER_EXTENSION -> importShader(file, customDir)
            ShaderRegistry.PRESET_EXTENSION -> importPreset(file, customDir)
            else -> Result.Unsupported
        }
    }

    private fun importArchive(file: File, customDir: File): Result {
        val target = freeName(customDir, file.nameWithoutExtension, "")
        ShaderArchiveImporter.unpack(file, target)
        val presets = target.walkTopDown()
            .onEnter { it == target || !it.name.startsWith(".") }
            .filter { it.isFile && it.extension.equals(ShaderRegistry.PRESET_EXTENSION, ignoreCase = true) }
            .map { it.relativeTo(customDir).invariantSeparatorsPath }
            .sortedBy { it.lowercase() }
            .toList()
        return if (presets.isEmpty()) Result.NoPresets else Result.Imported(presets)
    }

    private fun importShader(file: File, customDir: File): Result {
        val target = freeName(customDir, file.nameWithoutExtension, ".${ShaderRegistry.SHADER_EXTENSION}")
        file.copyTo(target)
        return Result.Imported(listOf(target.relativeTo(customDir).invariantSeparatorsPath))
    }

    private fun importPreset(file: File, customDir: File): Result {
        val presetDir = file.absoluteFile.parentFile ?: return Result.MissingFiles(listOf(file.name))
        val closure = ShaderDependencies.collect(file.name) { path ->
            File(presetDir, path).takeIf { it.isFile }?.readBytes()
        }
        if (closure.missing.isNotEmpty()) return Result.MissingFiles(closure.missing)

        val climb = closure.files.keys.maxOf { path -> path.split('/').takeWhile { it == ".." }.size }
        val anchor = (0 until climb).fold(presetDir) { dir, _ -> dir.parentFile ?: dir }
        val prefix = presetDir.relativeTo(anchor).invariantSeparatorsPath
        val target = freeName(customDir, file.nameWithoutExtension, "")

        val copies = closure.files.map { (path, bytes) ->
            val relative = GlslpParser.normalize(if (prefix.isEmpty()) path else "$prefix/$path")
            File(target, relative) to bytes
        }
        val targetRoot = target.canonicalFile
        for ((destination, _) in copies) {
            if (!destination.canonicalFile.path.startsWith(targetRoot.path + File.separator)) {
                return Result.MissingFiles(listOf(destination.name))
            }
        }
        for ((destination, bytes) in copies.asReversed()) {
            destination.parentFile?.mkdirs()
            destination.writeBytes(bytes)
        }
        return Result.Imported(listOf(copies.first().first.relativeTo(customDir).invariantSeparatorsPath))
    }

    private fun freeName(dir: File, base: String, extension: String): File {
        var candidate = File(dir, "$base$extension")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base-$index$extension")
            index++
        }
        return candidate
    }
}
