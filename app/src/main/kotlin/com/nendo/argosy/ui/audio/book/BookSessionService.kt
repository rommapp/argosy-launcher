package com.nendo.argosy.ui.audio.book

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.nendo.argosy.R
import com.nendo.argosy.core.service.ServiceNotificationIds
import com.nendo.argosy.data.audiobook.AudiobookFileAccess
import com.nendo.argosy.util.Logger
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BookSessionService"
private const val CHANNEL_ID = "audiobook_playback_channel"
private const val SESSION_ID = "audiobook"

/**
 * Keeps an audiobook playing with no Argosy screen in front, and puts its controls on the lock
 * screen, in the notifications and on headphones. It ends when the book is closed.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class BookSessionService : MediaSessionService() {
    @Inject lateinit var books: AudiobookPlayer
    @Inject lateinit var files: AudiobookFileAccess

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(ServiceNotificationIds.AUDIOBOOK)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.book_session_channel)
                .build()
                .apply { setSmallIcon(R.drawable.ic_helm) }
        )
        val player = BookSessionPlayer(this, books)
        val opened = MediaSession.Builder(this, player)
            .setId(SESSION_ID)
            .setBitmapLoader(CacheBitmapLoader(coverLoader()))
            .setMediaButtonPreferences(listOf(backButton(), forwardButton()))
            .apply { openArgosy()?.let(::setSessionActivity) }
            .build()
        session = opened
        addSession(opened)
        scope.launch {
            combine(books.state, books.jumps) { open, _ -> open }.collect { open ->
                player.refresh()
                if (open == null) stopSelf()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun coverLoader(): DataSourceBitmapLoader = DataSourceBitmapLoader.Builder(this)
        .setDataSourceFactory(
            DataSource.Factory {
                val client = files.clientFor(books.state.value?.serverId.orEmpty())
                OkHttpDataSource.Factory(client).createDataSource()
            }
        )
        .build()

    private fun backButton(): CommandButton = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_30)
        .setPlayerCommand(Player.COMMAND_SEEK_BACK)
        .setDisplayName(getString(R.string.book_session_back))
        .setSlots(CommandButton.SLOT_BACK)
        .build()

    private fun forwardButton(): CommandButton = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
        .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
        .setDisplayName(getString(R.string.book_session_forward))
        .setSlots(CommandButton.SLOT_FORWARD)
        .build()

    private fun openArgosy(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/**
 * Starts [BookSessionService] whenever a book begins to play.
 */
@Singleton
class BookSessionStarter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val books: AudiobookPlayer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun start() {
        scope.launch {
            books.state.map { it?.isPlaying == true }.distinctUntilChanged().collect { if (it) startService() }
        }
    }

    private fun startService() {
        try {
            context.startService(Intent(context, BookSessionService::class.java))
        } catch (e: IllegalStateException) {
            Logger.warn(TAG, "Android refused the audiobook controls: ${e.javaClass.simpleName}")
        }
    }
}
