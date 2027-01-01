package com.nendo.argosy.libretro.slot

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.core.os.bundleOf
import com.nendo.argosy.core.notification.MilestoneNoticeReports
import com.nendo.argosy.core.notification.ResolvedNotice
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.hardware.TuningPanel
import com.nendo.argosy.hardware.pad.PadSessionReport
import com.nendo.argosy.libretro.slot.SlotProtocol.optionalLong
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * A slot process's [GameSessionLink]: every call is a message to [SlotHostService] in Argosy's
 * main process, sent in order. Calls made before the service is bound wait in a queue.
 */
class RemoteGameSessionLink(
    private val context: Context,
    private val slotIndex: Int,
    private val onCloseRequested: () -> Unit,
    private val calls: ResumedGameCalls
) : GameSessionLink {

    private val handler = Handler(Looper.getMainLooper()) { message -> receive(message) }
    private val replyTo = Messenger(handler)
    private val pending = ArrayDeque<Message>()
    private val awaitingReplies = ConcurrentHashMap<Int, CompletableDeferred<Bundle>>()
    private val requestIds = AtomicInteger()
    private var host: Messenger? = null
    private var bound = false
    private var socialClient: SlotSocialClient? = null
    private var resumeOverlayClosed: ((Boolean) -> Unit)? = null

    private val _playClockStart = MutableStateFlow<Instant?>(null)
    override val playClockStart: StateFlow<Instant?> = _playClockStart.asStateFlow()

    private val _saveWrites = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val saveWrites: Flow<Unit> = _saveWrites

    private val _tuningPanel = MutableStateFlow<TuningPanel?>(null)
    internal val tuningPanel: StateFlow<TuningPanel?> = _tuningPanel.asStateFlow()

    private val _tuningTargets = MutableStateFlow<SaveTargets?>(null)
    internal val tuningTargets: StateFlow<SaveTargets?> = _tuningTargets.asStateFlow()

    private val _book = MutableStateFlow<BookSnapshot?>(null)
    internal val book: StateFlow<BookSnapshot?> = _book.asStateFlow()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder) {
            host = Messenger(service)
            while (pending.isNotEmpty()) deliver(pending.removeFirst())
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            host = null
            Logger.warn(TAG, "slot $slotIndex lost Argosy's session host")
            socialClient?.onConnection(connected = false)
            _book.value = null
            finishResumeOverlay(shown = true)
        }
    }

    fun connect() {
        if (bound) return
        bound = context.bindService(Intent(context, SlotHostService::class.java), connection, Context.BIND_AUTO_CREATE)
        if (!bound) Logger.error(TAG, "slot $slotIndex could not bind Argosy's session host")
        MilestoneNoticeReports.listen { noticeId, named ->
            send(
                SlotProtocol.MILESTONE_NOTICE_ENDED,
                bundleOf(SlotProtocol.KEY_NOTICE_ID to noticeId, SlotProtocol.KEY_NAMED to named)
            )
        }
    }

    /**
     * Gives this process's [social] and [repository] the main process's connection and friends.
     */
    fun carrySocial(social: ArgosSocialService, repository: SocialRepository) {
        socialClient = SlotSocialClient(social, repository) { text ->
            send(SlotProtocol.SOCIAL_SEND, bundleOf(SlotProtocol.KEY_TEXT to text))
        }
    }

    fun requestFriends() = send(SlotProtocol.SOCIAL_FRIENDS_WANTED, Bundle())

    /**
     * Tells the host which game this slot holds, so the launcher lists it and can resume or close it.
     */
    fun register(
        taskId: Int,
        gameId: Long,
        variantFileId: Long?,
        platformSlug: String?,
        startedAtMillis: Long,
        hardcore: Boolean
    ) {
        send(
            SlotProtocol.REGISTER,
            bundleOf(
                SlotProtocol.KEY_PID to android.os.Process.myPid(),
                SlotProtocol.KEY_TASK_ID to taskId,
                SlotProtocol.KEY_GAME_ID to gameId,
                SlotProtocol.KEY_VARIANT_FILE_ID to (variantFileId ?: SlotProtocol.NONE),
                SlotProtocol.KEY_PLATFORM to platformSlug,
                SlotProtocol.KEY_STARTED_AT to startedAtMillis,
                SlotProtocol.KEY_HARDCORE to hardcore
            )
        )
    }

    override fun startSession(request: SessionStartRequest) {
        _playClockStart.value = Instant.now()
        send(
            SlotProtocol.START_SESSION,
            bundleOf(
                SlotProtocol.KEY_GAME_ID to request.gameId,
                SlotProtocol.KEY_CORE_NAME to request.coreName,
                SlotProtocol.KEY_HARDCORE to request.isHardcore,
                SlotProtocol.KEY_NEW_GAME to request.isNewGame,
                SlotProtocol.KEY_NETPLAY_GUEST to request.isNetplayGuest,
                SlotProtocol.KEY_VARIANT_FILE_ID to (request.variantFileId ?: SlotProtocol.NONE),
                SlotProtocol.KEY_ORIGIN to request.origin.name
            )
        )
    }

    override fun hasActiveSession(): Boolean = _playClockStart.value != null

    override fun onResumed() = send(SlotProtocol.RESUMED, Bundle())

    override fun onPaused() = send(SlotProtocol.PAUSED, Bundle())

    override fun onSpectatingChanged(spectating: Boolean) =
        send(SlotProtocol.SPECTATING, bundleOf(SlotProtocol.KEY_ENABLED to spectating))

    override fun updateHardcore(gameId: Long, variantFileId: Long?, isHardcore: Boolean) = send(
        SlotProtocol.UPDATE_HARDCORE,
        bundleOf(
            SlotProtocol.KEY_GAME_ID to gameId,
            SlotProtocol.KEY_VARIANT_FILE_ID to (variantFileId ?: SlotProtocol.NONE),
            SlotProtocol.KEY_HARDCORE to isHardcore
        )
    )

    override fun reportSaveWritten() = send(SlotProtocol.SAVE_WRITTEN, Bundle())

    override fun reportMenuPause(gameId: Long, paused: Boolean) = send(
        SlotProtocol.MENU_PAUSE,
        bundleOf(SlotProtocol.KEY_GAME_ID to gameId, SlotProtocol.KEY_ENABLED to paused)
    )

    override fun reportPadSession(report: PadSessionReport) = send(SlotProtocol.PAD_SESSION, PadSessionWire.toBundle(report))

    override fun reportContentFps(gameId: Long, fps: Int?) = send(
        SlotProtocol.CONTENT_FPS,
        bundleOf(SlotProtocol.KEY_GAME_ID to gameId, SlotProtocol.KEY_FPS to (fps ?: SlotProtocol.NO_FPS))
    )

    override suspend fun cacheForQuit() {
        if (request(SlotProtocol.CACHE_FOR_QUIT, Bundle(), CACHE_TIMEOUT_MS) == null) {
            Logger.warn(TAG, "slot $slotIndex quit cache timed out")
        }
    }

    internal suspend fun request(what: Int, data: Bundle, timeoutMs: Long): Bundle? {
        val requestId = requestIds.incrementAndGet()
        val reply = CompletableDeferred<Bundle>()
        awaitingReplies[requestId] = reply
        data.putInt(SlotProtocol.KEY_REQUEST_ID, requestId)
        send(what, data)
        return try {
            withTimeoutOrNull(timeoutMs) { reply.await() }
        } finally {
            awaitingReplies.remove(requestId)
        }
    }

    internal fun post(what: Int, data: Bundle) = send(what, data)

    override fun endSessionIfOwned(gameId: Long, variantFileId: Long?, skipSaveSync: Boolean) = send(
        SlotProtocol.END_SESSION,
        bundleOf(
            SlotProtocol.KEY_GAME_ID to gameId,
            SlotProtocol.KEY_VARIANT_FILE_ID to (variantFileId ?: SlotProtocol.NONE),
            SlotProtocol.KEY_SKIP_SAVE_SYNC to skipSaveSync
        )
    )

    override fun showResumeOverlay(displayId: Int, onClosed: (shown: Boolean) -> Unit) {
        finishResumeOverlay(shown = true)
        if (!bound) {
            onClosed(false)
            return
        }
        resumeOverlayClosed = onClosed
        send(SlotProtocol.SHOW_RESUME, bundleOf(SlotProtocol.KEY_DISPLAY_ID to displayId))
    }

    private fun finishResumeOverlay(shown: Boolean) {
        val callback = resumeOverlayClosed ?: return
        resumeOverlayClosed = null
        callback(shown)
    }

    override fun release() {
        if (!bound) return
        bound = false
        if (host != null) while (pending.isNotEmpty()) deliver(pending.removeFirst())
        runCatching { context.unbindService(connection) }
        host = null
    }

    private fun send(what: Int, data: Bundle) {
        data.putInt(SlotProtocol.KEY_SLOT, slotIndex)
        val message = Message.obtain(null, what).apply {
            this.data = data
            this.replyTo = this@RemoteGameSessionLink.replyTo
        }
        if (Looper.myLooper() == Looper.getMainLooper()) enqueue(message) else handler.post { enqueue(message) }
    }

    private fun enqueue(message: Message) {
        if (host == null) pending.addLast(message) else deliver(message)
    }

    private fun deliver(message: Message) {
        try {
            host?.send(message) ?: pending.addFirst(message)
        } catch (e: RemoteException) {
            Logger.warn(TAG, "slot $slotIndex message ${message.what} not delivered", e)
        }
    }

    private fun receive(message: Message): Boolean {
        val data = message.data
        when (message.what) {
            SlotProtocol.SESSION_STATE ->
                _playClockStart.value = data.optionalLong(SlotProtocol.KEY_SESSION_START)?.let(Instant::ofEpochMilli)
            SlotProtocol.SAVE_WRITTEN_PUSH -> _saveWrites.tryEmit(Unit)
            SlotProtocol.REPLY -> awaitingReplies[data.getInt(SlotProtocol.KEY_REQUEST_ID)]?.complete(data)
            SlotProtocol.SAVE_AND_CLOSE -> onCloseRequested()
            SlotProtocol.GUIDE_KEY -> calls.onGuideKey(data.getBoolean(SlotProtocol.KEY_PRESSED))
            SlotProtocol.NOTICE -> ResolvedNotice.fromBundle(data)?.let(calls.onNotice)
            SlotProtocol.OPEN_OVERLAY ->
                GameOverlay.entries.find { it.name == data.getString(SlotProtocol.KEY_NAME) }?.let(calls.onOverlay)
            SlotProtocol.RESUME_CLOSED -> finishResumeOverlay(data.getBoolean(SlotProtocol.KEY_SHOWN))
            SlotProtocol.TUNING_STATE -> receiveTuningState(data)
            SlotProtocol.BOOK_STATE -> receiveBook(data.getString(SlotProtocol.KEY_TEXT))
            SlotProtocol.SOCIAL_CONNECTION -> socialClient?.onConnection(data.getBoolean(SlotProtocol.KEY_CONNECTED))
            SlotProtocol.SOCIAL_MESSAGE -> data.getString(SlotProtocol.KEY_TEXT)?.let { socialClient?.onMessage(it) }
            SlotProtocol.SOCIAL_FRIENDS -> data.getString(SlotProtocol.KEY_TEXT)?.let { socialClient?.onFriends(it) }
            else -> return false
        }
        return true
    }

    private fun receiveTuningState(data: Bundle) {
        runCatching {
            _tuningPanel.value = data.getString(SlotProtocol.KEY_TUNING_PANEL)?.let(TuningWire::panel)
            _tuningTargets.value = data.getString(SlotProtocol.KEY_TUNING_TARGETS)?.let(TuningWire::targets)
        }.onFailure { Logger.warn(TAG, "slot $slotIndex could not read tuning state", it) }
    }

    private fun receiveBook(text: String?) {
        runCatching { _book.value = text?.let { BookWire.toSnapshot(it, last = _book.value) } }
            .onFailure { Logger.warn(TAG, "slot $slotIndex could not read the book", it) }
    }

    private companion object {
        const val TAG = "RemoteGameSessionLink"
        const val CACHE_TIMEOUT_MS = 15_000L
    }
}
