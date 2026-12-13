package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.BananaNative
import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.SwitchProfileParser
import com.nendo.argosy.data.emulator.SwitchTitleIds
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SwitchSaveHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fal: FileAccessLayer,
    private val saveArchiver: SaveArchiver,
    private val switchProfileParser: SwitchProfileParser
) : PlatformSaveHandler {
    companion object {
        private const val TAG = "SwitchSaveHandler"

        val DEVICE_SAVE_TITLE_IDS = setOf(
            "01006F8002326000", // Animal Crossing: New Horizons
            "0100D2F00D5C0000", // Nintendo Switch Sports
            "01000320000CC000", // 1-2-Switch
            "01002FF008C24000", // Ring Fit Adventure
            "0100C4B0034B2000", // Nintendo Labo Toy-Con 01: Variety Kit
            "01009AB0034E0000", // Nintendo Labo Toy-Con 02: Robot Kit
            "01001E9003502000", // Nintendo Labo Toy-Con 03: Vehicle Kit
            "0100165003504000", // Nintendo Labo Toy-Con 04: VR Kit
            "0100C1800A9B6000"  // Go Vacation
        )

        val JKSV_EXCLUDE_FILES = setOf(".nx_save_meta.bin")

        private val FLAT_LAYOUT_PACKAGES = setOf(PeanutsNative.PACKAGE, BananaNative.PACKAGE)
        private const val FLAT_DEVICE_SUFFIX = "_device"

        /**
         * Whether [path] is a Peanuts or Banana Native save root, which keeps each game's account
         * save at `<root>/<titleId>` and its device save at `<root>/<titleId>_device`, with no user
         * or profile folders. Every save root of one of those apps, named by [emulatorPackage], is.
         */
        fun isFlatSaveRoot(path: String, emulatorPackage: String? = null): Boolean {
            if (emulatorPackage in FLAT_LAYOUT_PACKAGES) return true
            val normalized = path.trimEnd('/')
            return FLAT_LAYOUT_PACKAGES.any { normalized.endsWith("/Android/data/$it/files/saves") }
        }

        fun flatSaveFolderName(titleId: String): String {
            val normalized = SwitchTitleIds.baseApplicationId(titleId).uppercase()
            return if (normalized in DEVICE_SAVE_TITLE_IDS) "$normalized$FLAT_DEVICE_SUFFIX" else normalized
        }
    }

    override suspend fun prepareForUpload(localPath: String, context: SaveContext): PreparedSave? =
        withContext(Dispatchers.IO) {
            val saveFolder = fal.getTransformedFile(localPath)
            if (!saveFolder.exists() || !saveFolder.isDirectory) {
                Logger.debug(TAG, "prepareForUpload: Save folder does not exist or is not a directory | path=$localPath")
                return@withContext null
            }

            val outputFile = File(this@SwitchSaveHandler.context.cacheDir, "${saveFolder.name}.zip")
            if (!saveArchiver.zipFolder(saveFolder, outputFile)) {
                Logger.error(TAG, "prepareForUpload: Failed to zip folder | source=$localPath")
                return@withContext null
            }

            Logger.debug(TAG, "prepareForUpload: Created ZIP | path=${outputFile.absolutePath}, size=${outputFile.length()}")
            PreparedSave(outputFile, isTemporary = true, listOf(localPath))
        }

    override suspend fun extractDownload(tempFile: File, context: SaveContext): ExtractResult =
        withContext(Dispatchers.IO) {
            val targetPath = context.localSavePath
                ?: resolveSaveTargetPath(tempFile, context.config, context.emulatorPackage)
                ?: run {
                    val basePath = resolveBasePath(context.config, context.emulatorPackage)
                    if (basePath == null) {
                        return@withContext ExtractResult(false, null, "No base path for Switch saves")
                    }
                    val saveId = context.saveId
                    if (saveId == null) {
                        return@withContext ExtractResult(false, null, "No save ID for Switch save")
                    }
                    constructSavePath(basePath, saveId, context.emulatorPackage)
                        ?: return@withContext ExtractResult(false, null, "No emulator profile for Switch saves yet")
                }

            fal.mkdirs(targetPath)
            val targetFolder = fal.getTransformedFile(targetPath)

            val success = try {
                if (saveArchiver.isJksvFormat(tempFile)) {
                    Logger.debug(TAG, "extractDownload: JKSV format detected, preserving structure")
                    saveArchiver.unzipPreservingStructure(tempFile, targetFolder, JKSV_EXCLUDE_FILES)
                } else {
                    saveArchiver.unzipSingleFolder(tempFile, targetFolder)
                }
            } catch (e: com.nendo.argosy.data.sync.CorruptZipException) {
                Logger.error(TAG, "extractDownload: Server zip is corrupt | target=$targetPath, ${e.message}")
                return@withContext ExtractResult(false, null, "Corrupt server zip: ${e.message}", corruptZip = true)
            }

            if (!success) {
                Logger.error(TAG, "extractDownload: Unzip failed | target=$targetPath")
                return@withContext ExtractResult(false, null, "Failed to extract Switch save")
            }

            Logger.debug(TAG, "extractDownload: Complete | target=$targetPath")
            ExtractResult(true, targetPath)
        }

    private fun resolveBasePathInternal(config: SavePathConfig, emulatorPackage: String?): String? {
        val resolvedPaths = SavePathRegistry.resolvePathWithPackage(config, emulatorPackage, context.filesDir.absolutePath)
        return resolvedPaths.firstOrNull { fal.exists(it) && fal.isDirectory(it) }
            ?: resolvedPaths.firstOrNull()
    }

    fun resolveBasePath(config: SavePathConfig, basePathOverride: String?, emulatorPackage: String?): String? {
        if (basePathOverride != null) {
            return resolveOverrideSaveBase(basePathOverride, emulatorPackage)
        }
        return resolveBasePathInternal(config, emulatorPackage)
    }

    private fun flatSaveBase(overridePath: String): String {
        val root = OpenSavesFolder.rootOf(overridePath) { fal.exists(it) && fal.isDirectory(it) }
        return if (root.open) root.path else "${root.path}/${OpenSavesFolder.TOP}"
    }

    private fun resolveOverrideSaveBase(overridePath: String, emulatorPackage: String?): String {
        val normalized = overridePath.trimEnd('/')
        if (isFlatSaveRoot(normalized, emulatorPackage)) return flatSaveBase(normalized)
        val suffixes = listOf("", "/user/save", "/nand/user/save")
        return suffixes
            .map { "$normalized$it" }
            .firstOrNull { fal.exists(it) && fal.isDirectory(it) && looksLikeSaveRoot(it) }
            ?: suffixes
                .map { "$normalized$it" }
                .firstOrNull { fal.exists(it) && fal.isDirectory(it) }
            ?: normalized
    }

    private fun looksLikeSaveRoot(path: String): Boolean {
        val children = fal.listFiles(path) ?: return false
        return children.any { it.isDirectory && isValidUserFolderId(it.name) }
    }

    fun isValidHexId(name: String): Boolean {
        return name.length == 16 && name.all { it.isDigit() || it in 'A'..'F' || it in 'a'..'f' }
    }

    fun isValidTitleId(titleId: String): Boolean {
        return isValidHexId(titleId) && titleId.uppercase().startsWith("01")
    }

    fun isValidUserFolderId(name: String): Boolean {
        return name.length == 16 && name.all { it.isDigit() || it in 'A'..'F' || it in 'a'..'f' }
    }

    /**
     * Whether [path] is already a profile folder, whose children are title ids, rather than the
     * save root, whose children are user folders.
     *
     * A resolved base arrives at either depth: [findActiveProfileFolder] descends to the profile
     * and [constructSavePath] appends the title id to it, while an unresolved override stops at
     * the save root. One level cannot tell them apart, because a title id and a user folder id
     * are both 16 hex; the pair of trailing segments can, since only a profile sits under a user
     * folder. Reading the wrong depth discards the exact title match as a device save and then
     * searches its siblings for a nesting that is not there.
     */
    private fun isProfileLevel(path: String): Boolean {
        val segments = path.trimEnd('/').split("/")
        if (segments.size < 2) return false
        return isValidProfileFolderId(segments.last()) &&
            isValidUserFolderId(segments[segments.size - 2])
    }

    fun isValidProfileFolderId(name: String): Boolean {
        return (name.length == 16 || name.length == 32) &&
            name.all { it.isDigit() || it in 'A'..'F' || it in 'a'..'f' }
    }

    fun isDeviceSave(titleId: String): Boolean {
        return titleId.uppercase() in DEVICE_SAVE_TITLE_IDS
    }

    /**
     * Shape is `<base>/save/<userFolder>/<profileFolder>/<titleId>`, where the user folder is 16
     * hex, the profile folder 16 or 32 hex, and the title id 16 hex beginning `01`.
     */
    override fun isValidCachedSavePath(path: String): Boolean {
        val folder = File(path.trimEnd('/'))
        if (folder.parent?.let { isFlatSaveRoot(it) } == true) {
            val titleId = folder.name.removeSuffix(FLAT_DEVICE_SUFFIX)
            return isValidTitleId(titleId) && flatSaveFolderName(titleId).equals(folder.name, ignoreCase = true)
        }
        val parts = path.split("/")
        if (parts.size < 4) return false

        val titleId = parts.last().takeIf { it.isNotEmpty() } ?: parts[parts.size - 2]
        val profileFolder = if (parts.last().isEmpty()) parts[parts.size - 3] else parts[parts.size - 2]
        val userFolder = if (parts.last().isEmpty()) parts[parts.size - 4] else parts[parts.size - 3]

        val isValid = isValidUserFolderId(userFolder) &&
            isValidProfileFolderId(profileFolder) &&
            isValidTitleId(titleId) &&
            SwitchTitleIds.baseApplicationId(titleId).equals(titleId, ignoreCase = true)

        if (!isValid) {
            Logger.debug(TAG, "isValidCachedSavePath: invalid | path=$path, user=$userFolder, profile=$profileFolder, titleId=$titleId")
        }
        return isValid
    }

    fun resolveSaveTargetPath(
        zipFile: File,
        config: SavePathConfig,
        emulatorPackage: String?,
        basePathOverride: String? = null
    ): String? {
        val titleId = saveArchiver.peekRootFolderName(zipFile)
            ?.takeIf { isValidHexId(it) }
            ?: saveArchiver.parseTitleIdFromJksvMeta(zipFile)

        if (titleId == null) {
            Logger.debug(TAG, "resolveSaveTargetPath: no valid titleId from ZIP (tried Argosy and JKSV formats)")
            return null
        }

        val basePath = if (basePathOverride != null) {
            resolveOverrideSaveBase(basePathOverride, emulatorPackage)
        } else {
            val resolvedPaths = SavePathRegistry.resolvePathWithPackage(config, emulatorPackage, context.filesDir.absolutePath)
            resolvedPaths.firstOrNull { fal.exists(it) && fal.isDirectory(it) }
                ?: resolvedPaths.firstOrNull()
        } ?: return null

        val normalizedTitleId = SwitchTitleIds.baseApplicationId(titleId).uppercase()
        if (isFlatSaveRoot(basePath, emulatorPackage)) {
            return "${basePath.trimEnd('/')}/${flatSaveFolderName(normalizedTitleId)}"
        }
        val isDeviceSave = normalizedTitleId in DEVICE_SAVE_TITLE_IDS

        val profileFolder = if (isDeviceSave) {
            findOrCreateZeroProfileFolder(basePath)
        } else {
            findActiveProfileFolder(basePath, emulatorPackage)
        } ?: run {
            Logger.debug(TAG, "resolveSaveTargetPath: no emulator profile yet | base=$basePath")
            return null
        }
        val targetPath = "$profileFolder/$normalizedTitleId"

        Logger.debug(TAG, "resolveSaveTargetPath: resolved to $targetPath (titleId=$normalizedTitleId, isDeviceSave=$isDeviceSave)")
        return targetPath
    }

    fun findActiveProfileFolder(basePath: String, emulatorPackage: String? = null): String? {
        val configuredProfile = emulatorPackage?.let { pkg ->
            val dataPath = basePath
                .substringBefore("/nand/user/save")
                .substringBefore("/user/save")
            switchProfileParser.parseActiveProfile(pkg, dataPath)
                ?.takeIf { isValidProfileFolderId(it) }
                ?.let { "$basePath/0000000000000000/$it" }
        }
        if (configuredProfile != null && fal.exists(configuredProfile) && fal.isDirectory(configuredProfile)) {
            Logger.debug(TAG, "findActiveProfileFolder: using profile from emulator config | pkg=$emulatorPackage, path=$configuredProfile")
            return configuredProfile
        }

        if (!fal.exists(basePath) || !fal.isDirectory(basePath)) {
            Logger.debug(TAG, "findActiveProfileFolder: baseDir doesn't exist | configured=$configuredProfile")
            return configuredProfile
        }

        var mostRecentPath: String? = null
        var mostRecentTime = 0L
        var firstNonZeroProfile: String? = null

        fal.listFiles(basePath)?.forEach { userFolder ->
            if (!userFolder.isDirectory) return@forEach
            if (!isValidUserFolderId(userFolder.name)) return@forEach

            fal.listFiles(userFolder.path)?.forEach { profileFolder ->
                if (!profileFolder.isDirectory) return@forEach
                if (!isValidProfileFolderId(profileFolder.name)) return@forEach

                val isZeroProfile = profileFolder.name.all { it == '0' }
                if (!isZeroProfile && firstNonZeroProfile == null) {
                    firstNonZeroProfile = profileFolder.path
                }

                val newestFileTime = findNewestFileTime(profileFolder.path)
                if (!isZeroProfile && newestFileTime > mostRecentTime) {
                    mostRecentTime = newestFileTime
                    mostRecentPath = profileFolder.path
                }
            }
        }

        val result = mostRecentPath ?: firstNonZeroProfile ?: configuredProfile
        Logger.debug(TAG, "findActiveProfileFolder: selected=$result (byFileTime=${mostRecentPath != null}, firstNonZero=$firstNonZeroProfile, configured=$configuredProfile)")

        return result
    }

    fun findOrCreateZeroProfileFolder(basePath: String): String {
        val zeroUserPath = "$basePath/0000000000000000"
        val zeroProfilePath = "$zeroUserPath/00000000000000000000000000000000"

        if (!fal.exists(zeroProfilePath)) {
            fal.mkdirs(zeroProfilePath)
            Logger.debug(TAG, "findOrCreateZeroProfileFolder: created $zeroProfilePath")
        }

        return zeroProfilePath
    }

    override fun findSaveFolderBySaveId(basePath: String, saveId: String): String? =
        findSaveFolderBySaveId(basePath, saveId, null)

    fun findSaveFolderBySaveId(basePath: String, saveId: String, emulatorPackage: String?): String? {
        if (!fal.exists(basePath) || !fal.isDirectory(basePath)) {
            Logger.debug(TAG, "findSaveFolderBySaveId: base path does not exist | path=$basePath")
            return null
        }

        val normalizedSaveId = SwitchTitleIds.baseApplicationId(saveId).uppercase()
        Logger.debug(TAG, "findSaveFolderBySaveId: scanning | path=$basePath, saveId=$normalizedSaveId")

        if (isFlatSaveRoot(basePath, emulatorPackage)) {
            val wanted = flatSaveFolderName(normalizedSaveId)
            val match = fal.listFiles(basePath)
                ?.firstOrNull { it.isDirectory && it.name.equals(wanted, ignoreCase = true) }
            Logger.debug(TAG, "findSaveFolderBySaveId: flat save root | wanted=$wanted, match=${match?.path}")
            return match?.path
        }

        if (isProfileLevel(basePath)) {
            val match = fal.listFiles(basePath)
                ?.firstOrNull { it.isDirectory && it.name.equals(normalizedSaveId, ignoreCase = true) }
            Logger.debug(
                TAG,
                "findSaveFolderBySaveId: base is a profile folder | match=${match?.path}"
            )
            return match?.path
        }

        var bestMatchPath: String? = null
        var bestModTime = 0L

        val topLevelFolders = fal.listFiles(basePath)
        Logger.debug(TAG, "findSaveFolderBySaveId: top-level folders=${topLevelFolders?.map { it.name }}")

        topLevelFolders?.forEach { userFolder ->
            if (!userFolder.isDirectory) return@forEach

            if (userFolder.name.equals(normalizedSaveId, ignoreCase = true)) {
                Logger.debug(TAG, "findSaveFolderBySaveId: skipping device save format | path=${userFolder.path}")
                return@forEach
            }

            if (!isValidUserFolderId(userFolder.name)) {
                Logger.debug(TAG, "findSaveFolderBySaveId: skipping non-user folder | name=${userFolder.name}")
                return@forEach
            }

            val userChildren = fal.listFiles(userFolder.path)
            Logger.debug(TAG, "findSaveFolderBySaveId: userFolder=${userFolder.name}, children=${userChildren?.map { it.name }}")

            userChildren?.forEach { profileFolder ->
                if (!profileFolder.isDirectory) return@forEach
                if (!isValidProfileFolderId(profileFolder.name)) {
                    return@forEach
                }
                val profileChildren = fal.listFiles(profileFolder.path)
                Logger.debug(TAG, "findSaveFolderBySaveId: profileFolder=${profileFolder.name}, children=${profileChildren?.map { it.name }}")

                val nestedSaveFolder = profileChildren?.firstOrNull {
                    it.isDirectory && it.name.equals(normalizedSaveId, ignoreCase = true)
                }
                if (nestedSaveFolder != null) {
                    val modTime = findNewestFileTime(nestedSaveFolder.path)
                    Logger.debug(TAG, "findSaveFolderBySaveId: found nested match | path=${nestedSaveFolder.path}, modTime=$modTime")
                    if (bestMatchPath == null || modTime > bestModTime) {
                        bestModTime = modTime
                        bestMatchPath = nestedSaveFolder.path
                    }
                }
            }
        }

        if (bestMatchPath != null) {
            Logger.debug(TAG, "findSaveFolderBySaveId: found | path=$bestMatchPath")
        }
        return bestMatchPath
    }

    override fun constructSavePath(baseDir: String, saveId: String): String? =
        if (isFlatSaveRoot(baseDir)) constructSavePath(baseDir, saveId, null) else null

    fun constructSavePath(
        baseDir: String,
        saveId: String,
        emulatorPackage: String?
    ): String? {
        val normalizedSaveId = SwitchTitleIds.baseApplicationId(saveId).uppercase()
        if (isFlatSaveRoot(baseDir, emulatorPackage)) return "${baseDir.trimEnd('/')}/${flatSaveFolderName(normalizedSaveId)}"
        val profileFolder = if (isDeviceSave(normalizedSaveId)) {
            findOrCreateZeroProfileFolder(baseDir)
        } else {
            findActiveProfileFolder(baseDir, emulatorPackage)
        } ?: return null
        return "$profileFolder/$normalizedSaveId"
    }

    private fun findNewestFileTime(folderPath: String): Long {
        var newest = 0L
        fal.listFiles(folderPath)?.forEach { child ->
            if (child.isFile) {
                if (child.lastModified > newest) {
                    newest = child.lastModified
                }
            } else if (child.isDirectory) {
                val childNewest = findNewestFileTime(child.path)
                if (childNewest > newest) {
                    newest = childNewest
                }
            }
        }
        return newest
    }
}
