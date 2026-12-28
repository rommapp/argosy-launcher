package com.nendo.argosy.libretro.linkplay

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * Makes one view at most, for the one thing it shows. A load that is cut short goes on by itself, and
 * asking for the same thing again waits for it.
 */
class SingleLoad<Shown : Any, View : Any>(
    private val limit: Duration,
    private val make: suspend (Shown) -> Loading<View>
) {
    class Loading<View : Any>(val view: View, val isReady: Deferred<Boolean>)

    private var shown: Shown? = null
    private var loading: Loading<View>? = null

    /**
     * The view once it is ready. Null when it can't be or takes too long, or when it shows something else.
     */
    suspend fun load(wanted: Shown): View? {
        if (shown != null && shown != wanted) return null
        shown = wanted
        val current = loading ?: make(wanted).also { loading = it }
        return current.view.takeIf { withTimeoutOrNull(limit) { current.isReady.await() } == true }
    }
}
