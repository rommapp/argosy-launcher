package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "emulator_configs",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("platformId"),
        Index("gameId", unique = true)
    ]
)
data class EmulatorConfigEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val platformId: Long?,
    val gameId: Long?,

    val packageName: String?,
    val displayName: String?,
    val coreName: String?,
    val isDefault: Boolean = false,
    val preferredExtension: String? = null,
    val useFileUri: Boolean? = null,
    val displayTarget: String? = null,
    val savePath: String? = null,
    val selectedMemcardPath: String? = null,
    val controllerTypes: String? = null,
    val gpuDriver: String? = null,
    val graphicsBackend: String? = null,
    val emulatorId: String? = null
)
