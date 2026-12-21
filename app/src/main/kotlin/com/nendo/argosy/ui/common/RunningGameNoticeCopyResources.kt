package com.nendo.argosy.ui.common

import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.background.GameExitCause
import com.nendo.argosy.data.emulator.background.RunningGameNoticeCopy
import javax.inject.Inject

class RunningGameNoticeCopyResources @Inject constructor() : RunningGameNoticeCopy {
    override val stopped = R.string.running_notice_game_stopped

    override fun stoppedBecause(cause: GameExitCause): Int = when (cause) {
        GameExitCause.VENDOR_CLEANER -> R.string.running_notice_game_stopped_by_cleaner
        GameExitCause.SYSTEM -> R.string.running_notice_game_stopped_by_system
        GameExitCause.CRASH -> R.string.running_notice_game_stopped_by_crash
    }
}
