package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.data.local.entity.CoreVersionEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CoreVersionRepositoryTest {

    private val outdated = CoreVersionEntity(
        coreId = "snes9x",
        installedVersion = "2026-01-01",
        latestVersion = "2026-02-01",
        updateAvailable = true
    )

    private fun repository(enabled: Flow<Boolean>): CoreVersionRepository {
        val dao = mockk<CoreVersionDao>()
        every { dao.observeWithUpdatesAvailable() } returns flowOf(listOf(outdated))
        val prefs = mockk<BuiltinEmulatorPreferencesRepository>()
        every { prefs.isBuiltinLibretroEnabled() } returns enabled
        return CoreVersionRepository(dao, prefs)
    }

    @Test
    fun `an outdated core counts while the built-in emulator is on`() = runBlocking {
        assertEquals(1, repository(flowOf(true)).observeUpdateCount().first())
    }

    @Test
    fun `nothing counts while the built-in emulator is off`() = runBlocking {
        assertEquals(listOf(0), repository(flowOf(false)).observeUpdateCount().toList())
    }

    @Test
    fun `the count follows the switch`() = runBlocking {
        val enabled = MutableStateFlow(true)
        val count = repository(enabled).observeUpdateCount()

        assertEquals(1, count.first())
        enabled.value = false
        assertEquals(0, count.first())
        enabled.value = true
        assertEquals(1, count.first())
    }
}
