package com.nendo.argosy.libretro.shader

import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderPickerAction
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus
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
    fun `entries without a library category never form a category`() {
        val local = entry("custom:plain", ShaderRegistry.Category.OTHER)

        assertEquals(emptyList<LibraryCategory>(), ShaderPickerCatalog.libraryCategories(listOf(local), emptySet()))
    }

    @Test
    fun `each user source is one category with its counts, in the order sources were added`() {
        val first = ShaderSource("alpha", "lcd-pack")
        val second = ShaderSource("beta", "slang-only")
        val presets = listOf(
            user(first, "handheld/gbc.glslp"),
            user(first, "handheld/gba.glslp"),
            remote("crt/crt-geom.glslp")
        )
        val installed = setOf(user(first, "handheld/gba.glslp").id)

        val categories = ShaderPickerCatalog.sourceCategories(
            sources = listOf(first, second, ShaderSource.LIBRETRO),
            presets = presets,
            installedIds = installed,
            statuses = mapOf(first.key to ShaderRemoteStatus.READY, second.key to ShaderRemoteStatus.READY)
        )

        assertEquals(
            listOf(
                LibraryCategory("alpha/lcd-pack", 2, 1, first.key, ShaderRemoteStatus.READY),
                LibraryCategory("beta/slang-only", 0, 0, second.key, ShaderRemoteStatus.READY)
            ),
            categories
        )
        assertEquals(
            ShaderRemoteStatus.LOADING,
            ShaderPickerCatalog.sourceCategories(listOf(first), presets, installed, emptyMap()).single().status
        )
        assertEquals(listOf("crt"), ShaderPickerCatalog.libraryCategories(presets, installed).map { it.key })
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
    fun `a user source category groups by folder below its scope path`() {
        val source = ShaderSource("alpha", "pack", "main", "glsl")
        val presets = listOf(
            user(source, "glsl/borders/gba.glslp"),
            user(source, "glsl/lcd.glslp"),
            user(source, "glsl/borders/gbc.glslp")
        )

        val ordered = ShaderPickerCatalog.categoryPresets(presets, "alpha/pack")

        assertEquals(listOf("glsl/lcd.glslp", "glsl/borders/gba.glslp", "glsl/borders/gbc.glslp"), ordered.map { it.githubPath })
        assertEquals(listOf(null, "borders", "borders"), ordered.map { it.description })
    }

    @Test
    fun `the top level lists built-in groups, the library, then user sources and the actions`() {
        val local = listOf(
            entry("custom:mine", ShaderRegistry.Category.OTHER),
            entry("crt-pi", ShaderRegistry.Category.CRT),
            entry("lcd3x", ShaderRegistry.Category.HANDHELD),
            entry("crt-geom", ShaderRegistry.Category.CRT)
        )
        val library = listOf(LibraryCategory("crt", 2, 0), LibraryCategory("ntsc", 4, 1))
        val sources = listOf(LibraryCategory("alpha/pack", 1, 0, "alpha/pack"))

        val rows = ShaderPickerCatalog.topLevelRows(
            local,
            library,
            sources,
            listOf(ShaderPickerAction.ADD_GITHUB_SOURCE, ShaderPickerAction.IMPORT_FILE)
        )

        assertEquals(
            listOf(
                "library_builtin:CRT", "library_builtin:HANDHELD", "library_builtin:OTHER",
                "library_crt", "library_ntsc", "library_alpha/pack",
                "action_ADD_GITHUB_SOURCE", "action_IMPORT_FILE"
            ),
            rows.map { it.key }
        )
        assertEquals(listOf(0, 3, 5), ShaderPickerCatalog.sectionStarts(rows))
        val crt = (rows.first() as ShaderPickerRow.Category).category
        assertEquals(2, crt.presetCount)
        assertEquals(ShaderRegistry.Category.CRT, ShaderPickerCatalog.builtInCategoryOf(crt.key))
        assertNull(ShaderPickerCatalog.builtInCategoryOf("crt"))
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
        val scoped = ShaderSource("o", "r", "main", "shaders/glsl")
        assertNull(ShaderRegistry.scopedFolderOf(scoped, "shaders/glsl/lcd.glslp"))
        assertEquals("gb/dmg", ShaderRegistry.scopedFolderOf(scoped, "shaders/glsl/gb/dmg/green.glslp"))
        assertNull(ShaderRegistry.scopedFolderOf(ShaderSource("o", "r"), "root.glslp"))
    }

    private fun remote(path: String) = ShaderRegistry.ShaderEntry(
        id = "${ShaderRegistry.CUSTOM_PREFIX}${ShaderRegistry.REPO_FOLDER}/${path.substringBeforeLast('.')}",
        displayName = ShaderRegistry.displayNameOf(path),
        category = ShaderRegistry.Category.OTHER,
        source = ShaderRegistry.Source.REMOTE,
        githubPath = path,
        description = ShaderRegistry.subfolderOf(path),
        libraryCategory = ShaderLibrary.folderOf(path),
        sourceKey = ShaderSource.LIBRETRO.key
    )

    private fun user(source: ShaderSource, path: String) = ShaderRegistry.ShaderEntry(
        id = "${ShaderRegistry.CUSTOM_PREFIX}${source.storageFolder}/${path.substringBeforeLast('.')}",
        displayName = ShaderRegistry.displayNameOf(path),
        category = ShaderRegistry.Category.OTHER,
        source = ShaderRegistry.Source.REMOTE,
        githubPath = path,
        description = ShaderRegistry.scopedFolderOf(source, path),
        libraryCategory = source.label,
        sourceKey = source.key
    )

    private fun entry(id: String, category: ShaderRegistry.Category) =
        ShaderRegistry.ShaderEntry(id, id, category, ShaderRegistry.Source.CATALOG)
}
