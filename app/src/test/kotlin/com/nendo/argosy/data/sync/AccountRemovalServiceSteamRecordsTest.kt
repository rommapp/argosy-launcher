package com.nendo.argosy.data.sync

import android.content.Context
import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.RomMAccountEntity
import com.nendo.argosy.data.remote.romm.inlineTransactionDatabase
import com.nendo.argosy.data.repository.RomMAccountRepository
import com.nendo.argosy.data.security.StoredSecret
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory

class AccountRemovalServiceSteamRecordsTest {

    private lateinit var tempDir: File
    private val steamGameDao = mockk<RommSteamGameDao>(relaxed = true)
    private val database = inlineTransactionDatabase().also { db ->
        every { db.rommSteamGameDao() } returns steamGameDao
        coEvery { db.saveOwnershipDao().getByOwner(any()) } returns emptyList()
        coEvery { db.stateOwnershipDao().getByOwner(any()) } returns emptyList()
        coEvery { db.musicDownloadDao().serversOwnedBy(any()) } returns emptyList()
    }
    private val rommAccountRepository = mockk<RomMAccountRepository>(relaxed = true).also { repo ->
        coEvery { repo.accounts() } returns listOf(account(id = 1L, userId = OWNER), account(id = 2L, userId = OTHER_OWNER))
    }

    @Before
    fun setUp() {
        tempDir = createTempDirectory("account_removal").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun account(id: Long, userId: Long) = RomMAccountEntity(
        id = id,
        rommUserId = userId,
        username = "user$userId",
        baseUrl = "https://romm.example",
        token = StoredSecret("token"),
        isActive = id == 2L,
        lastLoginAt = Instant.EPOCH,
        createdAt = Instant.EPOCH
    )

    private fun service() = AccountRemovalService(
        context = mockk<Context>(relaxed = true).also { every { it.filesDir } returns tempDir },
        database = database,
        markerStore = mockk(relaxed = true),
        artifactService = mockk(relaxed = true),
        stateService = mockk(relaxed = true),
        rommAccountRepository = rommAccountRepository,
        preferenceStores = mockk(relaxed = true),
        quayPassKeystore = mockk(relaxed = true),
        downloadManager = dagger.Lazy { mockk(relaxed = true) },
        localHistoryRepair = mockk(relaxed = true),
        syncPreferencesRepository = mockk(relaxed = true)
    )

    @Test
    fun `removing an account deletes its steam records and leaves the other account's`() = runTest {
        val result = service().remove(accountId = 1L, unflushed = UnflushedQueuePolicy.DISCARD)

        assertTrue(result is AccountRemovalResult.Removed)
        coVerify(exactly = 1) { steamGameDao.deleteByOwner(OWNER) }
        coVerify(exactly = 0) { steamGameDao.deleteByOwner(OTHER_OWNER) }
    }

    private companion object {
        const val OWNER = 5L
        const val OTHER_OWNER = 6L
    }
}
