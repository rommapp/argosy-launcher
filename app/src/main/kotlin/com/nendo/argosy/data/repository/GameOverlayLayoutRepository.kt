package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameOverlayLayoutDao
import com.nendo.argosy.data.local.entity.GameOverlayLayoutEntity
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.model.OverlayStyle
import com.nendo.argosy.data.model.ResolvedOverlayLayout
import com.nendo.argosy.data.model.overlayCornerFromStored
import com.nendo.argosy.data.preferences.GameOverlayPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The overlay layout each game runs with. Edits to a game that has its own layout stay unsaved
 * until [savePerGame], and are dropped when that game's session ends; edits to any other game
 * change the universal layout at once.
 */
@Singleton
class GameOverlayLayoutRepository @Inject constructor(
    private val preferences: GameOverlayPreferencesRepository,
    private val dao: GameOverlayLayoutDao,
    private val sessionTracker: dagger.Lazy<PlaySessionTracker>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val drafts = MutableStateFlow<Map<Long, GameOverlayLayout>>(emptyMap())
    private var dropsStarted = false

    val universal: Flow<GameOverlayLayout> = preferences.layout

    fun resolved(gameId: Long?): Flow<ResolvedOverlayLayout> {
        startDroppingEndedDrafts()
        if (gameId == null) return preferences.layout.map { ResolvedOverlayLayout(it) }
        return combine(
            preferences.layout,
            dao.observe(gameId),
            drafts.map { it[gameId] }.distinctUntilChanged()
        ) { universal, saved, draft ->
            val savedLayout = saved?.toModel()
            when {
                savedLayout == null -> ResolvedOverlayLayout(universal)
                draft != null -> ResolvedOverlayLayout(draft, perGame = true, unsaved = draft != savedLayout)
                else -> ResolvedOverlayLayout(savedLayout, perGame = true)
            }
        }.distinctUntilChanged()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun resolvedForActiveSession(): Flow<ResolvedOverlayLayout> =
        sessionTracker.get().activeSession
            .map { it?.gameId }
            .distinctUntilChanged()
            .flatMapLatest { resolved(it) }

    suspend fun edit(gameId: Long?, transform: (GameOverlayLayout) -> GameOverlayLayout) {
        val saved = gameId?.let { dao.get(it) }?.toModel()
        if (gameId == null || saved == null) {
            preferences.update(transform)
            return
        }
        drafts.update { current -> current + (gameId to transform(current[gameId] ?: saved)) }
    }

    suspend fun editUniversal(transform: (GameOverlayLayout) -> GameOverlayLayout) = preferences.update(transform)

    /**
     * Edits [gameId]'s own layout as an unsaved draft. A game without one first gets a saved copy
     * of the universal layout, so the edit stays on that game alone.
     */
    suspend fun editGame(gameId: Long, transform: (GameOverlayLayout) -> GameOverlayLayout) {
        val saved = dao.get(gameId)?.toModel() ?: preferences.layout.first().also { dao.upsert(it.toEntity(gameId)) }
        drafts.update { current -> current + (gameId to transform(current[gameId] ?: saved)) }
    }

    suspend fun savePerGame(gameId: Long) {
        val draft = drafts.value[gameId] ?: return
        dao.upsert(draft.toEntity(gameId))
        drafts.update { it - gameId }
    }

    suspend fun clearPerGame(gameId: Long) {
        dao.delete(gameId)
        drafts.update { it - gameId }
    }

    private fun startDroppingEndedDrafts() {
        if (dropsStarted) return
        dropsStarted = true
        scope.launch {
            sessionTracker.get().activeSession
                .map { it?.gameId }
                .distinctUntilChanged()
                .runningFold(null as Long? to null as Long?) { (_, previous), next -> previous to next }
                .collect { (ended, _) -> ended?.let { id -> drafts.update { it - id } } }
        }
    }

    companion object {
        fun GameOverlayLayoutEntity.toModel(): GameOverlayLayout = GameOverlayLayout(
            enabled = enabled,
            detail = OverlayDetail.fromToken(detail),
            style = OverlayStyle.fromToken(style),
            draggable = draggable,
            showBattery = showBattery,
            showClock = showClock,
            showSessionTime = showSessionTime,
            showFps = showFps,
            showLastSave = showLastSave,
            showCpuGpu = showCpuGpu,
            showFramePacing = showFramePacing,
            stats = OverlayGroupPlacement(overlayCornerFromStored(statsCorner), statsFloating, statsOffsetX, statsOffsetY),
            performance = OverlayGroupPlacement(
                overlayCornerFromStored(performanceCorner),
                performanceFloating,
                performanceOffsetX,
                performanceOffsetY
            )
        )

        fun GameOverlayLayout.toEntity(gameId: Long, now: Long = System.currentTimeMillis()) = GameOverlayLayoutEntity(
            gameId = gameId,
            enabled = enabled,
            detail = detail.token,
            style = style.token,
            draggable = draggable,
            showBattery = showBattery,
            showClock = showClock,
            showSessionTime = showSessionTime,
            showFps = showFps,
            showLastSave = showLastSave,
            showCpuGpu = showCpuGpu,
            showFramePacing = showFramePacing,
            statsCorner = stats.corner.token,
            statsFloating = stats.floating,
            statsOffsetX = stats.offsetX,
            statsOffsetY = stats.offsetY,
            performanceCorner = performance.corner.token,
            performanceFloating = performance.floating,
            performanceOffsetX = performance.offsetX,
            performanceOffsetY = performance.offsetY,
            updatedAt = now
        )
    }
}
