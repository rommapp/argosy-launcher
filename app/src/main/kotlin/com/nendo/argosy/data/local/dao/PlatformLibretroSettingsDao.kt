package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.data.platform.PlatformSettingsCandidate
import com.nendo.argosy.data.platform.PlatformSystems
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

@Dao
interface PlatformLibretroSettingsDao {
    @Query(PLATFORM_SETTINGS_CANDIDATES_SQL)
    suspend fun getPlatformSettingsCandidates(platformId: Long): List<PlatformSettingsCandidate>

    suspend fun getSettingsPlatformId(platformId: Long): Long =
        PlatformSystems.settingsPlatformId(platformId, getPlatformSettingsCandidates(platformId))

    @Query("SELECT * FROM platform_libretro_settings WHERE platformId = :platformId")
    suspend fun getByPlatformIdRow(platformId: Long): PlatformLibretroSettingsEntity?

    suspend fun getByPlatformId(platformId: Long): PlatformLibretroSettingsEntity? =
        getByPlatformIdRow(getSettingsPlatformId(platformId))

    @Query("SELECT * FROM platform_libretro_settings WHERE platformId = :platformId")
    fun observeByPlatformIdRow(platformId: Long): Flow<PlatformLibretroSettingsEntity?>

    fun observeByPlatformId(platformId: Long): Flow<PlatformLibretroSettingsEntity?> = flow {
        emitAll(observeByPlatformIdRow(getSettingsPlatformId(platformId)))
    }

    @Query("SELECT * FROM platform_libretro_settings")
    suspend fun getAll(): List<PlatformLibretroSettingsEntity>

    @Query("SELECT * FROM platform_libretro_settings")
    fun observeAll(): Flow<List<PlatformLibretroSettingsEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRow(settings: PlatformLibretroSettingsEntity): Long

    suspend fun upsert(settings: PlatformLibretroSettingsEntity): Long =
        upsertRow(settings.copy(platformId = getSettingsPlatformId(settings.platformId)))

    @Query("DELETE FROM platform_libretro_settings WHERE platformId IN ($SYSTEM_PLATFORM_IDS_SQL)")
    suspend fun deleteByPlatformId(platformId: Long)

    @Query("UPDATE platform_libretro_settings SET frame = NULL WHERE frame = :frameId")
    suspend fun clearFrame(frameId: String)
}
