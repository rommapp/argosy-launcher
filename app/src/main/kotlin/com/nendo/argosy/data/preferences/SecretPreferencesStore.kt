package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.security.SecretVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Keeps the logins in [KEYS] sealed in [stored] while every reader and writer sees them plain.
 * A login that can't be opened reads as missing, and stays stored until something replaces it.
 */
class SecretPreferencesStore(
    private val stored: DataStore<Preferences>,
    private val vault: SecretVault = SecretVault.device
) : DataStore<Preferences> {

    override val data: Flow<Preferences> = stored.data.map { prefs ->
        if (KEYS.all { key -> prefs[key]?.let(vault::opensAtOnce) != false }) {
            opened(prefs)
        } else {
            withContext(Dispatchers.IO) { opened(prefs) }
        }
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        withContext(Dispatchers.IO) {
            opened(
                stored.updateData { current ->
                    val before = opened(current)
                    sealed(current, before, transform(before))
                }
            )
        }

    private fun opened(prefs: Preferences): Preferences {
        if (KEYS.none { prefs[it]?.let(vault::isSealed) == true }) return prefs
        val plain = prefs.toMutablePreferences()
        KEYS.forEach { key ->
            val value = prefs[key]?.let(vault::open)
            if (value == null) plain.remove(key) else plain[key] = value
        }
        return plain.toPreferences()
    }

    private fun sealed(current: Preferences, before: Preferences, after: Preferences): Preferences {
        val next = after.toMutablePreferences()
        KEYS.forEach { key ->
            val kept = current[key]
            val value = after[key]
            val unreadable = kept?.takeIf { before[key] == null }
            when {
                value == null -> if (unreadable != null && after.asMap().isNotEmpty()) next[key] = unreadable
                value == before[key] && kept != null && vault.isSealed(kept) -> next[key] = kept
                else -> next[key] = vault.seal(value)
            }
        }
        return next.toPreferences()
    }

    companion object {
        val KEYS: List<Preferences.Key<String>> = listOf(
            "romm_token",
            "ra_token",
            "ra_web_api_key",
            "social_session_token",
            "social_test_session_token",
            "jellyfin_access_token",
            "navidrome_password",
            "audiobookshelf_server_tokens",
            "audiobookshelf_access_token",
            "audiobookshelf_refresh_token",
            "igdb_client_secret"
        ).map(::stringPreferencesKey)
    }
}
