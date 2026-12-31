package com.nendo.argosy.ui.retro

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import com.nendo.argosy.ui.common.fileImageModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Pixel covers made from the app's own covers as they are asked for. It keeps the ones asked for
 * most recently.
 */
class PixelCoverStore(private val context: Context, private val scope: CoroutineScope) {
    private data class Key(val path: String, val size: PixelCoverSize)

    private val ready = mutableStateMapOf<Key, PixelCover>()
    private val recent = LinkedHashSet<Key>()
    private val asked = HashSet<Key>()
    private val turns = Semaphore(AT_ONCE)

    /**
     * The cover at [path], or null until it is made.
     */
    fun cover(path: String?, size: PixelCoverSize): PixelCover? = path?.let { ready[Key(it, size)] }

    /**
     * Makes the cover at [path] unless it is here or on its way. [onFailed] is told when the picture
     * can't be read.
     */
    fun prepare(path: String, size: PixelCoverSize, onFailed: () -> Unit = {}) {
        val key = Key(path, size)
        recent.remove(key)
        recent.add(key)
        if (!asked.add(key)) return
        scope.launch {
            val cover = turns.withPermit { make(key) }
            if (cover == null) {
                asked.remove(key)
                onFailed()
                return@launch
            }
            ready[key] = cover
            forgetOldest()
        }
    }

    private fun forgetOldest() {
        while (recent.size > KEPT) {
            val oldest = recent.first()
            recent.remove(oldest)
            asked.remove(oldest)
            ready.remove(oldest)
        }
    }

    private suspend fun make(key: Key): PixelCover? = withContext(Dispatchers.Default) {
        val request = ImageRequest.Builder(context)
            .data(fileImageModel(key.path))
            .size(SOURCE_SIDE)
            .allowHardware(false)
            .build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@withContext null
        pixelCoverOf(bitmap, key.size)
    }

    private companion object {
        const val SOURCE_SIDE = 384
        const val KEPT = 180
        const val AT_ONCE = 3
    }
}

@Composable
fun rememberPixelCoverStore(): PixelCoverStore {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context) { PixelCoverStore(context, scope) }
}
