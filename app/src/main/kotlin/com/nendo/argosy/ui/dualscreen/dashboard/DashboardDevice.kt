package com.nendo.argosy.ui.dualscreen.dashboard

import android.view.Display
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.VolumeController
import com.nendo.argosy.util.ScreenCatalog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class DeviceTarget { PRIMARY_BRIGHTNESS, PRIMARY_VOLUME, SECONDARY_BRIGHTNESS, SECONDARY_VOLUME }

internal data class DeviceLevels(
    val primaryScreen: Int = 1,
    val secondaryScreen: Int? = null,
    val values: Map<DeviceTarget, Float> = emptyMap()
) {
    fun withLevel(target: DeviceTarget, value: Float?): DeviceLevels =
        copy(values = if (value == null) values - target else values + (target to value.coerceIn(0f, 1f)))
}

internal data class DeviceCard(
    val screenNumber: Int,
    val brightness: DeviceTarget?,
    val volume: DeviceTarget?
)

internal fun deviceCards(levels: DeviceLevels): List<DeviceCard> {
    fun card(number: Int, brightness: DeviceTarget, volume: DeviceTarget): DeviceCard? {
        val shownBrightness = brightness.takeIf { it in levels.values }
        val shownVolume = volume.takeIf { it in levels.values }
        if (shownBrightness == null && shownVolume == null) return null
        return DeviceCard(number, shownBrightness, shownVolume)
    }
    return listOfNotNull(
        card(levels.primaryScreen, DeviceTarget.PRIMARY_BRIGHTNESS, DeviceTarget.PRIMARY_VOLUME),
        levels.secondaryScreen?.let {
            card(it, DeviceTarget.SECONDARY_BRIGHTNESS, DeviceTarget.SECONDARY_VOLUME)
        }
    )
}

internal fun levelPercent(value: Float): Int = Math.round(value.coerceIn(0f, 1f) * 100f)

internal class DashboardDeviceController(
    private val brightness: BrightnessController,
    private val volume: VolumeController,
    private val screenCatalog: ScreenCatalog,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _levels = MutableStateFlow(DeviceLevels())
    val levels: StateFlow<DeviceLevels> = _levels.asStateFlow()

    private val pending = DeviceTarget.entries.associateWith { Channel<Float>(Channel.CONFLATED) }

    suspend fun run() = withContext(dispatcher) {
        val read = readAll()
        _levels.update { read }
        coroutineScope {
            DeviceTarget.entries.forEach { target ->
                launch {
                    for (value in pending.getValue(target)) {
                        if (!write(target, value)) {
                            val stored = read(target)
                            _levels.update { it.withLevel(target,stored) }
                        }
                    }
                }
            }
        }
    }

    fun set(target: DeviceTarget, value: Float) {
        if (target !in _levels.value.values) return
        _levels.update { it.withLevel(target,value) }
        pending.getValue(target).trySend(value.coerceIn(0f, 1f))
    }

    private fun readAll(): DeviceLevels {
        val screens = screenCatalog.attachedScreens()
        val primary = screens.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
        val secondary = screens.firstOrNull { it.builtIn && it.displayId != Display.DEFAULT_DISPLAY }
        val targets = if (secondary != null) {
            DeviceTarget.entries
        } else {
            listOf(DeviceTarget.PRIMARY_BRIGHTNESS, DeviceTarget.PRIMARY_VOLUME)
        }
        return targets.fold(
            DeviceLevels(primaryScreen = primary?.number ?: 1, secondaryScreen = secondary?.number)
        ) { levels, target -> levels.withLevel(target,read(target)) }
    }

    private fun read(target: DeviceTarget): Float? = when (target) {
        DeviceTarget.PRIMARY_BRIGHTNESS -> brightness.getBrightness().primary
        DeviceTarget.PRIMARY_VOLUME -> volume.getVolume().primary
        DeviceTarget.SECONDARY_BRIGHTNESS -> brightness.secondaryBrightness()
        DeviceTarget.SECONDARY_VOLUME -> volume.secondaryVolume()
    }

    private fun write(target: DeviceTarget, value: Float): Boolean = when (target) {
        DeviceTarget.PRIMARY_BRIGHTNESS -> brightness.setPrimaryBrightness(value)
        DeviceTarget.PRIMARY_VOLUME -> volume.setPrimaryVolume(value)
        DeviceTarget.SECONDARY_BRIGHTNESS -> brightness.setSecondaryBrightness(value)
        DeviceTarget.SECONDARY_VOLUME -> volume.setSecondaryVolume(value)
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
internal fun rememberDashboardDeviceController(): DashboardDeviceController {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val entry = EntryPointAccessors.fromApplication(context, DashboardDeviceEntryPoint::class.java)
        DashboardDeviceController(entry.brightnessController(), entry.volumeController(), entry.screenCatalog())
    }
}
