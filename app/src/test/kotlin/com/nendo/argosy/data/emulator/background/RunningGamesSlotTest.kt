package com.nendo.argosy.data.emulator.background

import android.os.Messenger
import com.nendo.argosy.libretro.slot.LiveSlot
import com.nendo.argosy.libretro.slot.SlotRegistry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test

class RunningGamesSlotTest {

    @Test
    fun `the list is read again as soon as a built-in game closes`() = runBlocking {
        val registry = SlotRegistry()
        val slot = LiveSlot(
            slotIndex = 1,
            pid = 10,
            taskId = 20,
            gameId = 7L,
            variantFileId = null,
            platformSlug = "snes",
            startedAtMillis = 0L,
            hardcore = false
        )
        registry.put(slot, mockk<Messenger>())
        val background = mockk<BackgroundGames> {
            every { recorded } returns MutableSharedFlow()
            every { stopped } returns MutableSharedFlow()
            coEvery { refresh() } returns emptyList()
        }
        RunningGames(
            backgroundGames = background,
            playStatsRepository = mockk(),
            slotRegistry = registry,
            taskSnapshots = mockk { coEvery { fetch(any()) } returns emptyMap() },
            gameDao = mockk(),
            gameArtDao = mockk(),
            notificationManager = mockk(),
            copy = mockk()
        ).start()
        Thread.sleep(SETTLE_MS)
        coVerify(exactly = 0) { background.refresh() }

        registry.remove(slot.slotIndex)

        coVerify(timeout = TIMEOUT_MS) { background.refresh() }
    }

    private companion object {
        const val SETTLE_MS = 300L
        const val TIMEOUT_MS = 3_000L
    }
}
