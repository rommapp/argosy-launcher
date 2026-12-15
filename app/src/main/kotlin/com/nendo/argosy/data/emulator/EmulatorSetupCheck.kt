package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.domain.model.EmulatorSetupQuestion
import java.io.File

/**
 * A setup step an emulator needs before Argosy can sync its saves, found missing for one game.
 * [folder] is the game folder the step concerns.
 */
data class MissingEmulatorSetup(val question: EmulatorSetupQuestion, val folder: String)

object EmulatorSetupCheck {

    private const val SUPER_ZSNES_GAME_DATA_SUFFIX = ".data.szsnes"

    /**
     * The setup [emulatorId] still needs for the game at [romPath], or null when it needs none or
     * Argosy cannot tell. Super ZSNES opens games and writes their saves only inside a folder the
     * player picked in it, and it leaves a game data folder beside the first game it opens there.
     */
    fun missing(emulatorId: String?, romPath: String?, fal: FileAccessLayer): MissingEmulatorSetup? {
        if (emulatorId != EmulatorRegistry.SUPER_ZSNES_ID || romPath == null) return null
        val folder = File(romPath).parent ?: return null
        val entries = fal.listFiles(folder) ?: return null
        if (entries.any { it.isDirectory && it.name.endsWith(SUPER_ZSNES_GAME_DATA_SUFFIX) }) return null
        return MissingEmulatorSetup(EmulatorSetupQuestion.PICK_GAME_FOLDER, folder)
    }
}
