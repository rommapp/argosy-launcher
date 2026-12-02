package com.nendo.argosy.debugtools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationProgress
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.FriendPresenceNotices
import com.nendo.argosy.data.social.PresenceGameInfo
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Debug-only notice harness, `am broadcast -n <pkg>/.debugtools.NoticeHarnessReceiver --es op <op>`.
 * Ops: `playing` and `online` post `count` (default 1) fake friend events through the presence
 * grouping (`game` sets the title, `igdb` its IGDB id); `sync` posts a synced-saves notice with one
 * cover per comma-separated path in `covers`; `progress` shows, advances or ends a persistent
 * notice by `step` (`start`, a percentage, or `done`); `hold` keeps a synced-save notice with
 * `covers` on screen until sent again with `step` `done`.
 */
class NoticeHarnessReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface NoticeHarnessEntryPoint {
        fun notificationManager(): NotificationManager
        fun friendPresenceNotices(): FriendPresenceNotices
    }

    override fun onReceive(context: Context, intent: Intent) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            NoticeHarnessEntryPoint::class.java
        )
        val count = intent.getStringExtra(EXTRA_COUNT)?.toIntOrNull() ?: 1
        when (val op = intent.getStringExtra(EXTRA_OP)) {
            OP_PLAYING -> {
                val game = PresenceGameInfo(
                    title = intent.getStringExtra(EXTRA_GAME) ?: DEFAULT_GAME,
                    igdbId = intent.getStringExtra(EXTRA_IGDB)?.toIntOrNull()
                )
                fakeFriends(count).forEach { entryPoint.friendPresenceNotices().friendStartedPlaying(it, game) }
            }
            OP_ONLINE -> fakeFriends(count).forEach { entryPoint.friendPresenceNotices().friendCameOnline(it) }
            OP_SYNC -> sync(intent, entryPoint.notificationManager())
            OP_PROGRESS -> progress(intent, entryPoint.notificationManager())
            OP_HOLD -> hold(intent, entryPoint.notificationManager())
            else -> Log.w(TAG, "unknown op $op")
        }
    }

    private fun sync(intent: Intent, notifications: NotificationManager) {
        val covers = intent.getStringExtra(EXTRA_COVERS)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        notifications.show(
            title = NotificationText.Raw(if (covers.size > 1) "${covers.size} saves synced" else "Save synced"),
            subtitle = NotificationText.Raw(SYNC_NAMES.take(covers.size.coerceAtLeast(1)).joinToString(", ")),
            type = NotificationType.SUCCESS,
            images = covers.map { NoticeImage.Cover(it) },
            key = "harness-sync",
            immediate = true
        )
    }

    private fun hold(intent: Intent, notifications: NotificationManager) {
        holdHandler.removeCallbacksAndMessages(null)
        if (intent.getStringExtra(EXTRA_STEP) == STEP_DONE) return
        val covers = intent.getStringExtra(EXTRA_COVERS)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        val post = object : Runnable {
            override fun run() {
                notifications.show(
                    title = NotificationText.Raw("Save synced"),
                    subtitle = NotificationText.Raw(intent.getStringExtra(EXTRA_GAME) ?: DEFAULT_GAME),
                    type = NotificationType.SUCCESS,
                    images = covers.map { NoticeImage.Cover(it) },
                    key = HOLD_KEY,
                    immediate = true,
                    duration = NotificationDuration.LONG
                )
                holdHandler.postDelayed(this, HOLD_REPOST_MS)
            }
        }
        post.run()
    }

    private fun progress(intent: Intent, notifications: NotificationManager) {
        when (val step = intent.getStringExtra(EXTRA_STEP) ?: STEP_START) {
            STEP_START -> notifications.showPersistent(
                title = NotificationText.Raw("Downloading"),
                subtitle = NotificationText.Raw(DEFAULT_GAME),
                key = PROGRESS_KEY
            )
            STEP_DONE -> notifications.completePersistent(
                key = PROGRESS_KEY,
                title = NotificationText.Raw("Download complete"),
                subtitle = NotificationText.Raw(DEFAULT_GAME),
                type = NotificationType.SUCCESS
            )
            else -> notifications.updatePersistent(
                key = PROGRESS_KEY,
                progress = NotificationProgress(current = step.toIntOrNull() ?: 0, total = 100)
            )
        }
    }

    private fun fakeFriends(count: Int): List<Friend> = List(count) { index ->
        val name = FRIEND_NAMES[index % FRIEND_NAMES.size]
        Friend(
            id = "harness-$index",
            username = name.lowercase(),
            displayName = name,
            avatarColor = FRIEND_COLORS[index % FRIEND_COLORS.size],
            status = "accepted"
        )
    }

    private companion object {
        const val TAG = "NoticeHarness"
        const val EXTRA_OP = "op"
        const val EXTRA_COUNT = "count"
        const val EXTRA_GAME = "game"
        const val EXTRA_IGDB = "igdb"
        const val EXTRA_COVERS = "covers"
        const val EXTRA_STEP = "step"
        const val OP_PLAYING = "playing"
        const val OP_ONLINE = "online"
        const val OP_SYNC = "sync"
        const val OP_PROGRESS = "progress"
        const val OP_HOLD = "hold"
        const val HOLD_KEY = "harness-hold"
        const val HOLD_REPOST_MS = 4000L
        val holdHandler = Handler(Looper.getMainLooper())
        const val STEP_START = "start"
        const val STEP_DONE = "done"
        const val PROGRESS_KEY = "harness-progress"
        const val DEFAULT_GAME = "Breath of the Wild"
        val FRIEND_NAMES = listOf("Mira", "Kai", "Jun", "Rho", "Ana", "Teo")
        val FRIEND_COLORS = listOf("#F27BA0", "#6CB8F5", "#A8D86A", "#B39DF5", "#FFC15E", "#3FD9A8")
        val SYNC_NAMES = listOf("Zelda", "Mario", "Metroid", "Kirby", "Pikmin")
    }
}
