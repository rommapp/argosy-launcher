package com.nendo.argosy.hardware

import android.os.Build
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.preferences.TuningRestorePoint
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The device writes a performance profile makes. Every call blocks on sysfs, settings or
 * root-shell I/O and runs off the main thread.
 */
interface TuningDevice {
    val canTune: Boolean

    val board: String

    val deviceModel: String

    /**
     * Firmware and kernel build. Anything Auto learned under a different value is discarded.
     */
    val fingerprint: String

    val steps: ClockSteps?

    val stock: ClockLimits?

    fun usable(profile: PerformanceProfile): Boolean

    fun snapshot(): TuningRestorePoint

    /**
     * Writes the profile's mode, then its fan, then its refresh rate, then its limits. A null
     * field leaves that setting as it is.
     */
    suspend fun applyProfile(profile: PerformanceProfile): Boolean

    /**
     * Returns every limit to stock, then writes [point] back. A null refresh rate clears the pin.
     */
    suspend fun restore(point: TuningRestorePoint): Boolean

    fun applyLimits(limits: ClockLimits): Boolean

    fun clearLimits(): Boolean
}

@Singleton
class DeviceTuning @Inject constructor(
    private val resolver: DevicePerformanceResolver,
    private val clockLimits: ClockLimitControl,
    private val refreshController: DisplayRefreshController
) : TuningDevice {

    private val backend: DevicePerformance? by lazy { resolver.resolve() }

    override val canTune: Boolean get() = clockLimits.isAvailable && backend?.canWrite != false

    override val board: String get() = clockLimits.board

    override val deviceModel: String get() = Build.MODEL

    override val fingerprint: String get() = Build.FINGERPRINT + "|" + System.getProperty("os.version").orEmpty()

    override val steps: ClockSteps? get() = clockLimits.steps

    override val stock: ClockLimits? get() = clockLimits.stock

    override fun usable(profile: PerformanceProfile): Boolean =
        profile.board == clockLimits.board && profile.cpuMaxKhz.size == clockLimits.stock?.cpuMaxKhz?.size

    override fun snapshot(): TuningRestorePoint {
        val backend = backend
        val fan = backend?.controlsFan == true
        return TuningRestorePoint(
            performanceMode = backend?.currentMode()?.name,
            fanMode = if (fan) AynFanSettings.mode() else null,
            fanDuty = if (fan) AynFanSettings.duty() else null,
            refreshRateHz = if (backend?.controlsRefreshRate == true) refreshController.currentRateHz() else null
        )
    }

    override suspend fun applyProfile(profile: PerformanceProfile): Boolean {
        writeBase(profile.performanceMode, profile.fanMode, profile.fanDuty)
        if (backend?.controlsRefreshRate == true) {
            profile.refreshRateHz?.let { hz ->
                refreshController.setRateHz(hz.takeIf { it != PerformanceProfile.REFRESH_SYSTEM })
            }
        }
        return clockLimits.apply(profile.limits)
    }

    override suspend fun restore(point: TuningRestorePoint): Boolean {
        val cleared = clockLimits.clear()
        writeBase(point.performanceMode, point.fanMode, point.fanDuty)
        if (backend?.controlsRefreshRate == true) refreshController.setRateHz(point.refreshRateHz)
        return cleared
    }

    override fun applyLimits(limits: ClockLimits): Boolean = clockLimits.apply(limits)

    override fun clearLimits(): Boolean = clockLimits.clear()

    private suspend fun writeBase(mode: String?, fanMode: Int?, fanDuty: Int?) {
        val backend = backend ?: return
        PerformanceMode.fromString(mode)?.takeIf { it in backend.modes }?.let { target ->
            backend.applyMode(target)
            if (backend.controlsFan) delay(AynFanSettings.MODE_SETTLE_MS)
        }
        if (!backend.controlsFan) return
        fanMode?.let { AynFanSettings.setMode(it) }
        fanDuty?.let { AynFanSettings.setDuty(it) }
    }
}
