package com.nendo.argosy.libretro.shader

/**
 * Prepares a RetroArch .slang file the way RetroArch's glslang_util does before compiling it:
 * includes expanded with `#line` markers, the supported-feature defines added, the `#pragma`
 * metadata read, and one source built per stage from the `#pragma stage` sections.
 */
object SlangPreprocessor {

    const val MAX_INCLUDE_DEPTH = 16

    data class Parameter(
        val id: String,
        val description: String,
        val initial: Float,
        val minimum: Float,
        val maximum: Float,
        val step: Float
    )

    /**
     * [name] is the `#pragma name` alias, empty when the file sets none; [format] is the
     * `#pragma format` name, empty when the file sets none.
     */
    data class Meta(
        val name: String = "",
        val format: String = "",
        val parameters: List<Parameter> = emptyList()
    )

    data class Stages(
        val vertex: String,
        val fragment: String,
        val meta: Meta
    )

    class SlangException(message: String) : Exception(message)

    private const val VERSION_PREFIX = "#version "
    private const val INCLUDE_PREFIX = "#include "
    private const val INCLUDE_OPTIONAL_PREFIX = "#pragma include_optional "
    private const val PRAGMA_PREFIX = "#pragma"
    private const val STAGE_PREFIX = "#pragma stage "
    private const val NAME_PREFIX = "#pragma name "
    private const val FORMAT_PREFIX = "#pragma format "
    private const val PARAMETER_PREFIX = "#pragma parameter "
    private const val LINE_DIRECTIVE_EXTENSION = "#extension GL_GOOGLE_cpp_style_line_directive : require"
    private val FEATURE_DEFINES = listOf(
        "#define _HAS_ORIGINALASPECT_UNIFORMS",
        "#define _HAS_FRAMETIME_UNIFORMS"
    )
    private val PARAMETER = Regex("""^#pragma parameter\s+(\S{1,63})\s+"([^"]{1,63})"(.*)$""")
    private val LEADING_FLOAT = Regex("""^\s*([-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?)""")

    val FORMATS = setOf(
        "R8_UNORM", "R8_UINT", "R8_SINT", "R8G8_UNORM", "R8G8_UINT", "R8G8_SINT",
        "R8G8B8A8_UNORM", "R8G8B8A8_UINT", "R8G8B8A8_SINT", "R8G8B8A8_SRGB",
        "A2B10G10R10_UNORM_PACK32", "A2B10G10R10_UINT_PACK32",
        "R16_UINT", "R16_SINT", "R16_SFLOAT", "R16G16_UINT", "R16G16_SINT", "R16G16_SFLOAT",
        "R16G16B16A16_UINT", "R16G16B16A16_SINT", "R16G16B16A16_SFLOAT",
        "R32_UINT", "R32_SINT", "R32_SFLOAT", "R32G32_UINT", "R32G32_SINT", "R32G32_SFLOAT",
        "R32G32B32A32_UINT", "R32G32B32A32_SINT", "R32G32B32A32_SFLOAT"
    )

    /**
     * Reads the .slang file at [path] through [read], which returns a file's text or null when it is
     * missing, and splits it into stage sources. Throws [SlangException] where RetroArch rejects it.
     */
    fun load(path: String, read: (String) -> String?): Stages {
        val lines = readShaderFile(GlslpParser.normalize(path), read, root = true, optional = false, depth = 0)
            ?: throw SlangException("Shader not found: $path")
        return Stages(
            vertex = buildStageSource(lines, "vertex"),
            fragment = buildStageSource(lines, "fragment"),
            meta = parseMeta(lines)
        )
    }

    /**
     * The lines of [path] with every include expanded, or null when [path] is missing.
     */
    fun readShaderFile(path: String, read: (String) -> String?, root: Boolean, optional: Boolean, depth: Int): List<String>? {
        if (depth > MAX_INCLUDE_DEPTH) throw SlangException("Includes nest deeper than $MAX_INCLUDE_DEPTH")
        val text = read(path) ?: if (optional) return null else throw SlangException("Shader not found: $path")
        val lines = text.replace("\r", "").split('\n')
        val basename = path.substringAfterLast('/')
        val output = mutableListOf<String>()

        if (root && path.substringAfterLast('.', "") == "slang") {
            val first = lines.first()
            if (!first.startsWith(VERSION_PREFIX)) {
                throw SlangException("First line of the shader must contain a valid #version string")
            }
            output += first
            output += LINE_DIRECTIVE_EXTENSION
        }

        output += FEATURE_DEFINES
        output += "#line ${if (root) 2 else 1} \"$basename\""

        val dir = GlslpParser.parentOf(path)
        for (index in (if (root) 1 else 0) until lines.size) {
            val line = lines[index]
            val includeOptional = line.startsWith(INCLUDE_OPTIONAL_PREFIX)
            if (line.startsWith(INCLUDE_PREFIX) || includeOptional) {
                val target = includeTarget(line) ?: throw SlangException("Invalid include statement \"$line\"")
                val included = readShaderFile(
                    GlslpParser.resolve(dir, target), read, root = false, optional = includeOptional, depth = depth + 1
                )
                if (included != null) output += included
                output += "#line ${index + 1} \"$basename\""
            } else if (line.startsWith("#endif") || line.startsWith(PRAGMA_PREFIX)) {
                output += line
                output += "#line ${index + 2} \"$basename\""
            } else {
                output += line
            }
        }
        return output
    }

    /**
     * The `#include` and `#pragma include_optional` targets of [source] in file order, each with
     * whether it is optional.
     */
    fun includes(source: String): List<Pair<String, Boolean>> =
        source.replace("\r", "").split('\n').mapNotNull { line ->
            val optional = line.startsWith(INCLUDE_OPTIONAL_PREFIX)
            if (!line.startsWith(INCLUDE_PREFIX) && !optional) return@mapNotNull null
            includeTarget(line)?.let { it to optional }
        }

    fun buildStageSource(lines: List<String>, stage: String): String {
        if (lines.isEmpty()) return ""
        val builder = StringBuilder()
        builder.append(lines.first()).append('\n')
        var active = true
        for (line in lines.drop(1)) {
            if (line.startsWith(PRAGMA_PREFIX)) {
                when {
                    line.startsWith(STAGE_PREFIX) -> active = line == STAGE_PREFIX + stage
                    line.startsWith(NAME_PREFIX) || line.startsWith(FORMAT_PREFIX) -> Unit
                    active -> builder.append(line)
                }
            } else if (active) {
                builder.append(line)
            }
            builder.append('\n')
        }
        return builder.toString()
    }

    fun parseMeta(lines: List<String>): Meta {
        var name = ""
        var format = ""
        val parameters = mutableListOf<Parameter>()
        for (line in lines) {
            if (!line.startsWith(PRAGMA_PREFIX)) continue
            when {
                line.startsWith(NAME_PREFIX) -> {
                    if (name.isNotEmpty()) throw SlangException("Trying to declare multiple names for file")
                    name = line.removePrefix(NAME_PREFIX).trimStart(' ')
                }
                line.startsWith(PARAMETER_PREFIX) -> {
                    val parameter = parseParameter(line) ?: throw SlangException("Invalid #pragma parameter line: \"$line\"")
                    val existing = parameters.firstOrNull { it.id == parameter.id }
                    if (existing == null) {
                        parameters += parameter
                    } else if (existing != parameter) {
                        throw SlangException("Duplicate parameters found for \"${parameter.id}\", but arguments do not match")
                    }
                }
                line.startsWith(FORMAT_PREFIX) -> {
                    if (format.isNotEmpty()) throw SlangException("Trying to declare format multiple times for file")
                    val value = line.removePrefix(FORMAT_PREFIX).trimStart(' ')
                    if (value !in FORMATS) throw SlangException("Failed to find format \"$value\"")
                    format = value
                }
            }
        }
        return Meta(name = name, format = format, parameters = parameters)
    }

    private fun parseParameter(line: String): Parameter? {
        val match = PARAMETER.matchEntire(line) ?: return null
        val numbers = leadingFloats(match.groupValues[3], limit = 4)
        if (numbers.size < 3) return null
        val (initial, minimum, maximum) = numbers
        val step = numbers.getOrNull(3) ?: (0.1f * (maximum - minimum))
        return Parameter(match.groupValues[1], match.groupValues[2], initial, minimum, maximum, step)
    }

    private fun leadingFloats(text: String, limit: Int): List<Float> {
        val values = mutableListOf<Float>()
        var rest = text
        while (values.size < limit) {
            val match = LEADING_FLOAT.find(rest) ?: break
            values += match.groupValues[1].toFloatOrNull() ?: break
            rest = rest.substring(match.range.last + 1)
            if (rest.isNotEmpty() && !rest.first().isWhitespace()) break
        }
        return values
    }

    private fun includeTarget(line: String): String? {
        val start = line.indexOf('"')
        if (start < 0) return null
        val end = line.indexOf('"', start + 1)
        if (end < 0) return null
        return line.substring(start + 1, end).ifEmpty { null }
    }
}
