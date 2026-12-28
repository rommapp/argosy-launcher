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
 * Owns one preferences file per RomM user id and opens each once per process. The first account
 * takes over every per-account value stored in `settings`. A later one starts empty beside another
 * account, and with the device's look and notification choices when nobody was signed in.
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
