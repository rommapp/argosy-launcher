package com.swordfish.libretrodroid

/**
 * Renders one still frame through the native shader pipeline, the same compiler and binder a running
 * game uses. Must be called on a thread with a current OpenGL ES 3 context whose default framebuffer
 * is [outputWidth] x [outputHeight].
 */
object ShaderPreviewNative {

    /**
     * [rgba] is the input frame as tightly packed RGBA rows, top row first. Returns the
     * framebuffer as RGBA rows in `glReadPixels` order, or null when the chain does not load.
     */
    fun render(
        config: ShaderConfig.Custom,
        rgba: ByteArray,
        width: Int,
        height: Int,
        outputWidth: Int,
        outputHeight: Int
    ): ByteArray? = LibretroDroid.renderShaderPreview(
        GLRetroShaders.custom(config, PREVIEW_GLES_VERSION),
        rgba,
        width,
        height,
        outputWidth,
        outputHeight
    )

    private const val PREVIEW_GLES_VERSION = 3
}
