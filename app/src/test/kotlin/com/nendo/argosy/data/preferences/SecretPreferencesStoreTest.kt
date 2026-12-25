package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.security.FakeSecretCipher
import com.nendo.argosy.data.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SecretPreferencesStoreTest {

    private class MemoryStore(initial: Preferences) : DataStore<Preferences> {
        val state = MutableStateFlow(initial)
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private val token = stringPreferencesKey("romm_token")
    private val password = stringPreferencesKey("navidrome_password")
    private val url = stringPreferencesKey("romm_url")
    private val cipher = FakeSecretCipher()

    private fun disk(vararg pairs: Preferences.Pair<*>) = MemoryStore(preferencesOf(*pairs))

    private fun MemoryStore.opened() = SecretPreferencesStore(this, SecretVault(cipher))

    @Test
    fun `logins are sealed on disk and plain to readers`() = runTest {
        val disk = MemoryStore(emptyPreferences())
        val store = disk.opened()
        store.edit {
            it[token] = "abc123"
            it[url] = "https://romm.example"
        }

        assertFalse(disk.state.value[token]!!.contains("abc123"))
        assertEquals("https://romm.example", disk.state.value[url])
        assertEquals("abc123", store.data.first()[token])
        assertEquals("abc123", disk.opened().data.first()[token])
    }

    @Test
    fun `logins are opened and sealed off the caller's thread`() {
        val used = mutableSetOf<Thread>()
        val watched = object : com.nendo.argosy.data.security.SecretCipher by cipher {
            override fun encrypt(plain: String): String? = cipher.encrypt(plain).also { used += Thread.currentThread() }
            override fun decrypt(encrypted: String): String = cipher.decrypt(encrypted).also { used += Thread.currentThread() }
        }
        val disk = disk(token to SecretVault(cipher).seal("abc123"))

        kotlinx.coroutines.runBlocking {
            SecretPreferencesStore(disk, SecretVault(watched)).edit { it[password] = it[token] + "2" }
        }

        assertTrue(used.isNotEmpty())
        assertFalse(Thread.currentThread() in used)
    }

    @Test
    fun `an upgrade keeps the login and seals it`() = runTest {
        val disk = disk(token to "abc123", password to "pw")
        val store = disk.opened()
        assertEquals("abc123", store.data.first()[token])

        store.updateData { it }

        assertTrue(SecretVault(cipher).isSealed(disk.state.value[token]!!))
        assertTrue(SecretVault(cipher).isSealed(disk.state.value[password]!!))
        assertEquals("abc123", disk.opened().data.first()[token])
    }

    @Test
    fun `changing another setting leaves the sealed login as it was`() = runTest {
        val disk = disk(token to SecretVault(cipher).seal("abc123"))
        val before = disk.state.value[token]
        disk.opened().edit { it[url] = "https://romm.example" }

        assertEquals(before, disk.state.value[token])
    }

    @Test
    fun `signing out removes the login`() = runTest {
        val disk = disk(token to SecretVault(cipher).seal("abc123"), url to "u")
        disk.opened().edit { it.remove(token) }

        assertNull(disk.state.value[token])
    }

    @Test
    fun `a login the key can't read survives a write and comes back`() = runTest {
        val disk = disk(token to SecretVault(cipher).seal("abc123"))
        cipher.readable = false
        val store = disk.opened()
        assertNull(store.data.first()[token])
        store.edit { it[url] = "https://romm.example" }

        cipher.readable = true
        assertEquals("abc123", disk.opened().data.first()[token])
    }

    @Test
    fun `signing in again replaces a login the key can't read`() = runTest {
        val disk = disk(token to SecretVault(cipher).seal("abc123"))
        cipher.readable = false
        disk.opened().edit { it[token] = "new" }

        cipher.readable = true
        assertEquals("new", disk.opened().data.first()[token])
    }

    @Test
    fun `clearing a removed account's file leaves nothing behind`() = runTest {
        val disk = disk(token to SecretVault(cipher).seal("abc123"))
        cipher.readable = false
        disk.opened().edit { it.clear() }

        assertTrue(disk.state.value.asMap().isEmpty())
    }

    @Test
    fun `every login the settings store is on the list`() {
        val sources = File("src/main/kotlin/com/nendo/argosy").walkTopDown().filter { it.extension == "kt" }
        val declared = sources
            .flatMap { Regex("""stringPreferencesKey\("([^"]+)"\)""").findAll(it.readText()) }
            .map { it.groupValues[1] }
            .filter { name -> LOGIN_ENDINGS.any(name::endsWith) }
            .toSet()

        assertTrue(declared.isNotEmpty())
        assertEquals(emptySet<String>(), declared - SecretPreferencesStore.KEYS.map { it.name }.toSet())
    }

    private companion object {
        val LOGIN_ENDINGS = listOf("_token", "_password", "_secret", "_api_key")
    }
}
