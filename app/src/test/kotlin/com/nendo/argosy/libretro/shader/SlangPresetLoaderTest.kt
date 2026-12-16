package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig.Custom.Filter
import com.swordfish.libretrodroid.ShaderConfig.Custom.ScaleType
import com.swordfish.libretrodroid.ShaderConfig.Custom.Wrap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SlangPresetLoaderTest {

    private fun pass(name: String, parameter: String = "", format: String = ""): String = buildString {
        append("#version 450\n")
        if (name.isNotEmpty()) append("#pragma name $name\n")
        if (format.isNotEmpty()) append("#pragma format $format\n")
        if (parameter.isNotEmpty()) append("$parameter\n")
        append("#pragma stage vertex\nvoid main() {}\n#pragma stage fragment\nvoid main() {}\n")
    }

    private val files = mapOf(
        "crt/look.slangp" to """
            shaders = 3
            shader0 = shaders/first.slang
            alias0 = Linearize
            scale_type0 = source
            scale0 = 2.0
            float_framebuffer0 = true
            filter_linear0 = false
            wrap_mode0 = mirrored_repeat
            shader1 = shaders/second.slang
            float_framebuffer1 = true
            mipmap_input1 = true
            frame_count_mod1 = 100
            shader2 = shaders/third.slang
            scale_type2 = viewport
            srgb_framebuffer2 = true
            textures = Mask
            Mask = mask.png
            Mask_linear = true
            Mask_wrap_mode = repeat
            GAIN = 1.5
        """.trimIndent(),
        "crt/shaders/first.slang" to pass("Ignored", "#pragma parameter GAIN \"Gain\" 1.0 0.0 2.0 0.1"),
        "crt/shaders/second.slang" to pass("Glow", "#pragma parameter GAIN \"Gain\" 1.0 0.0 2.0 0.1", "R8G8B8A8_SRGB"),
        "crt/shaders/third.slang" to pass("", "#pragma parameter LEVEL \"Level\" 0.25 0.0 1.0", "R16G16_SFLOAT"),
        "single.slang" to pass("Solo", "#pragma parameter LEVEL \"Level\" 0.25 0.0 1.0")
    )

    private val read: (String) -> String? = { files[it] }

    @Test
    fun `load dispatches on the file extension`() {
        assertTrue(ShaderPresetLoader.load("crt/look.slangp", read).passes.all { it.slang })
        assertTrue(ShaderPresetLoader.load("single.slang", read).passes.single().slang)
        assertThrows(IllegalArgumentException::class.java) { ShaderPresetLoader.load("notes.txt", read) }
    }

    @Test
    fun `a slangp keeps the glslp pass keys`() {
        val passes = ShaderPresetLoader.loadSlangPreset("crt/look.slangp", read).passes

        assertEquals(ScaleType.SOURCE, passes[0].scaleTypeX)
        assertEquals(2.0f, passes[0].scaleX)
        assertEquals(Filter.NEAREST, passes[0].filter)
        assertEquals(Wrap.MIRRORED_REPEAT, passes[0].wrap)
        assertTrue(passes[1].mipmapInput)
        assertEquals(100, passes[1].frameCountMod)
        assertEquals(ScaleType.VIEWPORT, passes[2].scaleTypeX)
        assertEquals(listOf(0), passes[0].textures)
        assertFalse(passes.any { it.floatFramebuffer || it.srgbFramebuffer })
    }

    @Test
    fun `the preset alias wins over pragma name, which names a pass the preset leaves unnamed`() {
        val passes = ShaderPresetLoader.loadSlangPreset("crt/look.slangp", read).passes

        assertEquals(listOf("Linearize", "Glow", ""), passes.map { it.alias })
    }

    @Test
    fun `preset framebuffer flags set the format only on a scaled pass`() {
        val passes = ShaderPresetLoader.loadSlangPreset("crt/look.slangp", read).passes

        assertEquals("R16G16B16A16_SFLOAT", passes[0].format)
        assertEquals("R8G8B8A8_SRGB", passes[1].format)
        assertEquals("R8G8B8A8_SRGB", passes[2].format)
    }

    @Test
    fun `parameters merge across passes and take the preset value`() {
        val loaded = ShaderPresetLoader.loadSlangPreset("crt/look.slangp", read)

        assertEquals(listOf("GAIN", "LEVEL"), loaded.parameters.map { it.name })
        assertEquals(1.5f, loaded.parameters[0].initial)
        assertEquals(mapOf("GAIN" to 1.5f, "LEVEL" to 0.25f), loaded.passes[2].parameters)
    }

    @Test
    fun `lookup textures resolve against the preset`() {
        val texture = ShaderPresetLoader.loadSlangPreset("crt/look.slangp", read).textures.single()

        assertEquals("Mask", texture.name)
        assertEquals("crt/mask.png", texture.path)
        assertEquals(true, texture.linear)
        assertEquals(Wrap.REPEAT, texture.wrap)
    }

    @Test
    fun `a single slang file is one unscaled pass with its own name and format`() {
        val loaded = ShaderPresetLoader.loadSlang("single.slang", read)
        val pass = loaded.passes.single()

        assertEquals("Solo", pass.alias)
        assertEquals(ScaleType.NONE, pass.scaleTypeX)
        assertEquals(mapOf("LEVEL" to 0.25f), pass.parameters)
        assertEquals(0.1f, loaded.parameters.single().step, 1e-6f)
    }

    @Test
    fun `conflicting parameter declarations across passes fail the preset`() {
        val conflicting = files + mapOf(
            "crt/shaders/second.slang" to pass("Glow", "#pragma parameter GAIN \"Gain\" 0.5 0.0 2.0 0.1")
        )

        assertThrows(SlangPreprocessor.SlangException::class.java) {
            ShaderPresetLoader.loadSlangPreset("crt/look.slangp") { conflicting[it] }
        }
    }

    @Test
    fun `slang ids keep the extension so they never collide with a glsl twin`() {
        assertEquals("custom:crt/look", ShaderRegistry.customIdOf("crt/look.glslp"))
        assertEquals("custom:crt/look.slangp", ShaderRegistry.customIdOf("crt/look.slangp"))
        assertEquals("custom:solo.slang", ShaderRegistry.customIdOf("solo.slang"))
        assertEquals("custom:solo", ShaderRegistry.customIdOf("solo.glsl"))
    }
}
