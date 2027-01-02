package com.nendo.argosy.ui.screens.settings

import androidx.annotation.StringRes
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.ui.common.serverName

enum class AudiobookshelfFormKind { ADDRESS, SECOND_ADDRESS, PASSWORD }

/**
 * A form open on the Audiobookshelf page. [openField] is the field the on-screen keyboard types into.
 */
data class AudiobookshelfForm(
    val kind: AudiobookshelfFormKind,
    val address: String = "",
    val username: String = "",
    val password: String = "",
    val openField: Int? = null,
    val isBusy: Boolean = false,
    @StringRes val errorRes: Int? = null
) {
    override fun toString(): String = "AudiobookshelfForm(kind=$kind, openField=$openField, isBusy=$isBusy)"
}

enum class AudiobookshelfConnection { UNKNOWN, CHECKING, CONNECTED, FAILED }

/**
 * A new folder for downloads that waits on what to do with the books there are. A null [path] is
 * internal storage.
 */
data class AudiobookLocationChange(val path: String?)

data class AudiobookServerUi(
    val id: String,
    val address: String,
    val userName: String?,
    val isSignedIn: Boolean,
    val needsSignIn: Boolean = false,
    val secondAddress: String? = null
) {
    val name: String get() = serverName(address)

    override fun toString(): String = "AudiobookServerUi(isSignedIn=$isSignedIn, needsSignIn=$needsSignIn)"
}

/**
 * What the server with [serverId] last answered, for its own page. [reachedAt] is the one of its
 * addresses that answered.
 */
data class AudiobookServerPage(
    val serverId: String,
    val reachedAt: String? = null,
    val connection: AudiobookshelfConnection = AudiobookshelfConnection.UNKNOWN,
    val version: String? = null,
    val itemCount: Int? = null,
    val allowsPassword: Boolean = false,
    val allowsBrowser: Boolean = false,
    val browserLoginLabel: String? = null,
    val isBrowserSignInRunning: Boolean = false,
    @StringRes val errorRes: Int? = null
)

enum class AudiobookServerExit { SIGN_OUT, REMOVE }

/**
 * Signing out of a server or removing it, waiting for the player to confirm. [unsentBooks] have
 * progress the server hasn't got.
 */
data class AudiobookServerLeaving(
    val serverId: String,
    val exit: AudiobookServerExit,
    val downloads: Int,
    val unsentBooks: Int
)

/**
 * The Audiobookshelf pages. [page] belongs to the server opened last, and [location] is the folder
 * the player chose for downloads, null for internal storage.
 */
data class AudiobookshelfState(
    val servers: List<AudiobookServerUi> = emptyList(),
    val page: AudiobookServerPage? = null,
    val form: AudiobookshelfForm? = null,
    val opensLoginPage: Boolean = false,
    val leaving: AudiobookServerLeaving? = null,
    val downloads: List<AudiobookDownload> = emptyList(),
    val removing: AudiobookDownload? = null,
    val location: String? = null,
    val picksLocation: Boolean = false,
    val locationChange: AudiobookLocationChange? = null,
    val isMovingBooks: Boolean = false
) {
    val server: AudiobookServerUi? get() = servers.firstOrNull { it.id == page?.serverId }

    val isSignedIn: Boolean get() = servers.any { it.isSignedIn }

    override fun toString(): String = "AudiobookshelfState(servers=$servers, form=$form)"
}
