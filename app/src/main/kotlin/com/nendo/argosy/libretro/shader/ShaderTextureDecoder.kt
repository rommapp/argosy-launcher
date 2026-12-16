package com.nendo.argosy.libretro.shader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.swordfish.libretrodroid.ShaderConfig.Custom.ShaderTexture
import java.io.File

/**
 * Decodes preset lookup textures into the RGBA rows the renderer uploads, top row first and
 * without premultiplied alpha. Decoded pixels are cached per file path, size and modification time.
 */
object ShaderTextureDecoder {

    private const val CACHE_ENTRIES = 24

    private data class Key(val path: String, val modified: Long, val length: Long)

    private class Pixels(val width: Int, val height: Int, val rgba: ByteArray)

    private val cache = object : LinkedHashMap<Key, Pixels>(CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Pixels>?): Boolean = size > CACHE_ENTRIES
    }

    fun decode(file: File, texture: GlslpParser.PresetTexture): ShaderTexture {
        val pixels = pixelsOf(file)
        return ShaderTexture(
            name = texture.name,
            width = pixels.width,
            height = pixels.height,
            rgba = pixels.rgba,
            filter = ShaderPresetLoader.filterOf(texture.linear),
            mipmap = texture.mipmap,
            wrap = texture.wrap
        )
    }

    private fun pixelsOf(file: File): Pixels {
        val key = Key(file.absolutePath, file.lastModified(), file.length())
        synchronized(cache) { cache[key] }?.let { return it }

        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = false
            inScaled = false
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
            ?: throw IllegalArgumentException("Cannot decode lookup texture: ${file.path}")
        try {
            val argb = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(argb, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val rgba = ByteArray(argb.size * 4)
            for (i in argb.indices) {
                val pixel = argb[i]
                rgba[i * 4] = (pixel shr 16).toByte()
                rgba[i * 4 + 1] = (pixel shr 8).toByte()
                rgba[i * 4 + 2] = pixel.toByte()
                rgba[i * 4 + 3] = (pixel ushr 24).toByte()
            }
            val pixels = Pixels(bitmap.width, bitmap.height, rgba)
            synchronized(cache) { cache[key] = pixels }
            return pixels
        } finally {
            bitmap.recycle()
        }
    }
}
