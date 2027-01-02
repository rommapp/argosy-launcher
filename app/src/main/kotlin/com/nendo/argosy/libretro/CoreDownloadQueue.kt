package com.nendo.argosy.libretro

import com.nendo.argosy.data.emulator.BuiltinCoreChoice
import com.nendo.argosy.data.emulator.CorePlatform
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One core waiting for its download, or downloading when it is first in line. The platforms in
 * [platforms] use the core once it is there.
 */
data class QueuedCore(
    val coreId: String,
    val percent: Int = 0,
    val platforms: List<CorePlatform> = emptyList(),
    val isInUpdateAll: Boolean = false
)

data class CoreUpdateAll(val total: Int, val done: Int = 0) {
    val position: Int get() = (done + 1).coerceAtMost(total)
}

/**
 * [failures] holds the last failure of each core, [failedPicks] the core each platform was waiting for
 * when it failed, and [failedUpdates] the cores the last update of everything couldn't get.
 * [finished] counts the downloads that ended.
 */
data class CoreQueueState(
    val jobs: List<QueuedCore> = emptyList(),
    val updateAll: CoreUpdateAll? = null,
    val failures: Map<String, CoreDownloadFailure> = emptyMap(),
    val failedPicks: Map<String, String> = emptyMap(),
    val failedUpdates: Set<String> = emptySet(),
    val finished: Int = 0
) {
    fun jobOf(coreId: String): QueuedCore? = jobs.find { it.coreId == coreId }

    fun pickFor(platformSlug: String): QueuedCore? = jobs.find { job -> job.platforms.any { it.slug == platformSlug } }

    fun isDownloading(job: QueuedCore): Boolean = jobs.firstOrNull()?.coreId == job.coreId

    internal fun withoutPick(platformSlug: String): CoreQueueState = copy(
        jobs = jobs.map { job -> job.copy(platforms = job.platforms.filterNot { it.slug == platformSlug }) },
        failedPicks = failedPicks - platformSlug
    )

    internal fun adding(coreId: String, platform: CorePlatform?, isInUpdateAll: Boolean): CoreQueueState {
        val current = jobOf(coreId) ?: QueuedCore(coreId, isInUpdateAll = isInUpdateAll)
        val job = if (platform == null) current else current.copy(platforms = current.platforms + platform)
        val line = if (jobOf(coreId) == null) jobs + job else jobs.map { if (it.coreId == coreId) job else it }
        return copy(jobs = line, failures = failures - coreId)
    }

    internal fun ending(coreId: String, failure: CoreDownloadFailure?): CoreQueueState {
        val job = jobOf(coreId) ?: return this
        val batch = if (job.isInUpdateAll) updateAll?.let { it.copy(done = it.done + 1) } else updateAll
        return copy(
            jobs = jobs - job,
            updateAll = batch?.takeIf { it.done < it.total },
            failures = if (failure == null) failures - coreId else failures + (coreId to failure),
            failedPicks = if (failure == null) failedPicks else failedPicks + job.platforms.associate { it.slug to coreId },
            failedUpdates = when {
                failure == null -> failedUpdates - coreId
                job.isInUpdateAll -> failedUpdates + coreId
                else -> failedUpdates
            }
        )
    }
}

/**
 * Downloads built-in cores one at a time, in the order they were asked for.
 */
@Singleton
class CoreDownloadQueue internal constructor(
    private val coreManager: LibretroCoreManager,
    private val choice: BuiltinCoreChoice,
    scope: CoroutineScope
) {
    @Inject
    constructor(coreManager: LibretroCoreManager, choice: BuiltinCoreChoice) :
        this(coreManager, choice, SafeCoroutineScope(Dispatchers.IO, TAG))

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val _state = MutableStateFlow(CoreQueueState())
    val state: StateFlow<CoreQueueState> = _state.asStateFlow()

    init {
        scope.launch {
            for (signal in wake) {
                while (true) {
                    val next = _state.value.jobs.firstOrNull() ?: break
                    fetch(next.coreId)
                }
            }
        }
    }

    fun download(coreId: String) {
        _state.update { it.adding(coreId, platform = null, isInUpdateAll = false) }
        wake.trySend(Unit)
    }

    /**
     * Downloads [coreId] and makes it the core [platform] uses once it is there. A later pick for the
     * platform replaces this one.
     */
    fun downloadFor(platform: CorePlatform, coreId: String) {
        _state.update { it.withoutPick(platform.slug).adding(coreId, platform, isInUpdateAll = false) }
        wake.trySend(Unit)
    }

    fun dropPick(platformSlug: String) = _state.update { it.withoutPick(platformSlug) }

    fun updateAll(coreIds: List<String>) {
        _state.update { current ->
            val fresh = coreIds.filter { current.jobOf(it) == null }
            if (current.updateAll != null || fresh.isEmpty()) return@update current
            fresh.fold(current.copy(updateAll = CoreUpdateAll(fresh.size), failedUpdates = emptySet())) { state, coreId ->
                state.adding(coreId, platform = null, isInUpdateAll = true)
            }
        }
        wake.trySend(Unit)
    }

    fun forgetFailures(coreId: String) = _state.update { state ->
        state.copy(
            failures = state.failures - coreId,
            failedPicks = state.failedPicks.filterValues { it != coreId },
            failedUpdates = state.failedUpdates - coreId
        )
    }

    private suspend fun fetch(coreId: String) {
        val info = LibretroCoreRegistry.getCoreById(coreId)
        val result = if (info == null) {
            Result.failure(CoreDownloadException(CoreDownloadFailure.NotPublished, "Unknown core: $coreId"))
        } else {
            coreManager.downloadCore(info) { fraction -> report(coreId, (fraction * PERCENT).toInt()) }
        }
        val failure = result.exceptionOrNull()?.let {
            Logger.warn(TAG, "$coreId did not download: ${it.message}")
            classifyCoreDownloadFailure(it)
        }
        val ended = _state.getAndUpdate { it.ending(coreId, failure) }.jobOf(coreId)
        if (failure == null) ended?.platforms?.forEach { choice.use(it, coreId) }
        _state.update { it.copy(finished = it.finished + 1) }
    }

    private fun report(coreId: String, percent: Int) {
        if (_state.value.jobOf(coreId)?.percent == percent) return
        _state.update { state ->
            state.copy(jobs = state.jobs.map { if (it.coreId == coreId) it.copy(percent = percent) else it })
        }
    }

    private companion object {
        const val TAG = "CoreDownloadQueue"
        const val PERCENT = 100
    }
}
