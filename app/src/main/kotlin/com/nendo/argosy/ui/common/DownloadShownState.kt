package com.nendo.argosy.ui.common

import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator

/**
 * The download states a tile, row or button outside the Downloads screen tells apart.
 * [INSTALLED] and [NOT_DOWNLOADED] come from the game, the rest from its queue entry.
 */
enum class DownloadShownState {
    NOT_DOWNLOADED,
    QUEUED,
    CONVERTING,
    DOWNLOADING,
    STALLED,
    EXTRACTING,
    PAUSED,
    NEEDS_ATTENTION,
    INSTALLED
}

fun DownloadState.shownState(isAwaitingServer: Boolean = false): DownloadShownState = when (this) {
    DownloadState.QUEUED -> DownloadShownState.QUEUED
    DownloadState.DOWNLOADING ->
        if (isAwaitingServer) DownloadShownState.STALLED else DownloadShownState.DOWNLOADING
    DownloadState.CONVERTING -> DownloadShownState.CONVERTING
    DownloadState.RETRYING,
    DownloadState.WAITING_FOR_NETWORK -> DownloadShownState.STALLED
    DownloadState.EXTRACTING,
    DownloadState.MOVING -> DownloadShownState.EXTRACTING
    DownloadState.PAUSED -> DownloadShownState.PAUSED
    DownloadState.WAITING_FOR_STORAGE,
    DownloadState.FAILED -> DownloadShownState.NEEDS_ATTENTION
    DownloadState.COMPLETED -> DownloadShownState.INSTALLED
    DownloadState.CANCELLED -> DownloadShownState.NOT_DOWNLOADED
}

fun GameDownloadIndicator.shownState(isDownloaded: Boolean = false): DownloadShownState = when {
    needsAttention -> DownloadShownState.NEEDS_ATTENTION
    isExtracting -> DownloadShownState.EXTRACTING
    isConverting -> DownloadShownState.CONVERTING
    isStalled -> DownloadShownState.STALLED
    isDownloading -> DownloadShownState.DOWNLOADING
    isPaused -> DownloadShownState.PAUSED
    isQueued -> DownloadShownState.QUEUED
    isDownloaded -> DownloadShownState.INSTALLED
    else -> DownloadShownState.NOT_DOWNLOADED
}

val DownloadShownState.fillsCover: Boolean
    get() = when (this) {
        DownloadShownState.QUEUED,
        DownloadShownState.CONVERTING,
        DownloadShownState.DOWNLOADING,
        DownloadShownState.STALLED,
        DownloadShownState.EXTRACTING,
        DownloadShownState.PAUSED -> true
        DownloadShownState.NOT_DOWNLOADED,
        DownloadShownState.NEEDS_ATTENTION,
        DownloadShownState.INSTALLED -> false
    }

val DownloadShownState.fillMoves: Boolean
    get() = this == DownloadShownState.DOWNLOADING ||
        this == DownloadShownState.EXTRACTING ||
        this == DownloadShownState.CONVERTING ||
        this == DownloadShownState.QUEUED
