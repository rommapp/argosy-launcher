package com.nendo.argosy.ui.dualscreen.dashboard

import android.view.Display
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.VolumeController
import com.nendo.argosy.ui.components.DeviceLevelSource
import com.nendo.argosy.ui.components.DeviceLevelTarget
import com.nendo.argosy.ui.components.DeviceLevels
import com.nendo.argosy.util.ScreenCatalog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal data class DeviceScreens(val primary: Int = 1, val secondary: Int? = null) {
    val levelTargets: List<DeviceLevelTarget>
        get() = if (secondary != null) DeviceLevelTarget.entries else DeviceLevelTarget.PRIMARY
}

internal data class DeviceCard(
    val screenNumber: Int,
    val brightness: DeviceLevelTarget?,
    val volume: DeviceLevelTarget?
)

internal fun deviceCards(screens: DeviceScreens, levels: DeviceLevels): List<DeviceCard> {
    fun card(number: Int, brightness: DeviceLevelTarget, volume: DeviceLevelTarget): DeviceCard? {
        val shownBrightness = brightness.takeIf { levels[it] != null }
        val shownVolume = volume.takeIf { levels[it] != null }
        if (shownBrightness == null && shownVolume == null) return null
        return DeviceCard(number, shownBrightness, shownVolume)
    }
    return listOfNotNull(
        card(screens.primary, DeviceLevelTarget.PRIMARY_BRIGHTNESS, DeviceLevelTarget.PRIMARY_VOLUME),
        screens.secondary?.let {
            card(it, DeviceLevelTarget.SECONDARY_BRIGHTNESS, DeviceLevelTarget.SECONDARY_VOLUME)
        }
    )
}

internal class DashboardDevice(
    val levels: DeviceLevelSource,
    private val screenCatalog: ScreenCatalog,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _screens = MutableStateFlow<DeviceScreens?>(null)
    val screens: StateFlow<DeviceScreens?> = _screens.asStateFlow()

    suspend fun load() {
        val found = withContext(dispatcher) { readScreens() }
        _screens.update { found }
        levels.refresh(found.levelTargets)
    }

    private fun readScreens(): DeviceScreens {
        val attached = screenCatalog.attachedScreens()
        val primary = attached.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
        val secondary = attached.firstOrNull { it.builtIn && it.displayId != Display.DEFAULT_DISPLAY }
        return DeviceScreens(primary = primary?.number ?: 1, secondary = secondary?.number)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DashboardDeviceEntryPoint {
    fun brightnessController(): BrightnessController
    fun volumeController(): VolumeController
    fun screenCatalog(): ScreenCatalog
}

@Composable
internal fun rememberDashboardDevice(): DashboardDevice {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember(context, scope) {
        val entry = EntryPointAccessors.fromApplication(context, DashboardDeviceEntryPoint::class.java)
        DashboardDevice(
            levels = DeviceLevelSource(entry.brightnessController(), entry.volumeController(), scope),
            screenCatalog = entry.screenCatalog()
        )
    }
}
