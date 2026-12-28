package com.nendo.argosy.data.social.milestones

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nendo.argosy.data.preferences.MilestonePreferencesRepository
import com.nendo.argosy.data.quaypass.ClientFingerprint
import com.nendo.argosy.data.social.ArgosSocialService
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class MilestoneRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.Default)
    private val userId = MutableStateFlow<String?>("me")
    private val sent = CopyOnWriteArrayList<JSONObject>()
    private val service = ArgosSocialService(
        mockk<Application>(relaxed = true),
        mockk<ClientFingerprint> { every { apkSigningCertHash } returns "" }
    )
    private lateinit var preferences: MilestonePreferencesRepository
    private lateinit var repository: MilestoneRepository

    private val ownList = list(count = "1", pinned = """["finished"]""")
    private val friendList = list(count = "null", pinned = "[]")
    private val step = MilestoneStepKey("finished", 1)

    @Volatile
    private var answer: (type: String, payload: JSONObject) -> String? = { _, _ -> ownList }

    private fun list(count: String, pinned: String) = """{"type":"milestones","payload":{"milestones":[
        {"key":"finished","name":"Roll Credits","purpose":"p","unit":"games","count":$count,
        "steps":[{"step":1,"amount":1,"reached":true,"new":true}]}],"pinned":$pinned,"recent":["finished"],"max_pins":4}}"""

    private fun unknown(type: String) =
        """{"type":"error","payload":{"code":"unknown_type","message":"Unknown message type: $type"}}"""

    @Before
    fun setUp() {
        service.carryThrough { text ->
            val message = JSONObject(text)
            sent += message
            answer(message.getString("type"), message.optJSONObject("payload") ?: JSONObject())?.let(service::onCarried)
        }
        preferences = MilestonePreferencesRepository(
            PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "milestones.preferences_pb") }
        )
        repository = MilestoneRepository(service, preferences, userId, scope, answerTimeoutMs = 400L) { 1_000L }
        repository.start()
    }

    @After
    fun tearDown() = scope.cancel()

    private suspend fun ownWhere(condition: (OwnMilestones?) -> Boolean): OwnMilestones? =
        withTimeout(WAIT_MS) { repository.own.first(condition) }

    private suspend fun connected(): OwnMilestones {
        service.onCarrierConnected(true)
        return checkNotNull(ownWhere { it?.isLive == true })
    }

    @Test
    fun `the list is asked for on connecting and kept for the next time offline`() = runBlocking {
        val own = connected()
        assertEquals(1_000L, own.updatedAtMillis)

        service.onCarrierConnected(false)

        assertEquals(own.list, ownWhere { it?.isLive == false }?.list)
        withTimeout(WAIT_MS) { while (preferences.storedList("me")?.list != own.list) delay(5) }
        assertNull(preferences.storedList("somebody else"))
    }

    @Test
    fun `a server that doesn't know milestones leaves nothing, not even the stored copy`() = runBlocking {
        connected()

        answer = { type, _ -> unknown(type) }
        assertNull(repository.refreshOwn())

        assertNull(repository.own.value)
        assertNull(preferences.storedList("me"))
    }

    @Test
    fun `an unknown-type error about another question changes nothing`() = runBlocking {
        connected()

        answer = { _, _ -> unknown("get_songs") }
        assertNull(repository.refreshOwn())

        assertNotNull(repository.own.value)
    }

    @Test
    fun `a server that never answers is given up on and the next question still works`() = runBlocking {
        answer = { _, _ -> null }
        service.onCarrierConnected(true)
        assertNull(repository.refreshOwn())
        assertNull(repository.own.value)

        answer = { _, _ -> ownList }
        assertNotNull(repository.refreshOwn())
        assertEquals(true, repository.own.value?.isLive)
    }

    @Test
    fun `only what the server marked for this call comes back from marking`() = runBlocking {
        connected()

        answer = { _, _ -> """{"type":"milestones_seen","payload":{"milestones":[]}}""" }
        assertEquals(emptyList<MilestoneStepKey>(), repository.markSeen(listOf(step)))
        assertFalse(checkNotNull(repository.own.value).list.milestones.single().isNew)
    }

    @Test
    fun `marking without a connection says so and leaves them new`() = runBlocking {
        connected()
        service.onCarrierConnected(false)
        ownWhere { it?.isLive == false }

        assertNull(repository.markSeen(listOf(step)))
        repository.reportSeen(listOf(step))
        delay(50)

        assertTrue(checkNotNull(repository.own.value).list.milestones.single().isNew)
        assertEquals(0, sent.count { it.getString("type") == "mark_milestones_seen" })
    }

    private suspend fun awaitSent(type: String, count: Int) = withTimeout(WAIT_MS) {
        while (sent.count { it.getString("type") == type } < count) delay(5)
    }

    @Test
    fun `steps seen while the connection was gone are sent once it is back`() = runBlocking {
        connected()
        service.onCarrierConnected(false)
        ownWhere { it?.isLive == false }
        repository.reportSeen(listOf(step))
        delay(100)

        answer = { type, payload -> if (type == "mark_milestones_seen") """{"type":"milestones_seen","payload":$payload}""" else ownList }
        service.onCarrierConnected(true)

        awaitSent("mark_milestones_seen", 1)
        ownWhere { it?.isLive == true }
        service.onCarrierConnected(false)
        ownWhere { it?.isLive == false }
        service.onCarrierConnected(true)
        ownWhere { it?.isLive == true }
        assertEquals(1, sent.count { it.getString("type") == "mark_milestones_seen" })
    }

    @Test
    fun `pins survive a connection that drops while they are sent`() = runBlocking {
        connected()
        answer = { type, _ ->
            if (type == "set_milestone_pins") service.onCarrierConnected(false)
            null
        }

        assertTrue(repository.setPins(emptyList()))
        assertEquals(emptyList<String>(), repository.own.value?.list?.pinned)

        answer = { type, payload -> if (type == "set_milestone_pins") """{"type":"milestone_pins_set","payload":$payload}""" else ownList }
        service.onCarrierConnected(true)
        awaitSent("set_milestone_pins", 2)
        assertEquals("[]", sent.last { it.getString("type") == "set_milestone_pins" }.getJSONObject("payload").getJSONArray("pinned").toString())
    }

    @Test
    fun `pins show at once and go back when the server doesn't take them`() = runBlocking {
        connected()

        answer = { _, _ -> null }
        val saving = async(Dispatchers.Default) { repository.setPins(emptyList()) }
        ownWhere { it?.list?.pinned?.isEmpty() == true }
        assertFalse(saving.await())
        assertEquals(listOf("finished"), repository.own.value?.list?.pinned)

        answer = { _, payload -> """{"type":"milestone_pins_set","payload":$payload}""" }
        assertTrue(repository.setPins(emptyList()))
        assertEquals(emptyList<String>(), repository.own.value?.list?.pinned)
    }

    @Test
    fun `pins changed on another device show up`() = runBlocking {
        connected()

        service.onCarried("""{"type":"milestone_pins_changed","payload":{"pinned":[]}}""")

        assertNotNull(ownWhere { it?.list?.pinned?.isEmpty() == true })
    }

    @Test
    fun `odd milestone messages change nothing and the next good one works`() = runBlocking {
        val own = connected()

        listOf(
            """{"type":"milestones"}""",
            """{"type":"milestones","payload":[]}""",
            """{"type":"milestones","payload":{"milestones":"all"}}""",
            """{"type":"milestones_reached","payload":{"milestones":[{"key":5}]}}""",
            """{"type":"milestone_pins_changed","payload":{"pinned":"finished"}}""",
            """{"type":"milestones_seen","payload":{}}"""
        ).forEach(service::onCarried)
        delay(100)
        assertEquals(own, repository.own.value)

        service.onCarried("""{"type":"milestone_pins_changed","payload":{"pinned":[],"color":"red"},"trace":7}""")
        assertNotNull(ownWhere { it?.list?.pinned?.isEmpty() == true })
        assertTrue(service.isConnected())
    }

    @Test
    fun `a friend's list never becomes the player's`() = runBlocking {
        val own = connected()

        answer = { _, _ -> friendList }
        repository.requestFriend("friend")

        assertEquals(own, repository.own.value)
        assertEquals(setOf("friend"), repository.friends.value.keys)
        assertNull(repository.refreshOwn())
        assertEquals(own, repository.own.value)
    }

    @Test
    fun `another account starts with nothing of the first one`() = runBlocking {
        connected()
        answer = { _, _ -> friendList }
        repository.requestFriend("friend")
        answer = { _, _ -> null }

        userId.value = "other"

        ownWhere { it == null }
        withTimeout(WAIT_MS) { repository.friends.first { it.isEmpty() } }
        Unit
    }

    @Test
    fun `nobody signed in asks for nothing`() = runBlocking {
        userId.value = null

        service.onCarrierConnected(true)
        delay(100)

        assertEquals(0, sent.count { it.getString("type") == "get_milestones" })
        assertNull(repository.own.value)
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
