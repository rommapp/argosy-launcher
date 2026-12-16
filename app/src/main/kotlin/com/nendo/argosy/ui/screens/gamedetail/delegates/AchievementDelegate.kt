package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.AchievementDao
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.GameAchievements
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.SteamAchievementsRepository
import com.nendo.argosy.core.game.toAchievementUi
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toAchievementDefinition
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toRommEarnedByBadgeId
import com.nendo.argosy.domain.usecase.achievement.FetchAchievementsUseCase
import com.nendo.argosy.domain.usecase.achievement.VerifyRAGameIdUseCase
import com.nendo.argosy.core.event.AchievementUpdateBus
import com.nendo.argosy.core.game.AchievementUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

class AchievementDelegate @Inject constructor(
    private val achievementDao: AchievementDao,
    private val gameRepository: GameRepository,
    private val raRepository: RetroAchievementsRepository,
    private val steamAchievements: SteamAchievementsRepository,
    private val gameAchievements: GameAchievements,
    private val romMRepository: RomMRepository,
    private val imageCacheManager: ImageCacheManager,
    private val achievementUpdateBus: AchievementUpdateBus,
    private val verifyRAGameIdUseCase: VerifyRAGameIdUseCase,
    private val fetchAchievementsUseCase: FetchAchievementsUseCase
) {
    private val _achievements = MutableStateFlow<List<AchievementUi>>(emptyList())
    val achievements: StateFlow<List<AchievementUi>> = _achievements.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    suspend fun loadCached(gameId: Long) {
        _achievements.value = gameAchievements.cached(gameId)
    }

    fun refresh(scope: CoroutineScope, gameId: Long, rommId: Long?) {
        scope.launch {
            _isLoading.value = true
            val fresh = fetchAndCacheAchievements(rommId, gameId)
            if (fresh.isNotEmpty()) {
                _achievements.value = fresh
            }
            _isLoading.value = false
        }
    }

    private suspend fun fetchAndCacheAchievements(rommId: Long?, gameId: Long): List<AchievementUi> {
        if (gameRepository.getById(gameId)?.source == GameSource.STEAM) {
            steamAchievements.refresh(gameId)
            return gameAchievements.cached(gameId)
        }
        if (rommId != null) {
            return fetchAchievementsFromRomM(rommId, gameId)
        }
        return fetchAchievementsFromRetroAchievements(gameId)
    }

    private suspend fun fetchAchievementsFromRetroAchievements(gameId: Long): List<AchievementUi> {
        val raId = gameRepository.getById(gameId)?.effectiveRaId ?: return emptyList()
        val counts = fetchAchievementsUseCase(gameId = gameId, raId = raId) ?: return emptyList()
        achievementUpdateBus.emit(AchievementUpdateBus.AchievementUpdate(gameId, counts.total, counts.earned))
        return achievementDao.getByGameId(gameId, raRepository.activeOwnerUserId()).map { it.toAchievementUi() }
    }

    private suspend fun fetchAchievementsFromRomM(rommId: Long, gameId: Long): List<AchievementUi> {
        return when (val result = romMRepository.getRom(rommId)) {
            is RomMResult.Success -> {
                val rom = result.data
                val apiAchievements = rom.raMetadata?.achievements ?: emptyList()
                if (apiAchievements.isEmpty()) return emptyList()
                val verifiedRaId = gameRepository.getById(gameId)?.takeIf { it.raIdVerified }?.verifiedRaId
                if (verifiedRaId != null && verifiedRaId != rom.raId) return emptyList()

                val rommEarnedByBadgeId = if (rom.raId != null) {
                    romMRepository.refreshRAProgressionIfNeeded(force = true)
                    romMRepository.getEarnedAchievements(rom.raId).toRommEarnedByBadgeId()
                } else {
                    emptyMap()
                }

                val counts = raRepository.syncAchievementsForGame(
                    gameId = gameId,
                    gameRaId = rom.raId,
                    definitions = apiAchievements.map { it.toAchievementDefinition() },
                    rommEarnedById = rommEarnedByBadgeId
                ) ?: return emptyList()

                gameRepository.updateAchievementsFetchedAt(gameId, System.currentTimeMillis())
                gameRepository.updateAchievementCount(gameId, counts.total, counts.earned)
                achievementUpdateBus.emit(
                    AchievementUpdateBus.AchievementUpdate(gameId, counts.total, counts.earned)
                )

                val savedAchievements =
                    achievementDao.getByGameId(gameId, raRepository.activeOwnerUserId())
                savedAchievements.forEach { achievement ->
                    if (achievement.cachedBadgeUrl == null && achievement.badgeUrl != null) {
                        imageCacheManager.queueBadgeCache(achievement.id, achievement.badgeUrl, achievement.badgeUrlLock)
                    }
                }

                savedAchievements.map { it.toAchievementUi() }
            }
            is RomMResult.Error -> emptyList()
        }
    }
}
