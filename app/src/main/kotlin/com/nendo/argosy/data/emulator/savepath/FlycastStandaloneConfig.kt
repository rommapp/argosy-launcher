package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.storage.FileAccessLayer
import java.io.File

/**
 * The VMU settings standalone Flycast reads from `emu.cfg`, which sits beside its `data` folder.
 * [vmuDir] is the folder the VMUs live in, or null when `Dreamcast.VMUPath` names a location
 * that has no file path.
 */
data class FlycastStandaloneConfig(val perGameVmu: Boolean, val vmuDir: String?) {

    val sigilOptions: Map<String, String>
        get() = mapOf(PER_GAME_VMU to if (perGameVmu) "yes" else "no")

    companion object {
        const val PER_GAME_VMU = "PerGameVmu"
        private const val VMU_PATH = "Dreamcast.VMUPath"
        private const val SECTION = "config"
        private const val CONFIG_NAME = "emu.cfg"
        private val TRUE_VALUES = setOf("yes", "true", "on", "1")

        fun read(dataDir: String, fal: FileAccessLayer): FlycastStandaloneConfig {
            val dir = dataDir.trimEnd('/')
            val configPath = "${File(dir).parent}/$CONFIG_NAME"
            val text = fal.getInputStream(configPath)?.use { it.bufferedReader().readText() }.orEmpty()
            return parse(text, dir)
        }

        /**
         * The settings in [text], an `emu.cfg`, read the way Flycast's IniFile reads them: an
         * absent `PerGameVmu` is on, and an empty `Dreamcast.VMUPath` leaves the VMUs in [dataDir].
         */
        fun parse(text: String, dataDir: String): FlycastStandaloneConfig {
            val entries = IniSections.entries(text, SECTION)
            val perGame = entries[PER_GAME_VMU]?.let { it.lowercase() in TRUE_VALUES } ?: true
            val vmuPath = entries[VMU_PATH].orEmpty()
            val vmuDir = if (vmuPath.isEmpty()) dataDir else ExternalStorageUri.pathOf(vmuPath)
            return FlycastStandaloneConfig(perGame, vmuDir?.trimEnd('/'))
        }
    }
}
