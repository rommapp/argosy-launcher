package com.nendo.argosy.ui.common

import com.nendo.argosy.data.download.DownloadState
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator

fun DownloadState.toIndicator(
    progressPercent: Float,
    extractionPercent: Float,
    isAwaitingServer: Boolean = false
): GameDownloadIndicator =
    when (shownState(isAwaitingServer)) {
        DownloadShownState.DOWNLOADING -> GameDownloadIndicator(isDownloading = true, progress = progressPercent)
        DownloadShownState.CONVERTING -> GameDownloadIndicator(isDownloading = true, isConverting = true)
        DownloadShownState.STALLED ->
            GameDownloadIndicator(isDownloading = true, isStalled = true, progress = progressPercent)
        DownloadShownState.EXTRACTING -> GameDownloadIndicator(isExtracting = true, progress = extractionPercent)
        DownloadShownState.PAUSED -> GameDownloadIndicator(isPaused = true, progress = progressPercent)
        DownloadShownState.QUEUED -> GameDownloadIndicator(isQueued = true)
        DownloadShownState.NEEDS_ATTENTION ->
            GameDownloadIndicator(needsAttention = true, progress = progressPercent)
        DownloadShownState.NOT_DOWNLOADED,
        DownloadShownState.INSTALLED -> GameDownloadIndicator.NONE
    }

@get:StringRes
val DownloadState.retryStatusLabelRes: Int?
    get() = when (this) {
        DownloadState.RETRYING -> R.string.downloads_item_status_retrying
        DownloadState.WAITING_FOR_NETWORK -> R.string.downloads_item_status_waiting_for_network
        else -> null
    }
