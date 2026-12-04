package com.nendo.argosy.hardware

import com.nendo.argosy.data.emulator.OrphanVerdict
import com.nendo.argosy.data.emulator.orphanVerdict

enum class RespawnAction { WAIT, RECOVER, ATTACH }

object CompanionRespawn {

    fun atCreate(hasSession: Boolean, gameOnUncoveredDisplay: Boolean): RespawnAction =
        if (hasSession && !gameOnUncoveredDisplay) RespawnAction.WAIT else RespawnAction.RECOVER

    suspend fun afterPoll(
        managerExists: Boolean,
        hasSession: Boolean,
        gameOnUncoveredDisplay: Boolean,
        msSinceProcessStart: Long,
        onScreen: suspend () -> Boolean?
    ): RespawnAction = when {
        managerExists -> RespawnAction.ATTACH
        !hasSession || gameOnUncoveredDisplay -> RespawnAction.RECOVER
        orphanVerdict(onScreen(), msSinceProcessStart) == OrphanVerdict.END -> RespawnAction.RECOVER
        else -> RespawnAction.WAIT
    }
}
