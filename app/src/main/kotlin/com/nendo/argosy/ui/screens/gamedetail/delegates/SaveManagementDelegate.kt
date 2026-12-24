package com.nendo.argosy.ui.screens.gamedetail.delegates

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.repository.ForceSyncResult
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.ActiveVersionRepository
import com.nendo.argosy.data.repository.SaveSyncFailure
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionNames
import com.nendo.argosy.ui.common.savechannel.SaveChannelDelegate
import com.nendo.argosy.ui.common.savechannel.SaveTab
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusEvent
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusInfo
import com.nendo.argosy.ui.screens.gamedetail.components.SaveSyncStatus
import com.nendo.argosy.ui.screens.gamedetail.components.mapSaveSyncStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class SaveManagementDelegate @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameRepository: GameRepository,
    private val activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository,
    private val saveSyncDao: SaveSyncDao,
    private val savePathAuthority: com.nendo.argosy.data.emulator.savepath.SavePathAuthority,
    private val emulatorResolver: EmulatorResolver,
    private val builtinSaveBase: BuiltinSaveBase,
    private val saveCacheManager: SaveCacheManager,
    private val saveSyncRepository: SaveSyncRepository,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val getUnifiedSavesUseCase: com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase,
    private val notificationManager: NotificationManager,
    private val retroArchPathResolver: com.nendo.argosy.data.emulator.RetroArchPathResolver,
    private val coreVersionExtractor: com.nendo.argosy.data.emulator.CoreVersionExtractor,
    private val activeVersions: ActiveVersionRepository,
    private val versionNames: VersionNames,
    val saveChannelDelegate: SaveChannelDelegate
) {
    data class ActiveSaveMark(val channelName: String?, val timestamp: Long?)

    suspend fun activeVersionOf(gameId: Long): SaveVersion = activeVersions.of(gameId)

    /**
     * The channel and time of the active version's active save, following the version too.
     */
    fun observeActiveSave(gameId: Long): Flow<ActiveSaveMark> = activeVersions.observe(gameId).flatMapLatest { version ->
        activeSaveRepository.observeActiveRow(version).map { row ->
            ActiveSaveMark(activeSaveRepository.getActiveChannel(version), row?.cachedAt?.toEpochMilli())
        }
    }

    /**
     * The status of the active version's active save, read again each time one of its sync records
     * or the version changes. Nothing at first while the version has no sync record.
     */
    suspend fun observeSaveStatusInfo(gameId: Long, emulatorId: String): Flow<SaveStatusInfo?> =
        activeVersions.observe(gameId).withIndex().flatMapLatest { (index, version) ->
            saveSyncRepository.observeSaveRowsForGame(version).filter { index > 0 || it.isNotEmpty() }.map {
                statusOf(
                    version = version,
                    emulatorId = emulatorId,
                    activeChannel = activeSaveRepository.getActiveChannel(version),
                    activeSaveTimestamp = activeSaveRepository.getActiveRow(version)?.cachedAt?.toEpochMilli(),
                    includeServer = false
                )
            }
        }

    suspend fun loadSaveStatusInfo(
        gameId: Long,
        emulatorId: String,
        activeChannel: String?,
        activeSaveTimestamp: Long?,
        includeServer: Boolean
    ): SaveStatusInfo? = statusOf(activeVersions.of(gameId), emulatorId, activeChannel, activeSaveTimestamp, includeServer)

    private suspend fun statusOf(
        version: SaveVersion,
        emulatorId: String,
        activeChannel: String?,
        activeSaveTimestamp: Long?,
        includeServer: Boolean
    ): SaveStatusInfo {
        val versionName = versionNames.nameOf(version)
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val namedChannel = com.nendo.argosy.data.repository.SaveSyncApiClient
            .namedChannelOrNull(activeChannel)

        val syncEntity = saveSyncDao.getByGameEmulatorAndChannel(
            version.gameId, version.romFileId, emulatorId,
            com.nendo.argosy.data.repository.SaveSyncApiClient.syncKeyOf(namedChannel), ownerUserId
        )

        val newestCached = if (namedChannel != null) {
            saveCacheManager.getMostRecentInChannel(version, namedChannel)
        } else {
            saveCacheManager.getMostRecentSave(version)
        }
        val cacheTimestamp = newestCached?.cachedAt

        val serverTimestamp = if (cacheTimestamp == null && syncEntity == null) {
            getUnifiedSavesUseCase.resolveActive(
                version = version,
                activeChannel = activeChannel,
                activeSaveTimestamp = activeSaveTimestamp,
                includeServer = includeServer
            )?.timestamp
        } else {
            null
        }

        val activeInChannel = activeSaveRepository.getActiveRow(version)?.takeIf {
            com.nendo.argosy.data.repository.SaveSyncApiClient.namedChannelOrNull(it.channelName) == namedChannel
        }
        val effectiveTimestamp = activeSaveTimestamp
            ?: activeInChannel?.cachedAt?.toEpochMilli()
            ?: cacheTimestamp?.toEpochMilli()
            ?: serverTimestamp?.toEpochMilli()

        if (activeSaveTimestamp == null && activeInChannel == null && newestCached != null) {
            activeSaveRepository.activateCache(version, newestCached.id)
        }

        val lastSyncTime = syncEntity?.lastSyncedAt
            ?: syncEntity?.localUpdatedAt
            ?: syncEntity?.serverUpdatedAt
            ?: cacheTimestamp
            ?: serverTimestamp

        return if (syncEntity != null) {
            SaveStatusInfo(
                status = mapSaveSyncStatus(syncEntity.syncStatus),
                channelName = activeChannel,
                activeSaveTimestamp = effectiveTimestamp,
                lastSyncTime = lastSyncTime,
                versionName = versionName
            )
        } else {
            SaveStatusInfo(
                status = when {
                    cacheTimestamp != null -> SaveSyncStatus.LOCAL_ONLY
                    serverTimestamp != null -> SaveSyncStatus.SYNCED
                    else -> SaveSyncStatus.NO_SAVE
                },
                channelName = activeChannel,
                activeSaveTimestamp = effectiveTimestamp,
                lastSyncTime = lastSyncTime,
                versionName = versionName
            )
        }
    }

    fun showSaveCacheDialog(
        scope: CoroutineScope,
        gameId: Long,
        activeChannel: String?,
        onEmulatorNotFound: () -> Unit
    ) {
        scope.launch {
            val game = gameRepository.getById(gameId) ?: return@launch
            val emulatorId = emulatorResolver.getEmulatorIdForGame(gameId, game.platformId, game.platformSlug)
            if (emulatorId == null) {
                onEmulatorNotFound()
                return@launch
            }
            val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(gameId, game.platformId, game.platformSlug)
            val coreName = saveSyncRepository.resolveCoreForGame(gameId)
            val savePath = if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
                builtinSaveBase.forGame(game)
            } else {
                computeEffectiveSavePath(emulatorId, game.platformSlug, emulatorPackage, coreName)
            }
            saveChannelDelegate.show(
                scope = scope,
                gameId = gameId,
                activeChannel = activeChannel,
                savePath = savePath,
                emulatorId = emulatorId,
                emulatorPackage = emulatorPackage,
                currentCoreId = coreVersionExtractor.getCoreIdForEmulator(emulatorId, game)
            )
        }
    }

    private suspend fun computeEffectiveSavePath(
        emulatorId: String,
        platformSlug: String,
        emulatorPackage: String?,
        coreName: String? = null
    ): String? {
        if (com.nendo.argosy.data.emulator.RetroArchPathResolver.isRetroArch(emulatorId)) {
            val resolvedCore = coreName ?: SavePathRegistry.getRetroArchCore(platformSlug)
            val req = com.nendo.argosy.data.emulator.RetroArchPathResolver.Request(
                emulatorId = emulatorId,
                coreName = resolvedCore,
                romPath = null,
            )
            return when (val display = retroArchPathResolver.displaySavePath(req)) {
                is com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.ContentDirectory ->
                    context.getString(R.string.gamedetail_per_game_save_path_content_dir)
                is com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.Resolved -> display.path
                com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.Unknown -> null
            }
        }
        return savePathAuthority.resolve(
            com.nendo.argosy.data.emulator.savepath.SavePathRequest(
                platformSlug = platformSlug,
                emulatorId = emulatorId,
                emulatorPackage = emulatorPackage
            )
        ).basePath
    }

    fun confirmSaveCacheSelection(
        scope: CoroutineScope,
        gameId: Long,
        platformId: Long,
        platformSlug: String,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit
    ) {
        scope.launch {
            val emulatorId = emulatorResolver.getEmulatorIdForGame(gameId, platformId, platformSlug)
            if (emulatorId == null) {
                notificationManager.showError(
                    NotificationText.Res(R.string.gamedetail_notice_no_emulator_for_selection)
                )
                return@launch
            }
            saveChannelDelegate.confirmSelection(
                scope = scope,
                emulatorId = emulatorId,
                onSaveStatusChanged = onSaveStatusChanged,
                onRestored = { }
            )
        }
    }

    fun restoreSave(
        scope: CoroutineScope,
        gameId: Long,
        platformId: Long,
        platformSlug: String,
        syncToServer: Boolean,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit
    ) {
        scope.launch {
            val emulatorId = emulatorResolver.getEmulatorIdForGame(gameId, platformId, platformSlug)
            if (emulatorId == null) {
                notificationManager.showError(
                    NotificationText.Res(R.string.gamedetail_notice_no_emulator_for_restore)
                )
                return@launch
            }

            saveChannelDelegate.restoreSave(
                scope = scope,
                emulatorId = emulatorId,
                syncToServer = syncToServer,
                onSaveStatusChanged = onSaveStatusChanged
            )
        }
    }

    fun syncCurrentChannel(
        scope: CoroutineScope,
        gameId: Long,
        platformId: Long,
        platformSlug: String,
        channelName: String?,
        onLoadingChange: (Boolean) -> Unit,
        onSyncStatusChanged: (SaveStatusEvent) -> Unit
    ) {
        scope.launch {
            onLoadingChange(true)
            try {
                val emulatorId = emulatorResolver.getEmulatorIdForGame(gameId, platformId, platformSlug)
                if (emulatorId == null) {
                    notificationManager.showError(
                        NotificationText.Res(R.string.gamedetail_notice_no_emulator_for_sync)
                    )
                    return@launch
                }
                val version = activeVersions.of(gameId)
                when (val result = saveSyncRepository.forceSyncChannel(version, emulatorId, channelName)) {
                    ForceSyncResult.AlreadyInSync -> notificationManager.showSuccess(
                        NotificationText.Res(R.string.gamedetail_notice_saves_up_to_date)
                    )
                    is ForceSyncResult.Uploaded -> {
                        notificationManager.showSuccess(
                            NotificationText.Res(R.string.gamedetail_notice_save_uploaded)
                        )
                        onSyncStatusChanged(SaveStatusEvent(channelName = channelName, timestamp = null))
                    }
                    is ForceSyncResult.Downloaded -> {
                        notificationManager.showSuccess(
                            NotificationText.Res(R.string.gamedetail_notice_save_downloaded)
                        )
                        onSyncStatusChanged(SaveStatusEvent(channelName = channelName, timestamp = null))
                    }
                    ForceSyncResult.SkippedByUser -> notificationManager.showSuccess(
                        NotificationText.Res(R.string.gamedetail_notice_sync_skipped)
                    )
                    is ForceSyncResult.Error -> notificationManager.showError(
                        when (result.reason) {
                            SaveSyncFailure.NO_MATCHING_FILE -> NotificationText.Res(R.string.save_versions_sync_not_matched)
                            SaveSyncFailure.SERVER_UNREACHABLE -> NotificationText.Res(R.string.save_versions_sync_unreachable)
                            null -> NotificationText.Raw(result.message)
                        }
                    )
                }
            } finally {
                onLoadingChange(false)
            }
        }
    }

    fun confirmMigrateChannel(
        scope: CoroutineScope,
        gameId: Long,
        platformId: Long,
        platformSlug: String,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit
    ) {
        scope.launch {
            val emulatorId = emulatorResolver.getEmulatorIdForGame(
                gameId, platformId, platformSlug
            ) ?: "unknown"
            saveChannelDelegate.confirmMigrateChannel(
                scope = scope,
                emulatorId = emulatorId,
                onSaveStatusChanged = onSaveStatusChanged,
                onRestored = { }
            )
        }
    }
}
