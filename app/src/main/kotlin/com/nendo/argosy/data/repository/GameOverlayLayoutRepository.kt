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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The overlay layout each game runs with: its own when it has one, else the universal one. Every
 * edit is saved at once.
 */
@Singleton
class GameOverlayLayoutRepository @Inject constructor(
    private val preferences: GameOverlayPreferencesRepository,
    private val dao: GameOverlayLayoutDao,
    private val sessionTracker: dagger.Lazy<PlaySessionTracker>
) {
    private val ownLayouts = Mutex()

    val universal: Flow<GameOverlayLayout> = preferences.layout

    fun resolved(gameId: Long?): Flow<ResolvedOverlayLayout> {
        if (gameId == null) return preferences.layout.map { ResolvedOverlayLayout(it) }
        return combine(preferences.layout, dao.observe(gameId)) { universal, own ->
            own?.let { ResolvedOverlayLayout(it.toModel(universal), perGame = true) } ?: ResolvedOverlayLayout(universal)
        }.distinctUntilChanged()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun resolvedForActiveSession(): Flow<ResolvedOverlayLayout> =
        sessionTracker.get().activeSession
            .map { it?.gameId }
            .distinctUntilChanged()
            .flatMapLatest { resolved(it) }

    /**
     * Edits the layout [gameId] shows: its own when it has one, else the universal one.
     */
    suspend fun edit(gameId: Long?, transform: (GameOverlayLayout) -> GameOverlayLayout) {
        if (gameId != null && dao.get(gameId) != null) editGame(gameId, transform) else preferences.update(transform)
    }

    suspend fun editUniversal(transform: (GameOverlayLayout) -> GameOverlayLayout) = preferences.update(transform)

    /**
     * Edits [gameId]'s own layout, which starts as a copy of the universal one. The player list has
     * one place for every game, so moving it changes the universal layout.
     */
    suspend fun editGame(gameId: Long, transform: (GameOverlayLayout) -> GameOverlayLayout) = ownLayouts.withLock {
        val universal = preferences.layout.first()
        val current = dao.get(gameId)?.toModel(universal) ?: universal
        val next = transform(current)
        if (next.players != current.players) preferences.update { it.copy(players = next.players) }
        dao.upsert(next.toEntity(gameId))
    }

    /**
     * Gives [gameId] its own copy of the universal layout, unless it already has a layout.
     */
    suspend fun startPerGame(gameId: Long) = editGame(gameId) { it }

    /**
     * Removes [gameId]'s own layout when it is the same as the universal one.
     */
    suspend fun clearUnchangedPerGame(gameId: Long) = ownLayouts.withLock {
        val universal = preferences.layout.first()
        if (dao.get(gameId)?.toModel(universal) == universal) dao.delete(gameId)
    }

    suspend fun clearPerGame(gameId: Long) = ownLayouts.withLock { dao.delete(gameId) }

    companion object {
        /**
         * A game's own layout, with what every game shares from [universal].
         */
        fun GameOverlayLayoutEntity.toModel(universal: GameOverlayLayout = GameOverlayLayout()): GameOverlayLayout = GameOverlayLayout(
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
            ),
            players = universal.players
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
