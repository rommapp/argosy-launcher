package com.nendo.argosy.libretro.shader

import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow

/**
 * Orders the shader picker. The top level lists local shaders grouped by category, then one row
 * per library category; opening a category lists its presets.
 */
object ShaderPickerCatalog {

    private val PRIORITY_FOLDERS = listOf("crt", "handheld")

    fun libraryCategories(
        presets: List<ShaderRegistry.ShaderEntry>,
        installedIds: Set<String>
    ): List<LibraryCategory> =
        presets.filter { it.libraryFolder != null }
            .groupBy { it.libraryFolder.orEmpty() }
            .map { (folder, entries) ->
                LibraryCategory(
                    folder = folder,
                    presetCount = entries.size,
                    installedCount = entries.count { it.id in installedIds }
                )
            }
            .sortedWith(compareBy({ folderRank(it.folder) }, { it.folder.lowercase() }))

    /**
     * The presets of library category [folder]: those at its root first, then one run per
     * subfolder in name order, each run sorted by path.
     */
    fun categoryPresets(
        presets: List<ShaderRegistry.ShaderEntry>,
        folder: String
    ): List<ShaderRegistry.ShaderEntry> =
        presets.filter { it.libraryFolder == folder }
            .sortedWith(
                compareBy<ShaderRegistry.ShaderEntry>({ it.description != null }, { it.description?.lowercase() })
                    .thenBy { it.githubPath.lowercase() }
            )

    fun topLevelRows(
        local: List<ShaderRegistry.ShaderEntry>,
        categories: List<LibraryCategory>
    ): List<ShaderPickerRow> {
        val grouped = local.groupBy { it.category }
        val shaders = ShaderRegistry.Category.entries.flatMap { category ->
            grouped[category].orEmpty().map { ShaderPickerRow.Shader(it) }
        }
        return shaders + categories.map { ShaderPickerRow.Category(it) }
    }

    /**
     * The section a row belongs to: its local category at the top level, the library block for
     * category rows, and its subfolder inside an open library category.
     */
    fun sectionOf(row: ShaderPickerRow): String = when (row) {
        is ShaderPickerRow.Category -> LIBRARY_SECTION
        is ShaderPickerRow.Shader -> if (row.entry.libraryFolder != null) {
            "$SUBFOLDER_SECTION${row.entry.description.orEmpty()}"
        } else {
            row.entry.category.name
        }
    }

    /**
     * Indices in [rows] where a new section starts.
     */
    fun sectionStarts(rows: List<ShaderPickerRow>): List<Int> {
        var previous: String? = null
        return rows.mapIndexedNotNull { index, row ->
            val section = sectionOf(row)
            if (section != previous) {
                previous = section
                index
            } else {
                null
            }
        }
    }

    private const val LIBRARY_SECTION = "library"
    private const val SUBFOLDER_SECTION = "subfolder:"

    private fun folderRank(folder: String): Int =
        PRIORITY_FOLDERS.indexOf(folder).let { if (it < 0) PRIORITY_FOLDERS.size else it }
}
