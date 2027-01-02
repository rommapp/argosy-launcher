package com.nendo.argosy.data.social.milestones

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.preferences.MilestonePreferencesRepository
import com.nendo.argosy.data.preferences.UnsentMilestones
import com.nendo.argosy.data.quaypass.ClientFingerprint
import com.nendo.argosy.data.social.ArgosSocialService
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private var repositoryScope = CoroutineScope(Dispatchers.Default)
    private val userId = MutableStateFlow<String?>("me")
    private val sent = CopyOnWriteArrayList<JSONObject>()
    private val service = ArgosSocialService(
        mockk<Application>(relaxed = true),
        mockk<ClientFingerprint> { every { apkSigningCertHash } returns "" }
    )
    private val writing = Mutex()
    private lateinit var store: DataStore<Preferences>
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
        val disk = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "milestones.preferences_pb") }
        store = object : DataStore<Preferences> by disk {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                writing.withLock { disk.updateData(transform) }
        }
        preferences = MilestonePreferencesRepository(store)
        repository = newRepository()
        repository.start()
    }

    private fun newRepository() =
        MilestoneRepository(service, preferences, userId, repositoryScope, answerTimeoutMs = 400L) { 1_000L }

    @After
    fun tearDown() = runBlocking {
        endRepository()
        scope.coroutineContext.job.cancelAndJoin()
    }

    private suspend fun endRepository() = repositoryScope.coroutineContext.job.cancelAndJoin()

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

    private suspend fun awaitUnsent(condition: (UnsentMilestones) -> Boolean) = withTimeout(WAIT_MS) {
        while (!condition(preferences.unsent("me"))) delay(5)
    }

    private suspend fun restartRepository() {
        endRepository()
        repositoryScope = CoroutineScope(Dispatchers.Default)
        repository = newRepository()
        repository.start()
    }

    private fun answerEverything() {
        answer = { type, payload ->
            when (type) {
                "set_milestone_pins" -> """{"type":"milestone_pins_set","payload":$payload}"""
                "mark_milestones_seen" -> """{"type":"milestones_seen","payload":$payload}"""
                else -> ownList
            }
        }
    }

    private fun pinsSent() = sent.filter { it.getString("type") == "set_milestone_pins" }
        .map { it.getJSONObject("payload").getJSONArray("pinned").toString() }

    private suspend fun unpinWhileLosingTheConnection() {
        connected()
        answer = { type, _ ->
            if (type == "set_milestone_pins") service.onCarrierConnected(false)
            null
        }
        repository.changePins(emptyList())
        awaitSent("set_milestone_pins", 1)
        ownWhere { it?.isLive == false }
        assertEquals(emptyList<String>(), repository.own.value?.list?.pinned)
        sent.clear()
        answerEverything()
    }

    private fun changePinsElsewhere() {
        val changed = list(count = "1", pinned = """["weeks"]""")
        answer = { type, _ -> changed.takeIf { type == "get_milestones" } }
    }

    private suspend fun assertPinsFromElsewhereStay() {
        delay(100)
        assertEquals(emptyList<String>(), pinsSent())
        assertEquals(listOf("weeks"), repository.own.value?.list?.pinned)
        assertEquals(UnsentMilestones(), preferences.unsent("me"))
    }

    @Test
    fun `pins the server never got are sent when its own are still the same`() = runBlocking {
        unpinWhileLosingTheConnection()

        service.onCarrierConnected(true)

        awaitSent("set_milestone_pins", 1)
        assertEquals(listOf("[]"), pinsSent())
        awaitUnsent { it.pins == null }
        assertEquals("get_milestones", sent.first().getString("type"))
    }

    @Test
    fun `pins changed elsewhere meanwhile win over the ones never sent, without a word`() = runBlocking {
        unpinWhileLosingTheConnection()
        val refused = async(start = CoroutineStart.UNDISPATCHED) { repository.pinsRefused.first() }
        changePinsElsewhere()

        connected()

        assertPinsFromElsewhereStay()
        assertFalse(refused.isCompleted)
        refused.cancel()
    }

    @Test
    fun `a change still being stored when the connection comes back waits for the server's own pins`() = runBlocking {
        connected()
        withTimeout(WAIT_MS) { while (preferences.storedList("me") == null) delay(5) }
        writing.lock()
        repository.changePins(emptyList())
        service.onCarrierConnected(false)
        ownWhere { it?.isLive == false }
        sent.clear()
        answer = { _, _ -> null }
        service.onCarrierConnected(true)
        awaitSent("get_milestones", 1)

        writing.unlock()
        delay(100)
        service.onCarried(list(count = "1", pinned = """["weeks"]"""))

        ownWhere { it?.isLive == true }
        assertPinsFromElsewhereStay()
    }

    @Test
    fun `pins changed elsewhere while ours are on their way win, without a word`() = runBlocking {
        connected()
        val refused = async(start = CoroutineStart.UNDISPATCHED) { repository.pinsRefused.first() }
        answer = { type, _ ->
            """{"type":"milestone_pins_changed","payload":{"pinned":["weeks"]}}""".takeIf { type == "set_milestone_pins" }
        }

        repository.changePins(emptyList())
        awaitSent("set_milestone_pins", 1)
        ownWhere { it?.list?.pinned == listOf("weeks") }
        delay(600)

        assertEquals(listOf("weeks"), repository.own.value?.list?.pinned)
        assertEquals(UnsentMilestones(), preferences.unsent("me"))
        assertFalse(refused.isCompleted)
        refused.cancel()
    }

    @Test
    fun `pins and seen steps the server never got are sent after the app was closed`() = runBlocking {
        unpinWhileLosingTheConnection()
        repository.reportSeen(listOf(step))
        awaitUnsent { it.seen == setOf(step) && it.pins?.keys?.isEmpty() == true }

        restartRepository()
        connected()

        awaitSent("set_milestone_pins", 1)
        assertEquals(listOf("[]"), pinsSent())
        awaitSent("mark_milestones_seen", 1)
        awaitUnsent { it == UnsentMilestones() }
    }

    @Test
    fun `after the app was closed, pins changed elsewhere still win`() = runBlocking {
        unpinWhileLosingTheConnection()
        changePinsElsewhere()

        restartRepository()
        connected()

        assertPinsFromElsewhereStay()
    }

    @Test
    fun `a stored change that doesn't say what it was based on is not sent`() = runBlocking {
        store.edit { it[stringPreferencesKey("social_milestone_unsent")] = """{"user_id":"me","milestones":[],"pinned":[]}""" }
        answerEverything()

        restartRepository()
        assertEquals(listOf("finished"), connected().list.pinned)

        delay(100)
        assertEquals(emptyList<String>(), pinsSent())
    }

    @Test
    fun `pins show at once and go back with a word about it when the server doesn't take them`() = runBlocking {
        connected()
        val refused = async(start = CoroutineStart.UNDISPATCHED) { repository.pinsRefused.first() }

        answer = { _, _ -> null }
        repository.changePins(emptyList())
        assertEquals(emptyList<String>(), repository.own.value?.list?.pinned)

        withTimeout(WAIT_MS) { refused.await() }
        assertEquals(listOf("finished"), repository.own.value?.list?.pinned)
        awaitUnsent { it.pins == null }

        answerEverything()
        repository.changePins(emptyList())
        awaitUnsent { it.pins == null }
        assertEquals(emptyList<String>(), repository.own.value?.list?.pinned)
    }

    @Test
    fun `the last of several quick pin changes is what the server keeps`() = runBlocking {
        connected()
        answerEverything()

        repository.changePins(emptyList())
        repository.changePins(listOf("weeks"))
        repository.changePins(listOf("weeks", "finished"))

        withTimeout(WAIT_MS) { while (pinsSent().lastOrNull() != """["weeks","finished"]""") delay(5) }
        delay(100)
        assertEquals("""["weeks","finished"]""", pinsSent().last())
        assertEquals(listOf("weeks", "finished"), repository.own.value?.list?.pinned)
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
