package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig.Custom.ScaleType
import com.swordfish.libretrodroid.ShaderConfig.Custom.Wrap
import kotlin.math.roundToInt

/**
 * Reads RetroArch legacy GLSL presets (.glslp) with the key set and defaults of RetroArch's
 * video_shader_parse.c, including `#reference` chains.
 */
object GlslpParser {

    const val MAX_PASSES = 64
    const val MAX_TEXTURES = 64
    const val MAX_REFERENCE_DEPTH = 16

    data class PresetPass(
        val shaderPath: String,
        val filterLinear: Boolean? = null,
        val wrap: Wrap = Wrap.BORDER,
        val scaleTypeX: ScaleType = ScaleType.NONE,
        val scaleTypeY: ScaleType = ScaleType.NONE,
        val scaleX: Float = 1.0f,
        val scaleY: Float = 1.0f,
        val mipmapInput: Boolean = false,
        val floatFramebuffer: Boolean = false,
        val srgbFramebuffer: Boolean = false,
        val frameCountMod: Int = 0,
        val alias: String = ""
    )

    data class PresetTexture(
        val name: String,
        val path: String,
        val linear: Boolean? = null,
        val mipmap: Boolean = false,
        val wrap: Wrap = Wrap.BORDER
    )

    /**
     * A parsed preset. [values] holds every key of the file, which is where RetroArch looks up
     * each `#pragma parameter` id. [references] are the raw `#reference` targets in file order.
     */
    data class Preset(
        val passes: List<PresetPass> = emptyList(),
        val textures: List<PresetTexture> = emptyList(),
        val feedbackPass: Int = -1,
        val values: Map<String, String> = emptyMap(),
        val references: List<String> = emptyList()
    ) {
        fun parameterValue(id: String): Float? = values[id]?.toFloatOrNull()
    }

    class PresetException(message: String) : Exception(message)

    private val REFERENCE = Regex("""^\s*#reference\s+"?([^"]+?)"?\s*$""")
    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "bmp", "tga")

    fun parse(content: String): Preset {
        val values = linkedMapOf<String, String>()
        val references = mutableListOf<String>()

        for (line in content.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val reference = REFERENCE.matchEntire(trimmed)
            if (reference != null) {
                references += reference.groupValues[1].trim()
                continue
            }
            if (trimmed.startsWith("#")) continue
            val eqIndex = trimmed.indexOf('=')
            if (eqIndex <= 0) continue
            val key = trimmed.substring(0, eqIndex).trim()
            values[key] = parseValue(trimmed.substring(eqIndex + 1))
        }

        val shaderCount = values["shaders"]?.toIntOrNull() ?: 0
        if (shaderCount > MAX_PASSES) throw PresetException("Preset declares $shaderCount passes; the limit is $MAX_PASSES")

        val passes = (0 until shaderCount).map { parsePass(values, it) }
        val textures = parseTextures(values)
        val feedbackPass = values["feedback_pass"]?.toIntOrNull() ?: -1

        return Preset(
            passes = passes,
            textures = textures,
            feedbackPass = feedbackPass,
            values = values,
            references = references
        )
    }

    /**
     * Loads [path] and every preset it `#reference`s through [read], which returns a file's text or
     * null when it is missing. Every path in the result is resolved against the preset that named it
     * and normalized, so they can be handed straight back to [read]. The deepest preset that sets
     * `shaders` supplies the passes; presets above it override only parameter values and texture paths.
     */
    fun load(path: String, read: (String) -> String?): Preset {
        val files = mutableListOf<Pair<String, Preset>>()
        var current: String? = normalize(path)
        while (current != null) {
            if (files.size > MAX_REFERENCE_DEPTH) throw PresetException("Preset references nest deeper than $MAX_REFERENCE_DEPTH")
            if (files.any { it.first == current }) throw PresetException("Preset references loop through $current")
            val text = read(current) ?: throw PresetException("Preset not found: $current")
            val preset = parse(text)
            files += current to preset
            current = if (preset.values.containsKey("shaders")) {
                null
            } else {
                preset.references.firstOrNull()?.let { resolve(parentOf(files.last().first), it) }
            }
        }

        val (rootPath, root) = files.last()
        if (!root.values.containsKey("shaders")) throw PresetException("Preset chain from $path never sets shaders")
        val rootDir = parentOf(rootPath)

        var textures = root.textures.map { it.copy(path = resolve(rootDir, it.path)) }
        var values: Map<String, String> = root.values
        for ((filePath, preset) in files.dropLast(1).asReversed()) {
            val dir = parentOf(filePath)
            textures = textures.map { texture ->
                preset.values[texture.name]?.let { texture.copy(path = resolve(dir, it)) } ?: texture
            }
            values = values + preset.values
        }

        return root.copy(
            passes = root.passes.map { it.copy(shaderPath = resolve(rootDir, it.shaderPath)) },
            textures = textures,
            values = values,
            references = emptyList()
        )
    }

    /**
     * Every file [content] names, resolved against [presetPath]: references, pass shaders, lookup
     * textures and any value that names an image (texture overrides in a referencing preset).
     */
    fun referencedFiles(presetPath: String, content: String): List<String> {
        val preset = parse(content)
        val dir = parentOf(normalize(presetPath))
        val raw = preset.references +
            preset.passes.map { it.shaderPath } +
            preset.textures.map { it.path } +
            preset.values.values.filter { it.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS }
        return raw.filter { it.isNotBlank() }.map { resolve(dir, it) }.distinct()
    }

    fun resolve(dir: String, relative: String): String {
        val cleaned = relative.trim().replace('\\', '/')
        if (cleaned.startsWith("/")) return normalize(cleaned)
        return normalize(if (dir.isEmpty()) cleaned else "$dir/$cleaned")
    }

    fun normalize(path: String): String {
        val absolute = path.startsWith("/")
        val segments = ArrayDeque<String>()
        for (segment in path.replace('\\', '/').split('/')) {
            when {
                segment.isEmpty() || segment == "." -> Unit
                segment == ".." && segments.isNotEmpty() && segments.last() != ".." -> segments.removeLast()
                else -> segments.addLast(segment)
            }
        }
        val joined = segments.joinToString("/")
        return if (absolute) "/$joined" else joined
    }

    fun parentOf(path: String): String = path.substringBeforeLast('/', "")

    private fun parseValue(raw: String): String {
        val value = raw.trim()
        if (value.startsWith("\"")) {
            val end = value.indexOf('"', 1)
            return if (end > 0) value.substring(1, end) else value.removePrefix("\"")
        }
        val comment = value.indexOf('#')
        return (if (comment >= 0) value.substring(0, comment) else value).trim()
    }

    private fun parsePass(values: Map<String, String>, index: Int): PresetPass {
        val sharedType = values["scale_type$index"]
        val typeXName = sharedType ?: values["scale_type_x$index"]
        val typeYName = sharedType ?: values["scale_type_y$index"]

        val scaled = !typeXName.isNullOrBlank() || !typeYName.isNullOrBlank()
        val typeX = if (scaled) parseScaleType(typeXName) else ScaleType.NONE
        val typeY = if (scaled) parseScaleType(typeYName) else ScaleType.NONE

        val sharedScale = values["scale$index"]?.toFloatOrNull()
        val scaleX = if (scaled) sharedScale ?: values["scale_x$index"]?.toFloatOrNull() ?: 1.0f else 1.0f
        val scaleY = if (scaled) sharedScale ?: values["scale_y$index"]?.toFloatOrNull() ?: 1.0f else 1.0f

        return PresetPass(
            shaderPath = values["shader$index"] ?: throw PresetException("Preset has no shader$index"),
            filterLinear = parseBoolean(values["filter_linear$index"]),
            wrap = parseWrap(values["wrap_mode$index"]),
            scaleTypeX = typeX,
            scaleTypeY = typeY,
            scaleX = absoluteRounded(typeX, scaleX),
            scaleY = absoluteRounded(typeY, scaleY),
            mipmapInput = parseBoolean(values["mipmap_input$index"]) ?: false,
            floatFramebuffer = parseBoolean(values["float_framebuffer$index"]) ?: false,
            srgbFramebuffer = parseBoolean(values["srgb_framebuffer$index"]) ?: false,
            frameCountMod = values["frame_count_mod$index"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            alias = values["alias$index"].orEmpty()
        )
    }

    private fun parseTextures(values: Map<String, String>): List<PresetTexture> {
        val ids = values["textures"].orEmpty().split(';').map { it.trim() }.filter { it.isNotEmpty() }
        if (ids.size > MAX_TEXTURES) throw PresetException("Preset declares ${ids.size} textures; the limit is $MAX_TEXTURES")
        return ids.map { id ->
            PresetTexture(
                name = id,
                path = values[id] ?: throw PresetException("Preset texture $id has no path"),
                linear = parseBoolean(values["${id}_linear"]),
                mipmap = parseBoolean(values["${id}_mipmap"]) ?: false,
                wrap = parseWrap(values["${id}_wrap_mode"])
            )
        }
    }

    private fun absoluteRounded(type: ScaleType, scale: Float): Float =
        if (type == ScaleType.ABSOLUTE) scale.roundToInt().toFloat() else scale

    private fun parseScaleType(name: String?): ScaleType = when (name?.trim()) {
        "viewport" -> ScaleType.VIEWPORT
        "absolute" -> ScaleType.ABSOLUTE
        "original" -> ScaleType.ORIGINAL
        else -> ScaleType.SOURCE
    }

    private fun parseWrap(name: String?): Wrap = when (name?.trim()) {
        "clamp_to_edge" -> Wrap.EDGE
        "repeat" -> Wrap.REPEAT
        "mirrored_repeat" -> Wrap.MIRRORED_REPEAT
        else -> Wrap.BORDER
    }

    private fun parseBoolean(value: String?): Boolean? = when (value?.trim()?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }
}
