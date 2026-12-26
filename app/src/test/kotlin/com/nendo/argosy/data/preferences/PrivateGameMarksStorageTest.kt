package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.social.PrivateGameMarks
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PrivateGameMarksStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val marks = PrivateGameMarks(
        igdbIds = setOf(1070),
        steamAppIds = setOf(620L),
        androidPackages = setOf("com.example.game"),
        raGameIds = setOf(228L),
        coversAllIds = true
    )

    private fun TestScope.store(name: String, job: Job = Job()): DataStore<Preferences> {
        val file = File(tempFolder.root, "$name.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job)) {
            file
        }
    }

    private suspend fun SyncPreferencesRepository.stored() = privateGameMarks().first()

    @Test
    fun `marks survive a restart, and so does what the server supports`() = runTest {
        val firstRun = Job()
        SyncPreferencesRepository(store("settings", firstRun)).setPrivateGameMarks(marks)
        firstRun.cancelAndJoin()

        val restarted = SyncPreferencesRepository(store("settings"))
        assertEquals(marks, restarted.stored())

        restarted.setPrivateGameMarks(PrivateGameMarks(coversAllIds = true))
        assertEquals(PrivateGameMarks(coversAllIds = true), restarted.stored())

        restarted.setPrivateGameMarks(PrivateGameMarks(igdbIds = setOf(5)))
        assertEquals(PrivateGameMarks(igdbIds = setOf(5)), restarted.stored())
    }

    @Test
    fun `IGDB marks stored before the update still count`() = runTest {
        val name = "social_hidden_game_ids"
        val storedName = if (BuildConfig.SOCIAL_IS_TEST_SERVER) {
            AccountScopedPreferenceKeys.socialTestServerName(name)
        } else {
            name
        }
        val store = store("settings")
        store.edit { it[stringPreferencesKey(storedName)] = "1070,7" }

        assertEquals(PrivateGameMarks(igdbIds = setOf(1070, 7)), SyncPreferencesRepository(store).stored())
    }

    @Test
    fun `one account's marks never show for another`() = runTest {
        val global = store("settings")
        val accounts = mapOf(1L to store("account_1"), 2L to store("account_2"))
        val registry = mockk<AccountPreferenceStoreRegistry> {
            coEvery { storeFor(any()) } answers { accounts.getValue(firstArg()) }
        }
        val repository = SyncPreferencesRepository(AccountScopedDataStore(global, registry))
        val activeAccount = longPreferencesKey("romm_user_id")

        global.edit { it[activeAccount] = 1L }
        repository.setPrivateGameMarks(marks)
        assertEquals(marks, repository.stored())

        global.edit { it[activeAccount] = 2L }
        assertEquals(PrivateGameMarks(), repository.stored())

        global.edit { it[activeAccount] = 1L }
        assertEquals(marks, repository.stored())
    }
}
