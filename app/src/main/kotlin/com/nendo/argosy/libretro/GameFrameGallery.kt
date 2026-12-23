package com.nendo.argosy.libretro

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import android.util.Log
import com.nendo.argosy.data.emulator.ScreenshotFolderRegistry

private const val TAG = "GameFrameGallery"

internal fun ContentResolver.saveGameFrameToGallery(frame: Bitmap): Boolean = try {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "argosy_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, ScreenshotFolderRegistry.BUILTIN_RELATIVE_FOLDER)
    }
    insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?.let { openOutputStream(it) }
        ?.use { out -> frame.compress(Bitmap.CompressFormat.PNG, 100, out) } != null
} catch (e: Exception) {
    Log.e(TAG, "Could not save the game frame", e)
    false
}
