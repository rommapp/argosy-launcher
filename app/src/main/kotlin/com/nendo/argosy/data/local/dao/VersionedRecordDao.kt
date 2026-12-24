package com.nendo.argosy.data.local.dao

import androidx.room.Query
import com.nendo.argosy.data.local.entity.ROM_FILE_ID_SQL

/**
 * Shared by the tables whose rows name the RomM file they belong to.
 */
interface VersionedRecordDao {

    /**
     * The file a row of [gameId] is stored under. A row built before the main file's RomM ID was
     * known carries 0 and is stored under the ID once there is one.
     */
    @Query("SELECT $ROM_FILE_ID_SQL")
    suspend fun storedFileOf(gameId: Long, romFileId: Long): Long
}
