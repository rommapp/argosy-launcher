package com.swordfish.libretrodroid

internal class GLRetroShaderPass(
    val vertex: String,
    val fragment: String,
    val filter: Int,
    val scaleTypeX: Int,
    val scaleTypeY: Int,
    val scaleX: Float,
    val scaleY: Float,
    val wrap: Int,
    val mipmapInput: Boolean,
    val floatFramebuffer: Boolean,
    val srgbFramebuffer: Boolean,
    val frameCountMod: Int,
    val alias: String,
    val textures: IntArray,
    val parameterNames: Array<String>,
    val parameterValues: FloatArray,
    val slang: Boolean,
    val format: String,
    val compiled: ByteArray?
)

internal class GLRetroShaderTexture(
    val name: String,
    val width: Int,
    val height: Int,
    val rgba: ByteArray,
    val filter: Int,
    val mipmap: Boolean,
    val wrap: Int
)
