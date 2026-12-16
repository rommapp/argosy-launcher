package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.AutoTuningGameEntity
import com.nendo.argosy.data.local.entity.PerformanceProfileAssignmentEntity
import com.nendo.argosy.data.local.entity.PerformanceProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PerformanceProfileDao {

    @Query("SELECT * FROM performance_profiles ORDER BY createdAt")
    fun observeProfiles(): Flow<List<PerformanceProfileEntity>>

    @Query("SELECT * FROM performance_profiles WHERE id = :id")
    suspend fun getProfile(id: String): PerformanceProfileEntity?

    @Upsert
    suspend fun upsertProfile(profile: PerformanceProfileEntity)

    @Query("DELETE FROM performance_profiles WHERE id = :id")
    suspend fun deleteProfileRow(id: String)

    @Query("DELETE FROM performance_profile_assignments WHERE profileId = :profileId")
    suspend fun deleteAssignmentsTo(profileId: String)

    @Transaction
    suspend fun deleteProfile(id: String) {
        deleteAssignmentsTo(id)
        deleteProfileRow(id)
    }

    @Query("SELECT * FROM performance_profile_assignments")
    fun observeAssignments(): Flow<List<PerformanceProfileAssignmentEntity>>

    @Query("SELECT * FROM performance_profile_assignments WHERE tier = :tier AND scopeKey = :scopeKey")
    suspend fun getAssignment(tier: String, scopeKey: String): PerformanceProfileAssignmentEntity?

    @Upsert
    suspend fun upsertAssignment(assignment: PerformanceProfileAssignmentEntity)

    @Query("DELETE FROM performance_profile_assignments WHERE tier = :tier AND scopeKey = :scopeKey")
    suspend fun deleteAssignment(tier: String, scopeKey: String)

    @Query("SELECT * FROM auto_tuning_games WHERE gameId = :gameId")
    suspend fun getAutoTuning(gameId: Long): AutoTuningGameEntity?

    @Upsert
    suspend fun upsertAutoTuning(state: AutoTuningGameEntity)
}
