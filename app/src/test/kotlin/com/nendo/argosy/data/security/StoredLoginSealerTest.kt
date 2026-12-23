package com.nendo.argosy.data.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.nendo.argosy.data.local.dao.RomMAccountDao
import com.nendo.argosy.data.local.dao.SteamAccountDao
import com.nendo.argosy.data.local.dao.StoredColumn
import com.nendo.argosy.data.local.entity.RomMAccountEntity
import com.nendo.argosy.data.preferences.AccountPreferenceStoreRegistry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

class StoredLoginSealerTest {

    private val cipher = FakeSecretCipher()
    private val vault = SecretVault(cipher)
    private val preferences = mockk<DataStore<Preferences>>(relaxed = true)
    private val accountStores = mockk<AccountPreferenceStoreRegistry>(relaxed = true)
    private val rommAccounts = mockk<RomMAccountDao>(relaxed = true)
    private val steamAccounts = mockk<SteamAccountDao>(relaxed = true)
    private val sealer = StoredLoginSealer(preferences, accountStores, rommAccounts, steamAccounts, vault)

    private fun account(userId: Long) = RomMAccountEntity(
        rommUserId = userId,
        username = "player",
        baseUrl = "https://romm.example",
        token = StoredSecret("token"),
        lastLoginAt = Instant.EPOCH,
        createdAt = Instant.EPOCH
    )

    private fun signedInAs(userId: Long?) {
        val prefs = if (userId == null) preferencesOf() else preferencesOf(longPreferencesKey("romm_user_id") to userId)
        every { preferences.data } returns flowOf(prefs)
    }

    @Test
    fun `only rows still in plain text are replaced`() = runTest {
        signedInAs(7L)
        val sealed = vault.seal("done")
        coEvery { rommAccounts.storedTokens() } returns listOf(StoredColumn(1, "plain"), StoredColumn(2, sealed))
        coEvery { steamAccounts.storedRefreshTokens() } returns listOf(StoredColumn(3, "refresh"))

        sealer.run()

        coVerify(exactly = 1) { rommAccounts.replaceStoredToken(1, "plain", match { vault.open(it) == "plain" && it != "plain" }) }
        coVerify(exactly = 0) { rommAccounts.replaceStoredToken(2, any(), any()) }
        coVerify(exactly = 1) { steamAccounts.replaceStoredRefreshToken(3, "refresh", match { vault.isSealed(it) }) }
    }

    @Test
    fun `other accounts are sealed after the active one`() = runTest {
        signedInAs(7L)
        coEvery { rommAccounts.getAll() } returns listOf(account(9L), account(7L))

        sealer.run()

        coVerify(exactly = 1) { preferences.updateData(any()) }
        coVerify(exactly = 1) { accountStores.storeFor(9L) }
        coVerify(exactly = 0) { accountStores.storeFor(7L) }
    }

    @Test
    fun `signed out, no account file is opened`() = runTest {
        signedInAs(null)
        coEvery { rommAccounts.getAll() } returns listOf(account(9L))

        sealer.run()

        coVerify(exactly = 0) { accountStores.storeFor(any()) }
    }

    @Test
    fun `a device without a key changes nothing`() = runTest {
        cipher.hasKey = false

        sealer.run()

        coVerify(exactly = 0) { preferences.updateData(any()) }
        coVerify(exactly = 0) { rommAccounts.storedTokens() }
    }

    @Test
    fun `settings that can't be written don't stop the account rows`() = runTest {
        coEvery { preferences.updateData(any()) } throws java.io.IOException("disk full")
        coEvery { rommAccounts.storedTokens() } returns listOf(StoredColumn(1, "plain"))

        sealer.run()

        coVerify(exactly = 1) { rommAccounts.replaceStoredToken(1, "plain", any()) }
    }
}
