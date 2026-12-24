package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.SigilSyncStateEntity

@Dao
interface SigilSyncStateDao {
    @Query(
        "SELECT * FROM sigil_sync_state WHERE ownerUserId = :ownerUserId AND platformSlug = :platformSlug " +
            "AND layout = :layout AND root = :root"
    )
    suspend fun get(ownerUserId: Long, platformSlug: String, layout: String, root: String): SigilSyncStateEntity?

    @Query("""
        UPDATE OR IGNORE sigil_sync_state SET root = :folder || SUBSTR(root, LENGTH(:root) + 1)
        WHERE platformSlug = :platformSlug
        AND (root = :root OR SUBSTR(root, 1, LENGTH(:root) + 1) = :root || '/')
        AND root != :folder AND SUBSTR(root, 1, LENGTH(:folder) + 1) != :folder || '/'
    """)
    suspend fun repointPlatform(platformSlug: String, root: String, folder: String)

    @Upsert
    suspend fun upsert(entity: SigilSyncStateEntity)
}
