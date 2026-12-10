package com.nendo.argosy.libretro.shader

/**
 * Prepares a RetroArch legacy .glsl file the way RetroArch's GLSL driver does: the whole file is
 * compiled once per stage behind `#define VERTEX` or `#define FRAGMENT`, with `PARAMETER_UNIFORM`
 * defined and `#pragma parameter` values left as runtime uniforms. The `#version` line is removed
 * and reported in [ParsedShader.version]; the renderer prepends the GLES directive for it.
 */
object GlslParser {

    data class ParsedShader(
        val vertex: String,
        val fragment: String,
        val version: Int = 0,
        val parameters: List<ShaderParameter> = emptyList()
    )

    data class ShaderParameter(
        val name: String,
        val description: String,
        val initial: Float,
        val min: Float,
        val max: Float,
        val step: Float
    )

    const val MAX_INCLUDE_DEPTH = 16

    private val STAGE_MARKER = Regex("""defined\s*\(\s*(VERTEX|FRAGMENT)\s*\)|#\s*ifdef\s+(VERTEX|FRAGMENT)\b""")
    private val VERSION_DIRECTIVE = Regex("""^\s*#\s*version\s+(\d+).*$""")
    private val PRAGMA_PARAMETER_LINE = Regex("""^\s*#\s*pragma\s+parameter\s.*$""")
    private val PRAGMA_PARAMETER = Regex(
        """#\s*pragma\s+parameter\s+(\w+)\s+"([^"]*)"\s+([-+.\deE]+)\s+([-+.\deE]+)\s+([-+.\deE]+)(?:\s+([-+.\deE]+))?"""
    )
    private val INCLUDE = Regex("""^\s*#\s*include\s+"([^"]+)"\s*$""")
    private val PRECISION_STATEMENT = Regex("""precision\s+(mediump|highp)\s+float""")

    private const val COMMON_DEFINES = "#define PARAMETER_UNIFORM\n" +
        "#define _HAS_SENSOR_UNIFORMS\n" +
        "#define _HAS_ORIGINALASPECT_UNIFORMS\n"

    private const val ES_PRECISION = """#ifdef GL_ES
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
#endif
"""

    /**
     * Splits [source] into its two stage sources. [aliases] are every pass alias of the preset the
     * file belongs to; each becomes a `#define <alias>_ALIAS` line, as RetroArch injects them.
     */
    fun parse(source: String, aliases: List<String> = emptyList()): ParsedShader {
        val lines = source.lines()
        if (lines.none { STAGE_MARKER.containsMatchIn(it) }) {
            throw IllegalArgumentException(
                "GLSL file missing #if defined(VERTEX) / #elif defined(FRAGMENT) structure"
            )
        }

        var version = 0
        val body = lines.joinToString("\n") { line ->
            val versionMatch = VERSION_DIRECTIVE.matchEntire(line)
            when {
                versionMatch != null -> {
                    if (version == 0) version = versionMatch.groupValues[1].toIntOrNull() ?: 0
                    ""
                }
                PRAGMA_PARAMETER_LINE.matches(line) -> ""
                else -> line
            }
        }

        val aliasDefines = aliases.filter { it.isNotBlank() }.joinToString("") { "#define ${it}_ALIAS\n" }
        val precision = if (PRECISION_STATEMENT.containsMatchIn(body)) "" else ES_PRECISION

        return ParsedShader(
            vertex = "#define VERTEX\n$COMMON_DEFINES$aliasDefines$body",
            fragment = "#define FRAGMENT\n$COMMON_DEFINES$aliasDefines$precision$body",
            version = version,
            parameters = parseParameters(lines)
        )
    }

    fun parseParameters(lines: List<String>): List<ShaderParameter> {
        val seen = mutableSetOf<String>()
        return lines.mapNotNull { line ->
            PRAGMA_PARAMETER.find(line)?.let { match ->
                val values = match.groupValues
                val min = values[4].toFloatOrNull() ?: 0f
                val max = values[5].toFloatOrNull() ?: 1f
                ShaderParameter(
                    name = values[1],
                    description = values[2],
                    initial = values[3].toFloatOrNull() ?: 0f,
                    min = min,
                    max = max,
                    step = values[6].toFloatOrNull() ?: (0.1f * (max - min))
                )
            }?.takeIf { seen.add(it.name) }
        }
    }

    fun includePaths(source: String): List<String> =
        source.lines().mapNotNull { INCLUDE.matchEntire(it)?.groupValues?.get(1) }

    /**
     * [source] with each `#include "path"` replaced by the file it names, resolved against
     * [sourcePath] and read through [read]. A missing include throws.
     */
    fun expandIncludes(source: String, sourcePath: String, read: (String) -> String?, depth: Int = 0): String {
        if (depth > MAX_INCLUDE_DEPTH) throw IllegalArgumentException("Includes nest deeper than $MAX_INCLUDE_DEPTH")
        val dir = GlslpParser.parentOf(GlslpParser.normalize(sourcePath))
        return source.lines().joinToString("\n") { line ->
            val match = INCLUDE.matchEntire(line) ?: return@joinToString line
            val path = GlslpParser.resolve(dir, match.groupValues[1])
            val included = read(path) ?: throw IllegalArgumentException("Include not found: $path")
            expandIncludes(included, path, read, depth + 1)
        }
    }
}
