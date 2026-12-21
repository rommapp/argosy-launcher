package com.nendo.argosy.data.emulator.background

import androidx.annotation.StringRes

interface RunningGameNoticeCopy {
    @get:StringRes val stopped: Int

    @StringRes
    fun stoppedBecause(cause: GameExitCause): Int
}
