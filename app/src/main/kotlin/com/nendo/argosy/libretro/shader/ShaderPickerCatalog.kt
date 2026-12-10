package com.nendo.argosy.libretro.shader

import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderPickerAction
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus

/**
 * Orders the shader picker. The top level lists local shaders grouped by category, then one row
 * per libretro library category, then one row per user source followed by the add and import
 * actions; opening a category lists its presets.
 */
object ShaderPickerCatalog {

    private val PRIORITY_FOLDERS = listOf("crt", "handheld")
    private const val LIBRARY_SECTION = "library"
    private const val SOURCES_SECTION = "sources"
    private const val SUBFOLDER_SECTION = "subfolder:"

    /**
     * The libretro source's categories, one per top-level folder, crt and handheld first.
     */
    fun libraryCategories(
        presets: List<ShaderRegistry.ShaderEntry>,
        installedIds: Set<String>
    ): List<LibraryCategory> =
        presets.filter { it.libraryCategory != null && it.sourceKey == ShaderSource.LIBRETRO.key }
            .groupBy { it.libraryCategory.orEmpty() }
            .map { (folder, entries) ->
                LibraryCategory(
                    key = folder,
                    presetCount = entries.size,
                    installedCount = entries.count { it.id in installedIds }
                )
            }
            .sortedWith(compareBy({ folderRank(it.key) }, { it.key.lowercase() }))

    /**
     * One category per user source in [sources] order, present even when it has no presets.
     * A source missing from [statuses] has not been loaded yet and reads as loading.
     */
    fun sourceCategories(
        sources: List<ShaderSource>,
        presets: List<ShaderRegistry.ShaderEntry>,
        installedIds: Set<String>,
        statuses: Map<String, ShaderRemoteStatus>
    ): List<LibraryCategory> {
        val bySource = presets.groupBy { it.sourceKey }
        return sources.filterNot { it.isLibretro }.map { source ->
            val entries = bySource[source.key].orEmpty()
            LibraryCategory(
                key = source.label,
                presetCount = entries.size,
                installedCount = entries.count { it.id in installedIds },
                sourceKey = source.key,
                status = statuses[source.key] ?: ShaderRemoteStatus.LOADING
            )
        }
    }

    /**
     * The presets of library category [categoryKey]: those at its root first, then one run per
     * subfolder in name order, each run sorted by path.
     */
    fun categoryPresets(
        presets: List<ShaderRegistry.ShaderEntry>,
        categoryKey: String
    ): List<ShaderRegistry.ShaderEntry> =
        presets.filter { it.libraryCategory == categoryKey }
            .sortedWith(
                compareBy<ShaderRegistry.ShaderEntry>({ it.description != null }, { it.description?.lowercase() })
                    .thenBy { it.githubPath.lowercase() }
            )

    fun topLevelRows(
        local: List<ShaderRegistry.ShaderEntry>,
        libraryCategories: List<LibraryCategory>,
        sourceCategories: List<LibraryCategory>,
        actions: List<ShaderPickerAction>
    ): List<ShaderPickerRow> {
        val grouped = local.groupBy { it.category }
        val shaders = ShaderRegistry.Category.entries.flatMap { category ->
            grouped[category].orEmpty().map { ShaderPickerRow.Shader(it) }
        }
        return shaders +
            libraryCategories.map { ShaderPickerRow.Category(it) } +
            sourceCategories.map { ShaderPickerRow.Category(it) } +
            actions.map { ShaderPickerRow.Action(it) }
    }

    /**
     * The section a row belongs to: its local category at the top level, the libretro library
     * block, the user sources block (sources and actions), and its subfolder inside an open
     * library category.
     */
    fun sectionOf(row: ShaderPickerRow): String = when (row) {
        is ShaderPickerRow.Category -> if (row.category.isUserSource) SOURCES_SECTION else LIBRARY_SECTION
        is ShaderPickerRow.Action -> SOURCES_SECTION
        is ShaderPickerRow.Shader -> if (row.entry.libraryCategory != null) {
            "$SUBFOLDER_SECTION${row.entry.description.orEmpty()}"
        } else {
            row.entry.category.name
        }
    }

    fun isSourcesSection(row: ShaderPickerRow): Boolean = sectionOf(row) == SOURCES_SECTION

    fun isLibrarySection(row: ShaderPickerRow): Boolean = sectionOf(row) == LIBRARY_SECTION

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

    private fun folderRank(folder: String): Int =
        PRIORITY_FOLDERS.indexOf(folder).let { if (it < 0) PRIORITY_FOLDERS.size else it }
}
