package com.nendo.argosy.ui.screens.settings

import androidx.annotation.StringRes
import com.nendo.argosy.data.download.AudiobookDownload

enum class AudiobookshelfFormKind { ADDRESS, PASSWORD }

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

/**
 * The Audiobookshelf page. [location] is the folder the player chose for downloads, and null for
 * internal storage.
 */
data class AudiobookshelfState(
    val serverUrl: String = "",
    val userName: String = "",
    val isSignedIn: Boolean = false,
    val form: AudiobookshelfForm? = null,
    val connection: AudiobookshelfConnection = AudiobookshelfConnection.UNKNOWN,
    val serverVersion: String? = null,
    val itemCount: Int? = null,
    val allowsPassword: Boolean = false,
    val allowsBrowser: Boolean = false,
    val browserLoginLabel: String? = null,
    val isBrowserSignInRunning: Boolean = false,
    val opensLoginPage: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val showSignOutConfirm: Boolean = false,
    val downloads: List<AudiobookDownload> = emptyList(),
    val removing: AudiobookDownload? = null,
    val location: String? = null,
    val picksLocation: Boolean = false,
    val locationChange: AudiobookLocationChange? = null,
    val isMovingBooks: Boolean = false
) {
    val hasServer: Boolean get() = serverUrl.isNotBlank()

    override fun toString(): String =
        "AudiobookshelfState(isSignedIn=$isSignedIn, connection=$connection, form=$form)"
}
