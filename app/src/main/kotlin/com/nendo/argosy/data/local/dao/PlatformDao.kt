package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.platform.PlatformDef
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformSettingsCandidate
import com.nendo.argosy.data.platform.PlatformSystemId
import com.nendo.argosy.data.platform.PlatformSystems
import com.nendo.argosy.data.platform.SystemSettingsCandidate
import kotlinx.coroutines.flow.Flow

internal const val PLATFORM_ENABLED_SQL = "isVisible = 1 AND syncEnabled = 1"

private const val EMPTY_PLATFORM_SQL =
    "id NOT IN (SELECT DISTINCT platformId FROM games) AND id != ${LocalPlatformIds.ANDROID}"

@Dao
interface PlatformDao {

    @Query("SELECT * FROM platforms WHERE $PLATFORM_ENABLED_SQL AND gameCount > 0 ORDER BY sortOrder ASC, name ASC")
    fun observeVisiblePlatforms(): Flow<List<PlatformEntity>>

    @Query("SELECT * FROM platforms ORDER BY sortOrder ASC, name ASC")
    fun observeAllPlatforms(): Flow<List<PlatformEntity>>

    @Query("SELECT * FROM platforms WHERE id = :id")
    suspend fun getById(id: Long): PlatformEntity?

    @Query("SELECT * FROM platforms WHERE slug = :slug LIMIT 1")
    suspend fun getBySlug(slug: String): PlatformEntity?

    @Query("SELECT * FROM platforms WHERE slug = :slug AND (fsSlug = :fsSlug OR (fsSlug IS NULL AND :fsSlug IS NULL)) LIMIT 1")
    suspend fun getBySlugAndFsSlug(slug: String, fsSlug: String?): PlatformEntity?

    @Query("SELECT * FROM platforms WHERE slug IN (:slugs)")
    suspend fun getAllBySlugs(slugs: Collection<String>): List<PlatformEntity>

    @Query("SELECT * FROM platforms WHERE gameCount > 0 AND $PLATFORM_ENABLED_SQL ORDER BY sortOrder ASC, name ASC")
    fun observePlatformsWithGames(): Flow<List<PlatformEntity>>

    @Query("SELECT * FROM platforms WHERE gameCount > 0 AND $PLATFORM_ENABLED_SQL ORDER BY sortOrder ASC, name ASC")
    suspend fun getPlatformsWithGames(): List<PlatformEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(platform: PlatformEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(platforms: List<PlatformEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReturningRowId(platform: PlatformEntity): Long

    @Query(
        "SELECT * FROM platforms WHERE slug = :slug AND id <= ${LocalPlatformIds.LOCAL_ROM_CEILING} " +
            "ORDER BY id DESC LIMIT 1"
    )
    suspend fun getLocalRomPlatform(slug: String): PlatformEntity?

    @Query("SELECT MIN(id) FROM platforms")
    suspend fun getMinId(): Long?

    @Transaction
    suspend fun getOrCreateLocalRomPlatform(def: PlatformDef): PlatformEntity {
        PlatformDefinitions.toLocalPlatformEntity(def)?.let { fixed ->
            getById(fixed.id)?.let { return it }
            insert(fixed)
            return fixed
        }
        getLocalRomPlatform(def.slug)?.let { return it }
        val nextId = (getMinId() ?: 0L).coerceAtMost(LocalPlatformIds.LOCAL_ROM_CEILING) - 1
        val platform = PlatformDefinitions.toEntity(nextId, def)
        check(insertReturningRowId(platform) != -1L) { "Local platform ${def.slug} was not stored at id $nextId" }
        return platform
    }

    @Update
    suspend fun update(platform: PlatformEntity)

    @Query("UPDATE platforms SET gameCount = :count WHERE id = :platformId")
    suspend fun updateGameCount(platformId: Long, count: Int)

    @Query("UPDATE platforms SET sortOrder = :order WHERE id = :platformId")
    suspend fun updateSortOrder(platformId: Long, order: Int)

    @Query("UPDATE platforms SET isVisible = :visible WHERE id = :platformId")
    suspend fun updateVisibility(platformId: Long, visible: Boolean)

    @Query("UPDATE platforms SET logoPath = :path WHERE id = :platformId")
    suspend fun updateLogoPath(platformId: Long, path: String)

    @Query("UPDATE platforms SET logoPath = NULL WHERE id = :platformId")
    suspend fun clearLogoPath(platformId: Long)

    @Query("SELECT * FROM platforms WHERE logoPath LIKE 'http%'")
    suspend fun getPlatformsWithRemoteLogos(): List<PlatformEntity>

    @Query("UPDATE platforms SET syncEnabled = :enabled WHERE id = :platformId")
    suspend fun updateSyncEnabled(platformId: Long, enabled: Boolean)

    @Query("UPDATE platforms SET customRomPath = :path WHERE id = :platformId")
    suspend fun updateCustomRomPath(platformId: Long, path: String?)

    @Query("UPDATE platforms SET combineContent = :enabled WHERE id = :platformId")
    suspend fun updateCombineContent(platformId: Long, enabled: Boolean)

    @Query("SELECT combineContent FROM platforms WHERE id = :platformId")
    suspend fun getCombineContent(platformId: Long): Boolean?

    @Query("UPDATE platforms SET decompressNsw = :enabled WHERE id = :platformId")
    suspend fun updateDecompressNsw(platformId: Long, enabled: Boolean)

    @Query("SELECT decompressNsw FROM platforms WHERE id = :platformId")
    suspend fun getDecompressNsw(platformId: Long): Boolean?

    @Query("UPDATE platforms SET downloadFormat = :format WHERE id = :platformId")
    suspend fun updateDownloadFormat(platformId: Long, format: String?)

    @Query("SELECT downloadFormat FROM platforms WHERE id = :platformId")
    suspend fun getDownloadFormat(platformId: Long): String?

    @Query("UPDATE platforms SET skipFullSync = :skip WHERE id = :platformId")
    suspend fun updateSkipFullSync(platformId: Long, skip: Boolean)

    @Query("SELECT * FROM platforms WHERE syncEnabled = 1 ORDER BY sortOrder ASC, name ASC")
    suspend fun getSyncEnabledPlatforms(): List<PlatformEntity>

    @Query("SELECT * FROM platforms ORDER BY sortOrder ASC, name ASC")
    fun observeConfigurablePlatforms(): Flow<List<PlatformEntity>>

    @Query("DELETE FROM platforms WHERE id = :id")
    suspend fun deleteRow(id: Long)

    @Transaction
    suspend fun deleteById(id: Long) {
        rehomeSettingsWithinSystem(setOf(id))
        deleteRow(id)
    }

    /**
     * Android is exempt: it is the only platform whose own settings screen is how a user adds
     * games to it, so removing it when empty would take away the way to fill it.
     */
    @Query("SELECT id FROM platforms WHERE $EMPTY_PLATFORM_SQL")
    suspend fun getEmptyPlatformIds(): List<Long>

    @Query("DELETE FROM platforms WHERE $EMPTY_PLATFORM_SQL")
    suspend fun deleteEmptyPlatformRows()

    @Transaction
    suspend fun deleteEmptyPlatforms() {
        rehomeSettingsWithinSystem(getEmptyPlatformIds().toSet())
        deleteEmptyPlatformRows()
    }

    @Query(PLATFORM_SETTINGS_CANDIDATES_SQL)
    suspend fun getPlatformSettingsCandidates(platformId: Long): List<PlatformSettingsCandidate>

    @Query(ALL_PLATFORM_SETTINGS_CANDIDATES_SQL)
    fun observeSystemSettingsCandidates(): Flow<List<SystemSettingsCandidate>>

    suspend fun rehomeSettingsWithinSystem(leaving: Set<Long>) {
        leaving.forEach { platformId ->
            PlatformSystems.settingsRehome(platformId, getPlatformSettingsCandidates(platformId), leaving)
                ?.let { rehomeSettings(it.from, it.to, it.fromWins) }
        }
    }

    @Query("SELECT EXISTS(SELECT 1 FROM emulator_configs WHERE platformId = :platformId AND gameId IS NULL AND isDefault = 1)")
    suspend fun hasPlatformDefault(platformId: Long): Boolean

    @Query("UPDATE emulator_configs SET isDefault = 0 WHERE platformId = :platformId AND gameId IS NULL")
    suspend fun clearPlatformDefaultsOn(platformId: Long)

    @Query(
        "UPDATE emulator_configs SET platformId = :to, " +
            "isDefault = CASE WHEN :keepDefault THEN isDefault ELSE 0 END WHERE platformId = :from"
    )
    suspend fun moveEmulatorConfigs(from: Long, to: Long, keepDefault: Boolean)

    @Query("UPDATE OR REPLACE emulator_launch_args SET platformId = :to WHERE platformId = :from")
    suspend fun moveLaunchArgsReplacing(from: Long, to: Long)

    @Query("UPDATE OR IGNORE emulator_launch_args SET platformId = :to WHERE platformId = :from")
    suspend fun moveLaunchArgsKeeping(from: Long, to: Long)

    @Query("UPDATE OR REPLACE platform_libretro_settings SET platformId = :to WHERE platformId = :from")
    suspend fun moveLibretroSettingsReplacing(from: Long, to: Long)

    @Query("UPDATE OR IGNORE platform_libretro_settings SET platformId = :to WHERE platformId = :from")
    suspend fun moveLibretroSettingsKeeping(from: Long, to: Long)

    @Transaction
    suspend fun rehomeSettings(from: Long, to: Long, fromWins: Boolean) {
        if (fromWins) clearPlatformDefaultsOn(to)
        moveEmulatorConfigs(from, to, keepDefault = fromWins || !hasPlatformDefault(to))
        if (fromWins) {
            moveLaunchArgsReplacing(from, to)
            moveLibretroSettingsReplacing(from, to)
        } else {
            moveLaunchArgsKeeping(from, to)
            moveLibretroSettingsKeeping(from, to)
        }
    }

    @Query("SELECT * FROM platforms")
    suspend fun getAllPlatforms(): List<PlatformEntity>

    @Query("SELECT * FROM platforms ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllPlatformsOrdered(): List<PlatformEntity>

    @Query("SELECT COUNT(*) FROM platforms")
    suspend fun getTotalPlatformCount(): Int

    @Query(PLATFORM_SYSTEM_IDS_SQL)
    fun observeSystemIds(): Flow<List<PlatformSystemId>>

    @Query(PLATFORM_SYSTEM_IDS_SQL)
    suspend fun getSystemIds(): List<PlatformSystemId>

    @Query("SELECT slug FROM platforms GROUP BY slug HAVING COUNT(*) > 1")
    suspend fun getAmbiguousSlugs(): List<String>

    @Query("SELECT slug FROM platforms GROUP BY slug HAVING COUNT(*) > 1")
    fun observeAmbiguousSlugs(): Flow<List<String>>
}
