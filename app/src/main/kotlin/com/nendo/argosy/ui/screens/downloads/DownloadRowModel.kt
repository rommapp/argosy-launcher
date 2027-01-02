package com.nendo.argosy.ui.screens.downloads

import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.ui.common.DownloadShownState
import com.nendo.argosy.ui.common.shownState

enum class DownloadRowIcon { QUEUED, CONVERTING, DOWNLOADING, STALLED, EXTRACTING, MOVING, PAUSED, NO_SPACE, FAILED, INSTALLED }

enum class DownloadRowBar { NONE, ACTIVE, PAUSED, WORKING, WORKING_UNKNOWN }

enum class DownloadMainAction { NONE, PAUSE, RESUME, RETRY, FREE_SPACE, VIEW }

/**
 * What one Downloads row draws and does. [removes] is true for a finished row, whose trash button
 * removes the entry; on any other row it cancels the download.
 */
data class DownloadRowModel(
    val shown: DownloadShownState,
    val icon: DownloadRowIcon,
    val bar: DownloadRowBar,
    val mainAction: DownloadMainAction,
    val removes: Boolean
)

fun downloadRowModel(download: DownloadProgress, finished: Boolean, isSideDownload: Boolean): DownloadRowModel {
    val shown = download.state.shownState(download.isAwaitingServer)
    return DownloadRowModel(
        shown = shown,
        icon = downloadRowIcon(download.state, shown),
        bar = downloadRowBar(download.state, shown, finished),
        mainAction = downloadMainAction(download.state, finished, isSideDownload),
        removes = finished
    )
}

internal fun downloadRowIcon(state: DownloadState, shown: DownloadShownState): DownloadRowIcon = when (shown) {
    DownloadShownState.QUEUED, DownloadShownState.NOT_DOWNLOADED -> DownloadRowIcon.QUEUED
    DownloadShownState.CONVERTING -> DownloadRowIcon.CONVERTING
    DownloadShownState.DOWNLOADING -> DownloadRowIcon.DOWNLOADING
    DownloadShownState.STALLED -> DownloadRowIcon.STALLED
    DownloadShownState.EXTRACTING ->
        if (state == DownloadState.MOVING) DownloadRowIcon.MOVING else DownloadRowIcon.EXTRACTING
    DownloadShownState.PAUSED -> DownloadRowIcon.PAUSED
    DownloadShownState.NEEDS_ATTENTION ->
        if (state == DownloadState.WAITING_FOR_STORAGE) DownloadRowIcon.NO_SPACE else DownloadRowIcon.FAILED
    DownloadShownState.INSTALLED -> DownloadRowIcon.INSTALLED
}

internal fun downloadRowBar(state: DownloadState, shown: DownloadShownState, finished: Boolean): DownloadRowBar =
    when {
        finished -> DownloadRowBar.NONE
        state == DownloadState.MOVING -> DownloadRowBar.WORKING
        shown == DownloadShownState.EXTRACTING || shown == DownloadShownState.CONVERTING -> DownloadRowBar.WORKING_UNKNOWN
        shown == DownloadShownState.DOWNLOADING || shown == DownloadShownState.STALLED -> DownloadRowBar.ACTIVE
        shown == DownloadShownState.PAUSED -> DownloadRowBar.PAUSED
        else -> DownloadRowBar.NONE
    }

internal fun downloadMainAction(state: DownloadState, finished: Boolean, isSideDownload: Boolean): DownloadMainAction =
    when (state) {
        DownloadState.FAILED -> DownloadMainAction.RETRY
        DownloadState.COMPLETED ->
            if (finished && !isSideDownload) DownloadMainAction.VIEW else DownloadMainAction.NONE
        DownloadState.CANCELLED,
        DownloadState.EXTRACTING,
        DownloadState.MOVING -> DownloadMainAction.NONE
        DownloadState.QUEUED -> if (finished || isSideDownload) DownloadMainAction.NONE else DownloadMainAction.PAUSE
        DownloadState.CONVERTING,
        DownloadState.DOWNLOADING,
        DownloadState.RETRYING,
        DownloadState.WAITING_FOR_NETWORK -> if (finished) DownloadMainAction.NONE else DownloadMainAction.PAUSE
        DownloadState.PAUSED -> if (finished) DownloadMainAction.NONE else DownloadMainAction.RESUME
        DownloadState.WAITING_FOR_STORAGE ->
            if (finished) DownloadMainAction.NONE else DownloadMainAction.FREE_SPACE
    }

/**
 * Whether cancelling [items] asks first. Only a download that has fetched something does.
 */
fun cancelNeedsConfirmation(items: List<DownloadProgress>): Boolean = items.any { it.bytesDownloaded > 0L }

enum class DownloadsFocusArea { ROW, ROW_CANCEL, START_ALL, CLEAR_FINISHED }

sealed interface DownloadsStop {
    data object StartAll : DownloadsStop
    data object ClearFinished : DownloadsStop
    data class Row(val id: Long) : DownloadsStop
}

/**
 * The focus stops of the Downloads list in d-pad order. A header button comes before the first row
 * of its section. Start All sits in the Active header, or in the Queued header when nothing is
 * active.
 */
data class DownloadsFocusLayout(
    val activeIds: List<Long>,
    val queuedIds: List<Long>,
    val finishedIds: List<Long>,
    val hasStartAll: Boolean
) {
    val startAllInActive: Boolean get() = hasStartAll && activeIds.isNotEmpty()
    val startAllInQueued: Boolean get() = hasStartAll && activeIds.isEmpty() && queuedIds.isNotEmpty()
    val hasClearFinished: Boolean get() = finishedIds.isNotEmpty()

    val stops: List<DownloadsStop>
        get() = buildList {
            if (startAllInActive) add(DownloadsStop.StartAll)
            activeIds.forEach { add(DownloadsStop.Row(it)) }
            if (startAllInQueued) add(DownloadsStop.StartAll)
            queuedIds.forEach { add(DownloadsStop.Row(it)) }
            if (hasClearFinished) add(DownloadsStop.ClearFinished)
            finishedIds.forEach { add(DownloadsStop.Row(it)) }
        }

    val firstRow: DownloadsStop.Row?
        get() = (activeIds + queuedIds + finishedIds).firstOrNull()?.let { DownloadsStop.Row(it) }

    fun has(stop: DownloadsStop): Boolean = stop in stops

    /**
     * The stop [delta] steps from [from], held at either end. Null when [from] is not in the list
     * or the step does not move.
     */
    fun step(from: DownloadsStop, delta: Int): DownloadsStop? {
        val all = stops
        val index = all.indexOf(from)
        if (index < 0) return null
        val next = (index + delta).coerceIn(0, all.lastIndex)
        return all[next].takeIf { next != index }
    }

    /**
     * The index of [stop] among the list's items, where each section that has rows starts with one
     * header item. A header button answers with its header.
     */
    fun listIndexOf(stop: DownloadsStop): Int {
        val activeHeader = 0
        val queuedHeader = if (activeIds.isEmpty()) 0 else activeIds.size + 1
        val finishedHeader = queuedHeader + if (queuedIds.isEmpty()) 0 else queuedIds.size + 1
        return when (stop) {
            DownloadsStop.StartAll -> if (startAllInQueued) queuedHeader else activeHeader
            DownloadsStop.ClearFinished -> finishedHeader
            is DownloadsStop.Row -> {
                val inActive = activeIds.indexOf(stop.id)
                val inQueued = queuedIds.indexOf(stop.id)
                val inFinished = finishedIds.indexOf(stop.id)
                when {
                    inActive >= 0 -> activeHeader + 1 + inActive
                    inQueued >= 0 -> queuedHeader + 1 + inQueued
                    inFinished >= 0 -> finishedHeader + 1 + inFinished
                    else -> 0
                }
            }
        }
    }
}
