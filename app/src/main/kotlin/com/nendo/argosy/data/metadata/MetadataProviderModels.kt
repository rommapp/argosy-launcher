package com.nendo.argosy.data.metadata

sealed interface ProviderResult<out T> {
    data class Found<T>(val value: T) : ProviderResult<T>
    data object NotFound : ProviderResult<Nothing>
    data object Unauthorized : ProviderResult<Nothing>
    data object NetworkError : ProviderResult<Nothing>
}

data class RomHashes(val crc: String? = null, val md5: String? = null, val sha1: String? = null) {
    val isEmpty: Boolean get() = crc == null && md5 == null && sha1 == null
}

fun RomHashes.sharesAnyWith(other: RomHashes): Boolean =
    sameHash(crc, other.crc) || sameHash(md5, other.md5) || sameHash(sha1, other.sha1)

private fun sameHash(a: String?, b: String?): Boolean = a != null && b != null && a.equals(b, ignoreCase = true)

/**
 * A Twitch application's client credentials. [toString] leaves the secret out.
 */
data class IgdbCredentials(val clientId: String, val secret: String) {
    override fun toString(): String = "IgdbCredentials(clientId=$clientId)"
}

data class HasheousMatch(
    val hasheousId: Long?,
    val name: String?,
    val signatureName: String?,
    val igdbId: Long?,
    val raId: Long?
)

data class IgdbGame(
    val id: Long,
    val name: String,
    val summary: String? = null,
    val releaseYear: Int? = null,
    val rating: Float? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val genres: List<String> = emptyList(),
    val franchises: List<String> = emptyList(),
    val gameModes: List<String> = emptyList(),
    val alternativeNames: List<String> = emptyList(),
    val coverUrl: String? = null,
    val screenshotUrls: List<String> = emptyList(),
    val artworkUrls: List<String> = emptyList()
)

data class RaGameArt(
    val boxArtUrl: String?,
    val titleUrl: String?,
    val inGameUrl: String?
)

data class MetadataMatchCandidate(
    val igdbId: Long,
    val title: String,
    val releaseYear: Int?,
    val coverUrl: String?
)

sealed interface MetadataSearchResult {
    data class Found(val candidates: List<MetadataMatchCandidate>) : MetadataSearchResult
    data object NotConfigured : MetadataSearchResult
    data object Failed : MetadataSearchResult
}

sealed interface MetadataApplyResult {
    data object Applied : MetadataApplyResult
    data object NotConfigured : MetadataApplyResult
    data object Failed : MetadataApplyResult
}

data class LocalMetadataProgress(
    val running: Boolean = false,
    val evaluated: Int = 0,
    val total: Int = 0,
    val rescan: Boolean = false
)

/**
 * What a folder rescan does beyond adding new files. [NEW_GAMES] leaves every existing local game
 * as it is; [NEW_AND_MATCHED] also runs the chain again over every local game except
 * [com.nendo.argosy.data.model.LocalMetadataState.MANUAL] ones and replaces each field it finds a
 * new value for. A field it finds nothing for, or a game it finds no match for, keeps what it had.
 */
enum class LocalRescanMode { NEW_GAMES, NEW_AND_MATCHED }

enum class MissingCheckOutcome { CHECKED, FOLDER_UNREACHABLE, ALL_MISSING }

/**
 * The missing-file check of one rescan. [flagged] and [restored] count games whose flag changed;
 * both are zero unless [outcome] is [MissingCheckOutcome.CHECKED].
 */
data class MissingCheckResult(
    val outcome: MissingCheckOutcome,
    val flagged: Int = 0,
    val restored: Int = 0
)

sealed interface LocalRescanResult {
    data object NoRomFolder : LocalRescanResult
    data class Completed(val mode: LocalRescanMode, val missing: MissingCheckResult) : LocalRescanResult
}

sealed interface IgdbCredentialResult {
    data object Valid : IgdbCredentialResult
    data object Invalid : IgdbCredentialResult
    data object NetworkError : IgdbCredentialResult
}

/**
 * The provider switches and credentials one chain pass runs with, read once at its start.
 * A null [igdb] or [raWebApiKey] means that provider is not set up and is skipped.
 */
data class MetadataProviderSettings(
    val hasheousEnabled: Boolean,
    val libretroThumbnailsEnabled: Boolean,
    val igdb: IgdbCredentials?,
    val raWebApiKey: String?
)

data class LocalMetadataUpdate(
    val title: String? = null,
    val igdbId: Long? = null,
    val raId: Long? = null,
    val hasheousId: Long? = null,
    val description: String? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val releaseYear: Int? = null,
    val genres: List<String> = emptyList(),
    val franchises: List<String> = emptyList(),
    val gameModes: List<String> = emptyList(),
    val alternativeNames: List<String> = emptyList(),
    val rating: Float? = null
) {
    companion object {
        fun fromIgdb(game: IgdbGame): LocalMetadataUpdate = LocalMetadataUpdate(
            title = game.name,
            igdbId = game.id,
            description = game.summary,
            developer = game.developer,
            publisher = game.publisher,
            releaseYear = game.releaseYear,
            genres = game.genres,
            franchises = game.franchises,
            gameModes = game.gameModes,
            alternativeNames = game.alternativeNames,
            rating = game.rating
        )
    }
}

data class LocalArt(
    val coverUrls: List<String> = emptyList(),
    val backgroundUrls: List<String> = emptyList(),
    val screenshotUrls: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = coverUrls.isEmpty() && backgroundUrls.isEmpty() && screenshotUrls.isEmpty()

    companion object {
        fun fromIgdb(game: IgdbGame): LocalArt = LocalArt(
            coverUrls = listOfNotNull(game.coverUrl),
            backgroundUrls = game.artworkUrls + game.screenshotUrls,
            screenshotUrls = game.screenshotUrls
        )
    }
}
