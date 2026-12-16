package com.nendo.argosy.data.wallpaper

import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.app.WallpaperColors
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.animation.PathInterpolator
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.domain.model.isReducedMotion
import com.nendo.argosy.util.Logger
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

private const val TAG = "LockScreenWallpaper"
private const val SURFACE_RELEASE_WAIT_MS = 500L
private const val DRIFT_FRAME_NANOS = 30_000_000L

@AndroidEntryPoint
class LockScreenWallpaperService : WallpaperService() {

    @Inject lateinit var scenes: LockScreenScenes
    @Inject lateinit var artManager: LockScreenArtManager
    @Inject lateinit var displayPrefs: DisplayPreferencesRepository

    override fun onCreateEngine(): Engine = MosaicEngine()

    private inner class MosaicEngine : Engine(), Choreographer.FrameCallback {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val renderThread = HandlerThread("LockScreenWallpaper").apply { start() }
        private val renderer = Handler(renderThread.looper)
        private val keyguard = getSystemService(KeyguardManager::class.java)
        private var preview: Job? = null
        private var scene: LockScreenScene? = null
        private var visible = false
        private var reduceAnimations = false
        private var animating = false
        private var driftDrawnAt = 0L
        private var startedAt = SystemClock.uptimeMillis()
        private val power = getSystemService(PowerManager::class.java)
        private val sweepEase = PathInterpolator(0.2f, 0f, 0f, 1f)
        private var surfaceReady = false
        private var reveal: LockScreenReveal? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            scope.launch {
                scenes.scene.collect { next ->
                    renderer.post {
                        scene = next
                        startedAt = SystemClock.uptimeMillis()
                        markShotReady()
                        update()
                    }
                }
            }
            scope.launch {
                displayPrefs.preferences
                    .map { it.reduceAnimations }
                    .distinctUntilChanged()
                    .collect { reduce ->
                        renderer.post {
                            reduceAnimations = reduce
                            update()
                        }
                    }
            }
            if (isPreview) preview = artManager.prepareLivePreview() else artManager.onLiveWallpaperBound()
        }

        override fun onComputeColors(): WallpaperColors? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                WallpaperColors(Color.valueOf(Color.BLACK), null, null)
            } else {
                null
            }

        override fun onDestroy() {
            preview?.cancel()
            scope.cancel()
            renderer.post { stop() }
            renderThread.quitSafely()
            super.onDestroy()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            renderer.post {
                this.visible = visible
                beginReveal()
                update()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            renderer.post {
                surfaceReady = true
                update()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            val released = CountDownLatch(1)
            val posted = renderer.post {
                visible = false
                surfaceReady = false
                stop()
                released.countDown()
            }
            if (posted) released.await(SURFACE_RELEASE_WAIT_MS, TimeUnit.MILLISECONDS)
            super.onSurfaceDestroyed(holder)
        }

        override fun doFrame(frameTimeNanos: Long) {
            animating = false
            if (scene !is LockScreenScene.Library || frameTimeNanos - driftDrawnAt >= DRIFT_FRAME_NANOS) {
                driftDrawnAt = frameTimeNanos
                draw()
            }
            if (shouldAnimate()) start()
        }

        private fun update() {
            draw()
            if (shouldAnimate()) start() else stop()
        }

        private fun shouldAnimate(): Boolean {
            if (!visible || !mayMove()) return false
            return when (val current = scene) {
                is LockScreenScene.Library -> current.picture.moves
                is LockScreenScene.InGame -> reveal?.isRunning(SystemClock.uptimeMillis()) == true
                null -> false
            }
        }

        private fun mayMove(): Boolean =
            !isReducedMotion(reduceAnimations, ValueAnimator.areAnimatorsEnabled()) &&
                (isPreview || keyguard?.isKeyguardLocked == true)

        private fun beginReveal() {
            reveal = if (visible && power?.isInteractive == true) LockScreenReveal(SystemClock.uptimeMillis()) else null
            markShotReady()
            Logger.debug(TAG, "visibility: visible=$visible awake=${reveal != null} sweeps=${reveal?.reaches == true}")
        }

        private fun markShotReady() {
            if ((scene as? LockScreenScene.InGame)?.picture?.hasShot == true) reveal?.shotReady(SystemClock.uptimeMillis())
        }

        private fun sweptPart(): Float {
            val current = reveal?.takeIf { it.reaches } ?: return 0f
            return if (mayMove()) sweepEase.getInterpolation(current.sweptFraction(SystemClock.uptimeMillis())) else 1f
        }

        private fun start() {
            if (animating) return
            animating = true
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun stop() {
            if (!animating) return
            animating = false
            Choreographer.getInstance().removeFrameCallback(this)
        }

        private fun draw() {
            if (!surfaceReady || !(visible || scene is LockScreenScene.InGame)) return
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                render(canvas)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun render(canvas: Canvas) {
            canvas.drawColor(Color.BLACK)
            when (val current = scene) {
                null -> Unit
                is LockScreenScene.InGame -> current.picture.draw(canvas, sweptPart())
                is LockScreenScene.Library ->
                    current.picture.draw(canvas, (SystemClock.uptimeMillis() - startedAt) / 1000f)
            }
        }
    }
}
