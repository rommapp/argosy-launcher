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
import com.nendo.argosy.data.sync.ArchiveRoot
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.util.Logger
import com.nendo.sigil.SigilResult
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

        const val ZERO_USER_FOLDER = "0000000000000000"
        const val ZERO_PROFILE_FOLDER = "00000000000000000000000000000000"

        /**
         * The root a save archive keeps a game's device save under, as `device/<titleId>/`
         * beside the account save's `<titleId>/`. Sigil's yuzu-fork unit has the same shape.
         */
        const val DEVICE_ARCHIVE_ROOT = "device"

        /**
         * Titles whose one-folder archive, uploaded before archives carried both saves, holds the
         * device save. The list Sigil applies to the same archives (its sync.md, "Units from
         * before sigil"); it says nothing about which saves a game keeps today.
         */
        val LEGACY_DEVICE_SAVE_TITLE_IDS = setOf(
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

        fun flatSaveFolderName(titleId: String, device: Boolean): String {
            val normalized = SwitchTitleIds.baseApplicationId(titleId).uppercase()
            return if (device) "$normalized$FLAT_DEVICE_SUFFIX" else normalized
        }

        /**
         * The saves a game's control data declares, from the Sigil features stored for it, or
         * null when they were never read (no keys, or a dump read before Sigil reported them).
         */
        fun declaredSaves(features: Int?): SwitchSaveKinds? {
            val bits = features ?: return null
            if (bits and SigilResult.FEATURE_SAVES_DECLARED == 0) return null
            return SwitchSaveKinds(
                account = bits and SigilResult.FEATURE_ACCOUNT_SAVE != 0,
                device = bits and SigilResult.FEATURE_DEVICE_SAVE != 0
            )
        }

        /**
         * The saves a game keeps: what its control data declares when that was read, else the
         * folders on disk, else an account save alone, which nearly every game declares.
         */
        fun savesFor(features: Int?, accountOnDisk: Boolean, deviceOnDisk: Boolean): SwitchSaveKinds =
            declaredSaves(features)
                ?: SwitchSaveKinds(account = accountOnDisk || !deviceOnDisk, device = deviceOnDisk)
    }

    data class SwitchSaveKinds(val account: Boolean, val device: Boolean)

    /**
     * Where one game's two saves sit beside each other. [account] is null when no user profile
     * exists to hold it yet.
     */
    data class SwitchSaveFolders(val titleId: String, val account: String?, val device: String)

    override suspend fun prepareForUpload(localPath: String, context: SaveContext): PreparedSave? =
        withContext(Dispatchers.IO) {
            val roots = archiveRoots(localPath, context.emulatorPackage)
            if (roots.isEmpty()) {
                Logger.debug(TAG, "prepareForUpload: No save folder on disk | path=$localPath")
                return@withContext null
            }

            val outputFile = File(this@SwitchSaveHandler.context.cacheDir, "${File(localPath).name}.zip")
            if (!zipArchive(roots, outputFile)) {
                Logger.error(TAG, "prepareForUpload: Failed to zip | roots=${roots.map { it.name }}")
                return@withContext null
            }

            Logger.debug(TAG, "prepareForUpload: Created ZIP | roots=${roots.map { it.name }}, path=${outputFile.absolutePath}, size=${outputFile.length()}")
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

            val success = try {
                placeArchive(tempFile, targetPath, context.emulatorPackage)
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

    /**
     * The two save folders of the game whose save folder is [savePath], either one. On a flat
     * layout they are `<titleId>` and `<titleId>_device`; elsewhere the account save sits under a
     * user profile and the device save under the all-zero profile. Null when [savePath] has
     * neither shape.
     */
    fun foldersOf(savePath: String, emulatorPackage: String?): SwitchSaveFolders? {
        val folder = File(savePath.trimEnd('/'))
        val parent = folder.parentFile ?: return null
        if (isFlatSaveRoot(parent.path, emulatorPackage)) {
            val titleId = folder.name.removeSuffix(FLAT_DEVICE_SUFFIX).uppercase()
            if (!isValidTitleId(titleId)) return null
            return SwitchSaveFolders(
                titleId = titleId,
                account = "${parent.path}/$titleId",
                device = "${parent.path}/$titleId$FLAT_DEVICE_SUFFIX"
            )
        }
        val userFolder = parent.parentFile ?: return null
        val base = userFolder.parentFile ?: return null
        val titleId = folder.name
        if (!isValidTitleId(titleId) || !isValidProfileFolderId(parent.name) || !isValidUserFolderId(userFolder.name)) {
            return null
        }
        val device = "${userFolder.path}/$ZERO_PROFILE_FOLDER/$titleId"
        val account = if (parent.name.all { it == '0' }) {
            accountFolderFor(base.path, titleId, emulatorPackage)
        } else {
            folder.path
        }
        return SwitchSaveFolders(titleId, account, device)
    }

    /**
     * The game's save folders to watch while it runs, there yet or not: the account save folder
     * and the device save folder, each when the game keeps that save. [savePath] is either one.
     */
    fun watchFolders(savePath: String, emulatorPackage: String?, features: Int?): List<String> {
        val folders = foldersOf(savePath, emulatorPackage) ?: return listOf(savePath)
        val isFolder = { path: String -> fal.exists(path) && fal.isDirectory(path) }
        val kinds = savesFor(features, folders.account?.let(isFolder) == true, isFolder(folders.device))
        return listOfNotNull(
            folders.account?.takeIf { kinds.account },
            folders.device.takeIf { kinds.device }
        ).ifEmpty { listOf(savePath) }
    }

    private fun accountFolderFor(basePath: String, titleId: String, emulatorPackage: String?): String? =
        findAccountSave(basePath, titleId)
            ?: findActiveProfileFolder(basePath, emulatorPackage)?.let { "$it/$titleId" }

    /**
     * The game's save folders on disk, each under the name an archive gives it: `<titleId>` for
     * the account save and `device/<titleId>` for the device save. Empty when neither is there.
     */
    fun archiveRoots(savePath: String, emulatorPackage: String?): List<ArchiveRoot> {
        val folders = foldersOf(savePath, emulatorPackage)
            ?: return listOf(fal.getTransformedFile(savePath))
                .filter { it.exists() && it.isDirectory }
                .map { ArchiveRoot(it.name, it) }
        val account = folders.account
            ?.let { fal.getTransformedFile(it) }
            ?.takeIf { it.exists() && it.isDirectory }
            ?.let { ArchiveRoot(it.name, it) }
        val device = fal.getTransformedFile(folders.device)
            .takeIf { it.exists() && it.isDirectory }
            ?.let { ArchiveRoot("$DEVICE_ARCHIVE_ROOT/${folders.titleId}", it) }
        return listOfNotNull(account, device)
    }

    /**
     * Zips [roots] as [archiveRoots] names them, every entry dated 1980-01-01 as Sigil dates its
     * units, so a one-folder archive of an account save never reads as one from before archives
     * carried both saves.
     */
    fun zipArchive(roots: List<ArchiveRoot>, target: File): Boolean =
        if (roots.size == 1 && roots[0].isOwnName) {
            saveArchiver.zipFolder(roots[0].folder, target, sigilDated = true)
        } else {
            saveArchiver.zipNamedFolders(roots, target, sigilDated = true)
        }

    /**
     * Places `<titleId>/` in the account save and `device/<titleId>/` or `<titleId>_device/` in the
     * device save. A lone `<titleId>/` of a [LEGACY_DEVICE_SAVE_TITLE_IDS] title with no entry
     * dated 1980-01-01 is a device save. JKSV and other shapes unpack into [savePath].
     */
    fun placeArchive(zipFile: File, savePath: String, emulatorPackage: String?): Boolean {
        if (saveArchiver.isJksvFormat(zipFile)) {
            Logger.debug(TAG, "placeArchive: JKSV format detected, preserving structure")
            fal.mkdirs(savePath)
            return saveArchiver.unzipPreservingStructure(zipFile, fal.getTransformedFile(savePath), JKSV_EXCLUDE_FILES)
        }
        val folders = foldersOf(savePath, emulatorPackage)
        val parts = folders?.let { archiveParts(zipFile, it.titleId) }
        if (folders != null && parts == null && holdsTitleFolders(zipFile)) {
            Logger.error(TAG, "placeArchive: the archive holds another title's save; refusing | path=$savePath, roots=${saveArchiver.peekRootEntryNames(zipFile)}")
            return false
        }
        if (folders == null || parts == null) {
            Logger.debug(TAG, "placeArchive: not a title archive, unpacking into the save folder | path=$savePath")
            fal.mkdirs(savePath)
            return saveArchiver.unzipSingleFolder(zipFile, fal.getTransformedFile(savePath))
        }
        val destinations = parts.mapValues { (_, device) -> if (device) folders.device else folders.account }
        if (destinations.values.any { it == null }) {
            Logger.error(TAG, "placeArchive: the archive holds an account save and no user profile exists yet | path=$savePath")
            return false
        }
        Logger.debug(TAG, "placeArchive: placing | parts=$destinations")
        return saveArchiver.unzipPrefixesTo(zipFile, destinations.mapValues { it.value!! })
    }

    private fun archiveParts(zipFile: File, titleId: String): Map<String, Boolean>? {
        val roots = saveArchiver.peekRootEntryNames(zipFile)
        if (roots.isEmpty()) return null
        val parts = mutableMapOf<String, Boolean>()
        for (root in roots) {
            when {
                root == DEVICE_ARCHIVE_ROOT -> {
                    val titles = saveArchiver.listFileEntries(zipFile)
                        .filter { it.startsWith("$root/") }
                        .map { it.removePrefix("$root/").substringBefore('/') }
                        .toSet()
                    val title = titles.singleOrNull()?.takeIf { sameTitle(it, titleId) } ?: return null
                    parts["$root/$title/"] = true
                }
                root.endsWith(FLAT_DEVICE_SUFFIX) && sameTitle(root.removeSuffix(FLAT_DEVICE_SUFFIX), titleId) ->
                    parts["$root/"] = true
                sameTitle(root, titleId) -> parts["$root/"] = false
                else -> return null
            }
        }
        val legacyDeviceSave = parts.size == 1 && parts.values.none { it } &&
            titleId.uppercase() in LEGACY_DEVICE_SAVE_TITLE_IDS &&
            !saveArchiver.holdsSigilDatedEntry(zipFile)
        return if (legacyDeviceSave) parts.mapValues { true } else parts
    }

    private fun holdsTitleFolders(zipFile: File): Boolean =
        saveArchiver.peekRootEntryNames(zipFile).any {
            it == DEVICE_ARCHIVE_ROOT || isValidHexId(it.removeSuffix(FLAT_DEVICE_SUFFIX))
        }

    private fun sameTitle(folderName: String, titleId: String): Boolean =
        isValidHexId(folderName) && SwitchTitleIds.baseApplicationId(folderName).equals(titleId, ignoreCase = true)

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

    /**
     * Shape is `<base>/save/<userFolder>/<profileFolder>/<titleId>`, where the user folder is 16
     * hex, the profile folder 16 or 32 hex, and the title id 16 hex beginning `01`.
     */
    override fun isValidCachedSavePath(path: String): Boolean {
        val folder = File(path.trimEnd('/'))
        if (folder.parent?.let { isFlatSaveRoot(it) } == true) {
            val titleId = folder.name.removeSuffix(FLAT_DEVICE_SUFFIX)
            return isValidTitleId(titleId) && SwitchTitleIds.baseApplicationId(titleId).equals(titleId, ignoreCase = true)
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
        val titleId = archiveTitleId(zipFile) ?: saveArchiver.parseTitleIdFromJksvMeta(zipFile)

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
        val deviceOnly = archiveParts(zipFile, normalizedTitleId)?.values?.all { it }
            ?: (normalizedTitleId in LEGACY_DEVICE_SAVE_TITLE_IDS)
        if (isFlatSaveRoot(basePath, emulatorPackage)) {
            return "${basePath.trimEnd('/')}/${flatSaveFolderName(normalizedTitleId, device = deviceOnly)}"
        }

        val targetPath = if (deviceOnly) {
            "${findOrCreateZeroProfileFolder(basePath)}/$normalizedTitleId"
        } else {
            accountFolderFor(basePath, normalizedTitleId, emulatorPackage)
        } ?: run {
            Logger.debug(TAG, "resolveSaveTargetPath: no emulator profile yet | base=$basePath")
            return null
        }

        Logger.debug(TAG, "resolveSaveTargetPath: resolved to $targetPath (titleId=$normalizedTitleId, deviceOnly=$deviceOnly)")
        return targetPath
    }

    private fun archiveTitleId(zipFile: File): String? {
        val roots = saveArchiver.peekRootEntryNames(zipFile)
        roots.firstOrNull { isValidHexId(it) }?.let { return it }
        roots.firstOrNull { it.endsWith(FLAT_DEVICE_SUFFIX) && isValidHexId(it.removeSuffix(FLAT_DEVICE_SUFFIX)) }
            ?.let { return it.removeSuffix(FLAT_DEVICE_SUFFIX) }
        if (DEVICE_ARCHIVE_ROOT !in roots) return null
        return saveArchiver.listFileEntries(zipFile)
            .firstOrNull { it.startsWith("$DEVICE_ARCHIVE_ROOT/") }
            ?.removePrefix("$DEVICE_ARCHIVE_ROOT/")
            ?.substringBefore('/')
            ?.takeIf { isValidHexId(it) }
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

    /**
     * The game's save folder under [basePath]: its account save when the game keeps one and it is
     * there, else its device save, else whichever of the two is there. [features] are the game's
     * stored Sigil features, whose declared saves decide which comes first.
     */
    fun findSaveFolderBySaveId(
        basePath: String,
        saveId: String,
        emulatorPackage: String?,
        features: Int? = null
    ): String? {
        if (!fal.exists(basePath) || !fal.isDirectory(basePath)) {
            Logger.debug(TAG, "findSaveFolderBySaveId: base path does not exist | path=$basePath")
            return null
        }

        val normalizedSaveId = SwitchTitleIds.baseApplicationId(saveId).uppercase()
        Logger.debug(TAG, "findSaveFolderBySaveId: scanning | path=$basePath, saveId=$normalizedSaveId")

        val (account, device) = when {
            isFlatSaveRoot(basePath, emulatorPackage) -> {
                val children = fal.listFiles(basePath).orEmpty().filter { it.isDirectory }
                val account = flatSaveFolderName(normalizedSaveId, device = false)
                val device = flatSaveFolderName(normalizedSaveId, device = true)
                children.firstOrNull { it.name.equals(account, ignoreCase = true) }?.path to
                    children.firstOrNull { it.name.equals(device, ignoreCase = true) }?.path
            }
            isProfileLevel(basePath) -> {
                val match = fal.listFiles(basePath)
                    ?.firstOrNull { it.isDirectory && it.name.equals(normalizedSaveId, ignoreCase = true) }
                    ?.path
                val profile = File(basePath.trimEnd('/'))
                if (profile.name.all { it == '0' }) {
                    null to match
                } else {
                    val device = "${profile.parent}/$ZERO_PROFILE_FOLDER/$normalizedSaveId"
                    match to device.takeIf { fal.exists(it) && fal.isDirectory(it) }
                }
            }
            else -> findAccountSave(basePath, normalizedSaveId) to findDeviceSave(basePath, normalizedSaveId)
        }
        val kinds = savesFor(features, account != null, device != null)
        val chosen = if (kinds.account) account ?: device else device ?: account
        Logger.debug(TAG, "findSaveFolderBySaveId: account=$account, device=$device, declared=${declaredSaves(features)}, chosen=$chosen")
        return chosen
    }

    private fun findAccountSave(basePath: String, titleId: String): String? =
        findNestedSaves(basePath, titleId) { profile -> !profile.all { it == '0' } }

    private fun findDeviceSave(basePath: String, titleId: String): String? =
        findNestedSaves(basePath, titleId) { profile -> profile.all { it == '0' } }

    private fun findNestedSaves(basePath: String, normalizedSaveId: String, takesProfile: (String) -> Boolean): String? {
        if (!fal.exists(basePath) || !fal.isDirectory(basePath)) return null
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
                if (!isValidProfileFolderId(profileFolder.name) || !takesProfile(profileFolder.name)) {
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

        return bestMatchPath
    }

    override fun constructSavePath(baseDir: String, saveId: String): String? =
        if (isFlatSaveRoot(baseDir)) constructSavePath(baseDir, saveId, null) else null

    /**
     * The folder the game's save takes under [baseDir], there yet or not: the account save when
     * the game keeps one, else the device save, decided as [findSaveFolderBySaveId] decides.
     */
    fun constructSavePath(
        baseDir: String,
        saveId: String,
        emulatorPackage: String?,
        features: Int? = null
    ): String? {
        val normalizedSaveId = SwitchTitleIds.baseApplicationId(saveId).uppercase()
        if (isFlatSaveRoot(baseDir, emulatorPackage)) {
            val root = baseDir.trimEnd('/')
            val onDisk = { device: Boolean ->
                "$root/${flatSaveFolderName(normalizedSaveId, device)}".let { fal.exists(it) && fal.isDirectory(it) }
            }
            val kinds = savesFor(features, onDisk(false), onDisk(true))
            return "$root/${flatSaveFolderName(normalizedSaveId, device = !kinds.account)}"
        }
        val account = findAccountSave(baseDir, normalizedSaveId)
        val kinds = savesFor(features, account != null, findDeviceSave(baseDir, normalizedSaveId) != null)
        if (!kinds.account) return "${findOrCreateZeroProfileFolder(baseDir)}/$normalizedSaveId"
        return account ?: findActiveProfileFolder(baseDir, emulatorPackage)?.let { "$it/$normalizedSaveId" }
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
