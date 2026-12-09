package com.nendo.argosy.libretro.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.util.Log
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * State and loading for [GameArrival]: the cover and backdrop it draws, whether they are ready,
 * and whether the game has revealed. On API 30+ it turns the translucent game window opaque after
 * the first draw that follows readiness, or after [READY_LIMIT_MS].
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

    fun start(gameId: Long, backdrop: String?) {
        load(gameId, backdrop)
        becomeOpaqueAfterFirstDraw()
    }

    private fun load(gameId: Long, backdrop: String?) {
        if (gameId <= 0 && backdrop == null) {
            ready = true
            return
        }
        scope.launch {
            val cover = if (gameId > 0) gameRepository.coverPath(gameId) else null
            listOfNotNull(cover, backdrop).forEach { preload(it) }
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
                snapshotFlow { ready || revealed }.first { it }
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
    }
}
