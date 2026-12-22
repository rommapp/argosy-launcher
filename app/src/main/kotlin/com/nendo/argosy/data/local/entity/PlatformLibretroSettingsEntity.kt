package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "platform_libretro_settings",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId", unique = true)]
)
data class PlatformLibretroSettingsEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val platformId: Long,
    val shader: String? = null,
    val shaderChain: String? = null,
    val filter: String? = null,
    val aspectRatio: String? = null,
    val portraitPosition: String? = null,
    val rotation: Int? = null,
    val overscanCrop: Int? = null,
    val blackFrameInsertion: Boolean? = null,
    val frame: String? = null,
    val fastForwardEnabled: Boolean? = null,
    val fastForwardSpeed: Int? = null,
    val rewindEnabled: Boolean? = null,
    val skipDuplicateFrames: Boolean? = null,
    val lowLatencyAudio: Boolean? = null,
    val audioVolume: Int? = null,
    val audioLatencyMs: Int? = null,
    val analogAsDpad: Boolean? = null,
    val dpadAsAnalog: Boolean? = null,
    val rumbleEnabled: Boolean? = null,
    val rewindSpeed: Int? = null,
    val rewindBufferDuration: Int? = null,
    val vsync: Boolean? = null,
    val savePath: String? = null,
    val statePath: String? = null,
    val autoSaveState: Boolean? = null,
    val autoRestoreState: Boolean? = null,
    val hwCoreSaveStates: Boolean? = null,
    val frameOffsetX: Float? = null,
    val frameOffsetY: Float? = null,
    val frameZoom: Float? = null,
    val preferNewerServerSave: Boolean? = null,
    val graphicsApi: String? = null,
    val gpuDriver: String? = null,
    val motionEnabled: Boolean? = null,
    val blurredFill: Boolean? = null
) {
    fun hasAnyOverrides(): Boolean =
        hasAnyVideoOverrides() || hasAnyControlOverrides() || hasAnyPathOverrides() || hasAnySavingOverrides()

    fun hasAnySavingOverrides(): Boolean =
        autoSaveState != null ||
        autoRestoreState != null ||
        preferNewerServerSave != null ||
        hwCoreSaveStates != null

    fun hasAnyVideoOverrides(): Boolean =
        shader != null ||
        shaderChain != null ||
        filter != null ||
        aspectRatio != null ||
        portraitPosition != null ||
        rotation != null ||
        overscanCrop != null ||
        blackFrameInsertion != null ||
        frame != null ||
        blurredFill != null ||
        fastForwardEnabled != null ||
        fastForwardSpeed != null ||
        rewindEnabled != null ||
        skipDuplicateFrames != null ||
        lowLatencyAudio != null ||
        audioVolume != null ||
        audioLatencyMs != null ||
        rewindSpeed != null ||
        rewindBufferDuration != null ||
        vsync != null ||
        graphicsApi != null ||
        gpuDriver != null

    fun hasAnyControlOverrides(): Boolean =
        analogAsDpad != null || dpadAsAnalog != null || rumbleEnabled != null || motionEnabled != null

    fun hasAnyPathOverrides(): Boolean = savePath != null || statePath != null
}
