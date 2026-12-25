package com.nendo.argosy.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SocialProfileFromServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun TestScope.repository(): SyncPreferencesRepository {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val file = tempFolder.newFile("settings.preferences_pb")
        return SyncPreferencesRepository(PreferenceDataStoreFactory.create(scope = scope) { file })
    }

    private suspend fun SyncPreferencesRepository.signIn(id: String) = setSocialCredentials("token", id, id, id, null)

    private suspend fun SyncPreferencesRepository.now() = preferences.first()

    @Test
    fun `a fresh device takes the account's avatar, and its removal`() = runTest {
        val repo = repository()
        repo.signIn("ana")

        repo.setSocialAvatarFromServer("web")
        assertEquals("web", repo.now().socialAvatarDoodle)
        assertTrue(repo.now().socialAvatarUseDoodle)

        repo.setSocialAvatarFromServer(null)
        assertFalse(repo.now().socialAvatarUseDoodle)
        assertFalse(repo.now().quayPassAvatarSyncPending)
    }

    @Test
    fun `an avatar from the server never replaces one still waiting to be sent`() = runTest {
        val repo = repository()
        repo.signIn("ana")
        repo.setSocialAvatarDoodle("mine")

        repo.setSocialAvatarFromServer("web")
        repo.setSocialAvatarFromServer(null)

        assertEquals("mine", repo.now().socialAvatarDoodle)
        assertTrue(repo.now().socialAvatarUseDoodle)
        assertTrue(repo.now().quayPassAvatarSyncPending)

        repo.setSocialAvatarFromServer("mine")
        assertFalse(repo.now().quayPassAvatarSyncPending)
    }

    @Test
    fun `a drawing the server never had is sent, unless it was removed elsewhere`() = runTest {
        val repo = repository()
        repo.signIn("ana")
        repo.setSocialAvatarDoodle("mine")
        repo.setQuayPassAvatarSyncPending(false)

        repo.setSocialAvatarFromServer(null)
        assertTrue(repo.now().socialAvatarUseDoodle)
        assertTrue(repo.now().quayPassAvatarSyncPending)

        repo.setQuayPassAvatarSyncPending(false)
        repo.setSocialAvatarFromServer(null, wasRemoved = true)
        assertFalse(repo.now().socialAvatarUseDoodle)
        assertFalse(repo.now().quayPassAvatarSyncPending)
    }

    @Test
    fun `an avatar switched off here that the server still shows stays off`() = runTest {
        val repo = repository()
        repo.signIn("ana")
        repo.setSocialAvatarDoodle("mine")
        repo.setSocialAvatarUseDoodle(false)
        repo.setQuayPassAvatarSyncPending(false)

        repo.setSocialAvatarFromServer("mine")

        assertFalse(repo.now().socialAvatarUseDoodle)
        assertTrue(repo.now().quayPassAvatarSyncPending)
    }

    @Test
    fun `one account's drawing and greeting are never sent for the next account`() = runTest {
        val repo = repository()
        repo.signIn("ana")
        repo.setSocialAvatarDoodle("ana's")
        repo.setQuayPassGreeting("ana's")
        repo.clearSocialCredentials()
        repo.signIn("ben")

        repo.setSocialAvatarFromServer(null)
        repo.setQuayPassGreetingFromServer("")

        assertFalse(repo.now().quayPassAvatarSyncPending)
        assertFalse(repo.now().quayPassMessageSyncPending)
        assertFalse(repo.now().socialAvatarUseDoodle)
        assertNull(repo.now().quayPassGreeting)
    }

    @Test
    fun `a greeting the server never had is sent, and a later removal is taken`() = runTest {
        val repo = repository()
        repo.signIn("ana")
        repo.setQuayPassGreeting("Hi")
        repo.setQuayPassMessageSyncPending(false)

        repo.setQuayPassGreetingFromServer("")
        assertEquals("Hi", repo.now().quayPassGreeting)
        assertTrue(repo.now().quayPassMessageSyncPending)

        repo.setQuayPassGreetingFromServer("Hi")
        assertFalse(repo.now().quayPassMessageSyncPending)
        repo.setQuayPassGreetingFromServer("")
        assertNull(repo.now().quayPassGreeting)
    }
}
