package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig.Custom.ScaleType
import com.swordfish.libretrodroid.ShaderConfig.Custom.Wrap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GlslpParserTest {

    @Test
    fun `every pass key is read`() {
        val preset = GlslpParser.parse(
            """
                shaders = "2"
                feedback_pass = "0"
                shader0 = "shaders/first.glsl"
                filter_linear0 = "true"
                wrap_mode0 = "repeat"
                frame_count_mod0 = "120"
                srgb_framebuffer0 = "true"
                float_framebuffer0 = "false"
                mipmap_input0 = "true"
                alias0 = "FirstPass"
                scale_type0 = "viewport"
                scale0 = "0.5"
                shader1 = shaders/second.glsl
                filter_linear1 = false
                wrap_mode1 = mirrored_repeat
                float_framebuffer1 = true
            """.trimIndent()
        )

        assertEquals(0, preset.feedbackPass)
        val first = preset.passes[0]
        assertEquals("shaders/first.glsl", first.shaderPath)
        assertEquals(true, first.filterLinear)
        assertEquals(Wrap.REPEAT, first.wrap)
        assertEquals(120, first.frameCountMod)
        assertTrue(first.srgbFramebuffer)
        assertFalse(first.floatFramebuffer)
        assertTrue(first.mipmapInput)
        assertEquals("FirstPass", first.alias)
        assertEquals(ScaleType.VIEWPORT, first.scaleTypeX)
        assertEquals(ScaleType.VIEWPORT, first.scaleTypeY)
        assertEquals(0.5f, first.scaleX)
        assertEquals(0.5f, first.scaleY)

        val second = preset.passes[1]
        assertEquals("shaders/second.glsl", second.shaderPath)
        assertEquals(false, second.filterLinear)
        assertEquals(Wrap.MIRRORED_REPEAT, second.wrap)
        assertTrue(second.floatFramebuffer)
    }

    @Test
    fun `a pass without any scale type renders unscaled and keeps defaults`() {
        val pass = GlslpParser.parse("shaders = 1\nshader0 = a.glsl\nscale0 = 3.0").passes.single()

        assertEquals(ScaleType.NONE, pass.scaleTypeX)
        assertEquals(ScaleType.NONE, pass.scaleTypeY)
        assertEquals(1.0f, pass.scaleX)
        assertNull(pass.filterLinear)
        assertEquals(Wrap.BORDER, pass.wrap)
        assertEquals("", pass.alias)
        assertEquals(-1, GlslpParser.parse("shaders = 1\nshader0 = a.glsl").feedbackPass)
    }

    @Test
    fun `one axis type set leaves the other axis at source scale one`() {
        val pass = GlslpParser.parse(
            "shaders = 1\nshader0 = a.glsl\nscale_type_x0 = absolute\nscale_x0 = 320.4"
        ).passes.single()

        assertEquals(ScaleType.ABSOLUTE, pass.scaleTypeX)
        assertEquals(320f, pass.scaleX)
        assertEquals(ScaleType.SOURCE, pass.scaleTypeY)
        assertEquals(1.0f, pass.scaleY)
    }

    @Test
    fun `scale_type overrides the per axis types and scale overrides the per axis scales`() {
        val pass = GlslpParser.parse(
            """
                shaders = 1
                shader0 = a.glsl
                scale_type0 = original
                scale_type_x0 = viewport
                scale_type_y0 = absolute
                scale0 = 2.0
                scale_x0 = 4.0
                scale_y0 = 5.0
            """.trimIndent()
        ).passes.single()

        assertEquals(ScaleType.ORIGINAL, pass.scaleTypeX)
        assertEquals(ScaleType.ORIGINAL, pass.scaleTypeY)
        assertEquals(2.0f, pass.scaleX)
        assertEquals(2.0f, pass.scaleY)
    }

    @Test
    fun `per axis types and scales apply when the shared keys are absent`() {
        val pass = GlslpParser.parse(
            """
                shaders = 1
                shader0 = a.glsl
                scale_type_x0 = viewport
                scale_type_y0 = source
                scale_x0 = 1.0
                scale_y0 = 3.0
            """.trimIndent()
        ).passes.single()

        assertEquals(ScaleType.VIEWPORT, pass.scaleTypeX)
        assertEquals(ScaleType.SOURCE, pass.scaleTypeY)
        assertEquals(1.0f, pass.scaleX)
        assertEquals(3.0f, pass.scaleY)
    }

    @Test
    fun `lookup textures carry their path and sampling keys`() {
        val preset = GlslpParser.parse(
            """
                shaders = 1
                shader0 = a.glsl
                textures = "MaskLUT;Background"
                MaskLUT = "resources/mask.png"
                MaskLUT_linear = true
                MaskLUT_mipmap = true
                MaskLUT_wrap_mode = repeat
                Background = resources/bg.png
            """.trimIndent()
        )

        val (mask, background) = preset.textures
        assertEquals("MaskLUT", mask.name)
        assertEquals("resources/mask.png", mask.path)
        assertEquals(true, mask.linear)
        assertTrue(mask.mipmap)
        assertEquals(Wrap.REPEAT, mask.wrap)
        assertEquals("resources/bg.png", background.path)
        assertNull(background.linear)
        assertFalse(background.mipmap)
        assertEquals(Wrap.BORDER, background.wrap)
    }

    @Test
    fun `parameter values are looked up by id without a parameters key`() {
        val preset = GlslpParser.parse(
            "shaders = 1\nshader0 = a.glsl\nGRID_STRENGTH = \"0.25\"\nBRIGHT = 1.5 # trailing comment"
        )

        assertEquals(0.25f, preset.parameterValue("GRID_STRENGTH"))
        assertEquals(1.5f, preset.parameterValue("BRIGHT"))
        assertNull(preset.parameterValue("MISSING"))
    }

    @Test
    fun `presets over the pass limit are refused`() {
        assertThrows(GlslpParser.PresetException::class.java) { GlslpParser.parse("shaders = 65") }
    }

    @Test
    fun `a reference chain takes passes from the root and overrides only parameters and texture paths`() {
        val files = mapOf(
            "handheld/base/gameboy.glslp" to """
                shaders = 1
                shader0 = shaders/gameboy.glsl
                filter_linear0 = false
                textures = "COLOR_PALETTE;BACKGROUND"
                COLOR_PALETTE = resources/palette.png
                BACKGROUND = resources/bg.png
                baseContrast = 1.0
                pixelSize = 2.0
            """.trimIndent(),
            "handheld/middle.glslp" to """
                #reference "base/gameboy.glslp"
                baseContrast = 1.2
                COLOR_PALETTE = palettes/green.png
            """.trimIndent(),
            "handheld/top.glslp" to """
                #reference "middle.glslp"
                baseContrast = 1.4
                filter_linear0 = true
            """.trimIndent()
        )

        val preset = GlslpParser.load("handheld/top.glslp") { files[it] }

        val pass = preset.passes.single()
        assertEquals("handheld/base/shaders/gameboy.glsl", pass.shaderPath)
        assertEquals(false, pass.filterLinear)
        assertEquals("handheld/palettes/green.png", preset.textures[0].path)
        assertEquals("handheld/base/resources/bg.png", preset.textures[1].path)
        assertEquals(1.4f, preset.parameterValue("baseContrast"))
        assertEquals(2.0f, preset.parameterValue("pixelSize"))
    }

    @Test
    fun `a reference chain without a root that sets shaders is refused`() {
        val files = mapOf("a.glslp" to "#reference \"b.glslp\"", "b.glslp" to "x = 1")

        assertThrows(GlslpParser.PresetException::class.java) { GlslpParser.load("a.glslp") { files[it] } }
    }

    @Test
    fun `reference loops and chains deeper than sixteen are refused`() {
        val loop = mapOf("a.glslp" to "#reference \"b.glslp\"", "b.glslp" to "#reference \"a.glslp\"")
        assertThrows(GlslpParser.PresetException::class.java) { GlslpParser.load("a.glslp") { loop[it] } }

        val deep = (0..17).associate { "p$it.glslp" to "#reference \"p${it + 1}.glslp\"" } +
            ("p18.glslp" to "shaders = 1\nshader0 = a.glsl")
        assertThrows(GlslpParser.PresetException::class.java) { GlslpParser.load("p0.glslp") { deep[it] } }

        val within = (0..15).associate { "q$it.glslp" to "#reference \"q${it + 1}.glslp\"" } +
            ("q16.glslp" to "shaders = 1\nshader0 = a.glsl")
        assertEquals("a.glsl", GlslpParser.load("q0.glslp") { within[it] }.passes.single().shaderPath)
    }

    @Test
    fun `referenced files cover references, shaders, textures and image overrides`() {
        val files = GlslpParser.referencedFiles(
            "crt/crt-royale.glslp",
            """
                #reference "../shared/base.glslp"
                shaders = 1
                shader0 = shaders/royale.glsl
                textures = mask
                mask = "../shared/mask.png"
                overrideImage = images/frame.PNG
                someValue = 0.5
            """.trimIndent()
        )

        assertEquals(
            listOf("shared/base.glslp", "crt/shaders/royale.glsl", "shared/mask.png", "crt/images/frame.PNG"),
            files
        )
    }

    @Test
    fun `paths normalize parent and current segments`() {
        assertEquals("a/c/d.glsl", GlslpParser.resolve("a/b", "../c/./d.glsl"))
        assertEquals("../x.glsl", GlslpParser.resolve("", "../x.glsl"))
        assertEquals("a/b.png", GlslpParser.resolve("a", "b.png"))
        assertEquals("a/sub/b.png", GlslpParser.resolve("a", "sub\\b.png"))
    }
}
