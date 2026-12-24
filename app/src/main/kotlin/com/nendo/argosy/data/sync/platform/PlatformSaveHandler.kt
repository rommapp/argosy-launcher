package com.nendo.argosy.data.sync.platform

import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.sync.SaveVersion
import java.io.File

/**
 * Per-platform save bundling, extraction, and discovery. The two `prepareForUpload`/
 * `extractDownload` methods are total -- every handler implements them. The folder-discovery
 * methods (`findSaveFolderByTitleId`, `resolveBasePath`, `constructSavePath`) are optional and
 * return null when the platform doesn't follow a per-title-id folder layout (e.g. RetroArch's
 * single-file saves, GCI memory cards, Default file-based saves).
 *
 * Adding a new folder-based platform = register a new entry in [PlatformSaveHandlerRegistry];
 * no other call site changes.
 */
interface PlatformSaveHandler {
    suspend fun prepareForUpload(localPath: String, context: SaveContext): PreparedSave?
    suspend fun extractDownload(tempFile: File, context: SaveContext): ExtractResult

    /**
     * Every live path the save at [localPath] occupies -- the same set [prepareForUpload] reports
     * as [PreparedSave.originalPaths], without building the archive to find it out.
     *
     * The resolved save path is one member of that set, not the set: GameCube resolves to the
     * first matching .gci while the artifact is every matching .gci, and PSP resolves to the
     * shared parent while the artifact is the prefix-matched siblings under it. A teardown that
     * acts on the resolved path alone either strands files or destroys unrelated ones.
     */
    suspend fun sourcePathsFor(localPath: String, context: SaveContext): List<String> =
        listOf(localPath)

    /**
     * True when a save FILE is named after the disc's save id rather than after the rom file, so a
     * caller has to resolve the id before it can name or find the save.
     */
    val namesSavesBySaveId: Boolean get() = false

    /**
     * The file base names, extension excluded, a save for [saveId] can carry, most preferred
     * first. Empty for the platforms that name a save after the rom.
     */
    fun saveFileBaseNames(saveId: String): List<String> = emptyList()

    /**
     * Locate an existing save folder under [basePath] for [saveId]. Returns null when the
     * platform doesn't store saves per-save-id, or when no match is found.
     */
    fun findSaveFolderBySaveId(basePath: String, saveId: String): String? = null

    /**
     * Locate ALL save folders under [basePath] that belong to [saveId]. Default behavior
     * narrows to whatever [findSaveFolderBySaveId] returns. Platforms whose disc id maps to
     * many on-disk profile folders (PSP) override this to enumerate every match.
     */
    fun findAllSaveFoldersBySaveId(basePath: String, saveId: String): List<String> =
        listOfNotNull(findSaveFolderBySaveId(basePath, saveId))

    /**
     * Resolve the platform's save root, applying any user override. Returns null when the
     * platform doesn't expose a single base path (the default for non-folder handlers).
     */
    fun resolveBasePath(config: SavePathConfig, basePathOverride: String?): String? = null

    /**
     * Construct the path where a save for [saveId] should live under [baseDir]. Default returns
     * null (handler does not own a folder layout). Folder-based handlers override this.
     */
    fun constructSavePath(baseDir: String, saveId: String): String? = null

    fun isCanonicalFolderPath(savePath: String, saveId: String): Boolean = true

    /**
     * Whether a path cached on a sync row still has this platform's shape. Layouts that nest a
     * save under a per-install identifier (a Switch profile, an Xbox 360 XUID) override this,
     * because deleting the user that identifier names leaves a cached path that still exists on
     * disk while pointing at somewhere the emulator no longer reads. Existence alone cannot tell
     * the two apart, so the shape is checked before the row is trusted.
     */
    fun isValidCachedSavePath(path: String): Boolean = true
}

data class SaveContext(
    val config: SavePathConfig,
    val romPath: String?,
    val saveId: String?,
    val emulatorPackage: String?,
    val version: SaveVersion,
    val gameTitle: String,
    val platformSlug: String,
    val emulatorId: String,
    val localSavePath: String? = null,
    val coreName: String? = null,
    /**
     * The folder the user pointed this emulator at, when they set one. Handlers that build a
     * destination themselves must prefer it over the packaged default, or a restore lands where
     * the next discovery pass will not look for it.
     */
    val basePathOverride: String? = null,
    /**
     * The file name the server stored the downloaded save under, as RomM reports it. Null when
     * the save did not come from the server or its name is unknown.
     */
    val unitName: String? = null
)

/**
 * [sigilState] is set for a unit Sigil collected; the uploader commits it once the unit reached
 * the server.
 */
data class PreparedSave(
    val file: File,
    val isTemporary: Boolean,
    val originalPaths: List<String> = emptyList(),
    val sigilState: SigilPendingState? = null
)

data class ExtractResult(
    val success: Boolean,
    val targetPath: String?,
    val error: String? = null,
    /** True when the failure was caused by a corrupt server-side zip
     * (deflate stream broken, central directory mismatched, etc.).
     * SaveDownloader uses this to skip future attempts at the same
     * server timestamp. */
    val corruptZip: Boolean = false
)

/**
 * [name] is the on-disk memcard folder name for a real card, an upstream identifier that
 * must never be translated. The synthetic "use the inherited default" entry built by
 * [com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsDelegate] sets
 * [isDefault] instead of writing a display label into [name], leaving the "Default" wording
 * to the renderer.
 */
data class MemcardInfo(
    val name: String,
    val path: String,
    val gameFolderCount: Int,
    val lastModified: Long,
    val isDefault: Boolean = false
)
