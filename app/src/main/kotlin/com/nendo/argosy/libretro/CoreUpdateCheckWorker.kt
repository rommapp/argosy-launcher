package com.nendo.argosy.libretro

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nendo.argosy.util.Logger
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val TAG = "CoreUpdateCheck"

@HiltWorker
class CoreUpdateCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val updateCheck: CoreUpdateCheck
) : CoroutineWorker(context, params) {

    companion object {
        private const val WORK_NAME = "core_update_check"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()

            val request = PeriodicWorkRequestBuilder<CoreUpdateCheckWorker>(
                1, TimeUnit.DAYS,
                2, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )

            Logger.info(TAG, "Scheduled periodic core update check | interval=1d | network=unmetered")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Logger.info(TAG, "Starting core update check")

        try {
            val result = updateCheck.checkAll()
            Logger.info(TAG, "Core update check complete | $result")
            Result.success()
        } catch (e: Exception) {
            Logger.error(TAG, "Core update check failed", e)
            Result.retry()
        }
    }

}
