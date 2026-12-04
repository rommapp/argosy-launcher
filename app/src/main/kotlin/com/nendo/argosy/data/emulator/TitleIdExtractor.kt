package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.Logger
import com.nendo.sigil.Sigil
import com.nendo.sigil.SigilResult
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Title ID extraction result.
 *
 * - [titleId]: canonical save-matching form expected by the platform.
 * - [fromBinary]: whether [titleId] was decoded from the file content
 *   (high-confidence - locks the game record so filename heuristics can't
 *   override) or fell back to a filename pattern (lower confidence).
 * - [rawSerial]: ID as it appears in the binary, before normalization. Useful
 *   for UI/logging and cross-referencing external databases.
 * - [usage]: how the platform uses [titleId] for save artifacts on disk.
 *   `EXACT` = single save folder/file per game; `PREFIX` = multiple
 *   artifacts share the ID as a prefix (PSP profiles, GameCube GCI files);
 *   `FOLDER_SPLIT` = one folder, but the id nests as equal-length path
 *   segments rather than a flat name (3DS `0004000000033500` lands at
 *   `00040000/00033500`).
 */
data class TitleIdResult(
    val titleId: String,
    val fromBinary: Boolean,
    val rawSerial: String = titleId,
    val saveId: String = titleId,
    val usage: SaveUsage = SaveUsage.FOLDER_EXACT,
    val features: Int = 0,
    val switchContent: SwitchContent = SwitchContent.UNKNOWN
) {
    enum class SaveUsage { FOLDER_EXACT, FOLDER_PREFIX, FILE_EXACT, FILE_PREFIX, FOLDER_SPLIT }

    enum class SwitchContent { UNKNOWN, APPLICATION, PATCH, ADD_ON }
}

/**
 * Title ID extraction facade. All work delegates to the native sigil
 * library (com.nendo.sigil.Sigil); this class exists only to:
 *   - expose the legacy Kotlin API surface used by SavePathResolver,
 *     TitleIdDownloadObserver, and SaveDownloader, and
 *   - resolve the Switch prod.keys path (Android-specific filesystem
 *     discovery - sigil knows about ROMs, not about Android storage), and
 *   - map a Switch patch or add-on content id to its application id
 *     ([SwitchTitleIds.baseApplicationId]), the id saves are keyed by.
 */
@Singleton
class TitleIdExtractor @Inject constructor(
    private val switchKeyManager: SwitchKeyManager
) {
    private val TAG = "TitleIdExtractor"

    fun extractTitleId(romFile: File, platformId: String, emulatorPackage: String? = null): String? =
        extractTitleIdWithSource(romFile, platformId, emulatorPackage)?.titleId

    fun extractTitleIdWithSource(
        romFile: File,
        platformId: String,
        emulatorPackage: String? = null
    ): TitleIdResult? {
        val isSwitch = platformId == "switch" || platformId == "nsw"
        val prodKeys = if (isSwitch) {
            emulatorPackage?.let { switchKeyManager.findProdKeysPath(it) } ?: switchKeyManager.findAnyProdKeysPath()
        } else null

        val r = Sigil.extract(
            path = romFile.absolutePath,
            platformSlug = platformId,
            prodKeysPath = prodKeys
        )
        if (r == null) {
            Logger.debug(TAG, "[SaveSync] DETECT | sigil returned null | file=${romFile.name}, platform=$platformId")
            return null
        }
        Logger.debug(
            TAG,
            "[SaveSync] DETECT | sigil hit | file=${romFile.name}, platform=$platformId, " +
                "titleId=${r.titleId}, raw=${r.rawSerial}, saveId=${r.saveId}, source=${r.source}, usage=${r.usage}, " +
                "switchContentType=${r.switchContentType}"
        )
        val titleId = if (isSwitch) SwitchTitleIds.baseApplicationId(r.titleId) else r.titleId
        val saveId = r.saveId.ifBlank { r.titleId }
            .let { if (isSwitch) SwitchTitleIds.baseApplicationId(it) else it }
        return TitleIdResult(
            titleId = titleId,
            fromBinary = r.source == SigilResult.Source.Binary,
            rawSerial = r.rawSerial,
            saveId = saveId,
            usage = when (r.usage) {
                SigilResult.Usage.FolderExact  -> TitleIdResult.SaveUsage.FOLDER_EXACT
                SigilResult.Usage.FolderPrefix -> TitleIdResult.SaveUsage.FOLDER_PREFIX
                SigilResult.Usage.FileExact    -> TitleIdResult.SaveUsage.FILE_EXACT
                SigilResult.Usage.FilePrefix   -> TitleIdResult.SaveUsage.FILE_PREFIX
                SigilResult.Usage.FolderSplit  -> TitleIdResult.SaveUsage.FOLDER_SPLIT
            },
            features = r.features,
            switchContent = when (r.switchContentType) {
                SigilResult.SwitchContentType.Application -> TitleIdResult.SwitchContent.APPLICATION
                SigilResult.SwitchContentType.Patch -> TitleIdResult.SwitchContent.PATCH
                SigilResult.SwitchContentType.Addon -> TitleIdResult.SwitchContent.ADD_ON
                SigilResult.SwitchContentType.Unknown -> TitleIdResult.SwitchContent.UNKNOWN
            }
        )
    }
}
