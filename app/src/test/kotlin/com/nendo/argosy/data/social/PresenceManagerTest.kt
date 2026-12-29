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
import com.nendo.argosy.libretro.linkplay.LinkCore
import com.nendo.argosy.libretro.linkplay.LinkGames
import com.nendo.argosy.libretro.slot.GameSlots
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class PresenceManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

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

    private val connection = MutableStateFlow<ArgosSocialService.ConnectionState>(ArgosSocialService.ConnectionState.Connected)
    private val linkGame = MutableStateFlow<HostedLinkGame?>(null)
    private val isPresent = MutableStateFlow(true)
    private val session = MutableStateFlow<ActiveSession?>(
        ActiveSession(gameId = GAME_ID, startTime = Instant.EPOCH, emulatorPackage = "emulator")
    )

    private fun play(isPrivate: Boolean, hostsVisibleRoom: Boolean) =
        play(if (isPrivate) markedByIgdbId else PrivateGameMarks(), hostsVisibleRoom, IGDB_ID)

    private fun play(privateGames: PrivateGameMarks, hostsVisibleRoom: Boolean, igdbId: Int?) {
        every { social.privateGames.marks } returns MutableStateFlow(privateGames)
        every { social.hostsVisibleRoom } returns MutableStateFlow(hostsVisibleRoom)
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
        every { social.serviceConnectionState } returns connection
        every { social.hostedLinkGame } returns linkGame
        every { social.sendPresence(any(), any(), any(), any(), any(), any(), any()) } returns true
        PresenceManager(
            playerPresence = mockk(relaxed = true) { every { present } returns isPresent },
            socialRepository = social,
            playSessionTracker = mockk<PlaySessionTracker> {
                every { activeSession } returns session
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

    @Test
    fun `a host is shown in the same game as its room, whichever kind of room and with or without an IGDB id`() {
        for (igdbId in listOf(null, IGDB_ID)) {
            val hosted = GameEntity(
                id = GAME_ID, platformId = 1L, platformSlug = "gba", title = "Renamed in the library", sortTitle = "", localPath = null,
                rommId = null, igdbId = igdbId?.toLong(), source = GameSource.ROMM_SYNCED
            )
            val card = runBlocking {
                LinkGames(
                    mockk(), mockk(), mockk(), mockk { coEvery { getHashForCore(any()) } returns "core" }, mockk(),
                    mockk { coEvery { getById(GAME_ID) } returns hosted }
                ).cardOf(GAME_ID, temp.newFile().path, "/cores/gpsp.so", LinkCore.GPSP)
            }
            val rooms = listOf(
                NetplayOpenPayload.of(hosted, "Title at launch", "snes9x", "rom", "core"),
                requireNotNull(card).toOpenPayload("gpsp")
            )
            every { social.privateGames.marks } returns MutableStateFlow(PrivateGameMarks())
            every { social.hostsVisibleRoom } returns MutableStateFlow(true)
            start(hosted)
            for (room in rooms) {
                verify(timeout = TIMEOUT_MS) {
                    social.sendPresence(PresenceStatus.IN_GAME, room.gameIgdbId, room.gameTitle, any(), any(), any(), any())
                }
            }
        }
    }

    private fun verifyNothingButTheGame() {
        verify(exactly = 0) { social.sendPresence(neq(PresenceStatus.IN_GAME), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a host waiting in a link room is in its game, also after a reconnect`() {
        session.value = null
        linkGame.value = HostedLinkGame(GAME_ID, isHidden = false)
        play(isPrivate = true, hostsVisibleRoom = false)
        verifyGameShown()
        connection.value = ArgosSocialService.ConnectionState.Disconnected
        verify(timeout = TIMEOUT_MS) { social.reconnectUnlessWaiting() }
        connection.value = ArgosSocialService.ConnectionState.Connected
        verify(timeout = TIMEOUT_MS, exactly = 2) { social.sendPresence(PresenceStatus.IN_GAME, IGDB_ID, TITLE, any(), any(), any(), any()) }
        verifyNothingButTheGame()
    }

    @Test
    fun `a host whose screen turns off only disconnects, and shows as away once the room is over`() {
        linkGame.value = HostedLinkGame(GAME_ID, isHidden = false)
        play(isPrivate = false, hostsVisibleRoom = false)
        verifyGameShown()
        isPresent.value = false
        verify(timeout = TIMEOUT_MS) { social.pauseConnection() }
        verifyNothingButTheGame()
        linkGame.value = null
        verify(timeout = TIMEOUT_MS) { social.sendPresence(PresenceStatus.OFFLINE, null, null, null, null, GameIds.NONE) }
    }

    @Test
    fun `a hidden link room neither names a Private game nor reports another activity`() {
        linkGame.value = HostedLinkGame(GAME_ID, isHidden = true)
        play(isPrivate = true, hostsVisibleRoom = false)
        verify(timeout = TIMEOUT_MS) { social.resumeConnection() }
        isPresent.value = false
        verify(timeout = TIMEOUT_MS) { social.pauseConnection() }
        verify(exactly = 0) { social.sendPresence(any(), any(), any(), any(), any(), any(), any()) }
    }

    private companion object {
        const val GAME_ID = 7L
        const val IGDB_ID = 1070
        const val RA_ID = 228L
        const val TITLE = "Super Mario World"
        const val TIMEOUT_MS = 5_000L
    }
}
