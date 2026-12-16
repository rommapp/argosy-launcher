package com.nendo.argosy.ui.notification

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.Display
import com.nendo.argosy.DualScreenManagerHolder
import coil.imageLoader
import coil.request.ImageRequest
import com.nendo.argosy.data.emulator.PresenceEventKind
import com.nendo.argosy.ui.common.fileImageModel
import com.nendo.argosy.data.repository.GameRepository
import coil.request.ErrorResult
import com.nendo.argosy.data.emulator.cover.CoverDrop
import com.nendo.argosy.data.emulator.cover.CoverTick
import com.nendo.argosy.data.emulator.cover.LaunchCoverProfile
import com.nendo.argosy.data.emulator.cover.LaunchCoverProfiles
import com.nendo.argosy.data.emulator.cover.RawScreenCapture
import com.nendo.argosy.data.emulator.cover.coverDrop
import com.nendo.argosy.data.emulator.cover.holdsUntilGameDraws
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.ui.components.launch.LaunchStatusPhase
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Covers an external emulator's start with the launch content for [STATIC_COVER_MS]. On a rooted
 * single-display device, for an emulator with a [LaunchCoverProfile], it covers until the log
 * shows the game's screen, then from the started executable until [coverDrop] gives a reason.
 */
@Singleton
class ExternalLaunchCover @Inject constructor(
    @ApplicationContext private val context: Context,
    private val window: LaunchCoverWindow,
    private val permissionHelper: PermissionHelper,
    private val gameRepository: GameRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun canCover(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Settings.canDrawOverlays(context)

    /**
     * Starts covering and suspends until the cover is on screen, has failed to show, or
     * [COVER_UP_LIMIT_MS] has passed.
     */
    suspend fun begin(gameId: Long?, gameTitle: String?, emulatorPackage: String, backdropPath: String?) {
        job?.cancel()
        val progress = LaunchProgress(gameTitle, LaunchStep.Launching, gameId)
        val startedAtMs = System.currentTimeMillis()
        val settled = CompletableDeferred<Unit>()
        job = scope.launch {
            try {
                cover(progress, emulatorPackage, backdropPath, startedAtMs) { settled.complete(Unit) }
            } finally {
                settled.complete(Unit)
                window.remove()
            }
        }
        withTimeoutOrNull(COVER_UP_LIMIT_MS) { settled.await() }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }

    private suspend fun cover(
        progress: LaunchProgress,
        emulatorPackage: String,
        backdropPath: String?,
        startedAtMs: Long,
        onScreen: () -> Unit
    ) {
        val displayId = DualScreenManagerHolder.instance?.emulatorDisplayId ?: Display.DEFAULT_DISPLAY
        val art = CoverArt(
            coverPath = progress.gameId?.let { gameRepository.coverPath(it) },
            backdropPath = backdropPath
        )
        preload(listOfNotNull(art.backdropPath, art.coverPath))
        if (!window.show(displayId, progress, art, sampling = false, status = LaunchStatusPhase.STARTING)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            withTimeoutOrNull(COVER_UP_LIMIT_MS) { window.awaitDrawn() }
        }
        onScreen()
        val profile = LaunchCoverProfiles.forPackage(emulatorPackage)
        val holds = holdsUntilGameDraws(
            hasProfile = profile != null,
            rooted = RootShell.isAvailable,
            singleDisplay = DualScreenManagerHolder.instance?.isDualScreenDevice?.value != true,
            onDefaultDisplay = displayId == Display.DEFAULT_DISPLAY
        )
        if (profile == null || !holds) {
            delay(STATIC_COVER_MS)
            window.fade()
            return
        }
        val gameScreen = awaitLog(profile.gameScreenMarker, GAME_SCREEN_LIMIT_MS, emulatorPackage, startedAtMs) { true }
        if (gameScreen == null) {
            Logger.info(TAG, "$emulatorPackage held its own screens past ${GAME_SCREEN_LIMIT_MS}ms | showing them")
            window.fade()
        }
        val executable = awaitLog(
            profile.gameStartMarker, EXECUTABLE_WAIT_LIMIT_MS, emulatorPackage, startedAtMs, profile::gameExecutable
        ) ?: return
        Logger.info(TAG, "game executable $executable started | holding the cover")
        if (!window.show(displayId, progress, art, sampling = true, status = LaunchStatusPhase.STARTING)) return
        val drop = hold(executable, emulatorPackage, startedAtMs)
        Logger.info(TAG, "cover down for $executable | reason=$drop")
        window.fade()
    }

    private suspend fun <T : Any> awaitLog(
        marker: String,
        limitMs: Long,
        emulatorPackage: String,
        startedAtMs: Long,
        pick: (String) -> T?
    ): T? = withTimeoutOrNull(limitMs) {
        val since = epochSeconds(startedAtMs)
        var found: T? = null
        while (found == null && inFrontSince(emulatorPackage, startedAtMs)) {
            found = CoverTick.read(rootRun(CoverTick.waitScript(since, marker))).logLines.firstNotNullOfOrNull(pick)
            if (found == null) delay(LOG_POLL_MS)
        }
        found
    }

    private suspend fun hold(executable: String, emulatorPackage: String, startedAtMs: Long): CoverDrop {
        val capture = withContext(Dispatchers.IO) {
            File(File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }, CAPTURE_NAME)
        }
        val heldSinceMs = System.currentTimeMillis()
        delay(HOLD_SETTLE_MS)
        var darkSeen = false
        var executableSeen = false
        var executableGoneSinceMs: Long? = null
        var drop: CoverDrop? = null
        while (drop == null) {
            delay(HOLD_TICK_MS)
            val reading = CoverTick.read(rootRun(CoverTick.holdScript(capture.absolutePath, executable)))
            val points = window.samplePoints.value
            val lit = withContext(Dispatchers.IO) {
                RawScreenCapture.open(capture)?.use { it.countLit(points, LIT_CHANNEL_THRESHOLD) }
            }
            if (points.isNotEmpty() && lit != null && lit < MIN_LIT_POINTS) darkSeen = true
            val nowMs = System.currentTimeMillis()
            val listed = reading.executableCount?.let { it > 0 }
            if (listed == true) executableSeen = true
            executableGoneSinceMs = when (listed) {
                false -> executableGoneSinceMs ?: nowMs
                true -> null
                null -> executableGoneSinceMs
            }
            val executableRunning = listed?.let { running ->
                running || nowMs - (executableGoneSinceMs ?: nowMs) < EXIT_CONFIRM_MS
            }
            drop = coverDrop(
                emulatorInFront = inFrontSince(emulatorPackage, startedAtMs),
                litPoints = lit ?: 0,
                minLitPoints = MIN_LIT_POINTS,
                darkSeen = darkSeen,
                executableSeen = executableSeen,
                executableRunning = executableRunning,
                newestInputAgeMs = reading.newestInputAgeMs,
                heldForMs = System.currentTimeMillis() - heldSinceMs,
                capMs = HOLD_CAP_MS
            )
        }
        withContext(Dispatchers.IO) { capture.delete() }
        return drop
    }

    private suspend fun preload(paths: List<String>) {
        withTimeoutOrNull(PRELOAD_LIMIT_MS) {
            paths.forEach { path ->
                val request = ImageRequest.Builder(context).data(fileImageModel(path)).build()
                val result = context.imageLoader.execute(request)
                if (result is ErrorResult) Logger.warn(TAG, "preload: $path could not be decoded", result.throwable)
            }
        }
    }

    private suspend fun rootRun(script: String): List<String> = withContext(Dispatchers.IO) {
        RootShell.run(context, script)?.output.orEmpty()
    }

    private suspend fun inFrontSince(emulatorPackage: String, sinceMs: Long): Boolean = withContext(Dispatchers.IO) {
        val latest = permissionHelper.presenceEvents(context, sinceMs, System.currentTimeMillis())
            .lastOrNull { it.kind == PresenceEventKind.ACTIVITY_RESUMED }
        latest == null || latest.packageName == emulatorPackage
    }

    private fun epochSeconds(epochMs: Long): String =
        String.format(Locale.ROOT, "%d.%03d", epochMs / 1000, epochMs % 1000)

    private companion object {
        const val TAG = "LaunchCover"
        const val STATIC_COVER_MS = 2_000L
        const val COVER_UP_LIMIT_MS = 1_000L
        const val PRELOAD_LIMIT_MS = 400L
        const val GAME_SCREEN_LIMIT_MS = 8_000L
        const val LOG_POLL_MS = 500L
        const val EXECUTABLE_WAIT_LIMIT_MS = 180_000L
        const val HOLD_TICK_MS = 500L
        const val HOLD_SETTLE_MS = 1_500L
        const val EXIT_CONFIRM_MS = 5_000L
        const val HOLD_CAP_MS = 30_000L
        const val MIN_LIT_POINTS = 2
        const val LIT_CHANNEL_THRESHOLD = 40
        const val CAPTURE_DIR = "launch-cover"
        const val CAPTURE_NAME = "screen.raw"
    }
}
