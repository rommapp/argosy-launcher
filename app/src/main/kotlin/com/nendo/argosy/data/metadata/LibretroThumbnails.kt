package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.platform.PlatformDefinitions
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

enum class LibretroThumbnailKind(val folder: String) {
    BOXART("Named_Boxarts"),
    SNAP("Named_Snaps"),
    TITLE("Named_Titles")
}

object LibretroThumbnails {
    const val BASE_URL = "https://raw.githubusercontent.com/libretro-thumbnails"
    private const val BRANCH = "master"

    private const val UNSAFE_CHARACTERS = "&*/:`<>?\\|\""

    private val systemNames: Map<String, String> = mapOf(
        "nes" to "Nintendo - Nintendo Entertainment System",
        "fds" to "Nintendo - Family Computer Disk System",
        "snes" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64",
        "gc" to "Nintendo - GameCube",
        "wii" to "Nintendo - Wii",
        "gb" to "Nintendo - Game Boy",
        "gbc" to "Nintendo - Game Boy Color",
        "gba" to "Nintendo - Game Boy Advance",
        "vb" to "Nintendo - Virtual Boy",
        "pokemini" to "Nintendo - Pokemon Mini",
        "nds" to "Nintendo - Nintendo DS",
        "3ds" to "Nintendo - Nintendo 3DS",
        "psx" to "Sony - PlayStation",
        "ps2" to "Sony - PlayStation 2",
        "psp" to "Sony - PlayStation Portable",
        "sg1000" to "Sega - SG-1000",
        "sms" to "Sega - Master System - Mark III",
        "genesis" to "Sega - Mega Drive - Genesis",
        "scd" to "Sega - Mega-CD - Sega CD",
        "32x" to "Sega - 32X",
        "saturn" to "Sega - Saturn",
        "dreamcast" to "Sega - Dreamcast",
        "gg" to "Sega - Game Gear",
        "atari2600" to "Atari - 2600",
        "atari5200" to "Atari - 5200",
        "atari7800" to "Atari - 7800",
        "jaguar" to "Atari - Jaguar",
        "lynx" to "Atari - Lynx",
        "tg16" to "NEC - PC Engine - TurboGrafx 16",
        "supergrafx" to "NEC - PC Engine SuperGrafx",
        "tgcd" to "NEC - PC Engine CD - TurboGrafx-CD",
        "pcfx" to "NEC - PC-FX",
        "ngp" to "SNK - Neo Geo Pocket",
        "ngpc" to "SNK - Neo Geo Pocket Color",
        "wonderswan" to "Bandai - WonderSwan",
        "wsc" to "Bandai - WonderSwan Color",
        "coleco" to "Coleco - ColecoVision",
        "intellivision" to "Mattel - Intellivision",
        "vectrex" to "GCE - Vectrex",
        "3do" to "The 3DO Company - 3DO"
    )

    fun systemName(platformSlug: String): String? = systemNames[PlatformDefinitions.getCanonicalSlug(platformSlug)]

    /**
     * [name] with each character libretro-thumbnails cannot hold in a file name replaced by `_`.
     */
    fun sanitize(name: String): String =
        buildString(name.length) { name.forEach { append(if (it in UNSAFE_CHARACTERS) '_' else it) } }

    fun url(platformSlug: String, gameName: String, kind: LibretroThumbnailKind): String? {
        val system = systemName(platformSlug) ?: return null
        val name = gameName.trim().takeIf { it.isNotEmpty() } ?: return null
        return "$BASE_URL/${encode(system.replace(' ', '_'))}/$BRANCH/${kind.folder}/${encode(sanitize(name))}.png"
    }

    private fun encode(segment: String): String = URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
}

interface ThumbnailProbe {
    suspend fun exists(url: String): ProviderResult<Unit>
}

@Singleton
class HttpThumbnailProbe @Inject constructor() : ThumbnailProbe {
    override suspend fun exists(url: String): ProviderResult<Unit> {
        val reply = MetadataHttp.execute(Request.Builder().url(url).head().build()) ?: return ProviderResult.NetworkError
        return when (reply.code) {
            in HTTP_SUCCESS -> ProviderResult.Found(Unit)
            in HTTP_CLIENT_ERROR -> ProviderResult.NotFound
            else -> ProviderResult.NetworkError
        }
    }

    private companion object {
        val HTTP_SUCCESS = 200..299
        val HTTP_CLIENT_ERROR = 400..499
    }
}
