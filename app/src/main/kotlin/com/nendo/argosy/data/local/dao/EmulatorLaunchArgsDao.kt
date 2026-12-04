package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nendo.argosy.data.local.entity.EmulatorLaunchArgsEntity
import com.nendo.argosy.data.platform.PlatformSettingsCandidate
import com.nendo.argosy.data.platform.PlatformSystems
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

@Dao
interface EmulatorLaunchArgsDao {

    @Query(PLATFORM_SETTINGS_CANDIDATES_SQL)
    suspend fun getPlatformSettingsCandidates(platformId: Long): List<PlatformSettingsCandidate>

    suspend fun getSettingsPlatformId(platformId: Long): Long =
        PlatformSystems.settingsPlatformId(platformId, getPlatformSettingsCandidates(platformId))

    @Query("SELECT * FROM emulator_launch_args WHERE platformId = :platformId AND emulatorId = :emulatorId LIMIT 1")
    suspend fun getByPlatformAndEmulatorRow(platformId: Long, emulatorId: String): EmulatorLaunchArgsEntity?

    suspend fun getByPlatformAndEmulator(platformId: Long, emulatorId: String): EmulatorLaunchArgsEntity? =
        getByPlatformAndEmulatorRow(getSettingsPlatformId(platformId), emulatorId)

    @Query("SELECT * FROM emulator_launch_args WHERE platformId = :platformId AND emulatorId = :emulatorId LIMIT 1")
    fun observeByPlatformAndEmulatorRow(platformId: Long, emulatorId: String): Flow<EmulatorLaunchArgsEntity?>

    fun observeByPlatformAndEmulator(platformId: Long, emulatorId: String): Flow<EmulatorLaunchArgsEntity?> = flow {
        emitAll(observeByPlatformAndEmulatorRow(getSettingsPlatformId(platformId), emulatorId))
    }

    @Query("SELECT * FROM emulator_launch_args")
    suspend fun getAll(): List<EmulatorLaunchArgsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRow(entity: EmulatorLaunchArgsEntity)

    suspend fun upsert(entity: EmulatorLaunchArgsEntity) =
        upsertRow(entity.copy(platformId = getSettingsPlatformId(entity.platformId)))

    @Query(
        "DELETE FROM emulator_launch_args WHERE platformId IN ($SYSTEM_PLATFORM_IDS_SQL) " +
            "AND emulatorId = :emulatorId"
    )
    suspend fun deleteByPlatformAndEmulator(platformId: Long, emulatorId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM emulator_launch_args WHERE platformId = :platformId AND emulatorId = :emulatorId)")
    suspend fun hasOverrideRow(platformId: Long, emulatorId: String): Boolean

    suspend fun hasOverride(platformId: Long, emulatorId: String): Boolean =
        hasOverrideRow(getSettingsPlatformId(platformId), emulatorId)
}
