package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Upsert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.nendo.argosy.data.local.entity.GameCategoryInfo
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameGroupMemberRow
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.local.entity.GameNames
import com.nendo.argosy.data.local.entity.GameSiblingRow
import com.nendo.argosy.data.local.entity.LocalFileRow
import com.nendo.argosy.data.local.entity.MissingLocalGame
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataCodes
import kotlinx.coroutines.flow.Flow
import java.time.Instant

const val SHOWCASE_COVER_LIMIT = 250

internal const val INSTALLED_SQL =
    "(localPath IS NOT NULL OR (steamLauncher IS NOT NULL AND steamLauncher != '${GameEntity.LAUNCHER_UNSPECIFIED}'))"

internal const val PLAYABLE_IN_PEANUTS_SQL = "playableInPeanuts = 1"

internal const val OTHER_VERSION_GAME_IDS_SQL =
    "SELECT v.gameId FROM game_files v INNER JOIN games m ON m.id = v.gameId " +
        "WHERE m.localPath IS NULL AND v.localPath IS NOT NULL AND v.isLaunchTarget = 1 " +
        "AND v.category NOT IN ('mod', 'hack', 'update', 'dlc', 'manual', 'walkthrough', 'cheat', 'soundtrack', 'screenshot') " +
        "AND m.platformSlug NOT IN ('switch', 'switch2', '3ds', 'vita', 'psvita', 'wiiu', " +
        "'win', 'windows', 'win3x', 'win9x', 'dos', 'steam') " +
        "AND v.fileName != IFNULL(m.rommFileName, '') AND (m.isMultiDisc = 0 OR v.category != 'game') " +
        "AND EXISTS (SELECT 1 FROM game_files o WHERE o.gameId = v.gameId AND o.id != v.id AND o.isLaunchTarget = 1 AND o.category = 'game')"

internal const val HAS_OTHER_VERSION_SQL = "games.id IN ($OTHER_VERSION_GAME_IDS_SQL)"

internal const val MOVE_TO_FILE_SQL = """
    UPDATE games SET localPath = :path, fileOrigin = :fileOrigin, source = :source, addedAt = :addedAt,
        mainRomFileId = CASE
            WHEN mainRomFileId = 0 OR isMultiDisc = 1 OR m3uPath IS NOT NULL OR LOWER(:path) LIKE '%.m3u' THEN mainRomFileId
            ELSE IFNULL((
                SELECT CASE WHEN COUNT(*) = 1 THEN MIN(IFNULL(f.rommFileId, -f.id)) END FROM game_files f
                WHERE f.gameId = :gameId
                  AND (f.localPath = :path OR SUBSTR(:path, -LENGTH(f.fileName) - 1) = '/' || f.fileName)
            ), mainRomFileId)
        END
    WHERE id = :gameId
"""

internal const val INSTALLED_OR_BUILT_SQL = "($INSTALLED_SQL OR $PLAYABLE_IN_PEANUTS_SQL OR $HAS_OTHER_VERSION_SQL)"

internal const val OWNERSHIP_TIER_SQL =
    "CASE WHEN $INSTALLED_OR_BUILT_SQL AND isFavorite = 1 THEN 0 WHEN $INSTALLED_OR_BUILT_SQL THEN 1 " +
        "WHEN isFavorite = 1 THEN 2 ELSE 3 END"

internal const val ENABLED_PLATFORM_SQL =
    "EXISTS (SELECT 1 FROM platforms WHERE platforms.id = games.platformId AND $PLATFORM_ENABLED_SQL)"

internal const val HIDDEN_FOR_OWNER_SQL =
    "EXISTS (SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id " +
        "AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId))"

internal const val LOCAL_FILE_MISSING_SQL = "(source = 'LOCAL_ONLY' AND hasFileOnDisk = 0)"

internal const val NOT_HIDDEN_SQL = "NOT $HIDDEN_FOR_OWNER_SQL"

internal const val LISTED_SQL = "$NOT_HIDDEN_SQL AND NOT $LOCAL_FILE_MISSING_SQL"

internal const val LOCAL_METADATA_CHAIN_WRITABLE_SQL =
    "source = 'LOCAL_ONLY' AND (metadataState IS NULL OR metadataState != ${LocalMetadataCodes.MANUAL})"

private const val LOCAL_METADATA_FIELD_SQL =
    "title = COALESCE(:title, title), " +
        "sortTitle = COALESCE(:sortTitle, sortTitle), searchTitle = COALESCE(:searchTitle, searchTitle), " +
        "igdbId = CASE WHEN :replace THEN :igdbId ELSE COALESCE(:igdbId, igdbId) END, " +
        "raId = CASE WHEN :replace THEN :raId ELSE COALESCE(:raId, raId) END, " +
        "hasheousId = CASE WHEN :replace THEN :hasheousId ELSE COALESCE(:hasheousId, hasheousId) END, " +
        "description = CASE WHEN :replace THEN :description ELSE COALESCE(:description, description) END, " +
        "developer = CASE WHEN :replace THEN :developer ELSE COALESCE(:developer, developer) END, " +
        "publisher = CASE WHEN :replace THEN :publisher ELSE COALESCE(:publisher, publisher) END, " +
        "releaseYear = CASE WHEN :replace THEN :releaseYear ELSE COALESCE(:releaseYear, releaseYear) END, " +
        "genre = CASE WHEN :replace THEN :genre ELSE COALESCE(:genre, genre) END, " +
        "genres = CASE WHEN :replace THEN :genres ELSE COALESCE(:genres, genres) END, " +
        "franchises = CASE WHEN :replace THEN :franchises ELSE COALESCE(:franchises, franchises) END, " +
        "gameModes = CASE WHEN :replace THEN :gameModes ELSE COALESCE(:gameModes, gameModes) END, " +
        "alternativeNames = CASE WHEN :replace THEN :alternativeNames " +
        "ELSE COALESCE(:alternativeNames, alternativeNames) END, " +
        "rating = CASE WHEN :replace THEN :rating ELSE COALESCE(:rating, rating) END, " +
        "isIdentified = 1"

private const val TWIN_GAME_SQL = "FROM games f WHERE f.id = :fromGameId"

private const val TWIN_OVERLAY_SQL =
    "FROM game_user_overlay f WHERE f.gameId = :fromGameId AND f.ownerUserId = game_user_overlay.ownerUserId"

private const val TWIN_ACHIEVEMENT_SQL =
    "FROM achievements f WHERE f.gameId = :fromGameId " +
        "AND f.raId = achievements.raId AND f.ownerUserId = achievements.ownerUserId"

private const val TWIN_USER_COLUMNS_MERGE_SQL =
    "isFavorite = MAX(isFavorite, (SELECT f.isFavorite $TWIN_GAME_SQL)), " +
        "backlogged = MAX(backlogged, (SELECT f.backlogged $TWIN_GAME_SQL)), " +
        "nowPlaying = MAX(nowPlaying, (SELECT f.nowPlaying $TWIN_GAME_SQL)), " +
        "perGameSettingsEnabled = MAX(perGameSettingsEnabled, (SELECT f.perGameSettingsEnabled $TWIN_GAME_SQL)), " +
        "perGameControlsEnabled = MAX(perGameControlsEnabled, (SELECT f.perGameControlsEnabled $TWIN_GAME_SQL)), " +
        "userRating = CASE WHEN userRating > 0 THEN userRating ELSE (SELECT f.userRating $TWIN_GAME_SQL) END, " +
        "userDifficulty = CASE WHEN userDifficulty > 0 THEN userDifficulty " +
        "ELSE (SELECT f.userDifficulty $TWIN_GAME_SQL) END, " +
        "completion = CASE WHEN completion > 0 THEN completion ELSE (SELECT f.completion $TWIN_GAME_SQL) END, " +
        "status = COALESCE(status, (SELECT f.status $TWIN_GAME_SQL)), " +
        "playCount = MAX(playCount, (SELECT f.playCount $TWIN_GAME_SQL)), " +
        "playTimeMinutes = MAX(playTimeMinutes, (SELECT f.playTimeMinutes $TWIN_GAME_SQL)), " +
        "earnedAchievementCount = MAX(earnedAchievementCount, (SELECT f.earnedAchievementCount $TWIN_GAME_SQL)), " +
        "lastPlayed = MAX(COALESCE(lastPlayed, (SELECT f.lastPlayed $TWIN_GAME_SQL)), " +
        "COALESCE((SELECT f.lastPlayed $TWIN_GAME_SQL), lastPlayed))"

private const val TWIN_OVERLAY_MERGE_SQL =
    "isFavorite = MAX(isFavorite, (SELECT f.isFavorite $TWIN_OVERLAY_SQL)), " +
        "backlogged = MAX(backlogged, (SELECT f.backlogged $TWIN_OVERLAY_SQL)), " +
        "nowPlaying = MAX(nowPlaying, (SELECT f.nowPlaying $TWIN_OVERLAY_SQL)), " +
        "userRating = CASE WHEN userRating > 0 THEN userRating ELSE (SELECT f.userRating $TWIN_OVERLAY_SQL) END, " +
        "userDifficulty = CASE WHEN userDifficulty > 0 THEN userDifficulty " +
        "ELSE (SELECT f.userDifficulty $TWIN_OVERLAY_SQL) END, " +
        "completion = CASE WHEN completion > 0 THEN completion ELSE (SELECT f.completion $TWIN_OVERLAY_SQL) END, " +
        "status = COALESCE(status, (SELECT f.status $TWIN_OVERLAY_SQL)), " +
        "playCount = MAX(playCount, (SELECT f.playCount $TWIN_OVERLAY_SQL)), " +
        "playTimeMinutes = MAX(playTimeMinutes, (SELECT f.playTimeMinutes $TWIN_OVERLAY_SQL)), " +
        "earnedAchievementCount = MAX(earnedAchievementCount, (SELECT f.earnedAchievementCount $TWIN_OVERLAY_SQL)), " +
        "lastPlayed = MAX(COALESCE(lastPlayed, (SELECT f.lastPlayed $TWIN_OVERLAY_SQL)), " +
        "COALESCE((SELECT f.lastPlayed $TWIN_OVERLAY_SQL), lastPlayed))"

private const val TWIN_ACHIEVEMENT_MERGE_SQL =
    "unlockedAt = MIN(COALESCE(unlockedAt, (SELECT f.unlockedAt $TWIN_ACHIEVEMENT_SQL)), " +
        "COALESCE((SELECT f.unlockedAt $TWIN_ACHIEVEMENT_SQL), unlockedAt)), " +
        "unlockedHardcoreAt = MIN(COALESCE(unlockedHardcoreAt, (SELECT f.unlockedHardcoreAt $TWIN_ACHIEVEMENT_SQL)), " +
        "COALESCE((SELECT f.unlockedHardcoreAt $TWIN_ACHIEVEMENT_SQL), unlockedHardcoreAt)), " +
        "socialSharedAt = MIN(COALESCE(socialSharedAt, (SELECT f.socialSharedAt $TWIN_ACHIEVEMENT_SQL)), " +
        "COALESCE((SELECT f.socialSharedAt $TWIN_ACHIEVEMENT_SQL), socialSharedAt))"

private const val HOLDS_UNMOVED_ROWS_SQL =
    "SELECT EXISTS(SELECT 1 FROM download_queue WHERE gameId = :gameId " +
        "AND state NOT IN ('COMPLETED', 'FAILED', 'CANCELLED')) " +
        "OR EXISTS(SELECT 1 FROM pending_sync_queue WHERE gameId = :gameId " +
        "AND syncType IN ('SAVE_FILE', 'SAVE_STATE')) " +
        "OR EXISTS(SELECT 1 FROM save_cache WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM save_sync WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM save_channels WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM snapshot_channels WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM pending_conflicts WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM save_ownership WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM state_cache WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM state_ownership WHERE gameId = :gameId) " +
        "OR EXISTS(SELECT 1 FROM state_tombstones WHERE gameId = :gameId)"

internal const val PLAYABLE_SOURCE_SQL =
    "(((source = 'LOCAL_ONLY' OR source = 'ROMM_SYNCED' OR source = 'STEAM' OR source = 'ANDROID_APP') " +
        "AND (source != 'STEAM' OR localPath IS NOT NULL OR (steamLauncher IS NOT NULL AND steamLauncher != 'native'))) " +
        "OR $PLAYABLE_IN_PEANUTS_SQL OR $HAS_OTHER_VERSION_SQL)"

internal const val LIBRARY_LINK_CANDIDATE_SCOPE_SQL =
    "FROM games WHERE ((:source = 'HIDDEN') = $HIDDEN_FOR_OWNER_SQL) " +
        "AND (:platformCount = 0 OR $LISTED_SYSTEM_PLATFORMS_SQL) " +
        "AND (:source != 'FAVORITES' OR isFavorite = 1) " +
        "AND (:source != 'PLAYABLE' OR $PLAYABLE_SOURCE_SQL) " +
        "AND NOT $LOCAL_FILE_MISSING_SQL " +
        "AND $ENABLED_PLATFORM_SQL " +
        "ORDER BY sortTitle ASC"

internal const val GAME_LIST_COLUMNS =
    "id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite, " +
        "$HIDDEN_FOR_OWNER_SQL AS isHidden, " +
        "isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes, " +
        "lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt, " +
        "achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec, " +
        "playableInPeanuts, $HAS_OTHER_VERSION_SQL AS hasOtherVersion"

internal const val ALL_LIST_SCOPE_SQL = "isGroupVisible = 1 AND $LISTED_SQL AND $ENABLED_PLATFORM_SQL"

internal const val PLAYABLE_LIST_SCOPE_SQL =
    "isGroupVisible = 1 AND $LISTED_SQL AND $PLAYABLE_SOURCE_SQL AND $ENABLED_PLATFORM_SQL"

internal const val FAVORITES_LIST_SCOPE_SQL = "isFavorite = 1 AND $LISTED_SQL AND $ENABLED_PLATFORM_SQL"

internal const val PLATFORM_LIST_SCOPE_SQL = "$LISTED_SYSTEM_PLATFORM_SQL AND isGroupVisible = 1 AND $LISTED_SQL"

internal const val PLATFORM_PLAYABLE_LIST_SCOPE_SQL =
    "$LISTED_SYSTEM_PLATFORM_SQL AND isGroupVisible = 1 AND $LISTED_SQL AND $PLAYABLE_SOURCE_SQL"

internal const val PLATFORM_FAVORITES_LIST_SCOPE_SQL = "$LISTED_SYSTEM_PLATFORM_SQL AND isFavorite = 1 AND $LISTED_SQL"

internal const val CATEGORY_SCOPE_SQL = "$LISTED_SQL AND $ENABLED_PLATFORM_SQL"

internal const val REGION_SCOPE_SQL = "regions IS NOT NULL AND regions != ''"

internal const val TITLE_ORDER_SQL = "ORDER BY sortTitle ASC"

internal const val FAVORITES_ORDER_SQL = "ORDER BY (source = 'ROMM_REMOTE') ASC, sortTitle ASC"

data class PlatformGameCount(
    val platformId: Long,
    val gameCount: Int
)

data class PlatformShowcaseStats(
    val platformId: Long,
    val gameCount: Int,
    val installedCount: Int,
    val achievementsEarned: Int,
    val achievementsTotal: Int,
    val playTimeMinutes: Int,
    val earliestYear: Int?,
    val latestYear: Int?
)

data class LibraryWallCover(
    val gameId: Long,
    val coverPath: String
)

data class ShowcaseCoverCandidate(
    val coverPath: String,
    val installed: Boolean,
    val isFavorite: Boolean,
    val rating: Float?,
    val sortTitle: String
)

@Dao
interface GameDao : VersionRecordMoves {

    @Query("""
        SELECT * FROM games
        WHERE platformId = :platformId
        AND $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeByPlatform(platformId: Long, ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE platformId = :platformId
        AND $LISTED_SQL
        ORDER BY
            CASE
                WHEN $INSTALLED_SQL AND isFavorite = 1 THEN 0
                WHEN $INSTALLED_SQL THEN 1
                WHEN isFavorite = 1 THEN 2
                ELSE 3
            END,
            CASE WHEN lastPlayed IS NULL THEN 1 ELSE 0 END,
            lastPlayed DESC,
            CASE WHEN rating IS NULL THEN 1 ELSE 0 END,
            rating DESC,
            sortTitle ASC
        LIMIT :limit
    """)
    fun observeByPlatformSorted(platformId: Long, ownerUserId: Long?, limit: Int = 20): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SYSTEM_PLATFORM_SQL
        AND isGroupVisible = 1
        AND $LISTED_SQL
        ORDER BY
            $OWNERSHIP_TIER_SQL,
            CASE WHEN lastPlayed IS NULL THEN 1 ELSE 0 END,
            lastPlayed DESC,
            CASE WHEN rating IS NULL THEN 1 ELSE 0 END,
            rating DESC,
            sortTitle ASC
        LIMIT :limit
    """)
    suspend fun getByPlatformSorted(
        platformId: Long,
        ownerUserId: Long?,
        limit: Int = 20
    ): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SYSTEM_PLATFORM_SQL
        AND isGroupVisible = 1
        AND $LISTED_SQL
        ORDER BY
            $OWNERSHIP_TIER_SQL,
            CASE WHEN upper(substr(sortTitle, 1, 1)) BETWEEN 'A' AND 'Z' THEN 1 ELSE 0 END,
            sortTitle COLLATE NOCASE ASC,
            id ASC
        LIMIT :limit OFFSET :offset
    """)
    suspend fun getByPlatformTitleOrdered(
        platformId: Long,
        ownerUserId: Long?,
        limit: Int,
        offset: Int
    ): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeAll(ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getAllSortedByTitle(ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT id FROM games
        WHERE $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getAllSortedByTitleIds(ownerUserId: Long?): List<Long>

    @Query("""
        SELECT * FROM games
        WHERE $HIDDEN_FOR_OWNER_SQL AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getHiddenSortedByTitle(ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT id FROM games
        WHERE $HIDDEN_FOR_OWNER_SQL AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getHiddenSortedByTitleIds(ownerUserId: Long?): List<Long>

    @Query("""
        SELECT * FROM games
        WHERE source = :source
        AND $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeBySource(source: GameSource, ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE isFavorite = 1
        AND $LISTED_SQL
        ORDER BY (source = 'ROMM_REMOTE') ASC, sortTitle ASC
    """)
    fun observeFavorites(ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("SELECT $GAME_LIST_COLUMNS FROM games WHERE $ALL_LIST_SCOPE_SQL $TITLE_ORDER_SQL")
    fun observeAllList(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("SELECT $GAME_LIST_COLUMNS FROM games WHERE $PLATFORM_LIST_SCOPE_SQL $TITLE_ORDER_SQL")
    fun observeByPlatformList(platformId: Long, ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE source = :source
        AND $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeBySourceList(source: GameSource, ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("SELECT $GAME_LIST_COLUMNS FROM games WHERE $PLAYABLE_LIST_SCOPE_SQL $TITLE_ORDER_SQL")
    fun observePlayableList(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("SELECT $GAME_LIST_COLUMNS FROM games WHERE $FAVORITES_LIST_SCOPE_SQL $FAVORITES_ORDER_SQL")
    fun observeFavoritesList(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeAllListIncludingHidden(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT g.id, g.platformId, g.platformSlug, g.title, g.sortTitle, g.localPath, g.source, g.isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = g.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               g.isMultiDisc, g.rommId, g.steamAppId, g.packageName, g.steamLauncher, g.playCount, g.playTimeMinutes,
               g.lastPlayed, g.genre, g.players, g.rating, g.userRating, g.userDifficulty, g.releaseYear, g.addedAt,
               g.achievementCount, g.earnedAchievementCount, g.completion, g.status, g.developer, g.igdbId, g.timeToBeatMainSec,
               g.playableInPeanuts, g.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games g
        INNER JOIN platforms p ON g.platformId = p.id
        WHERE p.syncEnabled = 1
        AND NOT EXISTS (SELECT 1 FROM user_roms_hidden h WHERE h.gameId = g.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId))
        AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY g.sortTitle ASC
    """)
    fun observeSyncEnabledGames(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT g.*
        FROM games g
        INNER JOIN platforms p ON g.platformId = p.id
        WHERE p.syncEnabled = 1
        AND NOT EXISTS (SELECT 1 FROM user_roms_hidden h WHERE h.gameId = g.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId))
        AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY g.sortTitle ASC
    """)
    fun observeSyncEnabledGamesFull(ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT g.id, g.genre, g.gameModes
        FROM games g
        INNER JOIN platforms p ON g.platformId = p.id
        WHERE p.syncEnabled = 1
        AND NOT EXISTS (SELECT 1 FROM user_roms_hidden h WHERE h.gameId = g.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId))
        AND NOT $LOCAL_FILE_MISSING_SQL
    """)
    suspend fun getSyncEnabledGamesForCategories(ownerUserId: Long?): List<GameCategoryInfo>

    @Query("SELECT id, platformId, platformSlug, source, fileOrigin, localPath FROM games WHERE localPath IS NOT NULL")
    suspend fun getGamesWithLocalPathInfo(): List<GameLocalPathInfo>

    @Query("SELECT DISTINCT platformId FROM games WHERE rommFileName = :stem OR SUBSTR(rommFileName, 1, LENGTH(:stem) + 1) = :stem || '.'")
    suspend fun getPlatformsWithRomNamed(stem: String): List<Long>

    @Query("SELECT id FROM games WHERE localPath IS NOT NULL AND fileOrigin = 'ROMM_DOWNLOAD' AND source != 'LOCAL_ONLY' ORDER BY id")
    suspend fun getRommDownloadedGameIds(): List<Long>

    @Query("""
        SELECT id AS gameId, localPath AS path FROM games WHERE localPath IS NOT NULL
        UNION ALL SELECT id AS gameId, m3uPath AS path FROM games WHERE m3uPath IS NOT NULL
        UNION ALL SELECT gameId, localPath AS path FROM game_files WHERE localPath IS NOT NULL
        UNION ALL SELECT gameId, m3uPath AS path FROM game_files WHERE m3uPath IS NOT NULL
        UNION ALL SELECT gameId, localPath AS path FROM game_discs WHERE localPath IS NOT NULL
    """)
    suspend fun getAllRomPathOwners(): List<com.nendo.argosy.data.local.entity.RomPathOwnerRow>

    @Query("""
        SELECT id, platformId, localPath FROM games
        WHERE $LISTED_SQL
    """)
    suspend fun getAllStorageInfo(ownerUserId: Long?): List<GameStorageInfo>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE platformId = :platformId
        AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeByPlatformListIncludingHidden(platformId: Long, ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE isFavorite = 1
        AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY (source = 'ROMM_REMOTE') ASC, sortTitle ASC
    """)
    fun observeFavoritesListIncludingHidden(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE $HIDDEN_FOR_OWNER_SQL AND NOT $LOCAL_FILE_MISSING_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeHiddenList(ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE $LISTED_SYSTEM_PLATFORM_SQL
        AND $HIDDEN_FOR_OWNER_SQL AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY sortTitle ASC
    """)
    fun observeHiddenByPlatformList(platformId: Long, ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("SELECT $GAME_LIST_COLUMNS FROM games WHERE $PLATFORM_FAVORITES_LIST_SCOPE_SQL $FAVORITES_ORDER_SQL")
    fun observeFavoritesByPlatformList(platformId: Long, ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("SELECT $GAME_LIST_COLUMNS FROM games WHERE $PLATFORM_PLAYABLE_LIST_SCOPE_SQL $TITLE_ORDER_SQL")
    fun observePlayableByPlatformList(platformId: Long, ownerUserId: Long?): Flow<List<GameListItem>>

    @Query("""
        SELECT * FROM games
        WHERE isFavorite = 1
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY (source = 'ROMM_REMOTE') ASC, sortTitle ASC
    """)
    suspend fun getFavorites(ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT id FROM games
        WHERE isFavorite = 1
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY (source = 'ROMM_REMOTE') ASC, sortTitle ASC
    """)
    suspend fun getFavoriteIds(ownerUserId: Long?): List<Long>

    @Query("SELECT rommId FROM games WHERE isFavorite = 1 AND rommId IS NOT NULL")
    suspend fun getFavoriteRommIds(): List<Long>

    @Query("""
        SELECT * FROM games
        WHERE lastPlayed IS NOT NULL
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY lastPlayed DESC LIMIT :limit
    """)
    fun observeRecentlyPlayed(ownerUserId: Long?, limit: Int = 20): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE lastPlayed IS NOT NULL
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY lastPlayed DESC LIMIT :limit
    """)
    suspend fun getRecentlyPlayed(ownerUserId: Long?, limit: Int = 20): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE playTimeMinutes > 0
        AND lastPlayed IS NOT NULL AND lastPlayed < :cutoff
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY lastPlayed DESC LIMIT :limit
    """)
    suspend fun getGatheringDust(cutoff: Instant, ownerUserId: Long?, limit: Int): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE timeToBeatMainSec > 0 AND playTimeMinutes > 0
        AND (timeToBeatMainSec - playTimeMinutes * 60) > 0
        AND (timeToBeatMainSec - playTimeMinutes * 60) <= :maxRemainingSec
        AND completion < 100
        AND (status IS NULL OR status NOT IN ('finished', 'completed_100', 'retired'))
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY (timeToBeatMainSec - playTimeMinutes * 60) ASC LIMIT :limit
    """)
    suspend fun getAlmostThere(maxRemainingSec: Long, ownerUserId: Long?, limit: Int): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE igdbId IN (:igdbIds)
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
    """)
    suspend fun getByIgdbIds(igdbIds: List<Long>, ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SYSTEM_PLATFORM_SQL
        AND isGroupVisible = 1
        AND $LISTED_SQL
        ORDER BY
            $OWNERSHIP_TIER_SQL,
            CASE WHEN lastPlayed IS NULL THEN 1 ELSE 0 END,
            lastPlayed DESC,
            CASE WHEN rating IS NULL THEN 1 ELSE 0 END,
            rating DESC,
            sortTitle ASC
        LIMIT :limit
    """)
    suspend fun getPlatformLeadOrdered(
        platformId: Long,
        ownerUserId: Long?,
        limit: Int
    ): List<GameEntity>

    /**
     * Newly added games, narrowed to what can be launched only when [installedOnly] asks for it.
     * The predicate is a parameter rather than a second query so the two cannot drift; a caller
     * that always wanted playable games passes true.
     */
    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        AND lastPlayed IS NULL
        AND addedAt > :threshold
        AND $ENABLED_PLATFORM_SQL
        AND (:installedOnly = 0
            OR localPath IS NOT NULL OR source = 'ANDROID_APP'
            OR (source = 'STEAM' AND steamLauncher IS NOT NULL AND steamLauncher != 'native')
            OR $PLAYABLE_IN_PEANUTS_SQL OR $HAS_OTHER_VERSION_SQL)
        ORDER BY addedAt DESC
        LIMIT :limit
    """)
    suspend fun getNewlyAdded(
        threshold: Instant,
        ownerUserId: Long?,
        installedOnly: Boolean,
        limit: Int = 20
    ): List<GameEntity>

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun getById(id: Long): GameEntity?
    @Query("SELECT * FROM games WHERE id = :id")
    fun observeById(id: Long): Flow<GameEntity?>

    @Query("SELECT * FROM games WHERE rommId = :rommId")
    suspend fun getByRommId(rommId: Long): GameEntity?

    @Query("SELECT id, rommId FROM games WHERE rommId IS NOT NULL")
    suspend fun getRommIdMappings(): List<RommIdMapping>

    @Query("SELECT * FROM games WHERE igdbId = :igdbId")
    suspend fun getByIgdbId(igdbId: Long): GameEntity?

    @Query("SELECT * FROM games WHERE igdbId = :igdbId")
    suspend fun getAllByIgdbId(igdbId: Long): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE igdbId IN (:igdbIds) OR steamAppId IN (:steamAppIds) OR packageName IN (:packageNames)
           OR raId IN (:raIds) OR verifiedRaId IN (:raIds)
    """)
    suspend fun getWithAnyId(
        igdbIds: List<Long> = emptyList(),
        steamAppIds: List<Long> = emptyList(),
        packageNames: List<String> = emptyList(),
        raIds: List<Long> = emptyList()
    ): List<GameEntity>

    @Query("SELECT * FROM games WHERE igdbId = :igdbId AND platformId = :platformId")
    suspend fun getByIgdbIdAndPlatform(igdbId: Long, platformId: Long): GameEntity?

    @Query("SELECT * FROM games WHERE igdbId = :igdbId AND platformId = :platformId")
    suspend fun getAllByIgdbIdAndPlatform(igdbId: Long, platformId: Long): List<GameEntity>
    @Query("SELECT * FROM games WHERE steamAppId = :steamAppId")
    suspend fun getBySteamAppId(steamAppId: Long): GameEntity?

    @Query("SELECT * FROM games WHERE source = 'STEAM' AND steamAppId = :steamAppId ORDER BY id LIMIT 1")
    suspend fun getSteamGameByAppId(steamAppId: Long): GameEntity?

    @Query(
        """
        UPDATE games SET source = 'STEAM'
        WHERE platformId = :steamPlatformId AND steamAppId IS NOT NULL
          AND rommId IS NULL AND source = 'ROMM_REMOTE'
        """
    )
    suspend fun repairSteamSources(steamPlatformId: Long): Int

    @Query(
        """
        SELECT games.* FROM games
        $COVER_ART_JOIN
        WHERE games.platformId = :steamPlatformId AND games.steamAppId IS NOT NULL
          AND art.cachedPath IS NULL AND art.overridePath IS NULL
        """
    )
    suspend fun getSteamGamesWithUncachedCovers(steamPlatformId: Long): List<GameEntity>

    @Query("SELECT * FROM games WHERE steamAppId IS NOT NULL")
    suspend fun getAllWithSteamAppId(): List<GameEntity>

    @Query("UPDATE games SET igdbId = :igdbId WHERE id = :gameId")
    suspend fun updateIgdbId(gameId: Long, igdbId: Long)

    @Query("SELECT * FROM games WHERE source = 'STEAM' AND igdbId IS NULL AND steamAppId IS NOT NULL")
    suspend fun getUnresolvedSteamGames(): List<GameEntity>

    @Query("SELECT * FROM games WHERE localPath = :path")
    suspend fun getByPath(path: String): GameEntity?

    @Query("SELECT * FROM games WHERE sortTitle = :sortTitle AND platformId = :platformId")
    suspend fun getAllBySortTitleAndPlatform(sortTitle: String, platformId: Long): List<GameEntity>

    @Query(
        "SELECT * FROM games WHERE sortTitle = :sortTitle AND platformId IN (:platformIds) " +
            "AND localPath IS NULL AND source IN (:sources)"
    )
    suspend fun getFilelessBySortTitle(
        sortTitle: String,
        platformIds: List<Long>,
        sources: List<GameSource>
    ): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE searchTitle LIKE '%' || :query || '%'
        AND isGroupVisible = 1
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY sortTitle ASC
    """)
    fun search(query: String, ownerUserId: Long?): Flow<List<GameEntity>>

    @Upsert
    suspend fun writeOrInsert(game: GameEntity): Long

    @Update
    suspend fun write(game: GameEntity)

    @Query("SELECT mainRomFileId FROM games WHERE id = :gameId")
    suspend fun getMainRomFileId(gameId: Long): Long?

    /**
     * Writes [game], or adds it when it is new. A stored game keeps its main file's RomM ID, which
     * only [SaveVersionDao] and [updateLocalPath] change.
     */
    @Transaction
    suspend fun insert(game: GameEntity): Long = writeOrInsert(game.withStoredMainFile())

    @Transaction
    suspend fun insertAll(games: List<GameEntity>) = games.forEach { insert(it) }

    /**
     * Writes [game], which keeps the main file's RomM ID it has in the database.
     */
    @Transaction
    suspend fun update(game: GameEntity) = write(game.withStoredMainFile())

    private suspend fun GameEntity.withStoredMainFile(): GameEntity =
        getMainRomFileId(id)?.let { copy(mainRomFileId = it) } ?: this

    @Query("UPDATE games SET perGameSettingsEnabled = :enabled WHERE id = :gameId")
    suspend fun setPerGameSettingsEnabled(gameId: Long, enabled: Boolean)

    @Query("UPDATE games SET perGameControlsEnabled = :enabled WHERE id = :gameId")
    suspend fun setPerGameControlsEnabled(gameId: Long, enabled: Boolean)

    @Query("UPDATE games SET steamLauncher = :launcherPackage WHERE id = :gameId")
    suspend fun setSteamLauncher(gameId: Long, launcherPackage: String?)

    @Query("""
        UPDATE games SET description = COALESCE(:description, description),
            genre = COALESCE(:genre, genre), rating = COALESCE(:rating, rating)
        WHERE id = :gameId
    """)
    suspend fun updateSteamStoreMetadata(gameId: Long, description: String?, genre: String?, rating: Float?)

    @Query("""
        UPDATE games SET steamLauncher = COALESCE(steamLauncher, 'native'),
            steamInstallDir = COALESCE(:installDir, steamInstallDir)
        WHERE id = :gameId
            AND (steamLauncher IS NULL OR (:installDir IS NOT NULL AND steamInstallDir IS NOT :installDir))
    """)
    suspend fun updateSteamInstallInfo(gameId: Long, installDir: String?)

    @Query("""
        UPDATE games SET title = COALESCE(:title, title), sortTitle = COALESCE(:sortTitle, sortTitle),
            developer = COALESCE(:developer, developer), publisher = COALESCE(:publisher, publisher),
            releaseYear = COALESCE(:releaseYear, releaseYear), genre = COALESCE(:genre, genre),
            steamLauncher = COALESCE(steamLauncher, 'native'),
            steamInstallDir = COALESCE(:installDir, steamInstallDir), storeEnrichStatus = 0, igdbId = NULL
        WHERE id = :gameId
    """)
    suspend fun updateSteamLibraryMetadata(
        gameId: Long,
        title: String?,
        sortTitle: String?,
        developer: String?,
        publisher: String?,
        releaseYear: Int?,
        genre: String?,
        installDir: String?
    )

    @Query("UPDATE games SET launcherSetManually = 0 WHERE id = :gameId AND source = 'STEAM'")
    suspend fun clearSteamLauncherPin(gameId: Long)

    @Query("""
        UPDATE games SET steamLauncher = :launcher, launcherSetManually = :setManually
        WHERE id = :gameId AND source = 'STEAM'
          AND steamLauncher IS :expectedLauncher AND launcherSetManually = :expectedManually
          AND id NOT IN (
              SELECT gameId FROM game_user_overlay
              WHERE ownerUserId = :ownerUserId AND isMember = 0
          )
    """)
    suspend fun compareAndSetSteamLauncher(
        gameId: Long,
        expectedLauncher: String?,
        expectedManually: Boolean,
        launcher: String?,
        setManually: Boolean,
        ownerUserId: Long?
    ): Int

    /**
     * Points a game at [path]. When another known version of the game is at that path, it becomes
     * the main file. [fileOrigin] is the download's own origin, ADOPTED for a scan, and the row's
     * current one when the same content only moved.
     */
    @Transaction
    suspend fun updateLocalPath(
        gameId: Long,
        path: String?,
        source: GameSource,
        fileOrigin: FileOrigin,
        addedAt: Instant = Instant.now()
    ) {
        val before = mainRomFileIdOf(gameId) ?: return
        setLocalPathAndMainFile(gameId, path, source, fileOrigin, addedAt)
        moveRecordsOfReplacedMainFile(gameId, before, mainRomFileIdOf(gameId) ?: before)
    }

    @Query("SELECT mainRomFileId FROM games WHERE id = :gameId")
    suspend fun mainRomFileIdOf(gameId: Long): Long?

    @Query(MOVE_TO_FILE_SQL)
    suspend fun setLocalPathAndMainFile(
        gameId: Long,
        path: String?,
        source: GameSource,
        fileOrigin: FileOrigin,
        addedAt: Instant
    )

    /**
     * Repoints a game at the same content in a new location, leaving source and addedAt intact.
     */
    @Query("UPDATE games SET localPath = :path WHERE id = :gameId")
    suspend fun relocateLocalPath(gameId: Long, path: String)

    @Query(
        "SELECT id FROM games WHERE source = 'LOCAL_ONLY' " +
            "AND metadataState = ${LocalMetadataCodes.PENDING} ORDER BY id"
    )
    suspend fun getPendingLocalMetadataIds(): List<Long>

    @Query("SELECT id FROM games WHERE $LOCAL_METADATA_CHAIN_WRITABLE_SQL AND hasFileOnDisk = 1 ORDER BY id")
    suspend fun getRematchLocalMetadataIds(): List<Long>

    @Query(
        "UPDATE games SET metadataState = ${LocalMetadataCodes.PENDING} " +
            "WHERE source = 'LOCAL_ONLY' AND hasFileOnDisk = 1 AND metadataState IN (:codes)"
    )
    suspend fun requeueLocalMetadata(codes: List<Int>): Int

    @Query("SELECT id, platformId, localPath, hasFileOnDisk FROM games WHERE source = 'LOCAL_ONLY'")
    suspend fun getLocalFileRows(): List<LocalFileRow>

    @Query("UPDATE games SET hasFileOnDisk = :present WHERE source = 'LOCAL_ONLY' AND id IN (:ids)")
    suspend fun setLocalFilePresent(ids: List<Long>, present: Boolean): Int

    @Query("""
        SELECT g.id, g.title, g.platformId, g.platformSlug, p.name AS platformName, g.localPath,
               g.crcHash, g.md5Hash, g.sha1Hash
        FROM games g INNER JOIN platforms p ON p.id = g.platformId
        WHERE $LOCAL_FILE_MISSING_SQL
        ORDER BY g.sortTitle ASC
    """)
    fun observeMissingLocalGames(): Flow<List<MissingLocalGame>>

    @Query("""
        SELECT g.id, g.title, g.platformId, g.platformSlug, p.name AS platformName, g.localPath,
               g.crcHash, g.md5Hash, g.sha1Hash
        FROM games g INNER JOIN platforms p ON p.id = g.platformId
        WHERE g.id = :gameId AND $LOCAL_FILE_MISSING_SQL
    """)
    suspend fun getMissingLocalGame(gameId: Long): MissingLocalGame?

    @Query(
        "SELECT * FROM games WHERE $LOCAL_FILE_MISSING_SQL AND platformSlug = :platformSlug " +
            "AND (localPath = :fileName OR substr(localPath, -length(:pathSuffix)) = :pathSuffix)"
    )
    suspend fun getMissingLocalGamesNamed(platformSlug: String, fileName: String, pathSuffix: String): List<GameEntity>

    @Query(
        "UPDATE games SET localPath = :path, hasFileOnDisk = 1 " +
            "WHERE id = :gameId AND $LOCAL_FILE_MISSING_SQL"
    )
    suspend fun relinkMissingLocalFile(gameId: Long, path: String): Int

    @Query("DELETE FROM games WHERE id = :gameId AND $LOCAL_FILE_MISSING_SQL")
    suspend fun deleteMissingLocalGame(gameId: Long): Int

    @Query("DELETE FROM games WHERE id = :gameId AND source = 'LOCAL_ONLY'")
    suspend fun deleteLocalOnlyGame(gameId: Long): Int

    @Query("UPDATE games SET metadataState = :code WHERE id = :gameId AND $LOCAL_METADATA_CHAIN_WRITABLE_SQL")
    suspend fun setLocalMetadataState(gameId: Long, code: Int): Int

    @Query(
        "UPDATE games SET metadataState = ${LocalMetadataCodes.MANUAL} " +
            "WHERE id = :gameId AND source = 'LOCAL_ONLY'"
    )
    suspend fun markLocalMetadataManual(gameId: Long): Int

    @Query(
        "UPDATE games SET crcHash = COALESCE(:crc, crcHash), md5Hash = COALESCE(:md5, md5Hash), " +
            "sha1Hash = COALESCE(:sha1, sha1Hash) WHERE id = :gameId AND $LOCAL_METADATA_CHAIN_WRITABLE_SQL"
    )
    suspend fun updateLocalHashes(gameId: Long, crc: String?, md5: String?, sha1: String?): Int

    @Query(
        "UPDATE games SET $LOCAL_METADATA_FIELD_SQL WHERE id = :gameId AND source = 'LOCAL_ONLY' " +
            "AND (:replace OR metadataState IS NULL OR metadataState != ${LocalMetadataCodes.MANUAL})"
    )
    suspend fun applyLocalMetadata(
        gameId: Long,
        replace: Boolean,
        title: String?,
        sortTitle: String?,
        searchTitle: String?,
        igdbId: Long?,
        raId: Long?,
        hasheousId: Long?,
        description: String?,
        developer: String?,
        publisher: String?,
        releaseYear: Int?,
        genre: String?,
        genres: String?,
        franchises: String?,
        gameModes: String?,
        alternativeNames: String?,
        rating: Float?
    ): Int

    @Query("DELETE FROM games WHERE id = :gameId")
    suspend fun delete(gameId: Long)

    /**
     * Moves [fromGameId]'s rows onto [toGameId]. Its games-row user columns, overlays and
     * achievement unlocks merge into [toGameId]'s; in every other keyed table [toGameId]'s row
     * wins. Finished downloads are dropped; discs, art, hidden flags and the rows
     * [holdsUnmovedRows] reports are not moved.
     */
    @Transaction
    suspend fun moveChildRows(fromGameId: Long, toGameId: Long) {
        mergeUserColumns(fromGameId, toGameId)
        mergeUserOverlays(fromGameId, toGameId)
        mergeAchievementUnlocks(fromGameId, toGameId)
        moveCollectionGames(fromGameId, toGameId)
        movePlaySessions(fromGameId, toGameId)
        moveGameRuns(fromGameId, toGameId)
        movePlayRecordDeletions(fromGameId, toGameId)
        dropMovedPlayRecordDeletions(fromGameId)
        moveMusicGameContexts(fromGameId, toGameId)
        movePendingSyncRows(fromGameId, toGameId)
        dropFinishedDownloads(fromGameId)
        moveUserOverlays(fromGameId, toGameId)
        moveEmulatorConfig(fromGameId, toGameId)
        moveCoreOptionOverrides(fromGameId, toGameId)
        moveControllerMappings(fromGameId, toGameId)
        moveGroupPicks(fromGameId, toGameId)
        moveSpeedrunCategories(fromGameId, toGameId)
        moveAchievements(fromGameId, toGameId)
        moveScreenshots(fromGameId, toGameId)
        moveGameFiles(fromGameId, toGameId)
        moveUserCheats(fromGameId, toGameId)
        if (countServerCheats(toGameId) == 0) moveServerCheats(fromGameId, toGameId)
        moveHomeTiles(fromGameId, toGameId)
        movePageBackgrounds(fromGameId, toGameId)
        moveProfileAssignment(fromGameId, toGameId)
    }

    @Query(
        "UPDATE games SET $TWIN_USER_COLUMNS_MERGE_SQL " +
            "WHERE id = :toGameId AND EXISTS(SELECT 1 FROM games WHERE id = :fromGameId)"
    )
    suspend fun mergeUserColumns(fromGameId: Long, toGameId: Long)

    @Query(
        "UPDATE game_user_overlay SET $TWIN_OVERLAY_MERGE_SQL " +
            "WHERE gameId = :toGameId AND EXISTS(SELECT 1 $TWIN_OVERLAY_SQL)"
    )
    suspend fun mergeUserOverlays(fromGameId: Long, toGameId: Long)

    @Query(
        "UPDATE achievements SET $TWIN_ACHIEVEMENT_MERGE_SQL " +
            "WHERE gameId = :toGameId AND EXISTS(SELECT 1 $TWIN_ACHIEVEMENT_SQL)"
    )
    suspend fun mergeAchievementUnlocks(fromGameId: Long, toGameId: Long)

    @Query("UPDATE home_tiles SET gameId = :toGameId WHERE targetType = 'GAME' AND gameId = :fromGameId")
    suspend fun moveHomeTiles(fromGameId: Long, toGameId: Long)

    @Query("UPDATE home_grid_pages SET backgroundGameId = :toGameId WHERE backgroundGameId = :fromGameId")
    suspend fun movePageBackgrounds(fromGameId: Long, toGameId: Long)

    @Query("UPDATE play_sessions SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun movePlaySessions(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE game_runs SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveGameRuns(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE play_record_deletions SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun movePlayRecordDeletions(fromGameId: Long, toGameId: Long)

    @Query("DELETE FROM play_record_deletions WHERE gameId = :fromGameId")
    suspend fun dropMovedPlayRecordDeletions(fromGameId: Long)

    @Query("UPDATE music_game_contexts SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveMusicGameContexts(fromGameId: Long, toGameId: Long)

    @Query(
        "UPDATE pending_sync_queue SET gameId = :toGameId, romFileId = IFNULL((SELECT mainRomFileId FROM games WHERE id = :toGameId), 0) " +
            "WHERE gameId = :fromGameId AND syncType NOT IN ('SAVE_FILE', 'SAVE_STATE')"
    )
    suspend fun movePendingSyncRows(fromGameId: Long, toGameId: Long)

    @Query(
        "DELETE FROM download_queue WHERE gameId = :fromGameId " +
            "AND state IN ('COMPLETED', 'FAILED', 'CANCELLED')"
    )
    suspend fun dropFinishedDownloads(fromGameId: Long)

    @Query(
        "UPDATE OR IGNORE performance_profile_assignments SET scopeKey = CAST(:toGameId AS TEXT) " +
            "WHERE tier = 'game' AND scopeKey = CAST(:fromGameId AS TEXT)"
    )
    suspend fun moveProfileAssignment(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE collection_games SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveCollectionGames(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE game_user_overlay SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveUserOverlays(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE emulator_configs SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveEmulatorConfig(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE game_core_option_overrides SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveCoreOptionOverrides(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE game_controller_mappings SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveControllerMappings(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE game_group_picks SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveGroupPicks(fromGameId: Long, toGameId: Long)

    @Query("UPDATE speedrun_categories SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveSpeedrunCategories(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE achievements SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveAchievements(fromGameId: Long, toGameId: Long)

    @Query("UPDATE OR IGNORE game_screenshots SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveScreenshots(fromGameId: Long, toGameId: Long)

    @Query("UPDATE game_files SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveGameFiles(fromGameId: Long, toGameId: Long)

    @Query("UPDATE cheats SET gameId = :toGameId WHERE gameId = :fromGameId AND isUserCreated = 1")
    suspend fun moveUserCheats(fromGameId: Long, toGameId: Long)

    @Query("UPDATE cheats SET gameId = :toGameId WHERE gameId = :fromGameId AND isUserCreated = 0")
    suspend fun moveServerCheats(fromGameId: Long, toGameId: Long)

    @Query("SELECT COUNT(*) FROM cheats WHERE gameId = :gameId AND isUserCreated = 0")
    suspend fun countServerCheats(gameId: Long): Int

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM games WHERE id = :gameId AND (
                isFavorite = 1 OR userRating > 0 OR userDifficulty > 0 OR completion > 0
                OR status IS NOT NULL OR backlogged = 1 OR nowPlaying = 1
                OR playCount > 0 OR playTimeMinutes > 0 OR lastPlayed IS NOT NULL
            )
        ) OR EXISTS(
            SELECT 1 FROM game_user_overlay WHERE gameId = :gameId AND (
                isFavorite = 1 OR userRating > 0 OR userDifficulty > 0 OR completion > 0
                OR status IS NOT NULL OR backlogged = 1 OR nowPlaying = 1
                OR playCount > 0 OR playTimeMinutes > 0 OR lastPlayed IS NOT NULL
            )
        ) OR EXISTS(
            SELECT 1 FROM collection_games cg JOIN collections c ON c.id = cg.collectionId
            WHERE cg.gameId = :gameId AND c.type = 'REGULAR'
        ) OR EXISTS(
            SELECT 1 FROM achievements
            WHERE gameId = :gameId AND (unlockedAt IS NOT NULL OR unlockedHardcoreAt IS NOT NULL)
        )
        OR EXISTS(SELECT 1 FROM game_controller_mappings WHERE gameId = :gameId)
        OR EXISTS(SELECT 1 FROM game_core_option_overrides WHERE gameId = :gameId)
        OR EXISTS(SELECT 1 FROM emulator_configs WHERE gameId = :gameId)
        OR EXISTS(SELECT 1 FROM game_group_picks WHERE gameId = :gameId)
        OR EXISTS(SELECT 1 FROM game_art WHERE gameId = :gameId AND overridePath IS NOT NULL)
        OR EXISTS(SELECT 1 FROM cheats WHERE gameId = :gameId AND isUserCreated = 1)
        OR EXISTS(SELECT 1 FROM home_tiles WHERE targetType = 'GAME' AND gameId = :gameId)
        OR EXISTS(SELECT 1 FROM home_grid_pages WHERE backgroundGameId = :gameId)
        OR EXISTS(
            SELECT 1 FROM performance_profile_assignments
            WHERE tier = 'game' AND scopeKey = CAST(:gameId AS TEXT)
        )
        """
    )
    suspend fun ownsUserRows(gameId: Long): Boolean

    /**
     * Whether [gameId] holds rows [moveChildRows] never carries: an unfinished download, a queued
     * save or state sync, or any save, state, channel, conflict, ownership or tombstone row.
     */
    @Query(HOLDS_UNMOVED_ROWS_SQL)
    suspend fun holdsUnmovedRows(gameId: Long): Boolean

    @Query("DELETE FROM games WHERE platformId = :platformId")
    suspend fun deleteByPlatform(platformId: Long)

    @Query("SELECT * FROM games WHERE source IN (:sources) AND localPath IS NOT NULL")
    suspend fun getDownloadedBySources(sources: List<GameSource>): List<GameEntity>


    @Query("""
        SELECT * FROM games
        WHERE platformId = :platformId AND localPath IS NOT NULL
        AND $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getDownloadedGamesByPlatform(platformId: Long, ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE source = :source AND localPath IS NOT NULL
        AND $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getDownloadedGamesBySource(source: GameSource, ownerUserId: Long?): List<GameEntity>

    @Query("SELECT COUNT(*) FROM games WHERE localPath IS NOT NULL AND source = :source")
    suspend fun countWithLocalPathBySource(source: GameSource): Int

    @Query("DELETE FROM games WHERE source IN (:sources)")
    suspend fun deleteBySources(sources: List<GameSource>)

    @Query("""
        SELECT COUNT(*) FROM games
        WHERE platformId = :platformId
        AND isGroupVisible = 1
        AND $LISTED_SQL
    """)
    suspend fun countByPlatform(platformId: Long, ownerUserId: Long?): Int

    /**
     * Every platform's game count in one pass, carrying the same owner-scoped hidden predicate as
     * [countByPlatform] and [observeByPlatformList] so a count and the list it labels can never
     * disagree. Platforms with no games are absent rather than zero.
     */
    @Query("""
        SELECT platformId, COUNT(*) AS gameCount FROM games
        WHERE isGroupVisible = 1
        AND $LISTED_SQL
        GROUP BY platformId
    """)
    suspend fun countsByPlatform(ownerUserId: Long?): List<PlatformGameCount>

    @Query("""
        SELECT platformId, COUNT(*) AS gameCount FROM games
        WHERE isGroupVisible = 1
        AND $LISTED_SQL
        GROUP BY platformId
    """)
    fun observeCountsByPlatform(ownerUserId: Long?): Flow<List<PlatformGameCount>>

    @Query("""
        SELECT platformId,
               SUM(CASE WHEN isGroupVisible = 1 THEN 1 ELSE 0 END) AS gameCount,
               SUM(CASE WHEN isGroupVisible = 1 AND localPath IS NOT NULL THEN 1 ELSE 0 END) AS installedCount,
               SUM(earnedAchievementCount) AS achievementsEarned,
               SUM(achievementCount) AS achievementsTotal,
               SUM(playTimeMinutes) AS playTimeMinutes,
               MIN(releaseYear) AS earliestYear,
               MAX(releaseYear) AS latestYear
        FROM games
        WHERE $LISTED_SQL
        GROUP BY platformId
    """)
    suspend fun statsByPlatform(ownerUserId: Long?): List<PlatformShowcaseStats>

    @Query("""
        SELECT 0 AS platformId,
               COUNT(*) AS gameCount,
               COALESCE(SUM(CASE WHEN localPath IS NOT NULL THEN 1 ELSE 0 END), 0) AS installedCount,
               COALESCE(SUM(earnedAchievementCount), 0) AS achievementsEarned,
               COALESCE(SUM(achievementCount), 0) AS achievementsTotal,
               COALESCE(SUM(playTimeMinutes), 0) AS playTimeMinutes,
               MIN(releaseYear) AS earliestYear,
               MAX(releaseYear) AS latestYear
        FROM games
        WHERE id IN (:gameIds)
          AND $LISTED_SQL
    """)
    suspend fun statsForGames(gameIds: List<Long>, ownerUserId: Long?): PlatformShowcaseStats?

    @Query("""
        SELECT $RESOLVED_ART_SQL AS coverPath, (localPath IS NOT NULL) AS installed, isFavorite, rating, sortTitle FROM games
        $COVER_ART_JOIN
        WHERE games.id IN (:gameIds)
          AND $RESOLVED_ART_SQL IS NOT NULL AND $RESOLVED_ART_SQL != ''
          AND $LISTED_SQL
        ORDER BY (localPath IS NOT NULL) DESC, isFavorite DESC, rating DESC, sortTitle ASC
        LIMIT :limit
    """)
    suspend fun coverCandidatesForGames(
        gameIds: List<Long>,
        ownerUserId: Long?,
        limit: Int
    ): List<ShowcaseCoverCandidate>

    @Query("""
        SELECT $RESOLVED_ART_SQL FROM games
        $COVER_ART_JOIN
        WHERE (:platformId IS NULL OR $LISTED_SYSTEM_PLATFORM_SQL)
          AND (:oneEntryPerGroup = 0 OR isGroupVisible = 1)
          AND $RESOLVED_ART_SQL IS NOT NULL AND $RESOLVED_ART_SQL != ''
          AND $LISTED_SQL
        ORDER BY (localPath IS NOT NULL) DESC, isFavorite DESC, rating DESC, sortTitle ASC
        LIMIT :limit
    """)
    suspend fun showcaseCovers(
        platformId: Long?,
        ownerUserId: Long?,
        oneEntryPerGroup: Boolean,
        limit: Int = SHOWCASE_COVER_LIMIT
    ): List<String>

    @Query("""
        SELECT $RESOLVED_ART_SQL AS coverPath, (localPath IS NOT NULL) AS installed, isFavorite, rating, sortTitle FROM games
        $COVER_ART_JOIN
        WHERE isGroupVisible = 1
          AND $RESOLVED_ART_SQL IS NOT NULL AND $RESOLVED_ART_SQL != ''
          AND $LISTED_SQL
        ORDER BY (localPath IS NOT NULL) DESC, isFavorite DESC, rating DESC, sortTitle ASC
        LIMIT :limit
    """)
    suspend fun libraryCoverCandidates(ownerUserId: Long?, limit: Int = SHOWCASE_COVER_LIMIT): List<ShowcaseCoverCandidate>

    @Query("""
        SELECT games.id AS gameId, $RESOLVED_ART_SQL AS coverPath FROM games
        $COVER_ART_JOIN
        WHERE games.id IN (:gameIds)
          AND isGroupVisible = 1
          AND $RESOLVED_ART_SQL IS NOT NULL AND $RESOLVED_ART_SQL != ''
          AND $ENABLED_PLATFORM_SQL
          AND $LISTED_SQL
    """)
    suspend fun libraryWallCovers(gameIds: List<Long>, ownerUserId: Long?): List<LibraryWallCover>

    /**
     * Counts only what the library also counts, so a downloaded total can never exceed the total
     * beside it when a game is hidden.
     */
    @Query("""
        SELECT platformId, COUNT(*) AS gameCount FROM games
        WHERE localPath IS NOT NULL
          AND isGroupVisible = 1
          AND $LISTED_SQL
        GROUP BY platformId
    """)
    fun observeDownloadedCountsByPlatform(ownerUserId: Long?): Flow<List<PlatformGameCount>>

    @Query("SELECT COUNT(*) FROM games WHERE platformId = :platformId AND localPath IS NOT NULL")
    suspend fun countDownloadedByPlatform(platformId: Long): Int

    @Query("""
        SELECT COUNT(*) FROM games
        WHERE platformId = :platformId AND isFavorite = 1
        AND $LISTED_SQL
    """)
    suspend fun countFavoritesByPlatform(platformId: Long, ownerUserId: Long?): Int

    @Query("SELECT * FROM games WHERE platformId = :platformId AND localPath IS NOT NULL")
    suspend fun getDownloadedByPlatform(platformId: Long): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE platformId = :platformId
        AND isGroupVisible = 1
        AND $LISTED_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getByPlatform(platformId: Long, ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE platformId = :platformId
        AND $HIDDEN_FOR_OWNER_SQL AND NOT $LOCAL_FILE_MISSING_SQL
        ORDER BY sortTitle ASC
    """)
    suspend fun getHiddenByPlatform(platformId: Long, ownerUserId: Long?): List<GameEntity>

    @Query("SELECT COUNT(*) FROM games")
    suspend fun countAll(): Int

    @Query("SELECT * FROM games WHERE localPath IS NOT NULL")
    suspend fun getGamesWithLocalPath(): List<GameEntity>

    @Query("SELECT id FROM games WHERE localPath IS NOT NULL")
    suspend fun getGamesWithLocalPathIds(): List<Long>

    /**
     * The server-backed games [GameEntity.runsOnThisDevice] holds for.
     */
    @Query("SELECT id FROM games WHERE (localPath IS NOT NULL OR $PLAYABLE_IN_PEANUTS_SQL) AND rommId IS NOT NULL")
    suspend fun getDownloadedRommGameIds(): List<Long>

    @Query("SELECT id FROM games")
    suspend fun getAllGameIds(): List<Long>

    @Query("SELECT * FROM games WHERE rommId IS NOT NULL AND localPath IS NULL")
    suspend fun getGamesWithRommIdButNoPath(): List<GameEntity>

    @Query("SELECT * FROM games WHERE source = :source")
    suspend fun getBySource(source: GameSource): List<GameEntity>

    @Query("SELECT * FROM games WHERE source IN (:sources) AND platformId = :platformId")
    suspend fun getBySources(sources: List<GameSource>, platformId: Long): List<GameEntity>

    /**
     * Same set, minus the rows this account is masked off from. Duplicate cleanup and realignment
     * pick a survivor and delete the rest, which must never be decided from rows the account
     * cannot see.
     */
    @Query(
        """
        SELECT * FROM games
        WHERE source IN (:sources) AND platformId = :platformId
          AND id NOT IN (
              SELECT gameId FROM game_user_overlay
              WHERE ownerUserId = :ownerUserId AND isMember = 0
          )
        """
    )
    suspend fun getBySourcesForOwner(
        sources: List<GameSource>,
        platformId: Long,
        ownerUserId: Long?
    ): List<GameEntity>

    @Query(
        """
        SELECT id, rommId, platformId FROM games
        WHERE source IN (:sources) AND rommId IS NOT NULL AND rommId > 0
          AND id NOT IN (
              SELECT gameId FROM game_user_overlay
              WHERE ownerUserId = :ownerUserId AND isMember = 0
          )
        """
    )
    suspend fun getServerBackedIdsForOwner(
        sources: List<GameSource>,
        ownerUserId: Long?
    ): List<ServerBackedGameRef>

    @Query(
        """
        SELECT id, rommId, platformId FROM games
        WHERE source IN (:sources) AND rommId IS NOT NULL AND rommId < 0
          AND id NOT IN (
              SELECT gameId FROM game_user_overlay
              WHERE ownerUserId = :ownerUserId AND isMember = 0
          )
        """
    )
    suspend fun getServerRemovedIdsForOwner(
        sources: List<GameSource>,
        ownerUserId: Long?
    ): List<ServerBackedGameRef>

    @Query(
        """
        SELECT * FROM games
        WHERE rommFileName = :fileName AND platformId = :platformId
          AND syncDirty = 0 AND rommId IS NOT NULL
          AND id NOT IN (
              SELECT gameId FROM game_user_overlay
              WHERE ownerUserId = :ownerUserId AND isMember = 0
          )
        """
    )
    suspend fun getCleanSyncedByFileNameAndPlatformForOwner(
        fileName: String,
        platformId: Long,
        ownerUserId: Long?
    ): List<GameEntity>

    @Query("SELECT * FROM games WHERE packageName = :packageName")
    suspend fun getByPackageName(packageName: String): GameEntity?

    @Delete
    suspend fun delete(game: GameEntity)

    @Query("""
        UPDATE games
        SET localPath = NULL,
            fileOrigin = 'ADOPTED',
            source = CASE WHEN source = 'ROMM_SYNCED' THEN 'ROMM_REMOTE' ELSE source END
        WHERE id = :gameId
    """)
    suspend fun clearLocalPath(gameId: Long)

    @Query(
        """
        SELECT COUNT(*) FROM games
        WHERE $LISTED_SQL
          AND EXISTS (
            SELECT 1 FROM game_art box WHERE box.gameId = games.id AND box.slot = 'BOX_3D'
              AND COALESCE(box.overridePath, box.cachedPath) LIKE '/%'
          )
        """
    )
    suspend fun countBox3dCapable(ownerUserId: Long?): Int

    @Query(
        """
        SELECT id, siblingGroupKey, isHackVariant, isTranslationVariant,
               rommFileName, regions, localPath, isGroupVisible
        FROM games WHERE siblingGroupKey IS NOT NULL
        """
    )
    suspend fun getSiblingRows(): List<GameSiblingRow>

    @Query(
        """
        SELECT id, siblingGroupKey, isHackVariant, isTranslationVariant,
               rommFileName, regions, localPath, isGroupVisible
        FROM games WHERE siblingGroupKey IN (:groupKeys)
        """
    )
    suspend fun getSiblingRowsForGroups(groupKeys: List<String>): List<GameSiblingRow>

    @Query("SELECT siblingGroupKey FROM games WHERE id = :gameId")
    suspend fun getSiblingGroupKey(gameId: Long): String?

    @Query(
        """
        SELECT id, title, rommFileName, regions, localPath, isHackVariant, isTranslationVariant,
               isGroupVisible
        FROM games
        WHERE siblingGroupKey = :groupKey AND platformId = :platformId
        AND $LISTED_SQL
        ORDER BY id
        """
    )
    suspend fun getGroupMembers(groupKey: String, platformId: Long, ownerUserId: Long?): List<GameGroupMemberRow>

    @Query("SELECT DISTINCT platformId FROM games WHERE siblingGroupKey = :groupKey")
    suspend fun getPlatformIdsForGroup(groupKey: String): List<Long>

    @Query("UPDATE games SET isGroupVisible = :visible WHERE id IN (:gameIds)")
    suspend fun setGroupVisible(gameIds: List<Long>, visible: Boolean)

    @Query("UPDATE games SET isGroupVisible = 1 WHERE siblingGroupKey IS NULL AND isGroupVisible = 0")
    suspend fun showUngroupedRows(): Int

    @Query("""
        SELECT DISTINCT regions FROM games
        WHERE regions IS NOT NULL
        AND isGroupVisible = 1
        AND $LISTED_SQL
    """)
    suspend fun getDistinctRegions(ownerUserId: Long?): List<String>

    @Query("""
        SELECT DISTINCT genre FROM games
        WHERE genre IS NOT NULL
        AND (:oneEntryPerGroup = 0 OR isGroupVisible = 1)
        AND $LISTED_SQL
    """)
    suspend fun getDistinctGenres(ownerUserId: Long?, oneEntryPerGroup: Boolean): List<String>

    @Query("""
        SELECT DISTINCT developer FROM games
        WHERE developer IS NOT NULL AND developer != ''
        AND isGroupVisible = 1
        AND $LISTED_SQL
        ORDER BY developer COLLATE NOCASE ASC
    """)
    suspend fun getDistinctDevelopers(ownerUserId: Long?): List<String>

    @Query("""
        SELECT id, title, franchises, platformSlug FROM games
        WHERE $LISTED_SQL
        AND isGroupVisible = 1
        ORDER BY sortTitle ASC
    """)
    suspend fun getNames(ownerUserId: Long?): List<GameNames>

    @Query("""
        SELECT DISTINCT franchises FROM games
        WHERE franchises IS NOT NULL
        AND $LISTED_SQL
    """)
    suspend fun getDistinctFranchises(ownerUserId: Long?): List<String>

    @Query("""
        SELECT DISTINCT gameModes FROM games
        WHERE gameModes IS NOT NULL
        AND $LISTED_SQL
    """)
    suspend fun getDistinctGameModes(ownerUserId: Long?): List<String>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        AND regions LIKE '%' || :region || '%'
        ORDER BY sortTitle ASC
    """)
    fun observeByRegion(region: String, ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        AND genre = :genre
        ORDER BY sortTitle ASC
    """)
    fun observeByGenre(genre: String, ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        AND franchises LIKE '%' || :franchise || '%'
        ORDER BY sortTitle ASC
    """)
    fun observeByFranchise(franchise: String, ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        AND gameModes LIKE '%' || :gameMode || '%'
        ORDER BY sortTitle ASC
    """)
    fun observeByGameMode(gameMode: String, ownerUserId: Long?): Flow<List<GameEntity>>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE $LISTED_SQL
        AND id != :excludeGameId
        AND NOT (:excludeIgdbId IS NOT NULL AND igdbId IS :excludeIgdbId AND platformId = :excludePlatformId)
        AND collections LIKE '%' || :token || '%'
        ORDER BY releaseYear ASC
        LIMIT :limit
    """)
    suspend fun getRelatedByCollection(
        token: String,
        excludeGameId: Long,
        excludeIgdbId: Long?,
        excludePlatformId: Long,
        ownerUserId: Long?,
        limit: Int
    ): List<GameListItem>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE $LISTED_SQL
        AND id != :excludeGameId
        AND NOT (:excludeIgdbId IS NOT NULL AND igdbId IS :excludeIgdbId AND platformId = :excludePlatformId)
        AND franchises LIKE '%' || :token || '%'
        ORDER BY rating DESC
        LIMIT :limit
    """)
    suspend fun getRelatedByFranchise(
        token: String,
        excludeGameId: Long,
        excludeIgdbId: Long?,
        excludePlatformId: Long,
        ownerUserId: Long?,
        limit: Int
    ): List<GameListItem>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher, playCount, playTimeMinutes,
               lastPlayed, genre, players, rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        WHERE $LISTED_SQL
        AND id != :excludeGameId
        AND NOT (:excludeIgdbId IS NOT NULL AND igdbId IS :excludeIgdbId AND platformId = :excludePlatformId)
        AND releaseYear BETWEEN :yearLo AND :yearHi
        AND (genres LIKE '%' || :token || '%' OR (genres IS NULL AND genre = :token))
        ORDER BY rating DESC
        LIMIT :limit
    """)
    suspend fun getRelatedByGenreAndYear(
        token: String,
        yearLo: Int,
        yearHi: Int,
        excludeGameId: Long,
        excludeIgdbId: Long?,
        excludePlatformId: Long,
        ownerUserId: Long?,
        limit: Int
    ): List<GameListItem>

    @Query("UPDATE games SET lastPlayedDiscId = :discId WHERE id = :gameId")
    suspend fun updateLastPlayedDisc(gameId: Long, discId: Long)

    @Query("UPDATE games SET m3uPath = :path WHERE id = :gameId")
    suspend fun updateM3uPath(gameId: Long, path: String?)

    @Query("""
        UPDATE games SET localPath = :newPrefix || SUBSTR(localPath, LENGTH(:oldPrefix) + 1)
        WHERE localPath = :oldPrefix OR SUBSTR(localPath, 1, LENGTH(:oldPrefix) + 1) = :oldPrefix || '/'
    """)
    suspend fun relocateLocalPaths(oldPrefix: String, newPrefix: String)

    @Query("""
        UPDATE games SET m3uPath = :newPrefix || SUBSTR(m3uPath, LENGTH(:oldPrefix) + 1)
        WHERE m3uPath = :oldPrefix OR SUBSTR(m3uPath, 1, LENGTH(:oldPrefix) + 1) = :oldPrefix || '/'
    """)
    suspend fun relocateM3uPaths(oldPrefix: String, newPrefix: String)

    @Query("UPDATE games SET activeVariantFileId = :fileId WHERE id = :gameId")
    suspend fun updateActiveVariantFileId(gameId: Long, fileId: Long?)

    @Query(OTHER_VERSION_GAME_IDS_SQL)
    fun observeOtherVersionGameIds(): Flow<List<Long>>

    /**
     * Stamps the row as changed, for a change to the game's files that leaves its own columns alone.
     */
    @Query("UPDATE games SET changeSeq = changeSeq WHERE id = :gameId")
    suspend fun markChanged(gameId: Long)

    @Query("UPDATE games SET lastPlayedFileId = :fileId WHERE id = :gameId")
    suspend fun updateLastPlayedFileId(gameId: Long, fileId: Long?)

    @Query("SELECT * FROM games WHERE activeVariantFileId IS NOT NULL OR lastPlayedFileId IS NOT NULL")
    suspend fun getGamesWithFileSelection(): List<GameEntity>

    @Query("UPDATE games SET achievementsFetchedAt = :timestamp WHERE id = :gameId")
    suspend fun updateAchievementsFetchedAt(gameId: Long, timestamp: Long)

    @Query("SELECT achievementsFetchedAt FROM games WHERE id = :gameId")
    suspend fun getAchievementsFetchedAt(gameId: Long): Long?

    @Query("UPDATE games SET achievementsFetchedAt = NULL")
    suspend fun clearAllAchievementsFetchedAt()

    @Query("UPDATE games SET fileSizeBytes = :sizeBytes WHERE id = :gameId")
    suspend fun updateFileSize(gameId: Long, sizeBytes: Long)

    @Query("UPDATE games SET romHash = :hash WHERE id = :gameId")
    suspend fun updateRomHash(gameId: Long, hash: String)

    @Query("SELECT romHash FROM games WHERE id = :gameId")
    suspend fun getRomHash(gameId: Long): String?

    @Query("UPDATE games SET verifiedRaId = :raId, raIdVerified = 1 WHERE id = :gameId")
    suspend fun updateVerifiedRaId(gameId: Long, raId: Long?)

    @Query(
        "UPDATE games SET title = :title, sortTitle = :sortTitle, searchTitle = :searchTitle " +
            "WHERE id = :gameId AND (source = 'ANDROID_APP' OR platformSlug = 'android') AND rommId IS NULL"
    )
    suspend fun renameAndroidApp(gameId: Long, title: String, sortTitle: String, searchTitle: String): Int

    @Query("UPDATE games SET titleId = :titleId WHERE id = :gameId AND titleIdLocked = 0")
    suspend fun updateTitleId(gameId: Long, titleId: String?)

    @Query("UPDATE games SET titleId = :titleId, titleIdLocked = :locked WHERE id = :gameId")
    suspend fun setTitleIdWithLock(gameId: Long, titleId: String?, locked: Boolean)

    @Query("UPDATE games SET titleId = :titleId, saveId = :saveId, titleIdLocked = :locked WHERE id = :gameId")
    suspend fun setTitleAndSaveIdWithLock(gameId: Long, titleId: String?, saveId: String?, locked: Boolean)

    @Query("UPDATE games SET saveId = :saveId WHERE id = :gameId")
    suspend fun setSaveId(gameId: Long, saveId: String?)

    @Query(
        "SELECT COUNT(*) FROM games WHERE id != :gameId AND platformSlug = :platformSlug " +
            "AND (UPPER(saveId) = UPPER(:saveId) OR UPPER(titleId) = UPPER(:saveId))"
    )
    suspend fun countOtherGamesKeyedBy(gameId: Long, platformSlug: String, saveId: String): Int

    @Query("UPDATE games SET saveFeatures = :features WHERE id = :gameId")
    suspend fun setSaveFeatures(gameId: Long, features: Int)

    @Query("SELECT saveId FROM games WHERE id = :gameId")
    suspend fun getSaveId(gameId: Long): String?

    @Query("SELECT titleIdLocked FROM games WHERE id = :gameId")
    suspend fun isTitleIdLocked(gameId: Long): Boolean

    @Query("UPDATE games SET titleId = NULL, titleIdLocked = 0 WHERE id = :gameId")
    suspend fun clearTitleId(gameId: Long)

    @Query("SELECT * FROM games WHERE titleId = :titleId AND platformId = :platformId LIMIT 1")
    suspend fun getByTitleIdAndPlatform(titleId: String, platformId: Long): GameEntity?

    @Query("""
        SELECT * FROM games
        WHERE platformId = :platformId
        AND titleId IS NOT NULL
        AND localPath LIKE '%.apk'
        AND (packageName IS NULL OR source != 'ANDROID_APP')
    """)
    suspend fun getDownloadedApksAwaitingInstall(platformId: Long): List<GameEntity>

    @Query("SELECT titleId FROM games WHERE id = :gameId")
    suspend fun getTitleId(gameId: Long): String?

    @Query("UPDATE games SET titleIdCandidates = :candidates WHERE id = :gameId")
    suspend fun updateTitleIdCandidates(gameId: Long, candidates: String?)

    @Query("SELECT titleIdCandidates FROM games WHERE id = :gameId")
    suspend fun getTitleIdCandidates(gameId: Long): String?

    @Query("""
        SELECT * FROM games
        WHERE playCount > 0
        AND $LISTED_SQL
        ORDER BY playTimeMinutes DESC
    """)
    suspend fun getPlayedGames(ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE (playCount = 0 OR playCount IS NULL)
        AND (completion = 0 OR completion IS NULL)
        AND localPath IS NOT NULL
        AND $LISTED_SQL
    """)
    suspend fun getUnplayedInstalledGames(ownerUserId: Long?): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE (playCount = 0 OR playCount IS NULL)
        AND (completion = 0 OR completion IS NULL)
        AND localPath IS NULL
        AND $LISTED_SQL
    """)
    suspend fun getUnplayedUndownloadedGames(ownerUserId: Long?): List<GameEntity>

    @Query("SELECT * FROM games WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<GameEntity>

    @Query("SELECT * FROM games WHERE id IN (:ids) AND NOT $LOCAL_FILE_MISSING_SQL")
    suspend fun getListedByIds(ids: List<Long>): List<GameEntity>

    @Query("SELECT * FROM games WHERE titleId IS NOT NULL AND platformId IN (:platformIds)")
    suspend fun getWithTitleIdOnPlatforms(platformIds: List<Long>): List<GameEntity>

    @Query(
        "SELECT * FROM games WHERE source = 'LOCAL_ONLY' AND titleId IS NULL AND localPath IS NOT NULL " +
            "AND platformId IN (:platformIds)"
    )
    suspend fun getLocalWithoutTitleIdOnPlatforms(platformIds: List<Long>): List<GameEntity>

    @Query("SELECT id FROM games WHERE $PLAYABLE_IN_PEANUTS_SQL")
    suspend fun getPlayableInPeanutsIds(): List<Long>

    @Query("UPDATE games SET playableInPeanuts = :playable WHERE id IN (:ids) AND playableInPeanuts != :playable")
    suspend fun setPlayableInPeanuts(ids: List<Long>, playable: Boolean)

    @Query("UPDATE games SET platformId = :newPlatformId, platformSlug = :newPlatformSlug WHERE platformId = :oldPlatformId")
    suspend fun migratePlatform(oldPlatformId: Long, newPlatformId: Long, newPlatformSlug: String)

    @Query("UPDATE games SET steamLauncher = :launcher, launcherSetManually = :setManually WHERE id = :gameId")
    suspend fun updateSteamLauncher(gameId: Long, launcher: String?, setManually: Boolean)

    @Query("SELECT * FROM games")
    suspend fun getAllGames(): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE $LISTED_SQL
        AND (status IS NULL OR status NOT IN ('retired', 'never_playing'))
        AND $ENABLED_PLATFORM_SQL
        ORDER BY RANDOM()
        LIMIT 1
    """)
    suspend fun getRandomGame(ownerUserId: Long?): GameEntity?

    @Query("""
        SELECT id, genres FROM games
        WHERE $LISTED_SQL
        AND (status IS NULL OR status NOT IN ('retired', 'never_playing'))
        AND (:downloadedOnly = 0 OR localPath IS NOT NULL OR $PLAYABLE_IN_PEANUTS_SQL OR $HAS_OTHER_VERSION_SQL)
        AND (:neverPlayed = 0 OR (playCount = 0 AND lastPlayed IS NULL))
        AND (:platformCount = 0 OR $LISTED_SYSTEM_PLATFORMS_SQL)
        AND $ENABLED_PLATFORM_SQL
    """)
    suspend fun getRandomCandidates(
        ownerUserId: Long?,
        downloadedOnly: Boolean,
        neverPlayed: Boolean,
        platformCount: Int,
        platformIds: List<Long>
    ): List<RandomCandidate>

    @Query("""
        SELECT id, genre, players, developer, releaseYear, status, addedAt, achievementCount,
            earnedAchievementCount, isGroupVisible, sortTitle, (localPath IS NOT NULL OR $HAS_OTHER_VERSION_SQL) AS isInstalled,
            isFavorite, rating, userRating, userDifficulty, playCount, playTimeMinutes, lastPlayed
        $LIBRARY_LINK_CANDIDATE_SCOPE_SQL
    """)
    suspend fun getLibraryLinkCandidates(
        ownerUserId: Long?,
        platformCount: Int,
        platformIds: List<Long>,
        source: String
    ): List<LibraryLinkCandidate>

    @Query("""
        SELECT id, sortTitle, isGroupVisible
        $LIBRARY_LINK_CANDIDATE_SCOPE_SQL
    """)
    suspend fun getLibraryLinkTitleRows(
        ownerUserId: Long?,
        platformCount: Int,
        platformIds: List<Long>,
        source: String
    ): List<LibraryLinkTitleRow>

    @Query("""
        SELECT * FROM games
        WHERE searchTitle LIKE '%' || :query || '%'
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY
            CASE WHEN searchTitle LIKE :query || '%' THEN 0 ELSE 1 END,
            CASE WHEN rating IS NULL THEN 1 ELSE 0 END,
            rating DESC,
            sortTitle ASC
        LIMIT :limit
    """)
    fun searchForQuickMenu(query: String, ownerUserId: Long?, limit: Int = 10): Flow<List<GameEntity>>

    /**
     * Search narrowed to games that could be on this device, so the limit applies to candidates the
     * caller can actually use. Whether the file is still on disk is settled afterwards; everything
     * that was never downloaded is excluded here.
     */
    @Query("""
        SELECT * FROM games
        WHERE searchTitle LIKE '%' || :query || '%'
        AND $LISTED_SQL
        AND (
            source = 'ANDROID_APP'
            OR localPath IS NOT NULL
            OR (steamLauncher IS NOT NULL AND steamLauncher != 'native')
            OR $PLAYABLE_IN_PEANUTS_SQL
            OR $HAS_OTHER_VERSION_SQL
        )
        AND $ENABLED_PLATFORM_SQL
        ORDER BY
            CASE WHEN searchTitle LIKE :query || '%' THEN 0 ELSE 1 END,
            CASE WHEN rating IS NULL THEN 1 ELSE 0 END,
            rating DESC,
            sortTitle ASC
        LIMIT :limit
    """)
    fun searchInstalled(query: String, ownerUserId: Long?, limit: Int): Flow<List<GameEntity>>

    /**
     * Search among games RetroAchievements knows, for the tile that tracks one. Installed games
     * lead the list rather than being the only ones offered: tracking progress in a game does not
     * need its file on this device.
     */
    @Query("""
        SELECT * FROM games
        WHERE (raId IS NOT NULL OR verifiedRaId IS NOT NULL)
        AND searchTitle LIKE '%' || :query || '%'
        AND $LISTED_SQL
        AND $ENABLED_PLATFORM_SQL
        ORDER BY
            CASE WHEN source = 'ANDROID_APP'
                OR localPath IS NOT NULL OR $HAS_OTHER_VERSION_SQL
                OR (steamLauncher IS NOT NULL AND steamLauncher != 'native') THEN 0 ELSE 1 END,
            CASE WHEN searchTitle LIKE :query || '%' THEN 0 ELSE 1 END,
            CASE WHEN rating IS NULL THEN 1 ELSE 0 END,
            rating DESC,
            sortTitle ASC
        LIMIT :limit
    """)
    fun searchRaCompatible(query: String, ownerUserId: Long?, limit: Int): Flow<List<GameEntity>>

    /**
     * The local game standing for one RetroAchievements title, by the same rule as
     * [GameEntity.effectiveRaId]: a verified id wins, an unverified one counts only while the row
     * has not been verified to something else. Several rows can share an id, so the one played
     * most recently is taken.
     */
    @Query("""
        SELECT * FROM games
        WHERE verifiedRaId = :raId OR (raId = :raId AND raIdVerified = 0)
        ORDER BY CASE WHEN verifiedRaId = :raId THEN 0 ELSE 1 END, lastPlayed DESC
        LIMIT 1
    """)
    suspend fun getByRaId(raId: Long): GameEntity?

    @Query("""
        SELECT id, title, rating FROM games
        WHERE isGroupVisible = 1
        AND $LISTED_SQL
        AND (status IS NULL OR status NOT IN ('retired', 'never_playing'))
        AND $ENABLED_PLATFORM_SQL
    """)
    suspend fun getSearchCandidates(ownerUserId: Long?): List<SearchCandidate>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher,
               playCount, playTimeMinutes, lastPlayed, genre, players,
               rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        $COVER_ART_JOIN
        WHERE $RESOLVED_ART_SQL LIKE '/%'
        AND $LISTED_SQL
        LIMIT 1
    """)
    suspend fun getFirstGameWithCover(ownerUserId: Long?): GameListItem?

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher,
               playCount, playTimeMinutes, lastPlayed, genre, players,
               rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        $COVER_ART_JOIN
        WHERE $RESOLVED_ART_SQL LIKE '/%' AND lastPlayed IS NOT NULL AND localPath IS NOT NULL
        AND $LISTED_SQL
        ORDER BY lastPlayed DESC
        LIMIT :limit
    """)
    suspend fun getRecentlyPlayedWithCovers(ownerUserId: Long?, limit: Int = 10): List<GameListItem>

    @Query("""
        SELECT id, platformId, platformSlug, title, sortTitle, localPath, source, isFavorite,
               EXISTS(SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS :ownerUserId)) AS isHidden,
               isMultiDisc, rommId, steamAppId, packageName, steamLauncher,
               playCount, playTimeMinutes, lastPlayed, genre, players,
               rating, userRating, userDifficulty, releaseYear, addedAt,
               achievementCount, earnedAchievementCount, completion, status, developer, igdbId, timeToBeatMainSec,
               playableInPeanuts, games.id IN ($OTHER_VERSION_GAME_IDS_SQL) AS hasOtherVersion
        FROM games
        $COVER_ART_JOIN
        WHERE $RESOLVED_ART_SQL LIKE '/%' AND lastPlayed IS NOT NULL
              AND localPath IS NOT NULL AND platformSlug IN (:platformSlugs)
        AND $LISTED_SQL
        ORDER BY lastPlayed DESC
        LIMIT :limit
    """)
    suspend fun getRecentlyPlayedOnPlatforms(
        platformSlugs: List<String>,
        ownerUserId: Long?,
        limit: Int = 10
    ): List<GameListItem>

    @Query("UPDATE games SET cheatsFetched = :fetched WHERE id = :gameId")
    suspend fun updateCheatsFetched(gameId: Long, fetched: Boolean)

    @Query("UPDATE games SET cheatsFetchedAt = :timestamp WHERE id = :gameId")
    suspend fun updateCheatsFetchedAt(gameId: Long, timestamp: Long)

    @Query("UPDATE games SET cheatsSelectedRegion = :region, cheatsSelectedVersion = :version WHERE id = :gameId")
    suspend fun updateCheatsSelectedVariant(gameId: Long, region: String, version: String)

    @Query("SELECT * FROM games WHERE cheatsFetched = 0 AND localPath IS NOT NULL LIMIT :limit")
    suspend fun getGamesWithoutCheats(limit: Int = 50): List<GameEntity>

    @Query("""
        SELECT * FROM games
        WHERE localPath IS NOT NULL
          AND (cheatsFetchedAt IS NULL OR cheatsFetchedAt < :staleThreshold)
        LIMIT :limit
    """)
    suspend fun getGamesNeedingCheatSync(staleThreshold: Long, limit: Int = 50): List<GameEntity>

    /**
     * Marks this account's rows on a platform as unseen, ahead of a sync pass that clears the
     * flag for everything the server still returns. Rows another account holds and this one is
     * masked off are left alone, or the pass would treat them as orphans of a library it was
     * never shown.
     */
    @Query(
        """
        UPDATE games SET syncDirty = 1
        WHERE platformId = :platformId AND source IN (:sources)
          AND id NOT IN (
              SELECT gameId FROM game_user_overlay
              WHERE ownerUserId = :ownerUserId AND isMember = 0
          )
        """
    )
    suspend fun markSyncDirtyForOwner(platformId: Long, sources: List<GameSource>, ownerUserId: Long?)

    @Query("UPDATE games SET syncDirty = 0 WHERE platformId = :platformId AND source IN (:sources)")
    suspend fun clearSyncDirty(platformId: Long, sources: List<GameSource>)

    @Query("UPDATE games SET syncDirty = 0 WHERE rommId = :rommId AND localPath IS NOT NULL")
    suspend fun keepDownloadedRomLinked(rommId: Long): Int

    @Query("SELECT * FROM games WHERE platformId = :platformId AND syncDirty = 1 AND source IN (:sources)")
    suspend fun getSyncDirtyGames(platformId: Long, sources: List<GameSource>): List<GameEntity>

    @Query(
        """
        UPDATE games SET syncDirty = 0
        WHERE id NOT IN (
            SELECT gameId FROM game_user_overlay
            WHERE ownerUserId = :ownerUserId AND isMember = 0
        )
        """
    )
    suspend fun clearAllSyncDirtyForOwner(ownerUserId: Long?)

    @Query("SELECT * FROM games WHERE platformId = :platformId AND localPath IS NOT NULL")
    suspend fun getGamesWithLocalPathByPlatform(platformId: Long): List<GameEntity>

    @Query("SELECT * FROM games WHERE platformId = :platformId AND rommId IS NOT NULL AND localPath IS NULL")
    suspend fun getGamesWithRommIdButNoPathByPlatform(platformId: Long): List<GameEntity>

    @Query("UPDATE games SET storeEnrichStatus = :status WHERE id = :gameId")
    suspend fun updateStoreEnrichStatus(gameId: Long, status: Int)

    @Query("UPDATE games SET storeEnrichStatus = 0 WHERE source = 'STEAM' AND storeEnrichStatus = 2")
    suspend fun resetFailedStoreEnrichment()

    @Query("SELECT * FROM games WHERE source = 'STEAM' AND steamAppId IS NOT NULL")
    suspend fun getAllSteamGamesForResolve(): List<GameEntity>

    @Query("SELECT * FROM games WHERE source = 'STEAM' AND localPath IS NOT NULL")
    suspend fun getInstalledSteamGames(): List<GameEntity>

}

data class SearchCandidate(
    val id: Long,
    val title: String,
    val rating: Float?
)

data class GameLocalPathInfo(
    val id: Long,
    val platformId: Long,
    val platformSlug: String,
    val source: GameSource,
    val fileOrigin: FileOrigin,
    val localPath: String?
)

data class RandomCandidate(
    val id: Long,
    val genres: String?
)

interface LibraryLinkRow {
    val id: Long
    val sortTitle: String
    val isGroupVisible: Boolean
}

data class LibraryLinkTitleRow(
    override val id: Long,
    override val sortTitle: String,
    override val isGroupVisible: Boolean
) : LibraryLinkRow

data class LibraryLinkCandidate(
    override val id: Long,
    val genre: String?,
    val players: String?,
    val developer: String? = null,
    val releaseYear: Int? = null,
    val status: String? = null,
    val addedAt: Long = 0L,
    val achievementCount: Int = 0,
    val earnedAchievementCount: Int = 0,
    override val isGroupVisible: Boolean = true,
    override val sortTitle: String = "",
    val isInstalled: Boolean = false,
    val isFavorite: Boolean = false,
    val rating: Float? = null,
    val userRating: Int = 0,
    val userDifficulty: Int = 0,
    val playCount: Int = 0,
    val playTimeMinutes: Int = 0,
    val lastPlayed: Long? = null
) : LibraryLinkRow

data class GameStorageInfo(
    val id: Long,
    val platformId: Long,
    val localPath: String?
)

data class RommIdMapping(
    val id: Long,
    val rommId: Long
)

data class ServerBackedGameRef(
    val id: Long,
    val rommId: Long,
    val platformId: Long
)

private const val ID_FETCH_BATCH_SIZE = 100

suspend fun GameDao.getByIdsChunked(ids: List<Long>): List<GameEntity> {
    if (ids.isEmpty()) return emptyList()
    return ids.chunked(ID_FETCH_BATCH_SIZE).flatMap { getByIds(it) }
}

suspend fun GameDao.getListedByIdsChunked(ids: List<Long>): List<GameEntity> {
    if (ids.isEmpty()) return emptyList()
    return ids.chunked(ID_FETCH_BATCH_SIZE).flatMap { getListedByIds(it) }
}

suspend fun GameDao.getByIgdbIdsChunked(igdbIds: List<Long>, ownerUserId: Long?): List<GameEntity> {
    if (igdbIds.isEmpty()) return emptyList()
    return igdbIds.chunked(ID_FETCH_BATCH_SIZE).flatMap { getByIgdbIds(it, ownerUserId) }
}

private const val SQL_VARIABLE_LIMIT = 900

suspend fun GameDao.statsForGamesChunked(ids: List<Long>, ownerUserId: Long?): PlatformShowcaseStats? =
    ids.chunked(SQL_VARIABLE_LIMIT)
        .mapNotNull { statsForGames(it, ownerUserId) }
        .reduceOrNull { total, part ->
            total.copy(
                gameCount = total.gameCount + part.gameCount,
                installedCount = total.installedCount + part.installedCount,
                achievementsEarned = total.achievementsEarned + part.achievementsEarned,
                achievementsTotal = total.achievementsTotal + part.achievementsTotal,
                playTimeMinutes = total.playTimeMinutes + part.playTimeMinutes,
                earliestYear = listOfNotNull(total.earliestYear, part.earliestYear).minOrNull(),
                latestYear = listOfNotNull(total.latestYear, part.latestYear).maxOrNull()
            )
        }

suspend fun GameDao.coverPathsForGamesChunked(ids: List<Long>, ownerUserId: Long?, limit: Int): List<String> =
    ids.chunked(SQL_VARIABLE_LIMIT)
        .flatMap { coverCandidatesForGames(it, ownerUserId, limit) }
        .sortedWith(
            compareByDescending<ShowcaseCoverCandidate> { it.installed }
                .thenByDescending { it.isFavorite }
                .thenByDescending { it.rating ?: Float.NEGATIVE_INFINITY }
                .thenBy { it.sortTitle }
        )
        .take(limit)
        .map { it.coverPath }
