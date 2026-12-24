package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

/**
 * Moves the save and state rows kept under one emulator id to another. A row whose move would
 * collide with one already under the new id stays where it is.
 */
@Dao
interface EmulatorIdRekeyDao {

    @Query("UPDATE OR IGNORE save_sync SET emulatorId = :to WHERE emulatorId = :from")
    suspend fun rekeySaveSync(from: String, to: String)

    @Query("UPDATE OR IGNORE save_cache SET emulatorId = :to WHERE emulatorId = :from")
    suspend fun rekeySaveCache(from: String, to: String)

    @Query("UPDATE OR IGNORE state_cache SET emulatorId = :to WHERE emulatorId = :from")
    suspend fun rekeyStateCache(from: String, to: String)

    @Query("UPDATE OR IGNORE save_ownership SET emulatorId = :to WHERE emulatorId = :from")
    suspend fun rekeySaveOwnership(from: String, to: String)

    @Query("UPDATE OR IGNORE state_ownership SET emulatorId = :to WHERE emulatorId = :from")
    suspend fun rekeyStateOwnership(from: String, to: String)

    @Query("UPDATE OR IGNORE emulator_save_config SET emulatorId = :to WHERE emulatorId = :from")
    suspend fun rekeySaveConfig(from: String, to: String)

    @Transaction
    suspend fun rekey(from: String, to: String) {
        rekeySaveSync(from, to)
        rekeySaveCache(from, to)
        rekeyStateCache(from, to)
        rekeySaveOwnership(from, to)
        rekeyStateOwnership(from, to)
        rekeySaveConfig(from, to)
    }
}
