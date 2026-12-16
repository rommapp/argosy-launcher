package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig.Custom.Filter
import com.swordfish.libretrodroid.ShaderConfig.Custom.ScaleType
import com.swordfish.libretrodroid.ShaderConfig.Custom.ShaderPass

/**
 * A shader source read from disk. Every pass carries the default value of every parameter;
 * [textures] index-match each pass's `textures` list and still have to be decoded.
 */
data class LoadedShader(
    val passes: List<ShaderPass>,
    val textures: List<GlslpParser.PresetTexture> = emptyList(),
    val feedbackPass: Int = -1,
    val parameters: List<GlslParser.ShaderParameter> = emptyList()
) {
    /**
     * Every declared parameter mapped to its value in [overrides] when that parses as a float,
     * else its default, in declaration order.
     */
    fun parameterValues(overrides: Map<String, String>): Map<String, Float> =
        parameters.associate { parameter ->
            parameter.name to (overrides[parameter.name]?.toFloatOrNull() ?: parameter.initial)
        }
}

/**
 * Loads single .glsl and .slang files and .glslp and .slangp presets through a path-based read
 * function. Paths are relative to whatever root that function resolves.
 */
object ShaderPresetLoader {

    const val GLSL_EXTENSION = "glsl"
    const val GLSLP_EXTENSION = "glslp"
    const val SLANG_EXTENSION = "slang"
    const val SLANGP_EXTENSION = "slangp"

    private const val FLOAT_FORMAT = "R16G16B16A16_SFLOAT"
    private const val SRGB_FORMAT = "R8G8B8A8_SRGB"

    /**
     * Loads [path] by its extension. Throws [IllegalArgumentException] for any other extension.
     */
    fun load(path: String, read: (String) -> String?): LoadedShader =
        when (path.substringAfterLast('.', "").lowercase()) {
            GLSL_EXTENSION -> loadGlsl(path, read)
            GLSLP_EXTENSION -> loadPreset(path, read)
            SLANG_EXTENSION -> loadSlang(path, read)
            SLANGP_EXTENSION -> loadSlangPreset(path, read)
            else -> throw IllegalArgumentException("Not a shader file: $path")
        }

    fun loadSlang(path: String, read: (String) -> String?): LoadedShader {
        val stages = SlangPreprocessor.load(path, read)
        val parameters = stages.meta.parameters.map { it.toShaderParameter() }
        return LoadedShader(
            passes = listOf(
                ShaderPass(
                    vertex = stages.vertex,
                    fragment = stages.fragment,
                    alias = stages.meta.name,
                    parameters = parameters.associate { it.name to it.initial },
                    slang = true,
                    format = stages.meta.format
                )
            ),
            parameters = parameters
        )
    }

    /**
     * Loads a .slangp preset. As RetroArch's GL core driver does, a pass takes its alias from the
     * preset and else from its `#pragma name`, and its framebuffer format from the preset's
     * srgb_framebuffer or float_framebuffer only when the pass sets a scale, else from its
     * `#pragma format`.
     */
    fun loadSlangPreset(path: String, read: (String) -> String?): LoadedShader {
        val preset = GlslpParser.load(path, read)
        val stages = preset.passes.map { SlangPreprocessor.load(it.shaderPath, read) }

        val declared = mutableListOf<SlangPreprocessor.Parameter>()
        for (parameter in stages.flatMap { it.meta.parameters }) {
            val existing = declared.firstOrNull { it.id == parameter.id }
            if (existing == null) {
                declared += parameter
            } else if (existing != parameter) {
                throw SlangPreprocessor.SlangException(
                    "Duplicate parameters found for \"${parameter.id}\", but arguments do not match"
                )
            }
        }
        val parameters = declared.map { declaration ->
            val parameter = declaration.toShaderParameter()
            preset.parameterValue(parameter.name)?.let { parameter.copy(initial = it) } ?: parameter
        }
        val defaults = parameters.associate { it.name to it.initial }
        val textureIndices = preset.textures.indices.toList()

        val passes = preset.passes.zip(stages).map { (pass, stage) ->
            val scaled = pass.scaleTypeX != ScaleType.NONE || pass.scaleTypeY != ScaleType.NONE
            ShaderPass(
                vertex = stage.vertex,
                fragment = stage.fragment,
                filter = filterOf(pass.filterLinear),
                scaleTypeX = pass.scaleTypeX,
                scaleTypeY = pass.scaleTypeY,
                scaleX = pass.scaleX,
                scaleY = pass.scaleY,
                wrap = pass.wrap,
                mipmapInput = pass.mipmapInput,
                frameCountMod = pass.frameCountMod,
                alias = pass.alias.ifBlank { stage.meta.name },
                textures = textureIndices,
                parameters = defaults,
                slang = true,
                format = when {
                    scaled && pass.srgbFramebuffer -> SRGB_FORMAT
                    scaled && pass.floatFramebuffer -> FLOAT_FORMAT
                    else -> stage.meta.format
                }
            )
        }

        return LoadedShader(
            passes = passes,
            textures = preset.textures,
            feedbackPass = -1,
            parameters = parameters
        )
    }

    private fun SlangPreprocessor.Parameter.toShaderParameter() = GlslParser.ShaderParameter(
        name = id,
        description = description,
        initial = initial,
        min = minimum,
        max = maximum,
        step = step
    )

    fun loadGlsl(path: String, read: (String) -> String?): LoadedShader {
        val normalized = GlslpParser.normalize(path)
        val text = read(normalized) ?: throw IllegalArgumentException("Shader not found: $normalized")
        val parsed = GlslParser.parse(GlslParser.expandIncludes(text, normalized, read))
        val defaults = parsed.parameters.associate { it.name to it.initial }
        return LoadedShader(
            passes = listOf(
                ShaderPass(
                    vertex = parsed.vertex,
                    fragment = parsed.fragment,
                    glslVersion = parsed.version,
                    parameters = defaults
                )
            ),
            parameters = parsed.parameters
        )
    }

    fun loadPreset(path: String, read: (String) -> String?): LoadedShader {
        val preset = GlslpParser.load(path, read)
        val aliases = preset.passes.map { it.alias }.filter { it.isNotBlank() }
        val parsed = preset.passes.map { pass ->
            val text = read(pass.shaderPath) ?: throw IllegalArgumentException("Shader not found: ${pass.shaderPath}")
            GlslParser.parse(GlslParser.expandIncludes(text, pass.shaderPath, read), aliases)
        }

        val parameters = parsed.flatMap { it.parameters }
            .distinctBy { it.name }
            .map { parameter -> preset.parameterValue(parameter.name)?.let { parameter.copy(initial = it) } ?: parameter }
        val defaults = parameters.associate { it.name to it.initial }
        val textureIndices = preset.textures.indices.toList()

        val passes = preset.passes.zip(parsed).map { (pass, shader) ->
            ShaderPass(
                vertex = shader.vertex,
                fragment = shader.fragment,
                filter = filterOf(pass.filterLinear),
                scaleTypeX = pass.scaleTypeX,
                scaleTypeY = pass.scaleTypeY,
                scaleX = pass.scaleX,
                scaleY = pass.scaleY,
                wrap = pass.wrap,
                mipmapInput = pass.mipmapInput,
                floatFramebuffer = pass.floatFramebuffer,
                srgbFramebuffer = pass.srgbFramebuffer,
                frameCountMod = pass.frameCountMod,
                alias = pass.alias,
                glslVersion = shader.version,
                textures = textureIndices,
                parameters = defaults
            )
        }

        return LoadedShader(
            passes = passes,
            textures = preset.textures,
            feedbackPass = preset.feedbackPass,
            parameters = parameters
        )
    }

    fun filterOf(linear: Boolean?): Filter = when (linear) {
        null -> Filter.UNSET
        true -> Filter.LINEAR
        false -> Filter.NEAREST
    }
}
