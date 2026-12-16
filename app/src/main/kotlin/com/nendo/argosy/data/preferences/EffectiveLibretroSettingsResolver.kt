package com.nendo.argosy.data.preferences

import com.nendo.argosy.core.emulator.AudioLatencySteps
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.platform.PlatformWeightRegistry
import com.nendo.argosy.libretro.frame.FrameRegistry
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EffectiveLibretroSettingsResolver @Inject constructor(
    private val builtinPreferences: BuiltinEmulatorPreferencesRepository,
    private val platformLibretroSettingsDao: PlatformLibretroSettingsDao,
    private val frameRegistry: FrameRegistry
) {
    suspend fun getEffectiveSettings(
        platformId: Long,
        platformSlug: String
    ): BuiltinEmulatorSettings =
        getEffectiveSettings(platformId, platformSlug, builtinPreferences.getBuiltinEmulatorSettings().first())

    /**
     * The effective settings over an already-read [global], so a caller holding the global
     * settings resolves the per-platform overrides without reading the settings store again.
     */
    suspend fun getEffectiveSettings(
        platformId: Long,
        platformSlug: String,
        global: BuiltinEmulatorSettings
    ): BuiltinEmulatorSettings {
        val perPlatform = platformLibretroSettingsDao.getByPlatformId(platformId)

        val isHeavyPlatform = PlatformWeightRegistry.getWeight(platformSlug) == PlatformWeightRegistry.Weight.HEAVY

        val effectiveShader = perPlatform?.shader ?: global.shader
        val effectiveChainJson = perPlatform?.shaderChain ?: global.shaderChainJson

        return BuiltinEmulatorSettings(
            shader = effectiveShader,
            shaderChainJson = effectiveChainJson,
            filter = perPlatform?.filter ?: global.filter,
            aspectRatio = perPlatform?.aspectRatio ?: global.aspectRatio,
            portraitPosition = perPlatform?.portraitPosition ?: global.portraitPosition,
            rotation = perPlatform?.rotation ?: global.rotation,
            overscanCrop = perPlatform?.overscanCrop ?: global.overscanCrop,
            skipDuplicateFrames = perPlatform?.skipDuplicateFrames ?: global.skipDuplicateFrames,
            lowLatencyAudio = perPlatform?.lowLatencyAudio ?: global.lowLatencyAudio,
            audioVolume = perPlatform?.audioVolume ?: global.audioVolume,
            audioLatencyMs = perPlatform?.audioLatencyMs?.let(AudioLatencySteps::normalize)
                ?: global.audioLatencyMs,
            blackFrameInsertion = perPlatform?.blackFrameInsertion ?: global.blackFrameInsertion,
            framesEnabled = global.framesEnabled,
            frame = resolveEffectiveFrame(global.framesEnabled, platformSlug, perPlatform?.frame),
            fastForwardEnabled = perPlatform?.fastForwardEnabled ?: global.fastForwardEnabled,
            fastForwardSpeed = perPlatform?.fastForwardSpeed ?: global.fastForwardSpeed,
            fastForwardMode = global.fastForwardMode,
            selectAsBack = global.selectAsBack,
            dualScreenMatchSize = global.dualScreenMatchSize,
            fastForwardPreservePitch = global.fastForwardPreservePitch,
            rewindEnabled = if (isHeavyPlatform) false
                           else (perPlatform?.rewindEnabled ?: global.rewindEnabled),
            rewindSpeed = perPlatform?.rewindSpeed ?: global.rewindSpeed,
            rewindBufferDuration = perPlatform?.rewindBufferDuration ?: global.rewindBufferDuration,
            forceSoftwareTiming = perPlatform?.vsync?.let { !it } ?: global.forceSoftwareTiming,
            rumbleEnabled = perPlatform?.rumbleEnabled ?: global.rumbleEnabled,
            motionEnabled = perPlatform?.motionEnabled ?: global.motionEnabled,
            limitHotkeysToPlayer1 = global.limitHotkeysToPlayer1,
            confirmReturnHome = global.confirmReturnHome,
            analogAsDpad = perPlatform?.analogAsDpad
                ?: !PlatformWeightRegistry.hasAnalogStick(platformSlug),
            dpadAsAnalog = perPlatform?.dpadAsAnalog ?: false,
            autoSaveState = perPlatform?.autoSaveState ?: global.autoSaveState,
            autoRestoreState = perPlatform?.autoRestoreState ?: global.autoRestoreState,
            autoRestoreStateMode = global.autoRestoreStateMode,
            preferNewerServerSave = perPlatform?.preferNewerServerSave ?: global.preferNewerServerSave,
            hwCoreSaveStatesEnabled = perPlatform?.hwCoreSaveStates ?: global.hwCoreSaveStatesEnabled
        )
    }

    private fun resolveEffectiveFrame(
        framesEnabled: Boolean,
        platformSlug: String,
        platformOverride: String?
    ): String? {
        if (!framesEnabled) return null
        return when (platformOverride) {
            null -> frameRegistry.getFramesForPlatform(platformSlug).firstOrNull()?.id
            FrameRegistry.NO_FRAME_ID -> null
            else -> platformOverride
        }
    }
}
