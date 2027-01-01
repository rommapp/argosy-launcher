package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.ui.common.LocalImageCacheManager
import com.nendo.argosy.ui.retro.PixelCover
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelCoverStore
import com.nendo.argosy.ui.retro.PixelFill
import com.nendo.argosy.ui.retro.RetroCardSize
import com.nendo.argosy.ui.retro.rememberPixelCoverStore
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.theme.reducedMotion

private const val NANOS = 1_000_000_000f
private const val LONGEST_FRAME = 0.1f
private const val FROM_START_BELOW = 0.05f
private const val KEPT_SECONDS = 3f
private const val RUNNER_STEP_SECONDS = 0.1f
private const val CLOCK_ROUND_SECONDS = 1092f

val HomeRowItem.retroKey: String
    get() = when (this) {
        is HomeRowItem.Game -> "game-${game.id}"
        is HomeRowItem.Media -> "media-${media.itemId}"
        is HomeRowItem.ViewAll, is HomeRowItem.Section -> ""
    }

/**
 * Whether [this] can be played without downloading it first. Films and shows always can.
 */
val HomeRowItem.isHere: Boolean
    get() = this !is HomeRowItem.Game || game.isDownloaded || game.needsInstall

/**
 * The pixel covers and download fills of the games on screen.
 */
class RetroCovers(
    private val store: PixelCoverStore,
    private val art: ImageCacheManager?,
    private val repaired: () -> Map<Long, String>,
    private val onFailed: (gameId: Long, path: String) -> Unit,
    private val falls: Boolean
) {
    private val fills = mutableStateMapOf<String, PixelFill>()
    private val wasHere = HashMap<String, Boolean>()
    private val stoppedFor = HashMap<String, Float>()
    private val gotTo = HashMap<String, Float>()

    /**
     * Changes on every step of a fill.
     */
    var frame by mutableLongStateOf(0L)
        private set

    val isFilling: Boolean get() = fills.isNotEmpty()

    private val converting = HashSet<String>()
    private var clock = 0f

    /**
     * How far along [places] the mark of a download the server is still converting has run, or null for
     * any other. It goes round without end, and stands still without motion.
     */
    fun runnerAt(item: HomeRowItem, places: Int): Int? = when {
        item.retroKey !in converting -> null
        falls -> (clock / RUNNER_STEP_SECONDS).toInt() % places
        else -> places / 2
    }

    private fun pathOf(item: HomeRowItem): String? = when (item) {
        is HomeRowItem.Game -> repaired()[item.game.id] ?: art?.artFor(item.game.id)?.coverPath ?: item.game.coverPath
        is HomeRowItem.Media -> item.media.posterUrl.ifEmpty { null }
        is HomeRowItem.ViewAll, is HomeRowItem.Section -> null
    }

    fun cover(item: HomeRowItem, size: PixelCoverSize): PixelCover? = store.cover(pathOf(item), size)

    fun hasPicture(item: HomeRowItem): Boolean = !pathOf(item).isNullOrEmpty()

    fun fill(item: HomeRowItem): PixelFill? = fills[item.retroKey]

    fun picture(path: String, size: PixelCoverSize): PixelCover? = store.cover(path, size)

    fun preparePicture(path: String, size: PixelCoverSize) = store.prepare(path, size)

    fun prepare(item: HomeRowItem, size: PixelCoverSize) {
        val path = pathOf(item) ?: return
        store.prepare(path, size) { if (item is HomeRowItem.Game) onFailed(item.game.id, path) }
    }

    /**
     * Starts a fill for [item] once it downloads, or once it is here having not been a moment ago. That
     * one goes on from where the download's own fill got to.
     */
    fun watch(item: HomeRowItem, indicator: GameDownloadIndicator) {
        val key = item.retroKey
        val before = wasHere.put(key, item.isHere)
        if (key in fills) return
        when {
            !item.isHere && indicator.isShown -> {
                gotTo.remove(key)
                fills[key] = PixelFill(indicator.progress.takeIf { it > FROM_START_BELOW } ?: 0f, falls)
            }
            item.isHere && before == false && falls -> fills[key] = PixelFill(gotTo.remove(key) ?: 0f)
        }
    }

    /**
     * Moves every fill [seconds] on. [targetOf] is how far a download is, or null once it stopped. A
     * stopped one keeps its pixels for a moment, as a finished game takes one to be on the device.
     */
    fun step(seconds: Float, isConverting: (key: String) -> Boolean = { false }, targetOf: (key: String) -> Float?) {
        clock = (clock + seconds) % CLOCK_ROUND_SECONDS
        converting.clear()
        fills.keys.filterTo(converting, isConverting)
        fills.keys.toList().forEach { key ->
            val fill = fills.getValue(key)
            val target = targetOf(key)
            val stopped = if (target == null) (stoppedFor[key] ?: 0f) + seconds else 0f
            stoppedFor[key] = stopped
            if (stopped > KEPT_SECONDS) gotTo[key] = fill.dropped
            if (stopped > KEPT_SECONDS || fill.isDone) {
                fills.remove(key)
                stoppedFor.remove(key)
            } else {
                fill.advance(seconds, target ?: fill.dropped)
            }
        }
        frame++
    }
}

@Composable
fun rememberRetroCovers(repaired: Map<Long, String>, onFailed: (gameId: Long, path: String) -> Unit): RetroCovers {
    val store = rememberPixelCoverStore()
    val art = LocalImageCacheManager.current
    val currentRepaired by rememberUpdatedState(repaired)
    val currentOnFailed by rememberUpdatedState(onFailed)
    val falls = !reducedMotion()
    return remember(store, art, falls) {
        RetroCovers(store, art, { currentRepaired }, { id, path -> currentOnFailed(id, path) }, falls)
    }
}

/**
 * Keeps the covers around [focusedIndex] ready for cards of [size], and their download fills running.
 */
@Composable
fun RetroCoversEffect(
    covers: RetroCovers,
    items: List<HomeRowItem>,
    focusedIndex: Int,
    around: List<Int>,
    size: RetroCardSize,
    indicatorFor: (HomeRowItem) -> GameDownloadIndicator
) {
    val nearby = around.mapNotNull { items.getOrNull(it) }
    LaunchedEffect(covers, nearby, size) {
        items.getOrNull(focusedIndex)?.let { covers.prepare(it, size.cover) }
        nearby.forEach { covers.prepare(it, size.restCover) }
        nearby.forEach { covers.prepare(it, size.cover) }
    }
    RetroFillsEffect(covers, items, nearby, indicatorFor)
}

/**
 * Starts the download fills of the [nearby] ones and runs every fill while its game is in [items].
 */
@Composable
fun RetroFillsEffect(
    covers: RetroCovers,
    items: List<HomeRowItem>,
    nearby: List<HomeRowItem>,
    indicatorFor: (HomeRowItem) -> GameDownloadIndicator
) {
    val indicators = nearby.map(indicatorFor)
    LaunchedEffect(covers, nearby, indicators) {
        nearby.forEachIndexed { index, item -> covers.watch(item, indicators[index]) }
    }
    val currentItems by rememberUpdatedState(items)
    val currentIndicatorFor by rememberUpdatedState(indicatorFor)
    val running = covers.isFilling
    LaunchedEffect(covers, running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (covers.isFilling) {
            val now = withFrameNanos { it }
            fun itemAt(key: String) = currentItems.firstOrNull { it.retroKey == key }
            covers.step(
                seconds = ((now - last) / NANOS).coerceAtMost(LONGEST_FRAME),
                isConverting = { key -> itemAt(key)?.let { currentIndicatorFor(it).isConverting } == true }
            ) { key -> fillTarget(itemAt(key), currentIndicatorFor) }
            last = now
        }
    }
}

private fun fillTarget(item: HomeRowItem?, indicatorFor: (HomeRowItem) -> GameDownloadIndicator): Float? {
    if (item == null) return null
    if (item.isHere) return 1f
    val indicator = indicatorFor(item)
    return indicator.progress.takeIf { indicator.isShown }
}
