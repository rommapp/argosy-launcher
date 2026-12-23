package com.nendo.argosy.data.local.converter

import androidx.room.TypeConverter
import com.nendo.argosy.data.local.entity.SocialSyncStatus
import com.nendo.argosy.data.local.entity.SocialSyncType
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import com.nendo.argosy.data.security.StoredSecret
import java.time.Instant

class Converters {

    @TypeConverter
    fun fromTimestamp(value: Long?): Instant? = value?.let { Instant.ofEpochMilli(it) }

    @TypeConverter
    fun toTimestamp(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun fromGameSource(source: GameSource): String = source.name

    @TypeConverter
    fun toGameSource(value: String): GameSource = GameSource.valueOf(value)

    @TypeConverter
    fun fromStoredSecret(secret: StoredSecret): String = secret.toColumn()

    @TypeConverter
    fun toStoredSecret(value: String): StoredSecret = StoredSecret.fromColumn(value)

    @TypeConverter
    fun fromFileOrigin(origin: FileOrigin): String = origin.name

    @TypeConverter
    fun toFileOrigin(value: String): FileOrigin = FileOrigin.valueOf(value)

    @TypeConverter
    fun fromSocialSyncType(type: SocialSyncType): String = type.name

    @TypeConverter
    fun toSocialSyncType(value: String): SocialSyncType = SocialSyncType.valueOf(value)

    @TypeConverter
    fun fromSocialSyncStatus(status: SocialSyncStatus): String = status.name

    @TypeConverter
    fun toSocialSyncStatus(value: String): SocialSyncStatus = SocialSyncStatus.valueOf(value)

    @TypeConverter
    fun fromLocalMetadataState(state: LocalMetadataState?): Int? = state?.code

    @TypeConverter
    fun toLocalMetadataState(code: Int?): LocalMetadataState? = code?.let(LocalMetadataState::fromCode)
}
