package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import java.time.Instant

fun noSessionInPlay(): SessionPreferencesRepository = sessionInPlay(null)

fun sessionInPlay(gameId: Long?): SessionPreferencesRepository = mockk {
    every { activeSessionFlow } returns flowOf(
        gameId?.let { PersistedSession(gameId = it, emulatorPackage = "argosy.builtin.libretro", startTime = Instant.EPOCH, coreName = null, isHardcore = false) }
    )
}
