package com.nendo.argosy.hardware.pad

import android.content.Context
import android.view.Display
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.SeatLossWatch
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.ui.screens.seating.ControllerSeatingActivity
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.ScreenInteractivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens the controller seat screen over an external emulator when a seated pad leaves while the
 * gatekeeper runs. Built-in cores watch for the same loss in their own process.
 */
@Singleton
class SeatLossPrompter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playSessionTracker: PlaySessionTracker,
    private val padSessions: VpadSessionPublisher,
    private val screenInteractivity: ScreenInteractivity
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val watch = SeatLossWatch()
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            externalGameDisplay().collectLatest { displayId ->
                if (displayId == null) return@collectLatest
                watch.run(VirtualPads.status, screenInteractivity.screenOn) { player ->
                    Logger.info(TAG, "seat $player lost, opening the seat screen on display $displayId")
                    ControllerSeatingActivity.launchOnDisplay(
                        context,
                        displayId,
                        keepSeats = true,
                        emulatorPackage = playSessionTracker.activeSession.value?.emulatorPackage
                    )
                }
            }
        }
    }

    private fun externalGameDisplay(): Flow<Int?> = combine(
        playSessionTracker.activeSession,
        padSessions.externalInFront,
        padSessions.accessibilityBound
    ) { session, front, bound ->
        val external = session?.takeIf { it.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE && !it.isStream }
        when {
            external == null -> null
            front != null && front.packageName == external.emulatorPackage -> front.displayId
            !bound -> DualScreenManagerHolder.instance?.emulatorDisplayId ?: Display.DEFAULT_DISPLAY
            else -> null
        }
    }.distinctUntilChanged()

    private companion object {
        const val TAG = "SeatLossPrompter"
    }
}
