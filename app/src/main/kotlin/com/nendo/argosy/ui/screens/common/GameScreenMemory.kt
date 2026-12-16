package com.nendo.argosy.ui.screens.common

import android.content.Context
import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.domain.usecase.game.ConfigureEmulatorUseCase
import com.nendo.argosy.ui.screens.home.gameDisplayTargetFor
import com.nendo.argosy.util.DisplayAffinityHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Stores the screen a player picked for a game as that game's display setting.
 */
class GameScreenMemory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val displayAffinityHelper: DisplayAffinityHelper,
    private val configureEmulator: ConfigureEmulatorUseCase
) {
    private val sessionStateStore by lazy { SessionStateStore(context) }

    suspend fun remember(gameId: Long, displayId: Int) = withContext(Dispatchers.IO) {
        val rolesSwapped = sessionStateStore.isRolesSwapped()
        val target = gameDisplayTargetFor(
            displayId = displayId,
            roleDisplayIds = displayAffinityHelper.getRoleDisplayIds(rolesSwapped),
            appScreenDisplayId = displayAffinityHelper.appScreenDisplayId(rolesSwapped)
        )
        if (target != null) configureEmulator.setDisplayTargetForGame(gameId, target.name)
    }
}
