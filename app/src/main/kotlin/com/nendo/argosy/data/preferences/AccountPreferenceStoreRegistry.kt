package com.nendo.argosy.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns one preferences file per RomM account and hands out its [DataStore].
 *
 * A `preferencesDataStore` delegate is one instance per file and a second instance over the same
 * file throws, so every account store is created exactly once here and cached for the life of the
 * process. Files are named by RomM user id, which is the account key everywhere else.
 *
 * The first account to ask for a store inherits the per-account values that the pre-multi-account
 * device wrote into `settings`, so an upgrading install keeps its RA login, its sync watermarks
 * and its social link. That adoption happens once for one account; the
 * device-global store records which. A later account starts empty when another account was signed
 * in, and with the device's look and notification choices when none was.
 */
class AccountPreferenceStoreRegistry(
    private val globalStore: DataStore<Preferences>,
    private val openStore: (Long) -> DataStore<Preferences>
) {
    constructor(context: Context, globalStore: DataStore<Preferences>, scope: CoroutineScope) : this(
        globalStore,
        { rommUserId ->
            SecretPreferencesStore(
                multiProcessPreferencesStore(
                    file = context.preferencesDataStoreFile("account_$rommUserId"),
                    scope = scope
                )
            )
        }
    )

    private val mutex = Mutex()
    private val stores = mutableMapOf<Long, DataStore<Preferences>>()

    suspend fun storeFor(rommUserId: Long): DataStore<Preferences> = mutex.withLock {
        val cached = stores[rommUserId]
        if (cached != null) {
            cached
        } else {
            val store = openStore(rommUserId)
            adoptLegacyValues(rommUserId, store)
            stores[rommUserId] = store
            store
        }
    }

    /**
     * Empties a removed account's store. The instance is kept so the file is never opened twice.
     */
    suspend fun clearFor(rommUserId: Long) {
        storeFor(rommUserId).edit { it.clear() }
    }

    /**
     * Gives an account with nothing stored the look and notification choices in [device], the
     * settings in use while no account was signed in. Logins and sync state stay behind.
     */
    suspend fun carryDeviceChoices(rommUserId: Long, device: Preferences) {
        if (globalStore.data.first()[ADOPTED_BY] == null) return
        storeFor(rommUserId).updateData { current ->
            if (current.asMap().isNotEmpty()) return@updateData current
            val carried = current.toMutablePreferences()
            device.asMap().forEach { (key, value) ->
                if (AccountScopedPreferenceKeys.isDeviceChoice(key)) carried.putScoped(key, value)
            }
            carried.toPreferences()
        }
    }

    private suspend fun adoptLegacyValues(rommUserId: Long, store: DataStore<Preferences>) {
        val global = globalStore.data.first()
        if (global[ADOPTED_BY] != null) return
        store.updateData { current ->
            val merged = current.toMutablePreferences()
            global.asMap().forEach { (key, value) ->
                if (AccountScopedPreferenceKeys.isPerAccount(key) && !merged.containsScoped(key)) {
                    merged.putScoped(key, value)
                }
            }
            merged.toPreferences()
        }
        globalStore.edit { it[ADOPTED_BY] = rommUserId }
    }

    companion object {
        private val ADOPTED_BY = longPreferencesKey("per_account_prefs_adopted_by")
    }
}
