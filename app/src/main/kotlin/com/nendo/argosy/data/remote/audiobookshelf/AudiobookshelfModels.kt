package com.nendo.argosy.data.remote.audiobookshelf

import com.squareup.moshi.JsonClass
import java.io.IOException

private const val LOGIN_PASSWORD = "local"
private const val LOGIN_BROWSER = "openid"

/**
 * What a server says about itself to anyone. [address] is where it answered after any redirect, and
 * [browserLoginLabel] is the server's own text for its login page button.
 */
data class AudiobookshelfServer(
    val address: String,
    val version: String?,
    val allowsPassword: Boolean,
    val allowsBrowser: Boolean,
    val browserLoginLabel: String?
) {
    override fun toString(): String =
        "AudiobookshelfServer(version=$version, allowsPassword=$allowsPassword, allowsBrowser=$allowsBrowser)"
}

/**
 * A signed-in account. [refreshToken] is null on servers older than 2.26, whose token never expires.
 */
data class AudiobookshelfAccount(
    val username: String,
    val accessToken: String,
    val refreshToken: String?
) {
    override fun toString(): String = "AudiobookshelfAccount"
}

class AudiobookshelfHttpException(val code: Int, val serverMessage: String?) : IOException("HTTP $code")

/**
 * Something answered at the address, and it isn't Audiobookshelf.
 */
class NotAudiobookshelfException : IOException("Not an Audiobookshelf server")

@JsonClass(generateAdapter = true)
data class AudiobookshelfStatusDto(
    val app: String? = null,
    val serverVersion: String? = null,
    val authMethods: List<String>? = null,
    val authFormData: AudiobookshelfAuthFormDto? = null
) {
    fun toServer(address: String) = AudiobookshelfServer(
        address = address,
        version = serverVersion,
        allowsPassword = authMethods == null || LOGIN_PASSWORD in authMethods,
        allowsBrowser = authMethods.orEmpty().contains(LOGIN_BROWSER),
        browserLoginLabel = authFormData?.authOpenIDButtonText?.takeIf { it.isNotBlank() }
    )
}

@JsonClass(generateAdapter = true)
data class AudiobookshelfAuthFormDto(val authOpenIDButtonText: String? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfLoginDto(val user: AudiobookshelfUserDto? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfUserDto(
    val username: String? = null,
    val token: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null
) {
    fun toAccount(): AudiobookshelfAccount? {
        val access = (accessToken ?: token)?.takeIf { it.isNotBlank() } ?: return null
        return AudiobookshelfAccount(username.orEmpty(), access, refreshToken?.takeIf { it.isNotBlank() })
    }
}

@JsonClass(generateAdapter = true)
data class AudiobookshelfLibrariesDto(val libraries: List<AudiobookshelfLibraryDto>? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfLibraryDto(val id: String)

@JsonClass(generateAdapter = true)
data class AudiobookshelfItemPageDto(val total: Int? = null)
