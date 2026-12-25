package com.nendo.argosy.hardware

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.view.Display
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.libretro.slot.GameSlots
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.ScreenInteractivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileDescriptor
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Feeds the LEDs the colors of the screen a game is on, read by a root helper process
 * ([ScreenColorMain]) that runs only while a game is in front and the device is awake.
 */
@Singleton
class RootScreenColors @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ambientLedManager: AmbientLedManager,
    private val screenInteractivity: ScreenInteractivity
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private val pipes = File(context.cacheDir, PIPE_DIR)
    private val isWanted = MutableStateFlow(false)

    private val _isUnusable = MutableStateFlow(false)
    val isUnusable: StateFlow<Boolean> = _isUnusable.asStateFlow()

    init {
        scope.launch {
            if (!GameSlots.isSlotProcess) pipes.deleteRecursively()
            displayToRead().collectLatest { displayId -> if (displayId != null) keepReading(displayId) }
        }
    }

    fun start() {
        isWanted.value = true
    }

    fun stop() {
        isWanted.value = false
    }

    private fun displayToRead(): Flow<Int?> = combine(
        isWanted,
        screenInteractivity.screenOn,
        ambientLedManager.state.map { it.context == AmbientLedContext.IN_GAME }.distinctUntilChanged(),
        gameDisplay()
    ) { wanted, awake, inGame, displayId -> displayId.takeIf { wanted && awake && inGame } }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun gameDisplay(): Flow<Int> = DualScreenManagerHolder.instanceFlow
        .flatMapLatest { it?.emulatorDisplay ?: flowOf(null) }
        .map { it ?: Display.DEFAULT_DISPLAY }

    private suspend fun keepReading(displayId: Int) {
        delay(SETTLE_MS)
        var emptyRuns = 0
        while (emptyRuns < EMPTY_RUNS_ALLOWED) {
            emptyRuns = if (readOnce(displayId)) 0 else emptyRuns + 1
            delay(RESTART_MS)
        }
        Logger.warn(TAG, "no picture of display $displayId through root")
        _isUnusable.value = true
    }

    private suspend fun readOnce(displayId: Int): Boolean {
        pipes.mkdirs()
        val run = SystemClock.elapsedRealtimeNanos()
        val colors = File(pipes, "$run.colors")
        val settings = File(pipes, "$run.settings")
        var reader: FileDescriptor? = null
        return try {
            listOf(colors, settings).forEach { Os.mkfifo(it.absolutePath, OsConstants.S_IRUSR or OsConstants.S_IWUSR) }
            val opened = Os.open(colors.absolutePath, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK, 0)
            reader = opened
            val started = RootShell.run(context, startCommand(context.applicationInfo.sourceDir, displayId, colors, settings))
            Logger.debug(TAG, "reading display $displayId | started=${started?.succeeded}")
            started?.succeeded == true && followColors(opened, settings)
        } catch (e: ErrnoException) {
            Logger.warn(TAG, "screen color pipe failed: ${e.message}")
            false
        } finally {
            LedSettingPipe.close()
            reader?.let { runCatching { Os.close(it) } }
            colors.delete()
            settings.delete()
        }
    }

    private suspend fun followColors(reader: FileDescriptor, settings: File): Boolean {
        val bytes = ByteArray(ScreenColorFrames.BYTES * FRAMES_PER_READ)
        val poll = StructPollfd().apply {
            fd = reader
            events = OsConstants.POLLIN.toShort()
        }
        val giveUpAt = SystemClock.elapsedRealtime() + FIRST_FRAME_MS
        var gotFrame = false
        while (gotFrame || SystemClock.elapsedRealtime() < giveUpAt) {
            currentCoroutineContext().ensureActive()
            Os.poll(arrayOf(poll), POLL_MS)
            val signals = poll.revents.toInt()
            if (signals and OsConstants.POLLIN != 0) {
                val frame = ScreenColorFrames.newest(bytes, Os.read(reader, bytes, 0, bytes.size)) ?: continue
                currentCoroutineContext().ensureActive()
                if (!gotFrame) LedSettingPipe.open(settings)
                gotFrame = true
                ambientLedManager.setInGameColors(frame.first, frame.second)
            } else if (signals and OsConstants.POLLHUP != 0) {
                break
            }
        }
        return gotFrame
    }

    companion object {
        private const val TAG = "RootScreenColors"
        private const val PIPE_DIR = "screen-colors"
        private const val SETTLE_MS = 500L
        private const val RESTART_MS = 2000L
        private const val FIRST_FRAME_MS = 10_000L
        private const val POLL_MS = 500
        private const val EMPTY_RUNS_ALLOWED = 3
        private const val FRAMES_PER_READ = 64

        val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && RootShell.isAvailable

        internal fun startCommand(apk: String, displayId: Int, colors: File, settings: File): String =
            "setsid nohup app_process -Djava.class.path=${RootShell.quote(apk)} /system/bin ${ScreenColorMain::class.java.name} " +
                "$displayId ${RootShell.quote(colors.path)} ${RootShell.quote(settings.path)} > /dev/null 2>&1 < /dev/null &"
    }
}
