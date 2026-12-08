package com.nendo.argosy.ui.components.launch

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.SyncProgress

/**
 * What the launch status line says. The launcher maps its launch steps here; a built-in game adds
 * [STARTING] until its first frame, [COMPILING_SHADERS] in its place while the core builds its
 * shaders before that frame, and [RESTORING_STATE] while it loads a state.
 */
enum class LaunchStatusPhase(@StringRes val labelRes: Int) {
    FINISHING_PREVIOUS(R.string.ui_launch_status_finishing_previous),
    LOADING_RECAP(R.string.ui_launch_status_loading_recap),
    CHECKING_SAVES(R.string.ui_launch_status_checking_saves),
    DOWNLOADING_SAVE(R.string.ui_launch_status_downloading_save),
    RESTORING_SAVE(R.string.ui_launch_status_restoring_save),
    DOWNLOADING_CORE(R.string.ui_launch_status_downloading_core),
    PREPARING(R.string.ui_launch_status_preparing),
    EMULATOR_SETTINGS(R.string.ui_launch_status_emulator_settings),
    STARTING(R.string.ui_launch_status_starting),
    COMPILING_SHADERS(R.string.ui_launch_status_compiling_shaders),
    RESTORING_STATE(R.string.ui_launch_status_restoring_state)
}

/**
 * The status line for this step, null while the step asks the player something and the launch
 * overlay's question holds the screen.
 */
val LaunchStep.statusPhase: LaunchStatusPhase?
    get() = when (this) {
        LaunchStep.FinishingPrevious -> LaunchStatusPhase.FINISHING_PREVIOUS
        LaunchStep.RecapLoading -> LaunchStatusPhase.LOADING_RECAP
        is LaunchStep.Recap, is LaunchStep.Question, is LaunchStep.MakeRoom -> null
        is LaunchStep.Save -> progress.statusPhase
        is LaunchStep.DownloadingCore -> LaunchStatusPhase.DOWNLOADING_CORE
        LaunchStep.Starting, LaunchStep.PreparingSystemFiles, LaunchStep.PreparingUi -> LaunchStatusPhase.PREPARING
        LaunchStep.FinishingEmulatorSettings -> LaunchStatusPhase.EMULATOR_SETTINGS
        LaunchStep.Launching -> LaunchStatusPhase.STARTING
    }

private val SyncProgress.statusPhase: LaunchStatusPhase
    get() = when (this) {
        is SyncProgress.PreLaunch.Downloading -> LaunchStatusPhase.DOWNLOADING_SAVE
        is SyncProgress.PreLaunch.Writing -> LaunchStatusPhase.RESTORING_SAVE
        is SyncProgress.PreLaunch.Launching -> LaunchStatusPhase.STARTING
        else -> LaunchStatusPhase.CHECKING_SAVES
    }
