package com.nendo.argosy.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import com.nendo.argosy.util.Logger
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nendo.argosy.data.emulator.definitions.CustomEmulatorRepository
import com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.domain.usecase.save.CheckNewSavesUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class SaveSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val checkNewSavesUseCase: CheckNewSavesUseCase,
    private val syncCoordinator: SyncCoordinator,
    private val romMRepository: RomMRepository,
    private val accountSwitchMarkerStore: AccountSwitchMarkerStore,
    private val customEmulatorRepository: CustomEmulatorRepository
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "SaveSyncWorker"
        private const val WORK_NAME = "save_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SaveSyncWorker>(
                6, TimeUnit.HOURS,
                1, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )

            Logger.info(TAG, "[SaveSync] WORKER | Scheduled periodic sync | interval=6h")
        }

        fun runNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SaveSyncWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueue(request)
            Logger.info(TAG, "[SaveSync] WORKER | Manual sync triggered")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }

    override suspend fun doWork(): Result {
        if (accountSwitchMarkerStore.isSwitching()) {
            Logger.info(TAG, "[SaveSync] WORKER | Account switch in progress, deferring sync")
            return Result.retry()
        }

        val isConnected = romMRepository.connectionState.value is ConnectionState.Connected
        if (!isConnected) {
            Logger.info(TAG, "[SaveSync] WORKER | RomM not connected, skipping sync")
            return Result.success()
        }

        customEmulatorRepository.awaitFirstLoad()
        Logger.info(TAG, "[SaveSync] WORKER | Starting background sync")

        return try {
            val negotiates = (romMRepository.connectionState.value as? ConnectionState.Connected)
                ?.capabilities?.supportsSyncNegotiate == true
            if (negotiates) {
                val summary = syncCoordinator.reconcileAll()
                if (!summary.serverAnswered) {
                    Logger.warn(TAG, "[SaveSync] WORKER | Server did not answer negotiate, retrying later")
                    return Result.retry()
                }
                Logger.info(TAG, "[SaveSync] WORKER | Reconcile complete | games=${summary.planGames}, handled=${summary.planApplied}, conflicts=${summary.planConflicts}")
                return Result.success()
            }
            val checkResult = checkNewSavesUseCase()
            Logger.info(TAG, "[SaveSync] WORKER | Check complete | newSaves=${checkResult.newSavesCount}, platformsChecked=${checkResult.platformsChecked}")

            when (val result = syncCoordinator.processQueue()) {
                is SyncCoordinator.ProcessResult.NotConnected -> {
                    Logger.info(TAG, "[SaveSync] WORKER | Sync skipped - not connected")
                }
                is SyncCoordinator.ProcessResult.Completed -> {
                    Logger.info(TAG, "[SaveSync] WORKER | Sync complete | processed=${result.processed}, failed=${result.failed}")
                }
            }

            Result.success()
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] WORKER | Sync failed, will retry", e)
            Result.retry()
        }
    }
}
