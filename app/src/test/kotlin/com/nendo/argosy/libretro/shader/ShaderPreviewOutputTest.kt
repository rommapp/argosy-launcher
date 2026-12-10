package com.nendo.argosy.libretro.shader

import org.junit.Assert.assertEquals
import org.junit.Test

class ShaderPreviewOutputTest {

    @Test
    fun `read pixels keep their colour and become opaque`() {
        val transparentRed = 0x000000FF
        val halfGreen = 0x8000FF00.toInt()

        assertEquals(0xFFFF0000.toInt(), ShaderPreviewRenderer.opaqueArgb(transparentRed))
        assertEquals(0xFF00FF00.toInt(), ShaderPreviewRenderer.opaqueArgb(halfGreen))
        assertEquals(0xFF0000FF.toInt(), ShaderPreviewRenderer.opaqueArgb(0x00FF0000))
    }

    @Test
    fun `captured frames keep their resolution and large images scale to 224 lines`() {
        assertEquals(240 to 160, ShaderChainManager.previewInputSize(240, 160))
        assertEquals(640 to 480, ShaderChainManager.previewInputSize(640, 480))
        assertEquals(398 to 224, ShaderChainManager.previewInputSize(1920, 1080))
        assertEquals(1 to 1, ShaderChainManager.previewInputSize(0, 0))
    }
}
