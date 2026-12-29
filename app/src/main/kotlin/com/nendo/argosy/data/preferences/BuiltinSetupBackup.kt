package com.nendo.argosy.data.preferences

import com.nendo.argosy.data.local.dao.CoreOptionOverrideDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.local.entity.CoreOptionOverrideEntity
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

/**
 * The built-in emulator's per-platform settings and core options in the settings backup. Save and
 * state folders, the GPU driver and the frame name things on the device that wrote the file and are
 * never carried; import keeps the values the device already holds for them.
 */
class BuiltinSetupBackup @Inject constructor(
    private val platformSettingsDao: PlatformLibretroSettingsDao,
    private val coreOptionDao: CoreOptionOverrideDao,
    private val platformDao: PlatformDao
) {

    suspend fun export(): JSONObject {
        val platforms = platformDao.getAllPlatforms().associateBy { it.id }
        val platformRows = JSONArray()
        platformSettingsDao.getAll().forEach { settings ->
            val platform = platforms[settings.platformId] ?: return@forEach
            val values = settings.toJson().takeIf { it.length() > 0 } ?: return@forEach
            platformRows.put(platformKey(platform).put(FIELD_SETTINGS, values))
        }
        val optionRows = JSONArray()
        coreOptionDao.getAll().forEach { option ->
            optionRows.put(
                JSONObject()
                    .put(FIELD_CORE, option.coreId)
                    .put(FIELD_KEY, option.optionKey)
                    .put(FIELD_VALUE, option.value)
            )
        }
        return JSONObject().put(FIELD_PLATFORMS, platformRows).put(FIELD_CORE_OPTIONS, optionRows)
    }

    fun count(section: JSONObject): Int = listOf(FIELD_PLATFORMS, FIELD_CORE_OPTIONS)
        .sumOf { section.optJSONArray(it)?.length() ?: 0 }

    suspend fun import(section: JSONObject): PlatformSetupImport {
        val results = section.optJSONArray(FIELD_PLATFORMS).objects().map { importPlatform(it) } +
            section.optJSONArray(FIELD_CORE_OPTIONS).objects().map { importCoreOption(it) }
        return PlatformSetupImport(applied = results.count { it }, skipped = results.count { !it })
    }

    private suspend fun importPlatform(row: JSONObject): Boolean {
        val platform = platformDao.platformOf(row) ?: return false
        val values = row.optJSONObject(FIELD_SETTINGS) ?: return false
        val kept = platformSettingsDao.getByPlatformId(platform.id) ?: PlatformLibretroSettingsEntity(platformId = platform.id)
        platformSettingsDao.upsert(values.toSettings(kept))
        return true
    }

    private suspend fun importCoreOption(row: JSONObject): Boolean {
        coreOptionDao.upsert(
            CoreOptionOverrideEntity(
                coreId = row.optStringOrNull(FIELD_CORE) ?: return false,
                optionKey = row.optStringOrNull(FIELD_KEY) ?: return false,
                value = row.optStringOrNull(FIELD_VALUE) ?: return false
            )
        )
        return true
    }

    private fun PlatformLibretroSettingsEntity.toJson(): JSONObject = JSONObject()
        .putOpt("shader", shader)
        .putOpt("shader_chain", shaderChain)
        .putOpt("filter", filter)
        .putOpt("aspect_ratio", aspectRatio)
        .putOpt("portrait_position", portraitPosition)
        .putOpt("rotation", rotation)
        .putOpt("overscan_crop", overscanCrop)
        .putOpt("black_frame_insertion", blackFrameInsertion)
        .putOpt("fast_forward_enabled", fastForwardEnabled)
        .putOpt("fast_forward_speed", fastForwardSpeed)
        .putOpt("rewind_enabled", rewindEnabled)
        .putOpt("skip_duplicate_frames", skipDuplicateFrames)
        .putOpt("low_latency_audio", lowLatencyAudio)
        .putOpt("audio_volume", audioVolume)
        .putOpt("audio_latency_ms", audioLatencyMs)
        .putOpt("analog_as_dpad", analogAsDpad)
        .putOpt("dpad_as_analog", dpadAsAnalog)
        .putOpt("rumble_enabled", rumbleEnabled)
        .putOpt("rewind_speed", rewindSpeed)
        .putOpt("rewind_buffer_duration", rewindBufferDuration)
        .putOpt("vsync", vsync)
        .putOpt("auto_save_state", autoSaveState)
        .putOpt("auto_restore_state", autoRestoreState)
        .putOpt("hw_core_save_states", hwCoreSaveStates)
        .putOpt("prefer_newer_server_save", preferNewerServerSave)
        .putOpt("graphics_api", graphicsApi)
        .putOpt("motion_enabled", motionEnabled)
        .putOpt("blurred_fill", blurredFill)

    private fun JSONObject.toSettings(kept: PlatformLibretroSettingsEntity) = PlatformLibretroSettingsEntity(
        id = kept.id,
        platformId = kept.platformId,
        shader = optStringOrNull("shader"),
        shaderChain = optStringOrNull("shader_chain"),
        filter = optStringOrNull("filter"),
        aspectRatio = optStringOrNull("aspect_ratio"),
        portraitPosition = optStringOrNull("portrait_position"),
        rotation = intOrNull("rotation"),
        overscanCrop = intOrNull("overscan_crop"),
        blackFrameInsertion = flagOrNull("black_frame_insertion"),
        frame = kept.frame,
        fastForwardEnabled = flagOrNull("fast_forward_enabled"),
        fastForwardSpeed = intOrNull("fast_forward_speed"),
        rewindEnabled = flagOrNull("rewind_enabled"),
        skipDuplicateFrames = flagOrNull("skip_duplicate_frames"),
        lowLatencyAudio = flagOrNull("low_latency_audio"),
        audioVolume = intOrNull("audio_volume"),
        audioLatencyMs = intOrNull("audio_latency_ms"),
        analogAsDpad = flagOrNull("analog_as_dpad"),
        dpadAsAnalog = flagOrNull("dpad_as_analog"),
        rumbleEnabled = flagOrNull("rumble_enabled"),
        rewindSpeed = intOrNull("rewind_speed"),
        rewindBufferDuration = intOrNull("rewind_buffer_duration"),
        vsync = flagOrNull("vsync"),
        savePath = kept.savePath,
        statePath = kept.statePath,
        autoSaveState = flagOrNull("auto_save_state"),
        autoRestoreState = flagOrNull("auto_restore_state"),
        hwCoreSaveStates = flagOrNull("hw_core_save_states"),
        frameOffsetX = kept.frameOffsetX,
        frameOffsetY = kept.frameOffsetY,
        frameZoom = kept.frameZoom,
        preferNewerServerSave = flagOrNull("prefer_newer_server_save"),
        graphicsApi = optStringOrNull("graphics_api"),
        gpuDriver = kept.gpuDriver,
        motionEnabled = flagOrNull("motion_enabled"),
        blurredFill = flagOrNull("blurred_fill")
    )

    private fun JSONObject.intOrNull(name: String): Int? = (opt(name) as? Number)?.toInt()

    private fun JSONObject.flagOrNull(name: String): Boolean? = opt(name) as? Boolean

    companion object {
        const val FIELD_SECTION = "builtin_setup"
        private const val FIELD_PLATFORMS = "platforms"
        private const val FIELD_CORE_OPTIONS = "core_options"
        private const val FIELD_SETTINGS = "settings"
        private const val FIELD_CORE = "core"
        private const val FIELD_KEY = "key"
        private const val FIELD_VALUE = "value"
    }
}
