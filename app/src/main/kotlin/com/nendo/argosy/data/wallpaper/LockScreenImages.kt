package com.nendo.argosy.data.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * Decodes art for the lock screen into bitmaps that software canvases can read.
 */
class LockScreenImages @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun load(source: String, width: Int, height: Int): Bitmap? {
        val data: Any = if (source.startsWith("/")) File(source).takeIf { it.isFile } ?: return null else source
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(width, height)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        return (result.drawable as? BitmapDrawable)?.bitmap
    }
}
