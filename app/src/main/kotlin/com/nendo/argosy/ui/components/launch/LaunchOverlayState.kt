package com.nendo.argosy.ui.components.launch

import androidx.annotation.StringRes
import com.nendo.argosy.domain.model.LaunchPhase
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.MakeRoomStage
import com.nendo.argosy.domain.model.failure
import com.nendo.argosy.domain.model.phase
import com.nendo.argosy.ui.common.labelRes

/**
 * Whether the presentation display draws this step. Questions stay on the surface taking input;
 * only the recap card mirrors, and every other step leaves the game showcase up.
 */
val LaunchStep.mirrorsToPresentation: Boolean
    get() = this is LaunchStep.Recap

/**
 * Whether the footer carries the B cancel hint. Steps that draw their own cancel button, the
 * recap and a make-room choice, leave it off.
 */
fun LaunchStep.showsCancelHint(appPromptShowing: Boolean): Boolean =
    !appPromptShowing && this !is LaunchStep.Recap && this != LaunchStep.Launching &&
        (this as? LaunchStep.MakeRoom)?.stage != MakeRoomStage.CHOOSE

data class CalmLaunchUi(
    @StringRes val failureLine: Int?,
    val cancellable: Boolean,
    val reflowMs: Int,
    val statusFadeMs: Int,
    val statusFadeDelayMs: Int
)

/**
 * Maps a launch's progress to what the calm column shows. A failure the launch survives shows at
 * once and stays for the rest of the launch; the launch status line carries every other step.
 */
object LaunchOverlayState {
    fun from(
        progress: LaunchProgress,
        reducedMotion: Boolean,
        reflowMs: Int,
        statusFadeMs: Int,
        statusFadeDelayMs: Int
    ): CalmLaunchUi {
        val step = progress.step
        return CalmLaunchUi(
            failureLine = (progress.failure ?: step.failure)?.labelRes,
            cancellable = step.phase != LaunchPhase.LAUNCHING,
            reflowMs = if (reducedMotion) 0 else reflowMs,
            statusFadeMs = if (reducedMotion) 0 else statusFadeMs,
            statusFadeDelayMs = if (reducedMotion) 0 else statusFadeDelayMs
        )
    }
}
