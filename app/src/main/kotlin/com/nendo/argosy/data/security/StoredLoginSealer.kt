package com.nendo.argosy.data.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import com.nendo.argosy.data.local.dao.RomMAccountDao
import com.nendo.argosy.data.local.dao.SteamAccountDao
import com.nendo.argosy.data.preferences.AccountPreferenceStoreRegistry
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "StoredLoginSealer"
private val ACTIVE_ACCOUNT = longPreferencesKey("romm_user_id")

/**
 * Seals the logins an earlier version stored as plain text. Runs on every start of the main
 * process, and a row that changed in the meantime keeps its newer value.
 */
@Singleton
class StoredLoginSealer internal constructor(
    private val preferences: DataStore<Preferences>,
    private val accountStores: AccountPreferenceStoreRegistry,
    private val rommAccountDao: RomMAccountDao,
    private val steamAccountDao: SteamAccountDao,
    private val vault: SecretVault
) {
    @Inject
    constructor(
        preferences: DataStore<Preferences>,
        accountStores: AccountPreferenceStoreRegistry,
        rommAccountDao: RomMAccountDao,
        steamAccountDao: SteamAccountDao
    ) : this(preferences, accountStores, rommAccountDao, steamAccountDao, SecretVault.device)

    suspend fun run() = withContext(Dispatchers.IO) {
        if (!vault.prepare()) return@withContext
        step("settings") { sealPreferences() }
        step("RomM accounts") { sealRomMAccounts() }
        step("Steam accounts") { sealSteamAccounts() }
    }

    private suspend fun step(what: String, work: suspend () -> Unit) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Could not seal the $what: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun sealPreferences() {
        preferences.updateData { it }
        val active = preferences.data.first()[ACTIVE_ACCOUNT] ?: return
        rommAccountDao.getAll()
            .map { it.rommUserId }
            .filter { it != active }
            .forEach { accountStores.storeFor(it).updateData { prefs -> prefs } }
    }

    private suspend fun sealRomMAccounts() {
        rommAccountDao.storedTokens()
            .filterNot { vault.isSealed(it.onDisk) }
            .forEach { rommAccountDao.replaceStoredToken(it.id, it.onDisk, vault.seal(it.onDisk)) }
    }

    private suspend fun sealSteamAccounts() {
        steamAccountDao.storedRefreshTokens()
            .filterNot { vault.isSealed(it.onDisk) }
            .forEach { steamAccountDao.replaceStoredRefreshToken(it.id, it.onDisk, vault.seal(it.onDisk)) }
        steamAccountDao.storedAccessTokens()
            .filterNot { vault.isSealed(it.onDisk) }
            .forEach { steamAccountDao.replaceStoredAccessToken(it.id, it.onDisk, vault.seal(it.onDisk)) }
    }
}
