package com.nendo.argosy.data.remote.romm

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.net.URLDecoder

/**
 * What RomM answers when a game is asked for in another format.
 */
sealed interface ConvertedCopy {
    /**
     * The copy can be downloaded, under [fileName] and [bytes] long when RomM names them.
     */
    data class Ready(val fileName: String?, val bytes: Long?) : ConvertedCopy

    data class Converting(val retryAfter: String?) : ConvertedCopy

    /**
     * RomM can't serve the game in that format.
     */
    data object Unavailable : ConvertedCopy

    data class Unreachable(val message: String) : ConvertedCopy
}

@JsonClass(generateAdapter = true)
data class RomMServerConfig(
    @Json(name = "CONVERTO") val conversion: RomMConversionConfig? = null
)

@JsonClass(generateAdapter = true)
data class RomMConversionConfig(
    @Json(name = "download_conversion_enabled") val convertsDownloads: Boolean = false
)

internal fun fileNameIn(contentDisposition: String?): String? {
    val parts = contentDisposition.orEmpty().split(';').map { it.trim() }
    fun value(name: String) = parts.firstOrNull { it.startsWith("$name=", ignoreCase = true) }?.substringAfter('=')
    val encoded = value("filename*")?.substringAfter("''", "")?.takeIf { it.isNotEmpty() }?.let {
        runCatching { URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8.name()) }.getOrNull()
    }
    val name = encoded ?: value("filename")?.trim('"')
    return name?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }
}

internal fun totalBytesIn(contentRange: String?): Long? = contentRange?.substringAfterLast('/', "")?.toLongOrNull()
