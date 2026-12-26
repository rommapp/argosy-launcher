package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.social.GameCompletion
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.domain.model.CompletionStatus
import javax.inject.Inject

/**
 * Saves the status the player picked for a game, and tells friends when that finishes it.
 */
class ChooseGameStatusUseCase @Inject constructor(
    private val gameDao: GameDao,
    private val romMRepository: RomMRepository,
    private val socialRepository: SocialRepository
) {
    suspend operator fun invoke(gameId: Long, status: String?): RomMResult<Unit> {
        val before = gameDao.getById(gameId)
        val result = romMRepository.updateUserStatus(gameId, status)
        if (before == null || result !is RomMResult.Success) return result
        val completion = completionOf(from = before.status, to = status) ?: return result
        if (!socialRepository.privateGames.marks.value.isPrivate(before)) socialRepository.emitCompleted(before, completion)
        return result
    }

    private fun completionOf(from: String?, to: String?): GameCompletion? {
        val old = CompletionStatus.fromApiValue(from)
        return when (CompletionStatus.fromApiValue(to)) {
            old -> null
            CompletionStatus.COMPLETED_100 -> GameCompletion.FULL
            CompletionStatus.FINISHED -> GameCompletion.FINISHED.takeIf { old != CompletionStatus.COMPLETED_100 }
            else -> null
        }
    }
}
