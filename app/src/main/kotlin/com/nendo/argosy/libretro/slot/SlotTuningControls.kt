package com.nendo.argosy.libretro.slot

import android.os.Bundle
import androidx.core.os.bundleOf
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.hardware.TuningPanel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * A slot process's [PerformanceTuningControls]: the panel is the main process's session as
 * [SlotHostService] last pushed it, and every change runs on that session.
 */
class SlotTuningControls(private val link: RemoteGameSessionLink) : PerformanceTuningControls {

    override val panel: Flow<TuningPanel?> = link.tuningPanel

    override val saveTargets: StateFlow<SaveTargets?> = link.tuningTargets

    override suspend fun pick(profileId: String) =
        call(SlotProtocol.TUNING_PICK, bundleOf(SlotProtocol.KEY_PROFILE_ID to profileId))

    override suspend fun setLimits(limits: ClockLimits) =
        call(SlotProtocol.TUNING_SET_LIMITS, bundleOf(SlotProtocol.KEY_LIMITS to TuningWire.limits(limits).toString()))

    override suspend fun saveAsNew(name: String) =
        call(SlotProtocol.TUNING_SAVE_AS_NEW, bundleOf(SlotProtocol.KEY_NAME to name))

    override suspend fun updateActive() = call(SlotProtocol.TUNING_UPDATE_ACTIVE, Bundle())

    override suspend fun assignActive(tier: ProfileTier) =
        call(SlotProtocol.TUNING_ASSIGN_ACTIVE, bundleOf(SlotProtocol.KEY_TIER to tier.token))

    override suspend fun setAuto(enabled: Boolean) =
        call(SlotProtocol.TUNING_SET_AUTO, bundleOf(SlotProtocol.KEY_ENABLED to enabled))

    override suspend fun setAutoTarget(fps: Int) =
        call(SlotProtocol.TUNING_SET_AUTO_TARGET, bundleOf(SlotProtocol.KEY_FPS to fps))

    private suspend fun call(op: String, args: Bundle): Boolean {
        args.putString(SlotProtocol.KEY_TUNING_OP, op)
        return link.request(SlotProtocol.TUNING_CALL, args, CALL_TIMEOUT_MS)?.getBoolean(SlotProtocol.KEY_OK) ?: false
    }

    private companion object {
        const val CALL_TIMEOUT_MS = 10_000L
    }
}
