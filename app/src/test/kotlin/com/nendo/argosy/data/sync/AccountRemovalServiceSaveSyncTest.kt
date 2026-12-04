package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.entity.RomMAccountEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.RomMAccountRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRemovalServiceSaveSyncTest {

    private val rommAccountRepository: RomMAccountRepository = mockk()
    private val syncPreferencesRepository: SyncPreferencesRepository = mockk(relaxed = true)

    private val service = AccountRemovalService(
        context = mockk(relaxed = true),
        database = mockk(relaxed = true),
        markerStore = mockk(relaxed = true),
        artifactService = mockk(relaxed = true),
        stateService = mockk(relaxed = true),
        rommAccountRepository = rommAccountRepository,
        preferenceStores = mockk(relaxed = true),
        quayPassKeystore = mockk(relaxed = true),
        downloadManager = mockk(relaxed = true),
        localHistoryRepair = mockk(relaxed = true),
        syncPreferencesRepository = syncPreferencesRepository
    )

    @Test
    fun `save sync turns off when no account remains`() = runTest {
        coEvery { rommAccountRepository.accounts() } returns emptyList()

        assertTrue(service.turnOffSaveSyncWithoutAccounts())
        coVerify(exactly = 1) { syncPreferencesRepository.setSaveSyncEnabled(false) }
    }

    @Test
    fun `save sync stays as it is while an account remains`() = runTest {
        coEvery { rommAccountRepository.accounts() } returns listOf(mockk<RomMAccountEntity>())

        assertFalse(service.turnOffSaveSyncWithoutAccounts())
        coVerify(exactly = 0) { syncPreferencesRepository.setSaveSyncEnabled(any()) }
    }
}
