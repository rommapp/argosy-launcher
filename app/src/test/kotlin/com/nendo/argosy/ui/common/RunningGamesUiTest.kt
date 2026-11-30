package com.nendo.argosy.ui.common

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.background.BackgroundGame
import com.nendo.argosy.data.emulator.background.RunningApp
import com.nendo.argosy.data.emulator.background.RunningGamesSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class RunningGamesUiTest {

    private fun app(taskId: Int, packageName: String, gameId: Long, slotIndex: Int?) = RunningApp(
        taskId = taskId,
        packageName = packageName,
        displayId = 0,
        rssKb = null,
        game = BackgroundGame(
            emulatorPackage = packageName,
            gameId = gameId,
            variantFileId = null,
            pid = 1000 + taskId,
            endedAtMillis = 0L
        ),
        runStartedAtMillis = null,
        hardcore = false,
        slotIndex = slotIndex,
        platformSlug = "snes"
    )

    @Test
    fun `strip units carry the game id for slot units and units outside the pool`() {
        val ui = RunningGamesSnapshot(
            apps = listOf(
                app(taskId = 11, packageName = EmulatorRegistry.BUILTIN_PACKAGE, gameId = 101L, slotIndex = 2),
                app(taskId = 12, packageName = EmulatorRegistry.BUILTIN_PACKAGE, gameId = 102L, slotIndex = 1),
                app(taskId = 13, packageName = EmulatorRegistry.BUILTIN_PACKAGE, gameId = 103L, slotIndex = 0),
                app(taskId = 14, packageName = "org.citra.emu", gameId = 104L, slotIndex = null)
            )
        ).toRunningGamesUi()

        assertEquals(listOf(102L, 101L), ui.slotUnits.map { it.gameId })
        assertEquals(listOf(103L, 104L), ui.outsidePoolUnits.map { it.gameId })
    }
}
