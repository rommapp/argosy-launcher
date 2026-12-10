package com.nendo.argosy.libretro.shader

import android.content.Context
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.ShaderConfig.Custom.Filter
import com.swordfish.libretrodroid.ShaderConfig.Custom.ScaleType
import com.swordfish.libretrodroid.ShaderConfig.Custom.Wrap
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ShaderPresetResolveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var customDir: File
    private lateinit var registry: ShaderRegistry

    @Before
    fun setUp() {
        val filesDir = tempFolder.newFolder("files")
        val context = mockk<Context>(relaxed = true)
        every { context.getExternalFilesDir(null) } returns filesDir
        registry = ShaderRegistry(context)
        customDir = File(filesDir, "shaders/custom")
        write("glsl-shaders/handheld/shaders/grid.glsl", pass("GRID_STRENGTH", "0.5"))
        write("glsl-shaders/handheld/shaders/color.glsl", pass("SATURATION", "1.0"))
        write(
            "glsl-shaders/handheld/lcd-grid.glslp",
            """
                shaders = 2
                feedback_pass = 1
                shader0 = shaders/grid.glsl
                filter_linear0 = true
                scale_type0 = viewport
                scale0 = 1.0
                wrap_mode0 = repeat
                float_framebuffer0 = true
                alias0 = GridPass
                shader1 = shaders/color.glsl
                scale_type_x1 = absolute
                scale_x1 = 320
                frame_count_mod1 = 60
                GRID_STRENGTH = 0.8
            """.trimIndent()
        )
        write("plain.glsl", pass("PLAIN", "2.0"))
    }

    @Test
    fun `resolveChain keeps every preset pass setting including scale`() {
        val config = registry.resolveChain(chain("custom:glsl-shaders/handheld/lcd-grid")) as ShaderConfig.Custom

        val (grid, color) = config.passes
        assertEquals(Filter.LINEAR, grid.filter)
        assertEquals(ScaleType.VIEWPORT, grid.scaleTypeX)
        assertEquals(ScaleType.VIEWPORT, grid.scaleTypeY)
        assertEquals(1.0f, grid.scaleX)
        assertEquals(Wrap.REPEAT, grid.wrap)
        assertTrue(grid.floatFramebuffer)
        assertEquals("GridPass", grid.alias)
        assertEquals(130, grid.glslVersion)
        assertEquals(Filter.UNSET, color.filter)
        assertEquals(ScaleType.ABSOLUTE, color.scaleTypeX)
        assertEquals(320f, color.scaleX)
        assertEquals(ScaleType.SOURCE, color.scaleTypeY)
        assertEquals(60, color.frameCountMod)
        assertEquals(1, config.feedbackPass)
        for (pass in config.passes) {
            assertTrue(pass.fragment.contains("#define GridPass_ALIAS\n"))
        }
    }

    @Test
    fun `preset values are the defaults and chain params override them as uniforms`() {
        val defaults = registry.resolveChain(chain("custom:glsl-shaders/handheld/lcd-grid")) as ShaderConfig.Custom
        assertEquals(mapOf("GRID_STRENGTH" to 0.8f, "SATURATION" to 1.0f), defaults.passes[0].parameters)
        assertFalse(defaults.passes[0].fragment.contains("const float GRID_STRENGTH"))

        val tuned = registry.resolveChain(
            chain("custom:glsl-shaders/handheld/lcd-grid", mapOf("SATURATION" to "0.25"))
        ) as ShaderConfig.Custom
        for (pass in tuned.passes) {
            assertEquals(mapOf("GRID_STRENGTH" to 0.8f, "SATURATION" to 0.25f), pass.parameters)
        }
    }

    @Test
    fun `stacked entries keep their own parameters and offset the feedback pass`() {
        val config = registry.resolveChain(
            ShaderChainConfig(
                listOf(
                    ShaderChainConfig.Entry("custom:plain", mapOf("PLAIN" to "3.0")),
                    ShaderChainConfig.Entry("custom:glsl-shaders/handheld/lcd-grid")
                )
            )
        ) as ShaderConfig.Custom

        assertEquals(3, config.passes.size)
        assertEquals(mapOf("PLAIN" to 3.0f), config.passes[0].parameters)
        assertEquals(ScaleType.NONE, config.passes[0].scaleTypeX)
        assertEquals(2, config.feedbackPass)
    }

    @Test
    fun `nested folders list presets with a category from their folder and hide pass files`() {
        val entries = registry.getCustomShaders().associateBy { it.id }

        val preset = entries.getValue("custom:glsl-shaders/handheld/lcd-grid")
        assertEquals(ShaderRegistry.Category.HANDHELD, preset.category)
        assertEquals("Lcd grid", preset.displayName)
        assertEquals(ShaderRegistry.Category.OTHER, entries.getValue("custom:plain").category)
        assertFalse(entries.containsKey("custom:glsl-shaders/handheld/shaders/grid"))
    }

    @Test
    fun `a remote preset gets the id it is served under once installed`() {
        val libretro = ShaderSource.LIBRETRO
        val remote = registry.remotePresetEntry(libretro, "handheld/lcd-grid.glslp")

        assertEquals("custom:glsl-shaders/handheld/lcd-grid", remote.id)
        assertEquals(ShaderRegistry.Source.REMOTE, remote.source)
        assertEquals("handheld/lcd-grid.glslp", remote.githubPath)
        assertEquals("handheld", remote.libraryCategory)
        assertEquals(libretro.key, remote.sourceKey)
        assertEquals(null, remote.description)
        assertEquals("presets/tvout", registry.remotePresetEntry(libretro, "crt/presets/tvout/composite.glslp").description)
        assertTrue(registry.isInstalled(remote))
        assertFalse(registry.isInstalled(registry.remotePresetEntry(libretro, "handheld/missing.glslp")))
    }

    @Test
    fun `a user source preset is stored under its own folder and listed under owner slash repo`() {
        val source = ShaderSource("Alpha", "LcdPack", "main", "glsl")
        val remote = registry.remotePresetEntry(source, "glsl/gb/dmg.glslp")

        assertEquals("custom:sources/Alpha/LcdPack/glsl/gb/dmg", remote.id)
        assertEquals("Alpha/LcdPack", remote.libraryCategory)
        assertEquals("gb", remote.description)
        assertEquals(source.key, remote.sourceKey)
        assertFalse(registry.isInstalled(remote))

        write("sources/Alpha/LcdPack/glsl/gb/dmg.glslp", "shaders = 1\nshader0 = dmg.glsl")
        registry.invalidateInstalledCache()
        assertTrue(registry.isInstalled(remote))
        assertTrue(registry.getCustomShaders().any { it.id == remote.id })
    }

    @Test
    fun `preset lookup textures index into the preset texture list`() {
        val files = mapOf(
            "p.glslp" to "shaders = 1\nshader0 = a.glsl\ntextures = \"LUT1;LUT2\"\nLUT1 = l1.png\nLUT2 = sub/l2.png\nLUT2_linear = false",
            "a.glsl" to pass("X", "1.0")
        )

        val loaded = ShaderPresetLoader.loadPreset("p.glslp") { files[it] }

        assertEquals(listOf(0, 1), loaded.passes.single().textures)
        assertEquals(listOf("l1.png", "sub/l2.png"), loaded.textures.map { it.path })
        assertEquals(false, loaded.textures[1].linear)
    }

    private fun chain(id: String, params: Map<String, String> = emptyMap()) =
        ShaderChainConfig(listOf(ShaderChainConfig.Entry(id, params)))

    private fun write(path: String, content: String) {
        val file = File(customDir, path)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    private fun pass(parameter: String, initial: String) = """
        #version 130
        #pragma parameter $parameter "$parameter" $initial 0.0 4.0 0.05
        #if defined(VERTEX)
        void main() {}
        #elif defined(FRAGMENT)
        #ifdef PARAMETER_UNIFORM
        uniform float $parameter;
        #endif
        void main() {}
        #endif
    """.trimIndent()
}
