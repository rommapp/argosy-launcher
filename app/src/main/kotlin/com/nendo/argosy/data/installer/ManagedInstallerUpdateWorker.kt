package com.nendo.argosy.data.installer

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nendo.argosy.data.emulator.EmulatorUpdateManager
import com.nendo.argosy.util.Logger
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

private const val TAG = "InstallerUpdateCheck"

@HiltWorker
class ManagedInstallerUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val manager: ManagedInstallerManager,
    private val emulatorUpdateManager: EmulatorUpdateManager
) : CoroutineWorker(context, params) {

    companion object {
        private const val WORK_NAME = "managed_installer_update_check"
        internal const val INTERVAL_HOURS = 24L
        internal const val FLEX_HOURS = 4L

        internal fun buildRequest(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<ManagedInstallerUpdateWorker>(
                INTERVAL_HOURS, TimeUnit.HOURS,
                FLEX_HOURS, TimeUnit.HOURS
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                buildRequest()
            )
        }
    }

    override suspend fun doWork(): Result {
        try {
            manager.refreshInstalledInBackground()
        } catch (e: Exception) {
            Logger.error(TAG, "Installer update check failed", e)
        }
        emulatorUpdateManager.checkIfNeeded()
        return Result.success()
    }
}
