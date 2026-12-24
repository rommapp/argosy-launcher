package com.nendo.argosy.hardware

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The game screen at the moment a save was written, kept per version until it goes up with that save.
 * A built-in game hands over its own frame. An external emulator's window is captured on its own
 * through the root shell, and has no picture without root.
 */
@Singleton
class SaveScreenshotCapture @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }
    private val captureLock = Mutex()

    fun fileFor(version: SaveVersion): File = File(dir, "${version.storageName}$EXTENSION")

    /**
     * The screenshot taken for [version]'s save, when one was captured within [maxAgeMs].
     */
    fun recentFor(version: SaveVersion, maxAgeMs: Long = MAX_AGE_MS): File? =
        fileFor(version).takeIf {
            it.isFile && it.length() > 0 && System.currentTimeMillis() - it.lastModified() <= maxAgeMs
        }

    /**
     * Stores a picture of [emulatorPackage]'s window for [version]'s save, preferring its window on
     * [displayId]. False without root or when the emulator is not on screen.
     */
    suspend fun capture(version: SaveVersion, emulatorPackage: String, displayId: Int): Boolean = withContext(Dispatchers.IO) {
        captureLock.withLock {
            val bitmap = windowCapture(emulatorPackage, displayId)
            if (bitmap == null) {
                Logger.debug(TAG, "No screenshot for game ${version.gameId}: no picture of $emulatorPackage")
                return@withLock false
            }
            store(version, bitmap).also { bitmap.recycle() }
        }
    }

    /**
     * What [emulatorPackage]'s window on [displayId] shows now, at most [MAX_WIDTH] wide, with
     * nothing Argosy draws over it. Null without root or when the emulator is not on screen.
     */
    suspend fun currentFrame(emulatorPackage: String, displayId: Int): Bitmap? = withContext(Dispatchers.IO) {
        captureLock.withLock {
            windowCapture(emulatorPackage, displayId)?.let { full ->
                scale(full).also { if (it !== full) full.recycle() }
            }
        }
    }

    /**
     * Drops the picture waiting for [version]'s next save, so an older one never goes up with it.
     */
    suspend fun discard(version: SaveVersion) {
        withContext(Dispatchers.IO) { captureLock.withLock { fileFor(version).delete() } }
    }

    fun store(version: SaveVersion, frame: Bitmap): Boolean {
        val scaled = scale(frame)
        val written = writeJpeg(fileFor(version), scaled)
        if (scaled !== frame) scaled.recycle()
        Logger.debug(TAG, "Save screenshot for game ${version.storageName} | written=$written")
        return written
    }

    /**
     * The frame kept locally for [snapshotId] after this device pushed it, so the snapshot view
     * shows it without fetching from the server.
     */
    fun snapshotThumbFor(snapshotId: Long): File? =
        File(snapshotDir, "$snapshotId$EXTENSION").takeIf { it.isFile && it.length() > 0 }

    fun keepForSnapshot(snapshotId: Long, frame: File): Boolean {
        val bitmap = BitmapFactory.decodeFile(frame.absolutePath)
        if (bitmap == null) {
            Logger.warn(TAG, "Snapshot $snapshotId frame unreadable: ${frame.name}")
            return false
        }
        val scaled = scale(bitmap)
        val written = writeJpeg(File(snapshotDir, "$snapshotId$EXTENSION"), scaled)
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        pruneSnapshotThumbs()
        return written
    }

    fun carrySnapshotThumb(fromSnapshotId: Long, toSnapshotId: Long) {
        val source = snapshotThumbFor(fromSnapshotId) ?: return
        writeAtomically(File(snapshotDir, "$toSnapshotId$EXTENSION")) { temp -> source.copyTo(temp, overwrite = true) }
        pruneSnapshotThumbs()
    }

    private val snapshotDir: File get() = File(context.filesDir, SNAPSHOT_DIR).apply { mkdirs() }

    private fun writeJpeg(target: File, bitmap: Bitmap): Boolean = writeAtomically(target) { temp ->
        val encoded = temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        check(encoded) { "JPEG encoder refused the frame" }
    }

    private fun writeAtomically(target: File, write: (File) -> Unit): Boolean {
        val temp = File(target.parentFile, "${target.name}$TEMP_SUFFIX")
        return runCatching {
            write(temp)
            check(temp.renameTo(target)) { "rename to ${target.name} failed" }
        }.onFailure {
            temp.delete()
            Logger.warn(TAG, "Writing ${target.name} failed: ${it.message}")
        }.isSuccess
    }

    private fun pruneSnapshotThumbs() {
        val files = snapshotDir.listFiles { file -> file.name.endsWith(EXTENSION) }
            ?.takeIf { it.size > MAX_SNAPSHOT_THUMBS } ?: return
        files.sortedByDescending { it.lastModified() }.drop(MAX_SNAPSHOT_THUMBS).forEach { it.delete() }
    }

    private fun windowCapture(emulatorPackage: String, displayId: Int): Bitmap? {
        if (!RootShell.isAvailable) return null
        val shot = File(context.cacheDir, WINDOW_SHOT)
        return try {
            shot.writeBytes(ByteArray(0))
            val result = RootShell.run(
                context, windowScript(context.applicationInfo.sourceDir, emulatorPackage, displayId, shot.absolutePath)
            )
            if (result?.succeeded == true) BitmapFactory.decodeFile(shot.absolutePath) else null
        } catch (e: IOException) {
            Logger.warn(TAG, "Window capture file unusable: ${e.message}")
            null
        } finally {
            shot.delete()
        }
    }

    private fun scale(bitmap: Bitmap): Bitmap {
        if (bitmap.width <= MAX_WIDTH) return bitmap
        val height = bitmap.height * MAX_WIDTH / bitmap.width
        return Bitmap.createScaledBitmap(bitmap, MAX_WIDTH, height, true)
    }

    internal companion object {
        private const val TAG = "SaveScreenshot"
        private const val DIR = "save_screenshots"
        private const val SNAPSHOT_DIR = "snapshot_thumbs"
        private const val MAX_SNAPSHOT_THUMBS = 500
        private const val EXTENSION = ".jpg"
        private const val TEMP_SUFFIX = ".tmp"
        private const val WINDOW_SHOT = "save_window_capture.jpg"
        private const val MAX_WIDTH = 640
        private const val JPEG_QUALITY = 85
        private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L

        fun windowScript(apk: String, emulatorPackage: String, displayId: Int, target: String): String =
            "app_process -Djava.class.path=${RootShell.quote(apk)} /system/bin ${AppWindowCaptureMain::class.java.name} " +
                "${RootShell.quote(emulatorPackage)} $displayId ${RootShell.quote(target)}"
    }
}
