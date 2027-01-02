package com.nendo.argosy.data.download

import android.content.Context
import android.os.StatFs
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.StorageCategory
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject

private const val THROTTLE_STEP_MS = 100

/**
 * What audiobook downloads need from the rest of the app's downloads.
 */
interface AudiobookDownloadHost {
    suspend fun hasFreeSlot(): Boolean

    fun onSlotFreed()

    fun onStarted()

    fun onFilesChanged()

    /**
     * Waits for as long as the device is too hot to download.
     */
    suspend fun awaitCool()

    suspend fun slowDown()

    fun freeBytes(folder: File): Long

    /**
     * Whether the storage [folder] is on is connected, with the folder itself there or not.
     */
    fun isConnected(folder: File): Boolean

    fun onDisconnected()

    fun onBooksStayed(count: Int)
}

class AppAudiobookDownloadHost @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloads: Lazy<DownloadManager>,
    private val thermal: Lazy<DownloadThermalManager>,
    private val storage: Lazy<StorageAttributionRepository>,
    private val notifications: NotificationManager
) : AudiobookDownloadHost {

    override suspend fun hasFreeSlot(): Boolean = downloads.get().hasFreeDownloadSlot()

    override fun onSlotFreed() = downloads.get().onExternalSlotFreed()

    override fun onStarted() = DownloadForegroundService.start(context)

    override fun onFilesChanged() = storage.get().markDirty(StorageCategory.AUDIOBOOKS)

    override suspend fun awaitCool() {
        thermal.get().thermalStatus.first { it.state != ThermalState.PAUSED }
    }

    override suspend fun slowDown() {
        val multiplier = thermal.get().thermalStatus.value.throttleMultiplier
        if (multiplier in 0.01f..0.99f) delay((((1f / multiplier) - 1) * THROTTLE_STEP_MS).toLong())
    }

    override fun freeBytes(folder: File): Long = runCatching { StatFs(folder.absolutePath).availableBytes }.getOrDefault(0L)

    override fun isConnected(folder: File): Boolean {
        storage.get().refreshVolumes()
        return storage.get().isPathAvailable(folder.absolutePath)
    }

    override fun onDisconnected() = notifications.showError(
        NotificationText.Res(R.string.audiobook_download_disconnected)
    )

    override fun onBooksStayed(count: Int) = notifications.showError(
        NotificationText.Plural(R.plurals.audiobook_download_stayed, count, listOf(count))
    )
}
