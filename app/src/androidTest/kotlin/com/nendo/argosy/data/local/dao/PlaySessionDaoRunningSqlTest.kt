package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class PlaySessionDaoRunningSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var dao: PlaySessionDao
    private val start = Instant.parse("2026-12-02T10:00:00Z")
    private val end = Instant.parse("2026-12-02T11:00:00Z")

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.playSessionDao()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun insert(ownerUserId: Long?, deviceId: String = DEVICE) = dao.insert(
        PlaySessionEntity(
            userId = null, gameId = GAME, igdbId = null, gameTitle = "Game", platformSlug = "gba", startTime = start, endTime = end,
            deviceId = deviceId, deviceManufacturer = "m", deviceModel = "d", ownerUserId = ownerUserId
        )
    )

    private suspend fun ranAt(at: Instant, owner: Long? = OWNER, game: Long = GAME) =
        dao.wasRunningAt(game, owner, DEVICE, startedBy = at, endedAfter = at.minusSeconds(60))

    @Test
    fun a_time_inside_the_session_or_just_after_it_counts() = runBlocking {
        insert(OWNER)

        assertTrue(ranAt(start))
        assertTrue(ranAt(end.plusSeconds(60)))
        assertFalse(ranAt(start.minusMillis(1)))
        assertFalse(ranAt(end.plusSeconds(61)))
        assertFalse(ranAt(start, game = GAME + 1))
    }

    @Test
    fun only_this_accounts_sessions_on_this_device_count() = runBlocking {
        insert(OWNER, deviceId = "another device")
        insert(OWNER + 1)
        assertFalse(ranAt(start))
        assertFalse(ranAt(start, owner = null))

        insert(null)
        assertTrue(ranAt(start, owner = null))
        assertFalse(ranAt(start))
    }

    private companion object {
        const val GAME = 1L
        const val OWNER = 3L
        const val DEVICE = "this device"
    }
}
