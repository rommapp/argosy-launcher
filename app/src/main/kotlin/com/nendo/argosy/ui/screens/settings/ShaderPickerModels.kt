package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.libretro.shader.ShaderRegistry

/**
 * One glsl-shaders top-level folder as the picker lists it. [folder] is the upstream folder name.
 */
data class LibraryCategory(
    val folder: String,
    val presetCount: Int,
    val installedCount: Int
)

/**
 * A focusable row of the shader picker: a shader to add, or a library category to open.
 */
sealed interface ShaderPickerRow {
    val key: String

    data class Shader(val entry: ShaderRegistry.ShaderEntry) : ShaderPickerRow {
        override val key: String get() = "shader_${entry.id}"
    }

    data class Category(val category: LibraryCategory) : ShaderPickerRow {
        override val key: String get() = "library_${category.folder}"
    }
}
