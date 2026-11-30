package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nendo.argosy.data.local.entity.MediaItemEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class MediaPosterRef(
    val itemId: String,
    val primaryImageTag: String
)

data class MediaLibraryStats(
    val itemCount: Int,
    val downloadedCount: Int,
    val watchedCount: Int,
    val earliestYear: Int?,
    val latestYear: Int?
)

/**
 * Every read is scoped to a media account: an item row exists per account that can see it, so an
 * unscoped read mixes two users' libraries and their download state together.
 */
@Dao
interface MediaItemDao {

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND libraryId = :libraryId " +
            "AND itemType = :itemType ORDER BY sortName ASC"
    )
    fun observeByLibrary(
        ownerUserId: String,
        libraryId: String,
        itemType: String
    ): Flow<List<MediaItemEntity>>

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND libraryId = :libraryId " +
            "AND itemType = :itemType ORDER BY sortName ASC"
    )
    suspend fun getByLibrary(
        ownerUserId: String,
        libraryId: String,
        itemType: String
    ): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND itemId = :itemId LIMIT 1")
    suspend fun getByItemId(ownerUserId: String, itemId: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND itemId = :itemId LIMIT 1")
    fun observeByItemId(ownerUserId: String, itemId: String): Flow<MediaItemEntity?>

    @Query("SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND itemId IN (:itemIds)")
    suspend fun getByItemIds(ownerUserId: String, itemIds: List<String>): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND itemId IN (:itemIds)")
    fun observeByItemIds(ownerUserId: String, itemIds: List<String>): Flow<List<MediaItemEntity>>

    /**
     * Browsable titles sharing a genre and released near [yearLo]..[yearHi].
     *
     * Genres are stored comma-joined, so a token is matched by substring the way the game library
     * matches its own. A title with no year is excluded rather than treated as adjacent to
     * everything.
     */
    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND itemId != :excludeItemId " +
            "AND itemType IN (:itemTypes) AND productionYear BETWEEN :yearLo AND :yearHi " +
            "AND genres LIKE '%' || :token || '%' " +
            "ORDER BY communityRating DESC LIMIT :limit"
    )
    suspend fun getRelatedByGenreAndYear(
        ownerUserId: String,
        token: String,
        yearLo: Int,
        yearHi: Int,
        excludeItemId: String,
        itemTypes: List<String>,
        limit: Int
    ): List<MediaItemEntity>

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND itemId != :excludeItemId " +
            "AND itemType IN (:itemTypes) AND studios LIKE '%' || :token || '%' " +
            "ORDER BY communityRating DESC LIMIT :limit"
    )
    suspend fun getRelatedByStudio(
        ownerUserId: String,
        token: String,
        excludeItemId: String,
        itemTypes: List<String>,
        limit: Int
    ): List<MediaItemEntity>

    /**
     * The children one level below a series or a season, in the order the server numbers them. A
     * child whose number is missing sorts last rather than first, so an unnumbered special does not
     * displace episode one.
     */
    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND parentId = :parentId " +
            "AND itemType = :itemType " +
            "ORDER BY indexNumber IS NULL, indexNumber ASC, sortName ASC"
    )
    fun observeChildren(ownerUserId: String, parentId: String, itemType: String): Flow<List<MediaItemEntity>>

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND parentId = :parentId " +
            "AND itemType = :itemType " +
            "ORDER BY indexNumber IS NULL, indexNumber ASC, sortName ASC"
    )
    suspend fun getChildren(ownerUserId: String, parentId: String, itemType: String): List<MediaItemEntity>

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND seriesId = :seriesId " +
            "AND itemType = :itemType " +
            "ORDER BY parentIndexNumber IS NULL, parentIndexNumber ASC, " +
            "indexNumber IS NULL, indexNumber ASC"
    )
    suspend fun getBySeries(
        ownerUserId: String,
        seriesId: String,
        itemType: String
    ): List<MediaItemEntity>

    /**
     * The kinds to match are named by the caller rather than left open, because the limit is applied
     * by SQLite before any caller-side filtering could run: a query that matched enough episodes
     * would fill the limit with them and answer with none of the films it also matched.
     */
    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND name LIKE '%' || :query || '%' " +
            "AND itemType IN (:itemTypes) ORDER BY sortName ASC LIMIT :limit"
    )
    suspend fun search(
        ownerUserId: String,
        query: String,
        itemTypes: List<String>,
        limit: Int
    ): List<MediaItemEntity>

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND localPath IS NOT NULL " +
            "ORDER BY downloadedAt DESC"
    )
    fun observeDownloaded(ownerUserId: String): Flow<List<MediaItemEntity>>

    @Query(
        "SELECT * FROM media_items WHERE ownerUserId = :ownerUserId AND localPath IS NOT NULL " +
            "ORDER BY downloadedAt DESC"
    )
    suspend fun getDownloaded(ownerUserId: String): List<MediaItemEntity>

    @Query(
        "SELECT COUNT(*) FROM media_items WHERE ownerUserId = :ownerUserId AND libraryId = :libraryId " +
            "AND itemType = :itemType"
    )
    suspend fun countByLibrary(ownerUserId: String, libraryId: String, itemType: String): Int

    @Query(
        "SELECT m.itemId, m.primaryImageTag FROM media_items m " +
            "LEFT JOIN media_user_data u ON u.ownerUserId = m.ownerUserId AND u.itemId = m.itemId " +
            "WHERE m.ownerUserId = :ownerUserId AND m.libraryId = :libraryId " +
            "AND m.itemType = :itemType AND m.primaryImageTag IS NOT NULL " +
            "ORDER BY (m.localPath IS NOT NULL) DESC, COALESCE(u.isFavorite, 0) DESC, " +
            "m.communityRating DESC, m.sortName ASC LIMIT :limit"
    )
    suspend fun showcasePosters(
        ownerUserId: String,
        libraryId: String,
        itemType: String,
        limit: Int
    ): List<MediaPosterRef>

    @Query(
        "SELECT COUNT(*) AS itemCount, " +
            "SUM(CASE WHEN m.localPath IS NOT NULL THEN 1 ELSE 0 END) AS downloadedCount, " +
            "SUM(CASE WHEN u.played THEN 1 ELSE 0 END) AS watchedCount, " +
            "MIN(m.productionYear) AS earliestYear, MAX(m.productionYear) AS latestYear " +
            "FROM media_items m " +
            "LEFT JOIN media_user_data u ON u.ownerUserId = m.ownerUserId AND u.itemId = m.itemId " +
            "WHERE m.ownerUserId = :ownerUserId AND m.libraryId = :libraryId AND m.itemType = :itemType"
    )
    suspend fun libraryStats(ownerUserId: String, libraryId: String, itemType: String): MediaLibraryStats

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MediaItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MediaItemEntity>)

    @Query(
        "UPDATE media_items SET localPath = :localPath, downloadQuality = :quality, " +
            "downloadedBytes = :bytes, downloadedAt = :downloadedAt " +
            "WHERE ownerUserId = :ownerUserId AND itemId = :itemId"
    )
    suspend fun markDownloaded(
        ownerUserId: String,
        itemId: String,
        localPath: String,
        quality: String,
        bytes: Long,
        downloadedAt: Instant
    )

    /**
     * Forgets the downloaded copy without touching the item itself. For a file the user deleted or
     * a download that was replaced at another quality; a volume that is merely unplugged keeps its
     * path, since unreadable is not absent.
     */
    @Query(
        "UPDATE media_items SET localPath = NULL, downloadQuality = NULL, downloadedBytes = NULL, " +
            "downloadedAt = NULL WHERE ownerUserId = :ownerUserId AND itemId = :itemId"
    )
    suspend fun clearDownloaded(ownerUserId: String, itemId: String)

    @Query("UPDATE media_items SET localPath = :localPath WHERE ownerUserId = :ownerUserId AND itemId = :itemId")
    suspend fun updateLocalPath(ownerUserId: String, itemId: String, localPath: String)

    @Query("UPDATE media_items SET gradientColors = :json WHERE ownerUserId = :ownerUserId AND itemId = :itemId")
    suspend fun updateGradientColors(ownerUserId: String, itemId: String, json: String)

    @Query("DELETE FROM media_items WHERE ownerUserId = :ownerUserId AND itemId IN (:itemIds)")
    suspend fun deleteByItemIds(ownerUserId: String, itemIds: List<String>)

    @Query("DELETE FROM media_items WHERE ownerUserId = :ownerUserId AND parentId = :parentId")
    suspend fun deleteByParent(ownerUserId: String, parentId: String)

    @Query("DELETE FROM media_items WHERE ownerUserId = :ownerUserId AND libraryId = :libraryId")
    suspend fun deleteByLibrary(ownerUserId: String, libraryId: String)

    @Query("DELETE FROM media_items WHERE ownerUserId = :ownerUserId")
    suspend fun deleteByOwner(ownerUserId: String)

}
