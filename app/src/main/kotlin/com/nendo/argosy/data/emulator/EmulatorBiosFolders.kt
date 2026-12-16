package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.preferences.EmulatorBiosFolderRepository
import com.nendo.argosy.data.storage.AndroidDataMirror
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

enum class BiosFolderSource { CUSTOM, RETROARCH_CONFIG, DEFAULT }

/**
 * The folders an emulator reads BIOS from, in the order they are tried. [paths] holds one folder
 * for [BiosFolderSource.CUSTOM] and [BiosFolderSource.RETROARCH_CONFIG], and the registry's
 * folders for [BiosFolderSource.DEFAULT].
 */
data class EffectiveBiosFolder(
    val emulatorId: String,
    val paths: List<String>,
    val source: BiosFolderSource
)

/**
 * What a BIOS folder inside another app's Android/data looks like through root or the app-data
 * shell. [UNCHECKED] covers every folder outside Android/data, a device with neither route, and
 * a listing that failed.
 */
enum class BiosFolderReach { READY, CREATABLE, OPEN_APP_ONCE, ROOT_NEEDED, UNCHECKED }

@Singleton
class EmulatorBiosFolders @Inject constructor(
    private val folderRepository: EmulatorBiosFolderRepository,
    private val retroArchConfigParser: RetroArchConfigParser,
    private val mirror: AndroidDataMirror
) {
    suspend fun customFolders(): Map<String, String> = folderRepository.folders.first()

    suspend fun setCustomFolder(emulatorId: String, path: String?) = folderRepository.setFolder(emulatorId, path)

    /**
     * The BIOS folder of [emulatorId]: the player's folder from [customFolders], then the
     * `system_directory` RetroArch is configured with, then the registry's folders. Null for an
     * emulator with no BIOS entry in [BiosPathRegistry]. Blocks on reading RetroArch's config file.
     */
    fun resolve(emulatorId: String, customFolders: Map<String, String>): EffectiveBiosFolder? {
        val config = BiosPathRegistry.getEmulatorBiosPaths(emulatorId) ?: return null
        customFolders[emulatorId]?.let { return EffectiveBiosFolder(emulatorId, listOf(it), BiosFolderSource.CUSTOM) }
        retroArchSystemDirectory(emulatorId)?.let {
            return EffectiveBiosFolder(emulatorId, listOf(it), BiosFolderSource.RETROARCH_CONFIG)
        }
        return EffectiveBiosFolder(emulatorId, config.defaultPaths, BiosFolderSource.DEFAULT)
    }

    private fun retroArchSystemDirectory(emulatorId: String): String? {
        if (!emulatorId.startsWith(RETROARCH_ID_PREFIX)) return null
        val packageName = EmulatorRegistry.getById(emulatorId)?.packageName ?: return null
        return retroArchConfigParser.parse(packageName)?.systemDirectory?.trimEnd('/')?.takeIf { it.isNotEmpty() }
    }

    fun adoptAppOwnership(path: String): Boolean = mirror.adoptAppOwnership(path)

    fun reach(path: String): BiosFolderReach {
        val route = mirror.route
        if (route == AndroidDataMirror.Route.NONE) return BiosFolderReach.UNCHECKED
        val folder = path.trimEnd('/')
        val appFiles = APP_FILES_FOLDER.find(folder)?.groupValues?.get(1) ?: return BiosFolderReach.UNCHECKED
        when (mirror.realFolderExists(appFiles)) {
            null -> return BiosFolderReach.UNCHECKED
            false -> return BiosFolderReach.OPEN_APP_ONCE
            true -> if (appFiles == folder) return BiosFolderReach.READY
        }
        return when (mirror.realFolderExists(folder)) {
            null -> BiosFolderReach.UNCHECKED
            true -> BiosFolderReach.READY
            false -> if (route == AndroidDataMirror.Route.ROOT) BiosFolderReach.CREATABLE else BiosFolderReach.ROOT_NEEDED
        }
    }

    private companion object {
        const val RETROARCH_ID_PREFIX = "retroarch"
        val APP_FILES_FOLDER = Regex("^(.*/Android/data/[^/]+/files)(?:/.*)?$")
    }
}
