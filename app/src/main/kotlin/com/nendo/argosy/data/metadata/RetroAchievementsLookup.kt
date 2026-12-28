package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.remote.ra.RAGameVersion
import com.nendo.argosy.data.remote.ra.RAWebClient
import com.nendo.argosy.data.remote.ra.RAWebResult
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

interface RetroAchievementsLookup {
    suspend fun gameIdForMd5(md5: String): ProviderResult<Long>
    suspend fun gameArt(apiKey: String, raGameId: Long): ProviderResult<RaGameArt>
}

/**
 * Platforms whose RetroAchievements hash is the MD5 of the whole ROM file, per
 * `rc_hash_from_file` in the vendored rcheevos `src/rhash/hash.c`. A single uncompressed file on
 * one of these hashes the same in Argosy as in rcheevos.
 */
object RaWholeFileHash {
    private val SLUGS = setOf(
        "atari2600", "jaguar", "coleco", "channelf", "gb", "gba", "gbc", "gg", "intellivision",
        "odyssey2", "sms", "megaduck", "ngp", "ngpc", "pokemini", "32x", "sg1000", "supervision",
        "ti83", "tic80", "uzebox", "vectrex", "vb", "wonderswan", "wsc", "zx", "genesis",
        "amstradcpc", "appleii", "c64", "msx", "msx2", "pc8800"
    )

    fun applies(platformSlug: String): Boolean = PlatformDefinitions.getCanonicalSlug(platformSlug) in SLUGS
}

@Singleton
class RetroAchievementsLookupImpl @Inject constructor(
    private val repository: RetroAchievementsRepository,
    private val webClient: RAWebClient
) : RetroAchievementsLookup {

    override suspend fun gameIdForMd5(md5: String): ProviderResult<Long> = try {
        repository.resolveGameId(md5.lowercase())?.let { ProviderResult.Found(it) } ?: ProviderResult.NotFound
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ProviderResult.NetworkError
    }

    override suspend fun gameArt(apiKey: String, raGameId: Long): ProviderResult<RaGameArt> =
        when (val result = webClient.game(apiKey, RAGameVersion.gameIdOf(raGameId))) {
            is RAWebResult.Success -> ProviderResult.Found(
                RaGameArt(
                    boxArtUrl = mediaUrl(result.value.imageBoxArt),
                    titleUrl = mediaUrl(result.value.imageTitle),
                    inGameUrl = mediaUrl(result.value.imageIngame)
                )
            )
            RAWebResult.Rejected -> ProviderResult.Unauthorized
            is RAWebResult.Failed -> ProviderResult.NetworkError
        }

    private fun mediaUrl(path: String?): String? {
        val trimmed = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (trimmed.startsWith("http")) trimmed else MEDIA_HOST + "/" + trimmed.trimStart('/')
    }

    private companion object {
        const val MEDIA_HOST = "https://media.retroachievements.org"
    }
}
