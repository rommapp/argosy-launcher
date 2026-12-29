package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.savepath.Pcsx2DataFolder
import com.nendo.argosy.data.emulator.savepath.PpssppMemoryStick
import com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.util.Logger

/**
 * A save root on this device. [open] marks a folder that holds the game folders directly, as
 * [OpenSavesFolder] describes. [renamedAnchor] marks a folder that stands for that layout anchor
 * under another name, as [RenamedAnchorFolder] describes, and [packagedRoot] is then the
 * emulator's own root, which keeps whatever the settings did not move.
 */
data class EmulatorSaveRoot(
    val path: String,
    val open: Boolean = false,
    val renamedAnchor: String? = null,
    val packagedRoot: String? = null
)

class EmulatorSaveRoots(
    private val context: Context,
    private val fal: FileAccessLayer,
    private val emulatorSaveConfigRepository: EmulatorSaveConfigRepository
) {

    /**
     * The folder an external emulator keeps its saves under for the Sigil [layout], the first that
     * exists of: the user's path, the folder the emulator's settings name, the live PPSSPP stick
     * or PCSX2-family data folder, the evaluated
     * default, the packaged paths (on every volume for PCSX2). A chosen open folder is the root
     * whether or not it exists.
     */
    suspend fun rootFor(
        config: SavePathConfig,
        platformSlug: String,
        layout: String,
        emulatorPackage: String?
    ): EmulatorSaveRoot? {
        val pcsx2Family = layout == SigilSaveHandler.PCSX2_STANDALONE_LAYOUT
        val volumes = fal.externalStorageRoots()
        val packaged = SavePathRegistry.resolvePathWithPackage(
            config, emulatorPackage, context.filesDir.absolutePath, volumes
        )
        val registered = if (pcsx2Family) Pcsx2DataFolder.acrossVolumes(packaged, volumes) else packaged
        val userChosen = emulatorSaveConfigRepository.resolveUserSavePath(config.emulatorId, platformSlug, emulatorPackage)
            ?.takeIf { it.isNotBlank() }
        val reported = if (userChosen == null) {
            emulatorSaveConfigRepository.resolveConfigSavePath(config.emulatorId, emulatorPackage)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val chosen = userChosen
            ?: reported
            ?: PpssppMemoryStick.liveSaveData(config, registered, fal)
            ?: (if (pcsx2Family) Pcsx2DataFolder.liveCardsDir(registered, fal) else null)
            ?: emulatorSaveConfigRepository.resolveEvaluatedSavePath(config.emulatorId, platformSlug, emulatorPackage)
        val installed = SavePathRegistry.preferInstalledPackage(registered, emulatorPackage)
        val packagedRoot = installed.mapNotNull { SigilSaveHandler.rootFor(it, layout) }
            .let { found -> found.firstOrNull(fal::isDirectory) ?: found.firstOrNull() }
        val candidates = listOfNotNull(chosen) + installed
        val roots = candidates.mapNotNull {
            when {
                OpenSavesFolder.appliesTo(layout) -> OpenSavesFolder.rootOf(it, fal::isDirectory)
                layout in SigilSaveHandler.CONFIGURED_FOLDER_ROOT_LAYOUTS -> EmulatorSaveRoot(it.trimEnd('/'))
                else -> (SigilSaveHandler.rootFor(it, layout) ?: SigilSaveHandler.rootAbove(it, layout, fal::isDirectory))
                    ?.let { path -> EmulatorSaveRoot(path) }
                    ?: it.takeIf { path -> path == reported }
                        ?.let { path -> SigilSaveHandler.renamedAnchorRoot(path, layout, packaged) }
                        ?.copy(packagedRoot = packagedRoot)
            }
        }.distinct()
        if (roots.isEmpty()) {
            Logger.warn(TAG, "[SaveSync] SIGIL | no root for layout=$layout in ${candidates.firstOrNull()}")
        }
        return roots.firstOrNull()?.takeIf { it.open }
            ?: roots.firstOrNull { fal.isDirectory(it.path) }
            ?: roots.firstOrNull()
    }

    private companion object {
        const val TAG = "EmulatorSaveRoots"
    }
}
