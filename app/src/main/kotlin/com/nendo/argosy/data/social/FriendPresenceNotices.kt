package com.nendo.argosy.data.social

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeAvatar
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NotificationCategory
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.core.notification.truncatedNames
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val BATCH_WINDOW_MS = 3_000L
private const val TAG = "FriendPresenceNotices"

internal enum class PresenceNoticeKind(val noticeKey: String) {
    PLAYING("presence_playing"),
    ONLINE("presence_online")
}

internal data class PresenceEvent(val friend: Friend, val game: PresenceGameInfo?)

internal data class PresenceNotice(
    val title: NotificationText,
    val subtitle: NotificationText?,
    val images: List<NoticeImage>
)

/**
 * Friend presence notices, gathered per [PresenceNoticeKind] over a short window so friends who
 * start playing or come online together share one notice.
 */
@Singleton
class FriendPresenceNotices internal constructor(
    private val notificationManager: NotificationManager,
    private val gameRepository: GameRepository,
    private val platformRepository: PlatformRepository,
    private val scope: CoroutineScope
) {
    @Inject
    constructor(
        notificationManager: NotificationManager,
        gameRepository: GameRepository,
        platformRepository: PlatformRepository
    ) : this(
        notificationManager,
        gameRepository,
        platformRepository,
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    private val lock = Any()
    private val pending = mutableMapOf<PresenceNoticeKind, List<PresenceEvent>>()
    private val flushJobs = mutableMapOf<PresenceNoticeKind, Job>()

    fun friendStartedPlaying(friend: Friend, game: PresenceGameInfo) =
        enqueue(PresenceNoticeKind.PLAYING, PresenceEvent(friend, game))

    fun friendCameOnline(friend: Friend) = enqueue(PresenceNoticeKind.ONLINE, PresenceEvent(friend, null))

    private fun enqueue(kind: PresenceNoticeKind, event: PresenceEvent) {
        synchronized(lock) {
            pending[kind] = pending[kind].orEmpty().filterNot { it.friend.id == event.friend.id } + event
            flushJobs[kind]?.cancel()
            flushJobs[kind] = scope.launch {
                delay(BATCH_WINDOW_MS)
                flush(kind)
            }
        }
    }

    private suspend fun flush(kind: PresenceNoticeKind) {
        val self = currentCoroutineContext()[Job]
        val batch = synchronized(lock) {
            if (flushJobs[kind] !== self) return
            flushJobs.remove(kind)
            pending.remove(kind).orEmpty()
        }
        if (batch.isEmpty()) return
        val notice = presenceNotice(kind, batch, platformNameFor(kind, batch))
        notificationManager.show(
            title = notice.title,
            subtitle = notice.subtitle,
            type = NotificationType.INFO,
            images = notice.images,
            duration = NotificationDuration.SHORT,
            key = kind.noticeKey,
            immediate = true,
            accentColor = parseAvatarColorInt(batch.last().friend.avatarColor),
            category = NotificationCategory.SOCIAL
        )
    }

    private suspend fun platformNameFor(kind: PresenceNoticeKind, batch: List<PresenceEvent>): String? {
        if (kind != PresenceNoticeKind.PLAYING) return null
        val games = batch.mapNotNull { it.game }
        if (games.map { it.title }.distinct().size != 1) return null
        val igdbId = games.last().igdbId ?: return null
        return try {
            gameRepository.getByIgdbIds(listOf(igdbId.toLong())).firstOrNull()
                ?.let { platformRepository.getById(it.platformId)?.shortName }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "platform lookup failed for igdbId=$igdbId", e)
            null
        }
    }
}

internal fun Friend.noticeAvatar(): NoticeAvatar = NoticeAvatar(
    displayName = displayName,
    avatarColor = avatarColor,
    pngBase64 = quayPassAvatar
)

/**
 * The copy for [events] of one [kind], given in arrival order. [platformName] is the library
 * platform of the shared game, used only when every event names the same game.
 */
internal fun presenceNotice(
    kind: PresenceNoticeKind,
    events: List<PresenceEvent>,
    platformName: String?
): PresenceNotice {
    val newestFirst = events.asReversed()
    val newest = newestFirst.first().friend
    val images = newestFirst.map { NoticeImage.Avatar(it.friend.noticeAvatar()) }
    return when (kind) {
        PresenceNoticeKind.PLAYING -> {
            val games = newestFirst.mapNotNull { it.game?.title }.distinct()
            val gameLine = games.singleOrNull()?.let { gameLine(it, platformName) }
            when {
                events.size == 1 -> PresenceNotice(
                    title = NotificationText.Res(
                        R.string.notif_social_presence_playing,
                        listOf(newest.displayName)
                    ),
                    subtitle = gameLine,
                    images = images
                )
                games.size <= 1 -> PresenceNotice(
                    title = NotificationText.Plural(
                        R.plurals.notif_social_presence_playing_same_game,
                        events.size - 1,
                        listOf(newest.displayName, events.size - 1)
                    ),
                    subtitle = gameLine,
                    images = images
                )
                else -> PresenceNotice(
                    title = NotificationText.Plural(
                        R.plurals.notif_social_presence_playing_friends,
                        events.size,
                        listOf(events.size)
                    ),
                    subtitle = truncatedNames(
                        games,
                        R.string.notif_social_presence_games_two,
                        R.string.notif_social_presence_games_more
                    ),
                    images = images
                )
            }
        }
        PresenceNoticeKind.ONLINE -> if (events.size == 1) {
            PresenceNotice(
                title = NotificationText.Res(
                    R.string.notif_social_presence_is_online,
                    listOf(newest.displayName)
                ),
                subtitle = null,
                images = images
            )
        } else {
            PresenceNotice(
                title = NotificationText.Plural(
                    R.plurals.notif_social_presence_friends_online,
                    events.size,
                    listOf(events.size)
                ),
                subtitle = truncatedNames(
                    newestFirst.map { it.friend.displayName },
                    R.string.notif_social_presence_friends_two,
                    R.string.notif_social_presence_friends_more
                ),
                images = images
            )
        }
    }
}

private fun gameLine(title: String, platformName: String?): NotificationText =
    platformName?.let {
        NotificationText.Res(R.string.notif_social_presence_game_with_platform, listOf(title, it))
    } ?: NotificationText.Raw(title)

private fun parseAvatarColorInt(hexColor: String): Int? =
    runCatching { android.graphics.Color.parseColor(hexColor) }.getOrNull()
