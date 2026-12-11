package com.nendo.argosy.ui.screens.settings

import androidx.annotation.StringRes
import com.nendo.argosy.libretro.shader.ShaderRegistry
import com.nendo.argosy.ui.components.TextEntryFocus

/**
 * One library category as the picker lists it. [key] is the upstream name shown untranslated: a
 * libretro top-level folder, or owner/repo for a user source. [sourceKey] is set only for a user
 * source's row, whose [status] is its own tree's load state. [builtIn] is set only for a group of
 * the shaders that ship with the app, whose label comes from the category, not the key.
 */
data class LibraryCategory(
    val key: String,
    val presetCount: Int,
    val installedCount: Int,
    val sourceKey: String? = null,
    val status: ShaderRemoteStatus = ShaderRemoteStatus.READY,
    val builtIn: ShaderRegistry.Category? = null
) {
    val isUserSource: Boolean get() = sourceKey != null
}

enum class ShaderPickerAction { ADD_GITHUB_SOURCE, IMPORT_FILE }

/**
 * A focusable row of the shader picker: a shader to add, a library category to open, or an action.
 */
sealed interface ShaderPickerRow {
    val key: String

    data class Shader(val entry: ShaderRegistry.ShaderEntry) : ShaderPickerRow {
        override val key: String get() = "shader_${entry.id}"
    }

    data class Category(val category: LibraryCategory) : ShaderPickerRow {
        override val key: String get() = "library_${category.key}"
    }

    data class Action(val action: ShaderPickerAction) : ShaderPickerRow {
        override val key: String get() = "action_${action.name}"
    }
}

/**
 * The Add from GitHub entry modal. [errorRes] is the inline error for the last rejected draft.
 */
data class ShaderSourceEntryState(
    val draft: String = "",
    val focus: TextEntryFocus = TextEntryFocus(),
    @StringRes val errorRes: Int? = null
)

/**
 * The confirm for removing the user source [sourceKey]; [label] is its owner/repo.
 */
data class ShaderSourceRemovalState(
    val sourceKey: String,
    val label: String,
    val focusIndex: Int = 0
)

/**
 * Why an import failed. [detail] is untranslated file names, or null.
 */
data class ShaderImportError(
    @StringRes val messageRes: Int,
    val detail: String? = null
)
