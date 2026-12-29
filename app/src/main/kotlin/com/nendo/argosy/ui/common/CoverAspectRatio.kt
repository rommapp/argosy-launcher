package com.nendo.argosy.ui.common

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import com.nendo.argosy.data.cache.uprightBox3dFile
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Process-wide cache of cover-image aspect ratios (width / height) keyed by the
 * absolute file path. Decoding only the image bounds is cheap, but doing it for
 * every visible cover on every recomposition/scroll would still be wasteful, so
 * resolved ratios are memoized here and shared across the whole app.
 */
private val aspectRatioCache = ConcurrentHashMap<String, Float>()

@Composable
fun rememberGameArtAspectRatio(
    game: com.nendo.argosy.ui.screens.home.HomeGameUi,
    useBoxArt: Boolean,
    coverPath: String?,
    fallback: Float
): Float {
    val box3d = game.box3dPath?.takeIf { useBoxArt }
    return if (box3d != null) {
        rememberBox3dAspectRatio(box3d, fallback)
    } else {
        game.coverAspectRatio ?: rememberCoverAspectRatio(coverPath, fallback)
    }
}

/**
 * Resolves the real aspect ratio (width / height) of a cover image so that box
 * art can be laid out at its native proportions instead of a forced shape.
 *
 * Returns [fallback] immediately (the configured box-art shape ratio) and, for
 * local files, decodes the image bounds off the main thread. Once known, the
 * ratio is cached and the caller recomposes with the real value. Remote paths
 * (not yet cached to disk) keep using [fallback] until they resolve to a file.
 */
@Composable
fun rememberCoverAspectRatio(path: String?, fallback: Float): Float =
    rememberAspectRatio(path, path, fallback, ::decodeAspectRatio)

/**
 * [rememberCoverAspectRatio] for a 3D box image, in the shape [rememberBox3dImageModel] draws it.
 */
@Composable
fun rememberBox3dAspectRatio(path: String?, fallback: Float): Float =
    rememberAspectRatio(path, path?.let { "box3d:$it" }, fallback) {
        decodeAspectRatio(uprightBox3dFile(File(it)).path)
    }

@Composable
private fun rememberAspectRatio(path: String?, key: String?, fallback: Float, decode: (String) -> Float?): Float {
    val cached = key?.let { aspectRatioCache[it] }
    var ratio by remember(key) { mutableStateOf(cached ?: fallback) }

    LaunchedEffect(key) {
        if (path == null || key == null) return@LaunchedEffect
        aspectRatioCache[key]?.let {
            ratio = it
            return@LaunchedEffect
        }
        if (!path.startsWith("/")) return@LaunchedEffect
        val resolved = withContext(Dispatchers.IO) { decode(path) }
        if (resolved != null) {
            aspectRatioCache[key] = resolved
            ratio = resolved
        }
    }

    return ratio
}

/**
 * Fits a cover with the given [ratio] (width / height) inside the box defined by
 * [maxWidth] x [maxHeight], preserving the native ratio. The returned size never
 * exceeds the box in either dimension, so callers can keep a fixed footprint
 * (e.g. carousels with a focus zoom) while still showing covers at their real
 * proportions instead of cropping them.
 */
fun coverSizeWithin(maxWidth: Dp, maxHeight: Dp, ratio: Float): DpSize {
    if (ratio <= 0f) return DpSize(maxWidth, maxHeight)
    val boxRatio = maxWidth / maxHeight
    return if (ratio >= boxRatio) {
        DpSize(maxWidth, maxWidth / ratio)
    } else {
        DpSize(maxHeight * ratio, maxHeight)
    }
}

/**
 * The aspect ratio of a cover, from the shape stored for [gameId]'s art where there is one.
 * [coverPath] is read when nothing is stored.
 */
@Composable
fun rememberStoredCoverAspectRatio(coverPath: String?, gameId: Long?, fallback: Float): Float {
    val art = gameId?.let { rememberResolvedArt(it) }
    return art?.coverAspectRatio ?: rememberCoverAspectRatio(art?.coverPath ?: coverPath, fallback)
}

/**
 * A game's whole cover, placed at [alignment] in the slot earlier modifiers size, when the Box Art
 * shape is Native. Any other shape fills the slot. With a [gameId] the cover is that game's
 * resolved art, and [coverPath] is what stands in for it.
 */
@Composable
fun Modifier.nativeCover(
    coverPath: String?,
    gameId: Long? = null,
    alignment: Alignment = Alignment.Center
): Modifier {
    val style = LocalBoxArtStyle.current
    if (!style.nativeAspectRatio) return this
    return fitCover(rememberStoredCoverAspectRatio(coverPath, gameId, style.aspectRatio), alignment)
}

/**
 * Places content of the given [ratio] (width / height) in the slot earlier modifiers size. Later
 * modifiers apply to the content alone.
 */
fun Modifier.fitCover(ratio: Float, alignment: Alignment = Alignment.Center): Modifier =
    layout { measurable, constraints ->
        val slot = IntSize(constraints.maxWidth, constraints.maxHeight)
        val cover = coverPixelsWithin(slot, ratio)
        val placeable = measurable.measure(Constraints.fixed(cover.width, cover.height))
        layout(slot.width, slot.height) {
            placeable.place(alignment.align(cover, slot, layoutDirection))
        }
    }

internal fun coverPixelsWithin(slot: IntSize, ratio: Float): IntSize {
    if (ratio <= 0f || slot.width <= 0 || slot.height <= 0) return slot
    return if (ratio >= slot.width.toFloat() / slot.height) {
        IntSize(slot.width, (slot.width / ratio).roundToInt().coerceIn(1, slot.height))
    } else {
        IntSize((slot.height * ratio).roundToInt().coerceIn(1, slot.width), slot.height)
    }
}

private fun decodeAspectRatio(path: String): Float? {
    val file = File(path)
    if (!file.exists()) return null
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    val w = options.outWidth
    val h = options.outHeight
    if (w <= 0 || h <= 0) return null
    return w.toFloat() / h.toFloat()
}
