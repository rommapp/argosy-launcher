package com.swordfish.libretrodroid

internal object GLRetroShaders {

    fun custom(config: ShaderConfig.Custom, glesVersion: Int): GLRetroShader =
        GLRetroShader(
            LibretroDroid.SHADER_CUSTOM,
            passes = config.passes.map { pass -> nativePass(pass, glesVersion) },
            textures = config.textures.map { texture ->
                GLRetroShaderTexture(
                    name = texture.name,
                    width = texture.width,
                    height = texture.height,
                    rgba = texture.rgba,
                    filter = texture.filter.nativeValue,
                    mipmap = texture.mipmap,
                    wrap = texture.wrap.nativeValue
                )
            },
            feedbackPass = config.feedbackPass
        )

    private fun nativePass(pass: ShaderConfig.Custom.ShaderPass, glesVersion: Int): GLRetroShaderPass {
        val directive = if (pass.slang) "" else ShaderConfig.Custom.versionDirective(pass.glslVersion, glesVersion)
        val parameters = pass.parameters.entries.toList()
        return GLRetroShaderPass(
            vertex = directive + pass.vertex,
            fragment = directive + pass.fragment,
            filter = pass.filter.nativeValue,
            scaleTypeX = pass.scaleTypeX.nativeValue,
            scaleTypeY = pass.scaleTypeY.nativeValue,
            scaleX = pass.scaleX,
            scaleY = pass.scaleY,
            wrap = pass.wrap.nativeValue,
            mipmapInput = pass.mipmapInput,
            floatFramebuffer = pass.floatFramebuffer,
            srgbFramebuffer = pass.srgbFramebuffer,
            frameCountMod = pass.frameCountMod,
            alias = pass.alias,
            textures = pass.textures.toIntArray(),
            parameterNames = parameters.map { it.key }.toTypedArray(),
            parameterValues = parameters.map { it.value }.toFloatArray(),
            slang = pass.slang,
            format = pass.format,
            compiled = pass.compiled?.bytes
        )
    }
}
