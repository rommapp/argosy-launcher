package com.nendo.argosy.hardware

import android.util.Log
import com.nendo.argosy.util.runCatchingCancellable

internal suspend fun openRunningOrHome(
    refresh: suspend () -> List<*>,
    openRunning: () -> Boolean,
    goHome: () -> Unit
) {
    val running = runCatchingCancellable { refresh() }
        .onFailure { Log.w(OPEN_RUNNING_TAG, "Running games refresh failed", it) }
        .getOrDefault(emptyList<Any>())
    if (running.isEmpty() || !openRunning()) goHome()
}

private const val OPEN_RUNNING_TAG = "FocusA11y"
