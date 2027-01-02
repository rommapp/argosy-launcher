package com.nendo.argosy.di

import android.content.Context
import androidx.room.Room
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.DatabaseCallbacks
import com.nendo.argosy.data.local.migrations.MigrationRegistry
import com.nendo.argosy.data.local.dao.AchievementDao
import com.nendo.argosy.data.local.dao.AppCategoryDao
import com.nendo.argosy.data.local.dao.AudioLoudnessDao
import com.nendo.argosy.data.local.dao.BgmPlaylistDao
import com.nendo.argosy.data.local.dao.CheatDao
import com.nendo.argosy.data.local.dao.CollectionDao
import com.nendo.argosy.data.local.dao.CoreOptionOverrideDao
import com.nendo.argosy.data.local.dao.GameCoreOptionOverrideDao
import com.nendo.argosy.data.local.dao.GameControllerMappingDao
import com.nendo.argosy.data.local.dao.ControllerMappingDao
import com.nendo.argosy.data.local.dao.ControllerOrderDao
import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.data.local.dao.CoreVersionHistoryDao
import com.nendo.argosy.data.local.dao.HotkeyDao
import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.dao.EmulatorUpdateDao
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.GameScreenshotDao
import com.nendo.argosy.data.local.dao.MediaCreditDao
import com.nendo.argosy.data.local.dao.MediaDownloadQueueDao
import com.nendo.argosy.data.local.dao.MediaItemDao
import com.nendo.argosy.data.local.dao.MediaLibraryDao
import com.nendo.argosy.data.local.dao.MediaSourceDao
import com.nendo.argosy.data.local.dao.MediaStreamDao
import com.nendo.argosy.data.local.dao.MediaUserDataDao
import com.nendo.argosy.data.local.dao.OrphanedFileDao
import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.PendingSocialSyncDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.PinnedCollectionDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveChannelDao
import com.nendo.argosy.data.local.dao.RomMAccountDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SocialGameCacheDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.dao.StateTombstoneDao
import com.nendo.argosy.data.local.dao.CachedLicenseDao
import com.nendo.argosy.data.local.dao.QuayPassDailyStatsDao
import com.nendo.argosy.data.local.dao.QuayPassEncounterDao
import com.nendo.argosy.data.local.dao.QuayPassPendingReportDao
import com.nendo.argosy.data.local.dao.SteamAccountDao
import com.nendo.argosy.data.local.dao.SteamLicenseDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ALauncherDatabase {
        return Room.databaseBuilder(
            context,
            ALauncherDatabase::class.java,
            "alauncher.db"
        )
            .addMigrations(*MigrationRegistry.ARRAY)
            .addCallback(DatabaseCallbacks)
            .enableMultiInstanceInvalidation()
            .build()
    }

    @Provides
    fun providePlatformDao(database: ALauncherDatabase): PlatformDao = database.platformDao()

    @Provides
    fun provideGameDao(database: ALauncherDatabase): GameDao = database.gameDao()

    @Provides
    fun provideGameArtDao(database: ALauncherDatabase): GameArtDao = database.gameArtDao()

    @Provides
    fun provideGameChangeDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.GameChangeDao =
        database.gameChangeDao()

    @Provides
    fun provideGameScreenshotDao(database: ALauncherDatabase): GameScreenshotDao = database.gameScreenshotDao()

    @Provides
    fun provideSigilSyncStateDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.SigilSyncStateDao =
        database.sigilSyncStateDao()

    @Provides
    fun provideSnapshotChannelDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.SnapshotChannelDao =
        database.snapshotChannelDao()

    @Provides
    fun provideSaveVersionDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.SaveVersionDao =
        database.saveVersionDao()

    @Provides
    fun provideGameDiscDao(database: ALauncherDatabase): GameDiscDao = database.gameDiscDao()

    @Provides
    fun provideEmulatorConfigDao(database: ALauncherDatabase): EmulatorConfigDao =
        database.emulatorConfigDao()

    @Provides
    fun provideEmulatorIdRekeyDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.EmulatorIdRekeyDao =
        database.emulatorIdRekeyDao()

    @Provides
    fun provideDownloadQueueDao(database: ALauncherDatabase): DownloadQueueDao =
        database.downloadQueueDao()

    @Provides
    fun provideSaveSyncDao(database: ALauncherDatabase): SaveSyncDao =
        database.saveSyncDao()

    @Provides
    fun providePendingSyncQueueDao(database: ALauncherDatabase): PendingSyncQueueDao =
        database.pendingSyncQueueDao()

    @Provides
    fun provideEmulatorSaveConfigDao(database: ALauncherDatabase): EmulatorSaveConfigDao =
        database.emulatorSaveConfigDao()

    @Provides
    fun provideEmulatorLaunchArgsDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.EmulatorLaunchArgsDao =
        database.emulatorLaunchArgsDao()

    @Provides
    fun provideAchievementDao(database: ALauncherDatabase): AchievementDao =
        database.achievementDao()

    @Provides
    fun provideSteamAchievementDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.SteamAchievementDao =
        database.steamAchievementDao()

    @Provides
    fun provideRAPatchCacheDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.RAPatchCacheDao =
        database.raPatchCacheDao()

    @Provides
    fun providePlayRecordDeletionDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.PlayRecordDeletionDao =
        database.playRecordDeletionDao()

    @Provides
    fun provideSaveCacheDao(database: ALauncherDatabase): SaveCacheDao =
        database.saveCacheDao()

    @Provides
    fun provideSaveChannelDao(database: ALauncherDatabase): SaveChannelDao =
        database.saveChannelDao()

    @Provides
    fun provideRomMAccountDao(database: ALauncherDatabase): RomMAccountDao =
        database.rommAccountDao()

    @Provides
    fun provideSaveOwnershipDao(database: ALauncherDatabase): SaveOwnershipDao =
        database.saveOwnershipDao()

    @Provides
    fun provideGameUserOverlayDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.GameUserOverlayDao =
        database.gameUserOverlayDao()

    @Provides
    fun provideUserRomsHiddenDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.UserRomsHiddenDao =
        database.userRomsHiddenDao()

    @Provides
    fun provideGameGroupPickDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.GameGroupPickDao =
        database.gameGroupPickDao()

    @Provides
    fun provideCollectionMembershipDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.CollectionMembershipDao =
        database.collectionMembershipDao()

    @Provides
    fun provideStateCacheDao(database: ALauncherDatabase): StateCacheDao =
        database.stateCacheDao()

    @Provides
    fun provideStateOwnershipDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.StateOwnershipDao =
        database.stateOwnershipDao()

    @Provides
    fun provideStateTombstoneDao(database: ALauncherDatabase): StateTombstoneDao =
        database.stateTombstoneDao()

    @Provides
    fun provideOrphanedFileDao(database: ALauncherDatabase): OrphanedFileDao =
        database.orphanedFileDao()

    @Provides
    fun provideAppCategoryDao(database: ALauncherDatabase): AppCategoryDao =
        database.appCategoryDao()

    @Provides
    fun provideFirmwareDao(database: ALauncherDatabase): FirmwareDao =
        database.firmwareDao()

    @Provides
    fun provideCollectionDao(database: ALauncherDatabase): CollectionDao =
        database.collectionDao()

    @Provides
    fun providePinnedCollectionDao(database: ALauncherDatabase): PinnedCollectionDao =
        database.pinnedCollectionDao()

    @Provides
    fun provideHomeTileDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.HomeTileDao = database.homeTileDao()

    @Provides
    fun provideHomeGridPageDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.HomeGridPageDao = database.homeGridPageDao()

    @Provides
    fun provideGameFileDao(database: ALauncherDatabase): GameFileDao =
        database.gameFileDao()

    @Provides
    fun provideCoreVersionDao(database: ALauncherDatabase): CoreVersionDao =
        database.coreVersionDao()

    @Provides
    fun provideCoreVersionHistoryDao(database: ALauncherDatabase): CoreVersionHistoryDao =
        database.coreVersionHistoryDao()

    @Provides
    fun provideControllerOrderDao(database: ALauncherDatabase): ControllerOrderDao =
        database.controllerOrderDao()

    @Provides
    fun provideControllerMappingDao(database: ALauncherDatabase): ControllerMappingDao =
        database.controllerMappingDao()

    @Provides
    fun provideHotkeyDao(database: ALauncherDatabase): HotkeyDao =
        database.hotkeyDao()

    @Provides
    fun provideCheatDao(database: ALauncherDatabase): CheatDao =
        database.cheatDao()

    @Provides
    fun providePlatformLibretroSettingsDao(database: ALauncherDatabase): PlatformLibretroSettingsDao =
        database.platformLibretroSettingsDao()

    @Provides
    fun provideEmulatorUpdateDao(database: ALauncherDatabase): EmulatorUpdateDao =
        database.emulatorUpdateDao()

    @Provides
    fun providePlaySessionDao(database: ALauncherDatabase): PlaySessionDao =
        database.playSessionDao()

    @Provides
    fun providePendingSocialSyncDao(database: ALauncherDatabase): PendingSocialSyncDao =
        database.pendingSocialSyncDao()

    @Provides
    fun providePendingConflictDao(database: ALauncherDatabase): PendingConflictDao =
        database.pendingConflictDao()

    @Provides
    fun provideTouchLayoutOverrideDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.TouchLayoutOverrideDao =
        database.touchLayoutOverrideDao()

    @Provides
    fun provideSpeedrunDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.SpeedrunDao =
        database.speedrunDao()

    @Provides
    fun provideSocialGameCacheDao(database: ALauncherDatabase): SocialGameCacheDao =
        database.socialGameCacheDao()

    @Provides
    fun provideCoreOptionOverrideDao(database: ALauncherDatabase): CoreOptionOverrideDao =
        database.coreOptionOverrideDao()

    @Provides
    fun provideGameCoreOptionOverrideDao(database: ALauncherDatabase): GameCoreOptionOverrideDao =
        database.gameCoreOptionOverrideDao()

    @Provides
    fun provideGameControllerMappingDao(database: ALauncherDatabase): GameControllerMappingDao =
        database.gameControllerMappingDao()

    @Provides
    fun provideSteamAccountDao(database: ALauncherDatabase): SteamAccountDao =
        database.steamAccountDao()

    @Provides
    fun provideSteamLicenseDao(database: ALauncherDatabase): SteamLicenseDao =
        database.steamLicenseDao()

    @Provides
    fun provideCachedLicenseDao(database: ALauncherDatabase): CachedLicenseDao =
        database.cachedLicenseDao()

    @Provides
    fun provideBgmPlaylistDao(database: ALauncherDatabase): BgmPlaylistDao =
        database.bgmPlaylistDao()

    @Provides
    fun provideAudioLoudnessDao(database: ALauncherDatabase): AudioLoudnessDao =
        database.audioLoudnessDao()

    @Provides
    fun provideQuayPassEncounterDao(database: ALauncherDatabase): QuayPassEncounterDao =
        database.quayPassEncounterDao()

    @Provides
    fun provideQuayPassDailyStatsDao(database: ALauncherDatabase): QuayPassDailyStatsDao =
        database.quayPassDailyStatsDao()

    @Provides
    fun provideQuayPassPendingReportDao(database: ALauncherDatabase): QuayPassPendingReportDao =
        database.quayPassPendingReportDao()

    @Provides
    fun provideMediaLibraryDao(database: ALauncherDatabase): MediaLibraryDao =
        database.mediaLibraryDao()

    @Provides
    fun provideMediaItemDao(database: ALauncherDatabase): MediaItemDao =
        database.mediaItemDao()

    @Provides
    fun provideMediaCreditDao(database: ALauncherDatabase): MediaCreditDao =
        database.mediaCreditDao()

    @Provides
    fun provideManagedInstallerDao(
        database: ALauncherDatabase
    ): com.nendo.argosy.data.local.dao.ManagedInstallerDao = database.managedInstallerDao()

    @Provides
    fun provideMediaStreamDao(database: ALauncherDatabase): MediaStreamDao =
        database.mediaStreamDao()

    @Provides
    fun provideMediaSourceDao(database: ALauncherDatabase): MediaSourceDao =
        database.mediaSourceDao()

    @Provides
    fun provideMediaUserDataDao(database: ALauncherDatabase): MediaUserDataDao =
        database.mediaUserDataDao()

    @Provides
    fun provideMediaDownloadQueueDao(database: ALauncherDatabase): MediaDownloadQueueDao =
        database.mediaDownloadQueueDao()

    @Provides
    fun provideRommMusicIndexDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.RommMusicIndexDao =
        database.rommMusicIndexDao()

    @Provides
    fun provideMusicListenDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.MusicListenDao =
        database.musicListenDao()

    @Provides
    fun provideMusicGameContextDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.MusicGameContextDao =
        database.musicGameContextDao()

    @Provides
    fun provideMusicStatsDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.MusicStatsDao =
        database.musicStatsDao()

    @Provides
    fun provideMusicPlaylistOrderDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.MusicPlaylistOrderDao =
        database.musicPlaylistOrderDao()

    @Provides
    fun provideRommSteamGameDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.RommSteamGameDao =
        database.rommSteamGameDao()

    @Provides
    fun providePerformanceProfileDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.PerformanceProfileDao =
        database.performanceProfileDao()

    @Provides
    fun provideGameOverlayLayoutDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.GameOverlayLayoutDao =
        database.gameOverlayLayoutDao()

    @Provides
    fun provideAudiobookServerDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.AudiobookServerDao =
        database.audiobookServerDao()

    @Provides
    fun provideAudiobookDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.AudiobookDao =
        database.audiobookDao()

    @Provides
    fun provideAudiobookProgressDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.AudiobookProgressDao =
        database.audiobookProgressDao()

    @Provides
    fun provideAudiobookDownloadDao(database: ALauncherDatabase): com.nendo.argosy.data.local.dao.AudiobookDownloadDao =
        database.audiobookDownloadDao()
}
