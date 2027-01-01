package com.nendo.argosy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import com.nendo.argosy.util.SearchNormalizer
import java.time.Instant

@Entity(
    tableName = "games",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("platformId"),
        Index("title"),
        Index("lastPlayed"),
        Index("source"),
        Index(value = ["rommId"], unique = true),
        Index(value = ["steamAppId"], unique = true),
        Index(value = ["packageName"], unique = true),
        Index("regions"),
        Index("gameModes"),
        Index("franchises"),
        Index("genres"),
        Index("collections"),
        Index("siblingGroupKey"),
        Index("changeSeq"),
        Index(value = ["igdbId", "platformSlug"])
    ]
)
data class GameEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val platformId: Long,
    val platformSlug: String = "",
    val title: String,
    val sortTitle: String,
    val searchTitle: String = SearchNormalizer.normalize(title),

    val localPath: String?,
    @ColumnInfo(defaultValue = "ADOPTED")
    val fileOrigin: FileOrigin = FileOrigin.ADOPTED,
    val rommId: Long?,
    val rommFileName: String? = null,
    val igdbId: Long?,
    val raId: Long? = null,
    val steamAppId: Long? = null,
    val steamLauncher: String? = null,
    val steamInstallDir: String? = null,
    val packageName: String? = null,
    val launcherSetManually: Boolean = false,
    val source: GameSource,

    val developer: String? = null,
    val publisher: String? = null,
    val releaseYear: Int? = null,
    val genre: String? = null,
    val description: String? = null,
    val players: String? = null,
    val rating: Float? = null,

    val regions: String? = null,
    val languages: String? = null,
    val gameModes: String? = null,
    val franchises: String? = null,
    val genres: String? = null,
    val collections: String? = null,
    val alternativeNames: String? = null,
    val ageRatings: String? = null,

    val mobyId: Long? = null,
    val sgdbId: Long? = null,
    val ssId: Long? = null,
    val launchboxId: Long? = null,
    val hasheousId: Long? = null,
    val tgdbId: Long? = null,
    val hltbId: Long? = null,
    val timeToBeatMainSec: Int? = null,
    val timeToBeatExtraSec: Int? = null,
    val timeToBeatCompletionistSec: Int? = null,
    val flashpointId: String? = null,
    val gamelistId: String? = null,
    val libretroId: String? = null,

    val crcHash: String? = null,
    val md5Hash: String? = null,
    val sha1Hash: String? = null,
    val raHash: String? = null,

    val hasManual: Boolean = false,
    val manualPath: String? = null,
    val remoteHasSoundtrack: Boolean = false,
    val isIdentified: Boolean = true,

    val userRating: Int = 0,
    val userDifficulty: Int = 0,
    val completion: Int = 0,
    val status: String? = null,
    val backlogged: Boolean = false,
    val nowPlaying: Boolean = false,

    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val playTimeMinutes: Int = 0,
    val lastPlayed: Instant? = null,
    val addedAt: Instant = Instant.now(),

    val isMultiDisc: Boolean = false,
    val lastPlayedDiscId: Long? = null,
    val m3uPath: String? = null,
    val activeVariantFileId: Long? = null,
    val lastPlayedFileId: Long? = null,

    val achievementCount: Int = 0,
    val earnedAchievementCount: Int = 0,

    val titleId: String? = null,
    val titleIdLocked: Boolean = false,
    val saveTarget: String? = null,
    val saveTargetLayout: String? = null,
    val hasFileOnDisk: Boolean = true,
    val storeEnrichStatus: Int = 0,
    val titleIdCandidates: String? = null,
    val saveId: String? = null,
    val saveFeatures: Int? = null,
    val youtubeVideoId: String? = null,
    val videoNormalizedPath: String? = null,

    val cheatsFetched: Boolean = false,
    val cheatsFetchedAt: Long? = null,
    val cheatsSelectedRegion: String? = null,
    val cheatsSelectedVersion: String? = null,

    val achievementsFetchedAt: Long? = null,

    val romHash: String? = null,

    val verifiedRaId: Long? = null,
    val raIdVerified: Boolean = false,

    val fileSizeBytes: Long? = null,

    val perGameSettingsEnabled: Boolean = false,
    val perGameControlsEnabled: Boolean = false,

    val syncDirty: Boolean = false,

    val siblingGroupKey: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isHackVariant: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isTranslationVariant: Boolean = false,
    @ColumnInfo(defaultValue = "1")
    val isGroupVisible: Boolean = true,
    @ColumnInfo(defaultValue = "0")
    val changeSeq: Long = 0,
    /**
     * Set while the game's title has a `.nup` build for its platform's native app (Peanuts Native
     * on Switch, Banana Native on Switch 2) and that app is the game's resolved emulator.
     */
    @ColumnInfo(defaultValue = "0")
    val playableInPeanuts: Boolean = false,
    val metadataState: LocalMetadataState? = null,
    /**
     * The RomM file ID of the file at [localPath], or 0 while it is not known.
     */
    @ColumnInfo(defaultValue = "0")
    val mainRomFileId: Long = 0
) {
    val effectiveRaId: Long? get() = if (raIdVerified) verifiedRaId else (verifiedRaId ?: raId)

    val isExternallyManaged: Boolean
        get() = steamLauncher != null && steamLauncher != LAUNCHER_UNSPECIFIED

    val isDownloaded: Boolean
        get() = localPath != null || isExternallyManaged

    /**
     * Whether an emulator on this device can run the game, from its ROM file or from a native
     * build that outlived it. Save sync covers these games.
     */
    val runsOnThisDevice: Boolean
        get() = localPath != null || playableInPeanuts

    val isRemovedFromRomm: Boolean
        get() = isServerRemovedRomm(source, rommId)

    /**
     * A game whose saves, states and history travel to a RomM server. Everything else is local
     * history that belongs to the device. [SERVER_BACKED_SQL] is the same predicate for queries.
     */
    val isServerBacked: Boolean
        get() = rommId != null

    val isUserSuppliedRom: Boolean
        get() = localPath != null && fileOrigin == FileOrigin.ADOPTED

    /**
     * Whether an outgoing account's teardown leaves this game's saves and states on disk:
     * always for a game no server backs, and for a user-supplied rom when no account remains.
     */
    fun keepsSavesOnTeardown(leavingRomM: Boolean): Boolean =
        !isServerBacked || (leavingRomM && isUserSuppliedRom)

    companion object {
        const val STORE_NOT_ATTEMPTED = 0
        const val STORE_SUCCESS = 1
        const val STORE_FAILED = 2

        /**
         * Sentinel for manually-added Steam games where the user did not specify a
         * launcher at add time. Preserved for legacy rows; new AddManual flows are
         * per-launcher and write the actual package name.
         */
        const val LAUNCHER_UNSPECIFIED = "native"
    }
}

/**
 * What a game is called and the series and platform it belongs to. [franchises] has commas between
 * the series.
 */
data class GameNames(val id: Long, val title: String, val franchises: String?, val platformSlug: String)

/**
 * [isHidden] is not a column on `games`. Every projection computes it as the existence of a
 * `user_roms_hidden` row for the owner the query was run for, so it means "hidden for that
 * account" and nothing more. [hasOtherVersion] is computed too, true while the main file is not on
 * the device and another version is.
 */
data class GameListItem(
    val id: Long,
    val platformId: Long,
    val platformSlug: String,
    val title: String,
    val sortTitle: String,
    val localPath: String?,
    val source: GameSource,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val isMultiDisc: Boolean,
    val rommId: Long?,
    val steamAppId: Long?,
    val packageName: String?,
    val steamLauncher: String?,
    val playCount: Int,
    val playTimeMinutes: Int,
    val lastPlayed: Instant?,
    val genre: String?,
    val players: String?,
    val rating: Float?,
    val userRating: Int,
    val userDifficulty: Int,
    val releaseYear: Int?,
    val addedAt: Instant,
    val achievementCount: Int,
    val earnedAchievementCount: Int,
    val completion: Int,
    val status: String?,
    val developer: String?,
    val igdbId: Long?,
    val timeToBeatMainSec: Int?,
    val playableInPeanuts: Boolean = false,
    val hasOtherVersion: Boolean = false
) {
    val isExternallyManaged: Boolean
        get() = steamLauncher != null && steamLauncher != GameEntity.LAUNCHER_UNSPECIFIED

    val isDownloaded: Boolean
        get() = localPath != null || isExternallyManaged

    val isRemovedFromRomm: Boolean
        get() = isServerRemovedRomm(source, rommId)
}

fun GameEntity.toListItem(isHidden: Boolean): GameListItem = GameListItem(
    id = id,
    platformId = platformId,
    platformSlug = platformSlug,
    title = title,
    sortTitle = sortTitle,
    localPath = localPath,
    source = source,
    isFavorite = isFavorite,
    isHidden = isHidden,
    isMultiDisc = isMultiDisc,
    rommId = rommId,
    steamAppId = steamAppId,
    packageName = packageName,
    steamLauncher = steamLauncher,
    playCount = playCount,
    playTimeMinutes = playTimeMinutes,
    lastPlayed = lastPlayed,
    genre = genre,
    players = players,
    rating = rating,
    userRating = userRating,
    userDifficulty = userDifficulty,
    releaseYear = releaseYear,
    addedAt = addedAt,
    achievementCount = achievementCount,
    earnedAchievementCount = earnedAchievementCount,
    completion = completion,
    status = status,
    developer = developer,
    igdbId = igdbId,
    timeToBeatMainSec = timeToBeatMainSec,
    playableInPeanuts = playableInPeanuts
)

/**
 * [GameEntity.isServerBacked] as a predicate on the `games` table.
 */
const val SERVER_BACKED_SQL = "rommId IS NOT NULL"

const val SERVER_BACKED_GAME_IDS_SQL = "SELECT id FROM games WHERE $SERVER_BACKED_SQL"

const val LOCAL_GAME_IDS_SQL = "SELECT id FROM games WHERE NOT ($SERVER_BACKED_SQL)"

/**
 * [GameEntity.mainRomFileId] of the game a query names `:gameId`, or 0 when that game is gone.
 */
const val MAIN_ROM_FILE_ID_SQL = "IFNULL((SELECT mainRomFileId FROM games WHERE id = :gameId), 0)"

/**
 * The file a query names `:gameId` and `:romFileId`, where 0 is the game's main file under whatever
 * ID it has when the query runs.
 */
const val ROM_FILE_ID_SQL = "(CASE :romFileId WHEN 0 THEN $MAIN_ROM_FILE_ID_SQL ELSE :romFileId END)"

/**
 * The rows of a save or state table that belong to the version `:gameId` and `:romFileId` name.
 */
const val OF_VERSION_SQL = "gameId = :gameId AND romFileId = $ROM_FILE_ID_SQL"

fun isServerRemovedRomm(source: GameSource, rommId: Long?): Boolean =
    (source == GameSource.ROMM_REMOTE || source == GameSource.ROMM_SYNCED) &&
        rommId != null && rommId < 0

data class GameCategoryInfo(
    val id: Long,
    val genre: String?,
    val gameModes: String?
)

data class GameRegionInfo(
    val id: Long,
    val regions: String?
)

data class GameSiblingRow(
    val id: Long,
    val siblingGroupKey: String,
    val isHackVariant: Boolean,
    val isTranslationVariant: Boolean,
    val rommFileName: String?,
    val regions: String?,
    val localPath: String?,
    val isGroupVisible: Boolean
)

data class GameGroupMemberRow(
    val id: Long,
    val title: String,
    val rommFileName: String?,
    val regions: String?,
    val localPath: String?,
    val isHackVariant: Boolean,
    val isTranslationVariant: Boolean,
    val isGroupVisible: Boolean
)
