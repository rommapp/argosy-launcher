package com.nendo.argosy.data.social

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeAvatar
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NotificationCategory
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FriendPresenceNoticesTest {

    private val notificationManager = mockk<NotificationManager>(relaxed = true)
    private val gameRepository = mockk<GameRepository>()
    private val platformRepository = mockk<PlatformRepository>()

    private fun friend(id: String, name: String, raster: String? = null) = Friend(
        id = id,
        username = name.lowercase(),
        displayName = name,
        avatarColor = "#6366f1",
        status = "accepted",
        quayPassAvatar = raster
    )

    private val mira = friend("f1", "Mira", raster = "iVBORw0KGgo=")
    private val kai = friend("f2", "Kai")
    private val ada = friend("f3", "Ada")
    private val bo = friend("f4", "Bo")

    private fun avatarOf(friend: Friend) = NoticeImage.Avatar(
        NoticeAvatar(
            displayName = friend.displayName,
            avatarColor = friend.avatarColor,
            pngBase64 = friend.quayPassAvatar
        )
    )

    private fun game(title: String, igdbId: Int? = null) = PresenceGameInfo(title = title, igdbId = igdbId)

    private fun playing(vararg events: Pair<Friend, String>) =
        events.map { (friend, title) -> PresenceEvent(friend, game(title)) }

    private fun online(vararg friends: Friend) = friends.map { PresenceEvent(it, null) }

    private fun libraryHas(igdbId: Long, shortName: String) {
        val entity = mockk<GameEntity> { every { platformId } returns 7L }
        val platform = mockk<PlatformEntity> { every { this@mockk.shortName } returns shortName }
        coEvery { gameRepository.getByIgdbIds(listOf(igdbId)) } returns listOf(entity)
        coEvery { platformRepository.getById(7L) } returns platform
    }

    private fun TestScope.notices() =
        FriendPresenceNotices(notificationManager, gameRepository, platformRepository, this)

    private data class Shown(val title: NotificationText, val subtitle: NotificationText?, val images: List<NoticeImage>)

    private fun shownNotices(): List<Shown> {
        val titles = mutableListOf<NotificationText>()
        val subtitles = mutableListOf<NotificationText?>()
        val images = mutableListOf<List<NoticeImage>>()
        verify {
            notificationManager.show(
                title = capture(titles),
                subtitle = captureNullable(subtitles),
                type = any(),
                images = capture(images),
                platformSlug = any(),
                duration = any(),
                key = any(),
                immediate = any(),
                accentColor = any(),
                category = NotificationCategory.SOCIAL
            )
        }
        return titles.indices.map { Shown(titles[it], subtitles[it], images[it]) }
    }

    @Test
    fun `one friend playing names the friend and the game with its library platform`() = runTest {
        libraryHas(1234L, "SNES")
        notices().friendStartedPlaying(mira, game("Chrono Trigger", igdbId = 1234))
        advanceUntilIdle()

        assertEquals(
            listOf(
                Shown(
                    title = NotificationText.Res(R.string.notif_social_presence_playing, listOf("Mira")),
                    subtitle = NotificationText.Res(
                        R.string.notif_social_presence_game_with_platform,
                        listOf("Chrono Trigger", "SNES")
                    ),
                    images = listOf(avatarOf(mira))
                )
            ),
            shownNotices()
        )
    }

    @Test
    fun `a game missing from the library drops the platform bracket`() = runTest {
        coEvery { gameRepository.getByIgdbIds(any()) } returns emptyList()
        notices().friendStartedPlaying(mira, game("Chrono Trigger", igdbId = 1234))
        advanceUntilIdle()

        assertEquals(NotificationText.Raw("Chrono Trigger"), shownNotices().single().subtitle)
    }

    @Test
    fun `a game without an igdb id never touches the library`() = runTest {
        notices().friendStartedPlaying(mira, game("Homebrew"))
        advanceUntilIdle()

        assertEquals(NotificationText.Raw("Homebrew"), shownNotices().single().subtitle)
    }

    @Test
    fun `events inside the window share one notice per kind`() = runTest {
        val notices = notices()
        notices.friendStartedPlaying(mira, game("Zelda"))
        advanceTimeBy(2_000L)
        notices.friendStartedPlaying(kai, game("Mario"))
        notices.friendCameOnline(ada)
        advanceTimeBy(2_000L)
        runCurrent()
        verify(exactly = 0) { notificationManager.show(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }

        advanceUntilIdle()

        val shown = shownNotices()
        assertEquals(2, shown.size)
        assertEquals(
            NotificationText.Plural(R.plurals.notif_social_presence_playing_friends, 2, listOf(2)),
            shown.single { it.images.size == 2 }.title
        )
        assertEquals(
            NotificationText.Res(R.string.notif_social_presence_is_online, listOf("Ada")),
            shown.single { it.images.size == 1 }.title
        )
    }

    @Test
    fun `events further apart than the window post separately`() = runTest {
        val notices = notices()
        notices.friendCameOnline(mira)
        advanceTimeBy(3_001L)
        runCurrent()
        notices.friendCameOnline(kai)
        advanceUntilIdle()

        assertEquals(
            listOf(
                NotificationText.Res(R.string.notif_social_presence_is_online, listOf("Mira")),
                NotificationText.Res(R.string.notif_social_presence_is_online, listOf("Kai"))
            ),
            shownNotices().map { it.title }
        )
    }

    @Test
    fun `the same friend twice in a window counts once with the newest event`() = runTest {
        val notices = notices()
        notices.friendStartedPlaying(mira, game("Zelda"))
        notices.friendStartedPlaying(mira, game("Mario"))
        advanceUntilIdle()

        val shown = shownNotices().single()
        assertEquals(NotificationText.Res(R.string.notif_social_presence_playing, listOf("Mira")), shown.title)
        assertEquals(NotificationText.Raw("Mario"), shown.subtitle)
    }

    @Test
    fun `several friends on the same game name the newest and count the others`() {
        val notice = presenceNotice(
            PresenceNoticeKind.PLAYING,
            playing(mira to "Zelda", kai to "Zelda", ada to "Zelda"),
            platformName = "Switch"
        )

        assertEquals(
            NotificationText.Plural(R.plurals.notif_social_presence_playing_same_game, 2, listOf("Ada", 2)),
            notice.title
        )
        assertEquals(
            NotificationText.Res(R.string.notif_social_presence_game_with_platform, listOf("Zelda", "Switch")),
            notice.subtitle
        )
        assertEquals(listOf(avatarOf(ada), avatarOf(kai), avatarOf(mira)), notice.images)
    }

    @Test
    fun `two friends on different games list both games newest first`() {
        val notice = presenceNotice(PresenceNoticeKind.PLAYING, playing(mira to "Zelda", kai to "Mario"), null)

        assertEquals(
            NotificationText.Plural(R.plurals.notif_social_presence_playing_friends, 2, listOf(2)),
            notice.title
        )
        assertEquals(
            NotificationText.Res(R.string.notif_social_presence_games_two, listOf("Mario", "Zelda")),
            notice.subtitle
        )
    }

    @Test
    fun `more games than fit list two and count the rest`() {
        val notice = presenceNotice(
            PresenceNoticeKind.PLAYING,
            playing(mira to "Zelda", kai to "Mario", ada to "Metroid", bo to "Kirby"),
            null
        )

        assertEquals(
            NotificationText.Res(R.string.notif_social_presence_games_more, listOf("Kirby", "Metroid", 2)),
            notice.subtitle
        )
        assertEquals(listOf(avatarOf(bo), avatarOf(ada), avatarOf(kai), avatarOf(mira)), notice.images)
    }

    @Test
    fun `one friend online has the name in the title and no subtitle`() {
        val notice = presenceNotice(PresenceNoticeKind.ONLINE, online(mira), null)

        assertEquals(NotificationText.Res(R.string.notif_social_presence_is_online, listOf("Mira")), notice.title)
        assertNull(notice.subtitle)
        assertEquals(listOf(avatarOf(mira)), notice.images)
    }

    @Test
    fun `two friends online list both names`() {
        val notice = presenceNotice(PresenceNoticeKind.ONLINE, online(mira, kai), null)

        assertEquals(
            NotificationText.Res(R.string.notif_social_presence_friends_two, listOf("Kai", "Mira")),
            notice.subtitle
        )
    }

    @Test
    fun `several friends online count them and list two names`() {
        val notice = presenceNotice(PresenceNoticeKind.ONLINE, online(mira, kai, ada, bo), null)

        assertEquals(
            NotificationText.Plural(R.plurals.notif_social_presence_friends_online, 4, listOf(4)),
            notice.title
        )
        assertEquals(
            NotificationText.Res(R.string.notif_social_presence_friends_more, listOf("Bo", "Ada", 2)),
            notice.subtitle
        )
        assertEquals(listOf(avatarOf(bo), avatarOf(ada), avatarOf(kai), avatarOf(mira)), notice.images)
    }
}
