package com.nendo.argosy.data.social

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.media.ActiveMediaPlayback
import com.nendo.argosy.data.media.MediaPlaybackTracker
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.netplay.external.ExternalNetplay
import com.nendo.argosy.data.netplay.external.ExternalNetplayDetector
import com.nendo.argosy.data.preferences.JellyfinPreferences
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.libretro.slot.GameSlots
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

class PresenceManagerTest {

    private val social = mockk<SocialRepository>(relaxed = true)

    @Before
    fun setUp() {
        mockkObject(ProcessLifecycleOwner.Companion, GameSlots)
        every { ProcessLifecycleOwner.get() } returns mockk<LifecycleOwner>(relaxed = true)
        every { GameSlots.isSlotProcess } returns false
    }

    @After
    fun tearDown() {
        unmockkObject(ProcessLifecycleOwner.Companion, GameSlots)
    }

    private val markedByIgdbId = PrivateGameMarks(igdbIds = setOf(IGDB_ID))
    private val markedByRaId = PrivateGameMarks(raGameIds = setOf(RA_ID), coversAllIds = true)

    private fun play(isPrivate: Boolean, hostsVisibleRoom: Boolean) =
        play(if (isPrivate) markedByIgdbId else PrivateGameMarks(), hostsVisibleRoom, IGDB_ID)

    private fun play(privateGames: PrivateGameMarks, hostsVisibleRoom: Boolean, igdbId: Int?) {
        every { social.privateGames.marks } returns MutableStateFlow(privateGames)
        every { social.hostsVisibleRoom } returns MutableStateFlow(hostsVisibleRoom)
        every { social.serviceConnectionState } returns
            MutableStateFlow<ArgosSocialService.ConnectionState>(ArgosSocialService.ConnectionState.Connected)
        val game = GameEntity(
            id = GAME_ID,
            platformId = 1L,
            platformSlug = "snes",
            title = TITLE,
            sortTitle = TITLE,
            localPath = null,
            rommId = null,
            igdbId = igdbId?.toLong(),
            raId = RA_ID,
            source = GameSource.ROMM_SYNCED
        )
        start(game)
    }

    private fun start(game: GameEntity, facts: AndroidEntryFacts = AndroidEntryFacts.NONE) {
        every { social.sendPresence(any(), any(), any(), any(), any(), any(), any()) } returns true
        val session = ActiveSession(gameId = GAME_ID, startTime = Instant.EPOCH, emulatorPackage = "emulator")
        PresenceManager(
            playerPresence = mockk(relaxed = true) { every { present } returns MutableStateFlow(true) },
            socialRepository = social,
            playSessionTracker = mockk<PlaySessionTracker> {
                every { activeSession } returns MutableStateFlow<ActiveSession?>(session)
            },
            mediaPlaybackTracker = mockk<MediaPlaybackTracker> {
                every { activePlayback } returns MutableStateFlow<ActiveMediaPlayback?>(null)
            },
            syncPreferencesRepository = mockk<SyncPreferencesRepository> {
                every { preferences } returns
                    MutableStateFlow(SyncPreferences(socialSessionToken = "token", socialUserId = "me"))
            },
            jellyfinPreferencesRepository = mockk<JellyfinPreferencesRepository> {
                every { preferences } returns MutableStateFlow(JellyfinPreferences())
            },
            gameDao = mockk<GameDao> { coEvery { getById(GAME_ID) } returns game },
            mediaItemDao = mockk(),
            externalNetplayDetector = mockk<ExternalNetplayDetector> {
                every { current } returns MutableStateFlow<ExternalNetplay?>(null)
            },
            androidEntryFacts = mockk { coEvery { of(game) } returns facts }
        )
    }

    @Test
    fun `an Android app's presence says what is known of it`() {
        every { social.privateGames.marks } returns MutableStateFlow(PrivateGameMarks())
        every { social.hostsVisibleRoom } returns MutableStateFlow(false)
        every { social.serviceConnectionState } returns
            MutableStateFlow<ArgosSocialService.ConnectionState>(ArgosSocialService.ConnectionState.Connected)
        val facts = AndroidEntryFacts("communication", hasImage = false)
        val app = GameEntity(
            id = GAME_ID, platformId = 1L, platformSlug = "android", title = TITLE, sortTitle = TITLE, localPath = null,
            rommId = null, igdbId = null, source = GameSource.ANDROID_APP, packageName = "com.android.chrome"
        )

        start(app, facts)

        verify(timeout = TIMEOUT_MS) {
            social.sendPresence(
                PresenceStatus.IN_GAME, null, TITLE, null, null, GameIds(androidPackage = "com.android.chrome"), facts
            )
        }
    }

    private fun verifyGameShown() {
        verify(timeout = TIMEOUT_MS) {
            social.sendPresence(PresenceStatus.IN_GAME, IGDB_ID, TITLE, null, null, GameIds(raGameId = RA_ID))
        }
    }

    @Test
    fun `friends see a normal game by name`() {
        play(isPrivate = false, hostsVisibleRoom = false)
        verifyGameShown()
    }

    @Test
    fun `friends see only that somebody playing a Private game is online`() {
        play(isPrivate = true, hostsVisibleRoom = false)
        verify(timeout = TIMEOUT_MS) {
            social.sendPresence(PresenceStatus.ONLINE, null, null, null, null, GameIds.NONE)
        }
        verify(exactly = 0) { social.sendPresence(PresenceStatus.IN_GAME, any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a Private game without an IGDB id is kept from friends`() {
        play(markedByRaId, hostsVisibleRoom = false, igdbId = null)
        verify(timeout = TIMEOUT_MS) {
            social.sendPresence(PresenceStatus.ONLINE, null, null, null, null, GameIds.NONE)
        }
        verify(exactly = 0) { social.sendPresence(PresenceStatus.IN_GAME, any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a Private game without an IGDB id is shown while its room is open to friends`() {
        play(markedByRaId, hostsVisibleRoom = true, igdbId = null)
        verify(timeout = TIMEOUT_MS) {
            social.sendPresence(PresenceStatus.IN_GAME, null, TITLE, null, null, GameIds(raGameId = RA_ID))
        }
    }

    @Test
    fun `a Private game is shown while its room is open to friends`() {
        play(isPrivate = true, hostsVisibleRoom = true)
        verifyGameShown()
    }

    @Test
    fun `a normal game with a room open to friends is shown`() {
        play(isPrivate = false, hostsVisibleRoom = true)
        verifyGameShown()
    }

    private companion object {
        const val GAME_ID = 7L
        const val IGDB_ID = 1070
        const val RA_ID = 228L
        const val TITLE = "Super Mario World"
        const val TIMEOUT_MS = 5_000L
    }
}
