package com.nendo.argosy.ui.screens.settings.cores

import com.nendo.argosy.data.emulator.BuiltinCores
import com.nendo.argosy.data.emulator.DownloadedCore
import com.nendo.argosy.data.emulator.PlatformCores
import com.nendo.argosy.libretro.CoreDownloadFailure
import com.nendo.argosy.libretro.CoreQueueState
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.QueuedCore
import java.time.Instant

/**
 * The one thing going on with a core that its row tells the player about.
 */
sealed interface CoreNote {
    data class Downloading(val coreName: String, val percent: Int) : CoreNote
    data class Waiting(val coreName: String) : CoreNote
    data class Failed(val coreName: String, val failure: CoreDownloadFailure) : CoreNote
    data object Damaged : CoreNote
    data object NeedsBios : CoreNote
}

/**
 * What pressing a core in a platform's list does.
 */
enum class CoreOffer { IN_USE, USE, DOWNLOAD, DOWNLOAD_AGAIN, TRY_AGAIN, BUSY }

sealed interface CorePopup {
    data class Platform(val slug: String) : CorePopup
    data class Core(val coreId: String) : CorePopup
    data class OlderVersions(val coreId: String) : CorePopup
}

data class OpenCorePopup(val popup: CorePopup, val focusedKey: String? = null)

data class CoreCheckState(
    val isRunning: Boolean = false,
    val hasFailed: Boolean = false,
    val finishedAt: Instant? = null
)

enum class CoresPage { PLATFORMS, DOWNLOADED }

data class ManageCoresState(
    val cores: BuiltinCores = BuiltinCores(),
    val queue: CoreQueueState = CoreQueueState(),
    val check: CoreCheckState = CoreCheckState(),
    val popups: List<OpenCorePopup> = emptyList(),
    val deletingId: String? = null,
    val isLoaded: Boolean = false
) {
    val updatesToGet: List<DownloadedCore> get() = cores.updates.filter { queue.jobOf(it.info.coreId) == null }

    val failedUpdates: List<DownloadedCore> get() = cores.updates.filter { it.info.coreId in queue.failedUpdates }

    val lastCheckedAt: Instant? get() = listOfNotNull(check.finishedAt, cores.lastCheckedAt).maxOrNull()

    val downloadedBytes: Long get() = cores.downloaded.sumOf { it.totalBytes }

    fun lastIndex(page: CoresPage): Int = when (page) {
        CoresPage.PLATFORMS -> FIRST_PLATFORM_ROW + cores.platforms.size - 1
        CoresPage.DOWNLOADED -> (cores.downloaded.size - 1).coerceAtLeast(0)
    }

    fun platformAt(index: Int): PlatformCores? = cores.platforms.getOrNull(index - FIRST_PLATFORM_ROW)

    fun platform(slug: String): PlatformCores? = cores.platforms.find { it.platform.slug == slug }

    fun isDownloaded(coreId: String?): Boolean = coreId in cores.installedIds

    fun isDamaged(coreId: String): Boolean = cores.downloadedCore(coreId)?.isDamaged == true

    fun canReset(row: PlatformCores): Boolean =
        row.isPicked && row.defaultId != row.inUseId && isDownloaded(row.defaultId) &&
            queue.pickFor(row.platform.slug) == null

    fun noteOf(row: PlatformCores): CoreNote? {
        val inUse = row.inUse
        val job = queue.pickFor(row.platform.slug)
            ?: inUse?.takeUnless { isDownloaded(it.coreId) }?.let { queue.jobOf(it.coreId) }
        val failedId = queue.failedPicks[row.platform.slug]
        return when {
            job != null -> noteOf(job)
            failedId != null -> queue.failures[failedId]?.let { CoreNote.Failed(nameOf(failedId), it) }
            inUse == null || !isDownloaded(inUse.coreId) -> null
            isDamaged(inUse.coreId) -> CoreNote.Damaged
            inUse.coreId in row.missingBios -> CoreNote.NeedsBios
            else -> null
        }
    }

    fun noteOf(core: DownloadedCore): CoreNote? {
        val failure = queue.failures[core.info.coreId]
        return queue.jobOf(core.info.coreId)?.let(::noteOf)
            ?: failure?.let { CoreNote.Failed(core.info.displayName, it) }
            ?: CoreNote.Damaged.takeIf { core.isDamaged }
    }

    fun offerOf(row: PlatformCores, coreId: String): CoreOffer = when {
        queue.jobOf(coreId) != null -> CoreOffer.BUSY
        isDamaged(coreId) -> CoreOffer.DOWNLOAD_AGAIN
        !isDownloaded(coreId) -> if (coreId in queue.failures) CoreOffer.TRY_AGAIN else CoreOffer.DOWNLOAD
        row.inUseId == coreId -> CoreOffer.IN_USE
        else -> CoreOffer.USE
    }

    /**
     * The rows of [popup] from top to bottom, by key. Empty once what it is about is gone.
     */
    fun keysOf(popup: CorePopup): List<String> = when (popup) {
        is CorePopup.Platform -> platform(popup.slug)?.let { row ->
            row.cores.map { it.coreId } + listOfNotNull(KEY_BIOS.takeIf { row.missingBios.isNotEmpty() })
        }
        is CorePopup.Core -> cores.downloadedCore(popup.coreId)?.let { core ->
            listOfNotNull(KEY_DOWNLOAD, KEY_OLDER.takeIf { core.older.isNotEmpty() }, KEY_DELETE)
        }
        is CorePopup.OlderVersions -> cores.downloadedCore(popup.coreId)?.older?.map { it.id.toString() }
    }.orEmpty()

    fun focusedKeyOf(open: OpenCorePopup): String? {
        val keys = keysOf(open.popup)
        return open.focusedKey?.takeIf { it in keys } ?: keys.firstOrNull()
    }

    private fun noteOf(job: QueuedCore): CoreNote =
        if (queue.isDownloading(job)) CoreNote.Downloading(nameOf(job.coreId), job.percent) else CoreNote.Waiting(nameOf(job.coreId))

    companion object {
        const val UPDATES_ROW = 0
        const val DOWNLOADED_ROW = 1
        const val FIRST_PLATFORM_ROW = 2
        const val KEY_BIOS = "bios"
        const val KEY_DOWNLOAD = "download"
        const val KEY_OLDER = "older"
        const val KEY_DELETE = "delete"

        fun nameOf(coreId: String): String = LibretroCoreRegistry.displayNameFor(coreId)
    }
}
