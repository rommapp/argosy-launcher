package com.nendo.argosy.libretro.slot

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.core.os.bundleOf
import com.nendo.argosy.core.notification.MilestoneNoticeReports
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.background.TaskSnapshots
import com.nendo.argosy.hardware.PerformanceProfileSession
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.hardware.TuningPanel
import com.nendo.argosy.hardware.pad.VpadSessionPublisher
import kotlinx.coroutines.flow.combine
import org.json.JSONObject
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.GameDocumentLoader
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.libretro.slot.SlotProtocol.optionalLong
import com.nendo.argosy.ui.screens.gamedetail.GameDocument
import com.nendo.argosy.ui.screens.gamedetail.components.RomMDocumentRemote
import com.nendo.argosy.ui.screens.running.ResumeOverlay
import com.nendo.argosy.util.Logger
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Argosy's main process end of every game slot. It applies a slot's session calls to the one
 * [PlaySessionTracker], keeps [SlotRegistry] current, and ends the session of a slot whose process
 * dies while it owns it, so the save on disk is still cached and synced.
 */
@AndroidEntryPoint
class SlotHostService : Service() {

    @Inject lateinit var tracker: PlaySessionTracker
    @Inject lateinit var registry: SlotRegistry
    @Inject lateinit var resumeOverlay: ResumeOverlay
    @Inject lateinit var gameRepository: GameRepository
    @Inject lateinit var romMRepository: RomMRepository
    @Inject lateinit var documentLoader: GameDocumentLoader
    @Inject lateinit var tuning: PerformanceProfileSession
    @Inject lateinit var padSessions: VpadSessionPublisher
    @Inject lateinit var socialRelay: SlotSocialRelay
    @Inject lateinit var bookRelay: SlotBookRelay

    private val documentRemote by lazy { RomMDocumentRemote(gameRepository, romMRepository) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val messenger = Messenger(Handler(Looper.getMainLooper()) { message -> receive(message) })
    private var tuningState = Bundle()

    override fun onCreate() {
        super.onCreate()
        socialRelay.start(scope, socialSlots())
        bookRelay.start(scope, bookSlots())
        scope.launch { tracker.playClockStart.collect { pushSessionState() } }
        scope.launch {
            combine(tuning.panel, tuning.saveTargets) { panel, targets -> tuningBundle(panel, targets) }
                .collect { state ->
                    tuningState = state
                    registry.slots.value.keys.forEach { send(it, SlotProtocol.TUNING_STATE, Bundle(state)) }
                }
        }
        scope.launch {
            tracker.saveWrites.collect {
                ownerSlot()?.let { send(it, SlotProtocol.SAVE_WRITTEN_PUSH, Bundle()) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun receive(message: Message): Boolean {
        val data = message.data ?: return false
        val slotIndex = data.getInt(SlotProtocol.KEY_SLOT, -1)
        if (slotIndex < 1) return false
        when (message.what) {
            SlotProtocol.REGISTER -> register(slotIndex, data, message.replyTo ?: return false)
            SlotProtocol.START_SESSION -> {
                val hardcore = data.getBoolean(SlotProtocol.KEY_HARDCORE)
                registry.update(slotIndex) { it.copy(hardcore = hardcore) }
                startSession(data)
            }
            SlotProtocol.RESUMED -> {
                ResumedGameRouter.claim(
                    owner = resumedOwner(slotIndex),
                    calls = ResumedGameCalls(
                        onGuideKey = { pressed ->
                            send(slotIndex, SlotProtocol.GUIDE_KEY, bundleOf(SlotProtocol.KEY_PRESSED to pressed))
                        },
                        onNotice = { notice -> send(slotIndex, SlotProtocol.NOTICE, notice.toBundle()) },
                        onOverlay = { overlay ->
                            send(slotIndex, SlotProtocol.OPEN_OVERLAY, bundleOf(SlotProtocol.KEY_NAME to overlay.name))
                        }
                    )
                )
                if (owns(slotIndex)) tracker.onBuiltInGameResumed()
            }
            SlotProtocol.PAUSED -> {
                ResumedGameRouter.release(resumedOwner(slotIndex))
                if (owns(slotIndex)) tracker.onBuiltInGamePaused()
            }
            SlotProtocol.SPECTATING ->
                if (owns(slotIndex)) tracker.onSpectatingChanged(data.getBoolean(SlotProtocol.KEY_ENABLED))
            SlotProtocol.UPDATE_HARDCORE -> {
                val hardcore = data.getBoolean(SlotProtocol.KEY_HARDCORE)
                registry.update(slotIndex) { it.copy(hardcore = hardcore) }
                tracker.updateSessionHardcore(
                    data.getLong(SlotProtocol.KEY_GAME_ID),
                    data.optionalLong(SlotProtocol.KEY_VARIANT_FILE_ID),
                    hardcore
                )
            }
            SlotProtocol.SAVE_WRITTEN -> if (owns(slotIndex)) tracker.reportSaveWritten()
            SlotProtocol.CACHE_FOR_QUIT -> scope.launch {
                if (owns(slotIndex)) cacheSessionForQuit(tracker)
                reply(slotIndex, data, Bundle())
            }
            SlotProtocol.DOCUMENTS -> scope.launch {
                val documents = documentRemote.documents(data.getLong(SlotProtocol.KEY_GAME_ID))
                reply(slotIndex, data, documentsToBundle(documents))
            }
            SlotProtocol.DOCUMENT_FETCH -> scope.launch {
                val path = data.getBundle(SlotProtocol.KEY_DOCUMENT)?.toGameDocument()?.let { cachedPath(it) }
                reply(slotIndex, data, bundleOf(SlotProtocol.KEY_PATH to path))
            }
            SlotProtocol.DOCUMENT_PROGRESS -> scope.launch {
                val progress = documentRemote.readingProgress(
                    data.getLong(SlotProtocol.KEY_ROM_ID),
                    data.getLong(SlotProtocol.KEY_FILE_ID)
                )
                reply(slotIndex, data, progress?.let { bundleOf(SlotProtocol.KEY_PROGRESS to it) } ?: Bundle())
            }
            SlotProtocol.DOCUMENT_PROGRESS_SAVE -> scope.launch {
                documentRemote.saveReadingProgress(
                    romId = data.getLong(SlotProtocol.KEY_ROM_ID),
                    fileId = data.getLong(SlotProtocol.KEY_FILE_ID),
                    progress = data.getFloat(SlotProtocol.KEY_PROGRESS),
                    lastPage = data.getInt(SlotProtocol.KEY_LAST_PAGE, NO_PAGE).takeIf { it != NO_PAGE }
                )
            }
            SlotProtocol.END_SESSION -> {
                endBuiltInSessionIfOwned(
                    tracker,
                    data.getLong(SlotProtocol.KEY_GAME_ID),
                    data.optionalLong(SlotProtocol.KEY_VARIANT_FILE_ID),
                    data.getBoolean(SlotProtocol.KEY_SKIP_SAVE_SYNC)
                )
                val ended = registry.slots.value[slotIndex]
                ended?.let { forgetFrame(it.taskId) }
                registry.remove(slotIndex)
                padSessions.onSlotGone(slotIndex)
                socialRelay.onSlotGone(slotIndex)
                bookRelay.onSlotGone(slotIndex)
                ended?.let { retireProcess(it) }
            }
            SlotProtocol.SHOW_RESUME -> showResume(slotIndex, data.getInt(SlotProtocol.KEY_DISPLAY_ID))
            SlotProtocol.CONTENT_FPS -> scope.launch {
                val fps = data.getInt(SlotProtocol.KEY_FPS, SlotProtocol.NO_FPS).takeIf { it != SlotProtocol.NO_FPS }
                tuning.reportContentFps(data.getLong(SlotProtocol.KEY_GAME_ID), fps)
            }
            SlotProtocol.MENU_PAUSE -> scope.launch {
                tuning.reportMenuPause(data.getLong(SlotProtocol.KEY_GAME_ID), data.getBoolean(SlotProtocol.KEY_ENABLED))
            }
            SlotProtocol.PAD_SESSION -> PadSessionWire.fromBundle(data)?.let { padSessions.onSlotReport(slotIndex, it) }
            SlotProtocol.TUNING_CALL -> scope.launch {
                reply(slotIndex, data, bundleOf(SlotProtocol.KEY_OK to runTuningCall(tuning, data)))
            }
            SlotProtocol.BOOK_CALL -> data.getString(SlotProtocol.KEY_TEXT)?.let(bookRelay::onCall)
            SlotProtocol.BOOK_REFRESH -> scope.launch {
                reply(slotIndex, data, bundleOf(SlotProtocol.KEY_OK to bookRelay.refresh()))
            }
            SlotProtocol.SOCIAL_SEND -> data.getString(SlotProtocol.KEY_TEXT)?.let { socialRelay.onSend(slotIndex, it) }
            SlotProtocol.SOCIAL_FRIENDS_WANTED -> socialRelay.onFriendsWanted(slotIndex)
            SlotProtocol.MILESTONE_NOTICE_ENDED -> data.getString(SlotProtocol.KEY_NOTICE_ID)?.let {
                MilestoneNoticeReports.ended(it, data.getInt(SlotProtocol.KEY_NAMED))
            }
            else -> return false
        }
        return true
    }

    private fun register(slotIndex: Int, data: Bundle, client: Messenger) {
        val slot = LiveSlot(
            slotIndex = slotIndex,
            pid = data.getInt(SlotProtocol.KEY_PID),
            taskId = data.getInt(SlotProtocol.KEY_TASK_ID),
            gameId = data.getLong(SlotProtocol.KEY_GAME_ID),
            variantFileId = data.optionalLong(SlotProtocol.KEY_VARIANT_FILE_ID),
            platformSlug = data.getString(SlotProtocol.KEY_PLATFORM),
            startedAtMillis = data.getLong(SlotProtocol.KEY_STARTED_AT),
            hardcore = data.getBoolean(SlotProtocol.KEY_HARDCORE)
        )
        registry.put(slot, client)
        try {
            client.binder.linkToDeath({ onSlotDied(slot) }, 0)
        } catch (e: RemoteException) {
            onSlotDied(slot)
            return
        }
        pushSessionState()
        send(slotIndex, SlotProtocol.TUNING_STATE, Bundle(tuningState))
        socialRelay.onRegistered(slotIndex)
        bookRelay.onRegistered(slotIndex)
        Logger.debug(TAG, "slot $slotIndex holds game ${slot.gameId} in pid ${slot.pid}")
    }

    private fun onSlotDied(slot: LiveSlot) {
        scope.launch {
            Logger.warn(TAG, "slot ${slot.slotIndex} process ${slot.pid} died holding game ${slot.gameId}")
            if (registry.slots.value[slot.slotIndex]?.pid == slot.pid) {
                registry.remove(slot.slotIndex)
                padSessions.onSlotGone(slot.slotIndex)
                socialRelay.onSlotGone(slot.slotIndex)
                bookRelay.onSlotGone(slot.slotIndex)
                ResumedGameRouter.release(resumedOwner(slot.slotIndex))
                registry.reportDied(slot)
            }
            endBuiltInSessionIfOwned(tracker, slot.gameId, slot.variantFileId, skipSaveSync = false)
            removeTask(slot.taskId)
            forgetFrame(slot.taskId)
        }
    }

    private fun socialSlots() = object : SlotSocialRelay.Slots {
        override fun live(): Set<Int> = registry.slots.value.keys

        override fun onConnection(slotIndex: Int, connected: Boolean) =
            send(slotIndex, SlotProtocol.SOCIAL_CONNECTION, bundleOf(SlotProtocol.KEY_CONNECTED to connected))

        override fun onMessage(slotIndex: Int, text: String) =
            send(slotIndex, SlotProtocol.SOCIAL_MESSAGE, bundleOf(SlotProtocol.KEY_TEXT to text))

        override fun onFriends(slotIndex: Int, friends: String) =
            send(slotIndex, SlotProtocol.SOCIAL_FRIENDS, bundleOf(SlotProtocol.KEY_TEXT to friends))
    }

    private fun bookSlots() = object : SlotBookRelay.Slots {
        override fun live(): Set<Int> = registry.slots.value.keys

        override fun onBook(slotIndex: Int, book: String?) =
            send(slotIndex, SlotProtocol.BOOK_STATE, bundleOf(SlotProtocol.KEY_TEXT to book))
    }

    private fun showResume(slotIndex: Int, displayId: Int) {
        val shown = resumeOverlay.show(displayId) {
            send(slotIndex, SlotProtocol.RESUME_CLOSED, bundleOf(SlotProtocol.KEY_SHOWN to true))
        }
        if (!shown) send(slotIndex, SlotProtocol.RESUME_CLOSED, bundleOf(SlotProtocol.KEY_SHOWN to false))
    }

    private fun retireProcess(slot: LiveSlot) {
        val pid = processToRetire(slot, android.os.Process.myPid()) ?: return
        Logger.debug(TAG, "slot ${slot.slotIndex} closed game ${slot.gameId}, ending its process $pid")
        android.os.Process.killProcess(pid)
    }

    private fun resumedOwner(slotIndex: Int): String = ResumedGameRouter.ownerOf(slotIndex)

    private fun forgetFrame(taskId: Int) {
        val context = applicationContext
        scope.launch(Dispatchers.IO) { TaskSnapshots.deleteGameFrame(context, taskId) }
    }

    private fun removeTask(taskId: Int) {
        val activityManager = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        activityManager.appTasks
            .firstOrNull { task -> runCatching { task.taskInfo.taskId }.getOrNull() == taskId }
            ?.let { task -> runCatching { task.finishAndRemoveTask() } }
    }

    private fun startSession(data: Bundle) {
        tracker.startSession(
            gameId = data.getLong(SlotProtocol.KEY_GAME_ID),
            emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
            coreName = data.getString(SlotProtocol.KEY_CORE_NAME),
            isHardcore = data.getBoolean(SlotProtocol.KEY_HARDCORE),
            isNewGame = data.getBoolean(SlotProtocol.KEY_NEW_GAME),
            isNetplayGuest = data.getBoolean(SlotProtocol.KEY_NETPLAY_GUEST),
            variantFileId = data.optionalLong(SlotProtocol.KEY_VARIANT_FILE_ID),
            origin = runCatching { LaunchOrigin.valueOf(data.getString(SlotProtocol.KEY_ORIGIN).orEmpty()) }
                .getOrDefault(LaunchOrigin.INTERNAL)
        )
    }

    private fun owns(slotIndex: Int): Boolean = ownerSlot() == slotIndex

    private fun ownerSlot(): Int? {
        val session = tracker.activeSession.value ?: return null
        if (session.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE) return null
        return registry.slots.value.values
            .firstOrNull { it.gameId == session.gameId && it.variantFileId == session.variantFileId }
            ?.slotIndex
    }

    private fun pushSessionState() {
        val session = tracker.activeSession.value
        val owner = ownerSlot()
        registry.slots.value.keys.forEach { slotIndex ->
            val start = if (slotIndex == owner && session != null) tracker.playClockStart.value?.toEpochMilli() else null
            send(slotIndex, SlotProtocol.SESSION_STATE, bundleOf(SlotProtocol.KEY_SESSION_START to (start ?: SlotProtocol.NONE)))
        }
    }

    private suspend fun cachedPath(document: GameDocument): String? = withContext(Dispatchers.IO) {
        document.localPath?.takeIf { java.io.File(it).isFile }?.let { return@withContext it }
        if (!romMRepository.isConnected()) romMRepository.initialize()
        documentLoader.cacheDocument(document.rommFileId, document.remoteUrl, document.fileName)?.path
    }

    private fun reply(slotIndex: Int, request: Bundle, payload: Bundle) {
        payload.putInt(SlotProtocol.KEY_REQUEST_ID, request.getInt(SlotProtocol.KEY_REQUEST_ID))
        send(slotIndex, SlotProtocol.REPLY, payload)
    }

    private fun send(slotIndex: Int, what: Int, data: Bundle) {
        val client = registry.client(slotIndex) ?: return
        try {
            client.send(Message.obtain(null, what).apply { this.data = data })
        } catch (e: RemoteException) {
            Logger.warn(TAG, "slot $slotIndex unreachable for message $what", e)
        }
    }

    private companion object {
        const val TAG = "SlotHostService"
    }
}

internal fun processToRetire(slot: LiveSlot, myPid: Int): Int? =
    slot.pid.takeIf { it > 0 && it != myPid }

internal fun tuningBundle(panel: TuningPanel?, targets: SaveTargets?): Bundle = bundleOf(
    SlotProtocol.KEY_TUNING_PANEL to panel?.let(TuningWire::panel),
    SlotProtocol.KEY_TUNING_TARGETS to targets?.let(TuningWire::targets)
)

private suspend fun runTuningCall(controls: PerformanceTuningControls, data: Bundle): Boolean =
    TuningCall(
        op = data.getString(SlotProtocol.KEY_TUNING_OP),
        profileId = data.getString(SlotProtocol.KEY_PROFILE_ID),
        limitsJson = data.getString(SlotProtocol.KEY_LIMITS),
        name = data.getString(SlotProtocol.KEY_NAME),
        enabled = data.getBoolean(SlotProtocol.KEY_ENABLED),
        fps = data.getInt(SlotProtocol.KEY_FPS)
    ).runOn(controls)

internal data class TuningCall(
    val op: String?,
    val profileId: String? = null,
    val limitsJson: String? = null,
    val name: String? = null,
    val enabled: Boolean = false,
    val fps: Int = 0
) {
    suspend fun runOn(controls: PerformanceTuningControls): Boolean = when (op) {
        SlotProtocol.TUNING_PICK -> profileId?.let { controls.pick(it) } ?: false
        SlotProtocol.TUNING_SET_LIMITS -> limitsJson?.let { controls.setLimits(TuningWire.limits(JSONObject(it))) } ?: false
        SlotProtocol.TUNING_SAVE_AS_NEW -> name?.let { controls.saveAsNew(it) } ?: false
        SlotProtocol.TUNING_SET_THIS_GAME -> controls.setThisGame(enabled)
        SlotProtocol.TUNING_SAVE_DEVICE -> controls.saveDeviceSettings()
        SlotProtocol.TUNING_SET_AUTO -> controls.setAuto(enabled)
        SlotProtocol.TUNING_SET_AUTO_TARGET -> controls.setAutoTarget(fps)
        else -> false
    }
}
