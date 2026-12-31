package com.nendo.argosy.ui.retro

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.nendo.argosy.domain.model.RetroCoverColors
import com.nendo.argosy.ui.common.fileImageModel
import com.nendo.argosy.ui.theme.PixelLook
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
class PixelCoverStore(
    private val context: Context,
    private val scope: CoroutineScope,
    private val colors: RetroCoverColors
) {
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
    fun prepare(path: String, size: PixelCoverSize, onFailed: () -> Unit = {}) =
        ask(Key(path, size), onFailed) { data(fileImageModel(path)) }

    /**
     * Makes the picture at [url], which [cover] then finds under [cacheKey]. The key also names the
     * download on disk, and is free of any credentials the url carries.
     */
    fun prepareRemote(url: String, cacheKey: String, size: PixelCoverSize) = ask(Key(cacheKey, size), {}) {
        data(url).diskCacheKey(cacheKey).memoryCachePolicy(CachePolicy.DISABLED)
    }

    private fun ask(key: Key, onFailed: () -> Unit, source: ImageRequest.Builder.() -> Unit) {
        recent.remove(key)
        recent.add(key)
        if (!asked.add(key)) return
        scope.launch {
            val cover = turns.withPermit { make(key.size, source) }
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

    private suspend fun make(
        size: PixelCoverSize,
        source: ImageRequest.Builder.() -> Unit
    ): PixelCover? = makePixelCover(context, size, colors, source)

    private companion object {
        const val KEPT = 180
        const val AT_ONCE = 3
    }
}

private const val SOURCE_SIDE = 384

private suspend fun makePixelCover(
    context: Context,
    size: PixelCoverSize,
    colors: RetroCoverColors,
    source: ImageRequest.Builder.() -> Unit
): PixelCover? = withContext(Dispatchers.Default) {
    val request = ImageRequest.Builder(context)
        .apply(source)
        .size(SOURCE_SIDE)
        .allowHardware(false)
        .build()
    val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@withContext null
    pixelCoverOf(bitmap, size, colors)
}

private class LaunchCover(val path: String, val size: PixelCoverSize, val colors: RetroCoverColors, val cover: PixelCover)

@Volatile
private var launchCover: LaunchCover? = null

/**
 * Makes the cover at [path] ahead of the launch card that draws it.
 */
suspend fun keepLaunchCover(context: Context, path: String) {
    val colors = PixelLook.config.coverColors
    val screen = context.resources.displayMetrics
    val size = RetroCardSize.on(screen.heightPixels / pixelStep(screen.widthPixels, screen.heightPixels)).cover
    launchCover = makePixelCover(context, size, colors) { data(fileImageModel(path)) }
        ?.let { LaunchCover(path, size, colors, it) }
}

/**
 * The cover at [path] in [size] from [keepLaunchCover], or null when that kept another one.
 */
fun keptLaunchCover(path: String?, size: PixelCoverSize): PixelCover? =
    launchCover?.takeIf { it.path == path && it.size == size && it.colors == PixelLook.config.coverColors }?.cover

@Composable
fun rememberPixelCoverStore(): PixelCoverStore {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = PixelLook.config.coverColors
    return remember(context, colors) { PixelCoverStore(context, scope, colors) }
}
