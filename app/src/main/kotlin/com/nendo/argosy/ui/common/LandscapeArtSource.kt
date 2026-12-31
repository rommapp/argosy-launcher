package com.nendo.argosy.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.Logger
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private val Tokens = ComponentDefaults.TitleCard

@Immutable
data class LandscapeArt(val path: String, val isTitleCard: Boolean)

fun fillsLandscape(width: Int, height: Int): Boolean =
    height > 0 && width >= Tokens.minArtWidthPx && width.toFloat() / height >= Tokens.minArtAspect

/**
 * One landscape picture per game: its background when that [fillsLandscape] and is no screenshot of
 * text, or a title card drawn from its cover's colours. [peek] never touches disk.
 */
@Singleton
class LandscapeArtSource @Inject constructor(
    @ApplicationContext context: Context,
    private val colors: GradientColorExtractor,
    private val images: ImageCacheManager
) {
    private val cardDir = File(context.cacheDir, CARD_DIR)
    private val fits = ConcurrentHashMap<String, Boolean>()
    private val cards = ConcurrentHashMap<String, String>()
    private val drawing = Mutex()

    fun peek(background: String?, cover: String?): LandscapeArt? {
        if (background != null && fits[background] == true) return LandscapeArt(background, isTitleCard = false)
        if (background != null && fits[background] == null) return null
        return cover?.let(cards::get)?.let { LandscapeArt(it, isTitleCard = true) }
    }

    suspend fun resolve(gameId: Long, background: String?, cover: String?): LandscapeArt? = withContext(Dispatchers.IO) {
        if (background != null && fits.getOrPut(background) { fileFits(gameId, background) }) {
            return@withContext LandscapeArt(background, isTitleCard = false)
        }
        cover?.let { titleCard(it) }?.let { LandscapeArt(it, isTitleCard = true) }
    }

    suspend fun titleCard(cover: String): String? = withContext(Dispatchers.IO) {
        drawing.withLock { cards[cover] ?: drawCard(cover)?.also { cards[cover] = it } }
    }

    private suspend fun fileFits(gameId: Long, path: String): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        return fillsLandscape(bounds.outWidth, bounds.outHeight) &&
            !images.screenshotText.isMostlyText(gameId, File(path))
    }

    private fun drawCard(cover: String): String? = try {
        colors.extractAllPresets(cover)?.get(GradientPreset.VIBRANT)?.let { (primary, secondary) ->
            val target = File(cardDir, "${primary.hex()}_${secondary.hex()}.jpg")
            if (!target.isFile) writeCard(target, primary, secondary)
            target.path
        }
    } catch (e: Exception) {
        Logger.warn(TAG, "Title card failed for $cover: ${e.javaClass.simpleName}: ${e.message}")
        null
    }

    private fun writeCard(target: File, primary: Color, secondary: Color) {
        val width = Tokens.widthPx
        val height = Tokens.heightPx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val edge = lerp(secondary, Color.Black, Tokens.edgeShade)
            val paint = Paint(Paint.DITHER_FLAG)
            paint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                lerp(primary, Color.Black, Tokens.baseShade).toArgb(),
                edge.toArgb(),
                Shader.TileMode.CLAMP
            )
            canvas.drawPaint(paint)
            paint.shader = RadialGradient(
                width / 2f, height * Tokens.lightCenterYRatio, width * Tokens.lightRadiusRatio,
                primary.toArgb(),
                primary.copy(alpha = 0f).toArgb(),
                Shader.TileMode.CLAMP
            )
            canvas.drawPaint(paint)
            target.parentFile?.mkdirs()
            val staging = File(target.path + STAGING_SUFFIX)
            staging.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            check(staging.renameTo(target)) { "could not store the card" }
        } finally {
            bitmap.recycle()
        }
    }

    private fun Color.hex(): String = Integer.toHexString(toArgb())

    private companion object {
        const val TAG = "LandscapeArtSource"
        const val CARD_DIR = "title_cards"
        const val STAGING_SUFFIX = ".tmp"
        const val JPEG_QUALITY = 95
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LandscapeArtSourceEntryPoint {
    fun landscapeArtSource(): LandscapeArtSource
}

fun landscapeArtSource(context: Context): LandscapeArtSource =
    EntryPointAccessors.fromApplication(context.applicationContext, LandscapeArtSourceEntryPoint::class.java)
        .landscapeArtSource()
