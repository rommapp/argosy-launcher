package com.nendo.argosy.libretro.shader

import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShaderPickerCatalogTest {

    @Test
    fun `library categories count presets and installed presets per top-level folder`() {
        val presets = listOf(
            remote("scalefx/scalefx.glslp"),
            remote("crt/crt-geom.glslp"),
            remote("crt/presets/crt-royale.glslp"),
            remote("crt/presets/tvout/composite.glslp"),
            remote("handheld/gameboy.glslp"),
            remote("anti-aliasing/fxaa.glslp"),
            remote("motionblur/feedback.glslp")
        )
        val installed = setOf(
            remote("crt/crt-geom.glslp").id,
            remote("crt/presets/tvout/composite.glslp").id,
            remote("motionblur/feedback.glslp").id
        )

        val categories = ShaderPickerCatalog.libraryCategories(presets, installed)

        assertEquals(
            listOf(
                LibraryCategory("crt", presetCount = 3, installedCount = 2),
                LibraryCategory("handheld", presetCount = 1, installedCount = 0),
                LibraryCategory("anti-aliasing", presetCount = 1, installedCount = 0),
                LibraryCategory("motionblur", presetCount = 1, installedCount = 1),
                LibraryCategory("scalefx", presetCount = 1, installedCount = 0)
            ),
            categories
        )
    }

    @Test
    fun `entries without a library folder never form a category`() {
        val local = entry("custom:plain", ShaderRegistry.Category.OTHER)

        assertEquals(emptyList<LibraryCategory>(), ShaderPickerCatalog.libraryCategories(listOf(local), emptySet()))
    }

    @Test
    fun `a category lists root presets first, then each subfolder in name order`() {
        val presets = listOf(
            remote("crt/presets/tvout/composite.glslp"),
            remote("crt/zfast.glslp"),
            remote("crt/presets/crt-royale.glslp"),
            remote("crt/crt-geom.glslp"),
            remote("crt/mame_hlsl/mame.glslp"),
            remote("handheld/gameboy.glslp")
        )

        val ordered = ShaderPickerCatalog.categoryPresets(presets, "crt")

        assertEquals(
            listOf(
                "crt/crt-geom.glslp",
                "crt/zfast.glslp",
                "crt/mame_hlsl/mame.glslp",
                "crt/presets/crt-royale.glslp",
                "crt/presets/tvout/composite.glslp"
            ),
            ordered.map { it.githubPath }
        )
        val rows = ordered.map { ShaderPickerRow.Shader(it) }
        assertEquals(listOf(0, 2, 3, 4), ShaderPickerCatalog.sectionStarts(rows))
    }

    @Test
    fun `the top level lists local categories in enum order, then library categories`() {
        val local = listOf(
            entry("custom:mine", ShaderRegistry.Category.OTHER),
            entry("crt-pi", ShaderRegistry.Category.CRT),
            entry("lcd3x", ShaderRegistry.Category.HANDHELD),
            entry("crt-geom", ShaderRegistry.Category.CRT)
        )
        val categories = listOf(LibraryCategory("crt", 2, 0), LibraryCategory("ntsc", 4, 1))

        val rows = ShaderPickerCatalog.topLevelRows(local, categories)

        assertEquals(
            listOf("shader_crt-pi", "shader_crt-geom", "shader_lcd3x", "shader_custom:mine", "library_crt", "library_ntsc"),
            rows.map { it.key }
        )
        assertEquals(listOf(0, 2, 3, 4), ShaderPickerCatalog.sectionStarts(rows))
    }

    @Test
    fun `labels come from the file name and subfolders from the path below the category`() {
        assertEquals("Crt royale fake", ShaderRegistry.displayNameOf("crt/presets/crt-royale_fake.glslp"))
        assertEquals("Gameboy", ShaderRegistry.displayNameOf("gameboy.glslp"))
        assertEquals("presets/tvout", ShaderRegistry.subfolderOf("crt/presets/tvout/composite.glslp"))
        assertNull(ShaderRegistry.subfolderOf("crt/crt-geom.glslp"))
        assertNull(ShaderRegistry.subfolderOf("root.glslp"))
        assertEquals("crt", ShaderLibrary.folderOf("crt/presets/a.glslp"))
        assertEquals("", ShaderLibrary.folderOf("root.glslp"))
    }

    private fun remote(path: String) = ShaderRegistry.ShaderEntry(
        id = "${ShaderRegistry.CUSTOM_PREFIX}${ShaderRegistry.REPO_FOLDER}/${path.substringBeforeLast('.')}",
        displayName = ShaderRegistry.displayNameOf(path),
        category = ShaderRegistry.Category.OTHER,
        source = ShaderRegistry.Source.REMOTE,
        githubPath = path,
        description = ShaderRegistry.subfolderOf(path),
        libraryFolder = ShaderLibrary.folderOf(path)
    )

    private fun entry(id: String, category: ShaderRegistry.Category) =
        ShaderRegistry.ShaderEntry(id, id, category, ShaderRegistry.Source.CATALOG)
}
