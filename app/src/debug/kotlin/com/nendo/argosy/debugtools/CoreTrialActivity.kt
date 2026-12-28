package com.nendo.argosy.debugtools

import android.os.Bundle
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.nendo.argosy.data.netplay.RealLibretroNetplayOps
import com.swordfish.libretrodroid.ConsoleClock
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.LinkedGames
import com.swordfish.libretrodroid.Variable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.CRC32

/**
 * Debug-only screen that checks the built-in player with a core and game from the app's `core-trial`
 * folder, without a play session, and logs the results under `CoreTrial`.
 *
 * `am start -n com.nendo.argosy.debug/com.nendo.argosy.debugtools.CoreTrialActivity --es core <file>
 * --es game <file> [--es options key=value;key=value] [--es second <file> --es presses <name>
 * --es saves <file>;<file> --ei frames <count> --ez paced true --ei export <frame>]`
 *
 * One game with `frames` only has the time of that many frames measured. With a second game both run
 * linked and [LinkTrial] replays `<name>.presses`. With `--es role` as well the match is played against
 * another device by [LinkMatchTrial]. `--ei crowded <count>` lets that many loads of a linked core find
 * no free memory near its library, and needs a freshly started app.
 * `--es clocks <seconds>,<offset>;<seconds>,<offset>` gives each linked console its player's time.
 */
class CoreTrialActivity : ComponentActivity() {

    private val folder by lazy { File(filesDir, "core-trial") }
    private lateinit var view: GLRetroView
    @Volatile private var cpuNanos = 0.0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Os.setenv("LINK_PLAY_CROWDED", intent.getIntExtra("crowded", 0).toString(), true)
        val data = GLRetroViewData(this).apply {
            coreFilePath = File(folder, requireNotNull(intent.getStringExtra("core"))).path
            gameFilePath = File(folder, requireNotNull(intent.getStringExtra("game"))).path
            systemDirectory = folder.path
            savesDirectory = folder.path
            variables = intent.getStringExtra("options").orEmpty().split(';').filter { it.isNotBlank() }
                .map { Variable(it.substringBefore('='), it.substringAfter('=')) }.toTypedArray()
            linkedGames = intent.getStringExtra("second")?.let {
                val localConsole = if (intent.getStringExtra("role") == "guest") 1 else 0
                LinkedGames(coreFilePath!!, listOf(gameFilePath!!, File(folder, it).path), localConsole, clocks())
            }
        }
        view = GLRetroView(this, data)
        view.netplayTick = RealLibretroNetplayOps::renderFrameOnly
        lifecycle.addObserver(view)
        setContentView(view)
        lifecycleScope.launch(Dispatchers.Default) {
            if (intent.hasExtra("role")) {
                delay(SETTLE_MS)
                LinkMatchTrial(view, folder, intent, this).run()
            } else if (intent.hasExtra("rounds")) {
                delay(SETTLE_MS)
                LinkTrial(view, folder, intent.getStringExtra("presses").orEmpty()).rounds(
                    state = File(folder, intent.getStringExtra("start").orEmpty()),
                    from = intent.getIntExtra("from", 0).toLong(),
                    frames = intent.getIntExtra("frames", STEPS),
                    rounds = intent.getIntExtra("rounds", 1)
                )
            } else if (data.linkedGames != null) {
                delay(SETTLE_MS)
                val saves = intent.getStringExtra("saves").orEmpty().split(';').map { File(folder, it).takeIf(File::isFile) }
                LinkTrial(view, folder, intent.getStringExtra("presses").orEmpty())
                    .run(
                        saves, intent.getIntExtra("frames", STEPS), intent.getBooleanExtra("paced", false),
                        exportAt = intent.getIntExtra("export", -1).toLong()
                    )
            } else if (intent.hasExtra("frames")) {
                step(SETTLE_STEPS)
                log("steps", step(intent.getIntExtra("frames", STEPS)), "cpu=%.2f".format(cpuNanos / NANOS_PER_MS))
            } else {
                checkSteps()
                checkPlay()
                checkRewind()
            }
            Log.i(TAG, "done")
            withContext(Dispatchers.Main) { finish() }
        }
    }

    private fun clocks(): List<ConsoleClock>? = intent.getStringExtra("clocks")?.split(';')?.map {
        ConsoleClock(it.substringBefore(',').toLong(), it.substringAfter(',').toInt())
    }

    private suspend fun checkSteps() {
        val times = step(STEPS)
        val state = view.serializeState()
        log("steps", times, "state=${state.size}/${hash(state)} sram=${hash(view.serializeSRAM())}")
        step(STEPS / 3)
        val first = hash(view.serializeState())
        val loaded = view.unserializeState(state)
        step(STEPS / 3)
        val again = hash(view.serializeState())
        Log.i(TAG, "state loaded=$loaded replayed=$first repeated=$again same=${first == again}")
    }

    private suspend fun step(frames: Int): List<Long> {
        val times = ArrayList<Long>(frames)
        val finished = CompletableDeferred<Unit>()
        var cpuAtStart = 0L
        view.netplayTick = {
            if (times.isEmpty()) cpuAtStart = SystemClock.currentThreadTimeMillis()
            if (times.size < frames) {
                val pressed = if (times.size % PRESS_EVERY < PRESS_FRAMES) START or A else 0
                RealLibretroNetplayOps.setInputPortState(0, pressed)
                val startedAt = System.nanoTime()
                RealLibretroNetplayOps.stepForNetplay(view)
                times += System.nanoTime() - startedAt
            } else if (!finished.isCompleted) {
                cpuNanos = (SystemClock.currentThreadTimeMillis() - cpuAtStart) * NANOS_PER_MS / frames
                finished.complete(Unit)
            }
        }
        finished.await()
        view.netplayTick = RealLibretroNetplayOps::renderFrameOnly
        return times
    }

    private suspend fun checkPlay() {
        view.netplayTick = null
        delay(SETTLE_MS)
        val gaps = ArrayList<Long>()
        var last = 0L
        val counting = lifecycleScope.launch(Dispatchers.Default) {
            view.getGLRetroEvents().collect {
                val now = System.nanoTime()
                if (last != 0L) gaps += now - last
                last = now
            }
        }
        delay(PLAY_MS)
        counting.cancel()
        log("play", gaps, "drawn=%.2f/s".format(gaps.size * NANOS_PER_SECOND / gaps.sum()))
    }

    private suspend fun checkRewind() {
        view.initRewindBuffer(REWIND_SLOTS, REWIND_BYTES)
        view.rewindEnabled = true
        delay(REWIND_FILL_MS)
        val filled = view.getRewindBufferValidCount()
        view.isRewinding = true
        delay(REWIND_MS)
        view.isRewinding = false
        Log.i(TAG, "rewind filled=$filled left=${view.getRewindBufferValidCount()}")
        view.rewindEnabled = false
        view.destroyRewindBuffer()
    }

    private fun log(name: String, nanos: List<Long>, rest: String) {
        val sorted = nanos.sorted()
        val ms = { value: Double -> "%.2f".format(value / NANOS_PER_MS) }
        Log.i(TAG, "$name count=${nanos.size} average=${ms(nanos.average())} p99=${ms(sorted[sorted.size * 99 / 100].toDouble())} $rest")
    }

    private fun hash(bytes: ByteArray): String = "%08x".format(CRC32().apply { update(bytes) }.value)

    override fun onDestroy() {
        view.destroyNative()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "CoreTrial"
        const val STEPS = 1800
        const val SETTLE_STEPS = 300
        const val PRESS_EVERY = 120
        const val PRESS_FRAMES = 6
        const val START = 1 shl 3
        const val A = 1 shl 8
        const val SETTLE_MS = 2000L
        const val PLAY_MS = 20_000L
        const val REWIND_SLOTS = 600
        const val REWIND_BYTES = 200L * 1024 * 1024
        const val REWIND_FILL_MS = 6000L
        const val REWIND_MS = 2000L
        const val NANOS_PER_MS = 1_000_000.0
        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}
