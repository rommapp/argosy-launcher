package com.nendo.argosy.libretro.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.ViewTreeObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.OneShotPreDrawListener
import coil.imageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.common.fileImageModel
import com.nendo.argosy.ui.retro.keepLaunchCover
import com.nendo.argosy.ui.theme.PixelLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * State and loading for [GameArrival]: the cover and backdrop it draws, whether they are ready,
 * and whether the game has revealed. The window's first draw waits for them, up to
 * [READY_LIMIT_MS]. On API 30+ the translucent window then turns opaque.
 */
class GameArrivalController(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val gameRepository: GameRepository
) {
    var revealed by mutableStateOf(false)
    var coverPath by mutableStateOf<String?>(null)
        private set
    var backdropPath by mutableStateOf<String?>(null)
        private set
    var ready by mutableStateOf(false)
        private set
    var shown by mutableStateOf(false)
        private set

    fun start(gameId: Long, backdrop: String?) {
        load(gameId, backdrop)
        holdFirstDraw()
        becomeOpaqueAfterFirstDraw()
    }

    private fun holdFirstDraw() {
        val observed = activity.window.decorView
        var latest = 0L
        var readyDraws = 0
        observed.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (latest == 0L) latest = SystemClock.uptimeMillis() + READY_LIMIT_MS
                if (ready) readyDraws++
                val shows = readyDraws > DRAWS_TO_COMPOSE || SystemClock.uptimeMillis() > latest
                if (shows) {
                    observed.viewTreeObserver.removeOnPreDrawListener(this)
                    shown = true
                } else {
                    observed.postInvalidateOnAnimation()
                }
                return shows
            }
        })
    }

    private fun load(gameId: Long, backdrop: String?) {
        if (gameId <= 0 && backdrop == null) {
            ready = true
            return
        }
        scope.launch(Dispatchers.IO) {
            val cover = if (gameId > 0) gameRepository.coverPath(gameId) else null
            coroutineScope {
                listOfNotNull(cover, backdrop).forEach { launch { preload(it) } }
                if (cover != null && PixelLook.isOn) launch { keepLaunchCover(activity, cover) }
            }
            coverPath = cover
            backdropPath = backdrop
            ready = true
        }
    }

    private suspend fun preload(path: String) {
        val request = ImageRequest.Builder(activity).data(fileImageModel(path)).build()
        val result = activity.imageLoader.execute(request)
        if (result is ErrorResult) Log.w(TAG, "preload: $path could not be decoded", result.throwable)
    }

    private fun becomeOpaqueAfterFirstDraw() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        scope.launch {
            withTimeoutOrNull(READY_LIMIT_MS) {
                snapshotFlow { shown }.first { it }
            }
            val decor = activity.window.decorView
            OneShotPreDrawListener.add(decor) {
                decor.post {
                    activity.window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
                    activity.setTranslucent(false)
                }
            }
            decor.invalidate()
        }
    }

    private companion object {
        const val TAG = "GameArrival"
        const val READY_LIMIT_MS = 1_500L
        const val DRAWS_TO_COMPOSE = 8
    }
}
