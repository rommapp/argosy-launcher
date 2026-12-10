package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig.Custom.Filter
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
 * Loads single .glsl files and .glslp presets through a path-based read function. Paths are
 * relative to whatever root that function resolves.
 */
object ShaderPresetLoader {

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
