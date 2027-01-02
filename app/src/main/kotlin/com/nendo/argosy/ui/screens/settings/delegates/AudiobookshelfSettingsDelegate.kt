package com.nendo.argosy.ui.screens.settings.delegates

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.audiobook.AudiobookFolder
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.data.download.AudiobookDownloadManager
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfAccount
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfBrowserSignIn
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfHttpException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfLoginPageException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfReturnAddressException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServer
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSignedOutException
import com.nendo.argosy.data.remote.audiobookshelf.NotAudiobookshelfException
import com.nendo.argosy.ui.screens.settings.AudiobookLocationChange
import com.nendo.argosy.ui.screens.settings.AudiobookshelfConnection
import com.nendo.argosy.ui.screens.settings.AudiobookshelfForm
import com.nendo.argosy.ui.screens.settings.AudiobookshelfFormKind
import com.nendo.argosy.ui.screens.settings.AudiobookshelfState
import com.nendo.argosy.util.ServerAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private const val HTTP_SERVER_ERROR = 500
private const val BOOKS_FOLDER = "Audiobooks"

/**
 * Owns the Audiobookshelf settings page. An address is stored once Audiobookshelf answers on it, and
 * an account once the server has accepted it.
 */
class AudiobookshelfSettingsDelegate @Inject constructor(
    private val servers: AudiobookshelfServerStore,
    private val api: AudiobookshelfApiClient,
    private val session: AudiobookshelfSession,
    private val browserSignIn: AudiobookshelfBrowserSignIn,
    private val downloads: AudiobookDownloadManager,
    private val folder: AudiobookFolder,
    private val storagePreferences: StoragePreferencesRepository,
    private val notifications: NotificationManager
) {
    private val _state = MutableStateFlow(AudiobookshelfState())

    val state: Flow<AudiobookshelfState> = combine(
        _state,
        downloads.downloads,
        downloads.isMoving,
        storagePreferences.preferences.map { it.audiobookStoragePath }.distinctUntilChanged()
    ) { state, books, isMoving, location ->
        state.copy(downloads = books, isMovingBooks = isMoving, location = location)
    }

    fun openLocationPicker() = _state.update { it.copy(picksLocation = true) }

    fun closeLocationPicker() = _state.update { it.copy(picksLocation = false) }

    /**
     * Takes [picked] as the folder for downloads, or internal storage for null, and asks about the
     * books there are. Books get a folder of their own inside [picked].
     */
    fun chooseLocation(scope: CoroutineScope, picked: String?) {
        closeLocationPicker()
        scope.launch(Dispatchers.IO) {
            val path = picked?.let(::File)
                ?.let { if (it.name.equals(BOOKS_FOLDER, ignoreCase = true)) it else File(it, BOOKS_FOLDER) }
            if (path != null && !folder.isWritable(path)) {
                notifications.showError(NotificationText.Res(R.string.settings_audiobookshelf_location_error))
                return@launch
            }
            if (path?.absolutePath == storagePreferences.preferences.first().audiobookStoragePath) return@launch
            if (downloads.downloads.value.isEmpty()) {
                storagePreferences.setAudiobookStoragePath(path?.absolutePath)
            } else {
                _state.update { it.copy(locationChange = AudiobookLocationChange(path?.absolutePath)) }
            }
        }
    }

    fun applyLocation(scope: CoroutineScope, movesBooks: Boolean) {
        val change = _state.value.locationChange ?: return
        cancelLocationChange()
        scope.launch {
            storagePreferences.setAudiobookStoragePath(change.path)
            if (movesBooks) downloads.moveToChosenFolder()
        }
    }

    fun cancelLocationChange() = _state.update { it.copy(locationChange = null) }

    fun requestRemoval(book: AudiobookDownload) = _state.update { it.copy(removing = book) }

    fun cancelRemoval() = _state.update { it.copy(removing = null) }

    fun confirmRemoval() {
        _state.value.removing?.let { downloads.remove(it.ref) }
        cancelRemoval()
    }

    suspend fun hydrate() {
        val account = servers.current.first()
        val isSignedIn = account?.isSignedIn == true
        _state.update {
            it.copy(
                serverUrl = account?.server?.address.orEmpty(),
                isSignedIn = isSignedIn,
                userName = account?.server?.username.takeIf { isSignedIn }.orEmpty()
            )
        }
    }

    fun openAddressForm() {
        _state.update { it.copy(form = AudiobookshelfForm(AudiobookshelfFormKind.ADDRESS, address = it.serverUrl)) }
    }

    fun openPasswordForm() {
        _state.update { it.copy(form = AudiobookshelfForm(AudiobookshelfFormKind.PASSWORD)) }
    }

    fun closeForm() {
        _state.update { it.copy(form = null) }
    }

    fun openField(field: Int?) = updateForm { it.copy(openField = field) }

    fun setAddress(address: String) = updateForm { it.copy(address = address, errorRes = null) }

    fun setUsername(username: String) = updateForm { it.copy(username = username, errorRes = null) }

    fun setPassword(password: String) = updateForm { it.copy(password = password, errorRes = null) }

    fun submitForm(scope: CoroutineScope, onClosed: () -> Unit) {
        val form = _state.value.form ?: return
        if (form.isBusy) return
        when (form.kind) {
            AudiobookshelfFormKind.ADDRESS -> saveAddress(scope, form.address.trim(), onClosed)
            AudiobookshelfFormKind.PASSWORD -> signIn(scope, form.username.trim(), form.password, onClosed)
        }
    }

    fun startBrowserSignIn(scope: CoroutineScope) {
        val server = _state.value.serverUrl
        if (server.isBlank() || _state.value.isBrowserSignInRunning) return
        _state.update { it.copy(isBrowserSignInRunning = true, errorRes = null) }
        scope.launch {
            val account = browserSignIn.begin(server).fold(
                onSuccess = {
                    _state.update { it.copy(opensLoginPage = true) }
                    browserSignIn.finish()
                },
                onFailure = { Result.failure(it) }
            )
            _state.update { it.copy(isBrowserSignInRunning = false, opensLoginPage = false) }
            account
                .onSuccess { if (it != null) storeAccount(it) }
                .onFailure { error -> _state.update { it.copy(errorRes = messageFor(error)) } }
        }
    }

    fun loginPageOpened() {
        _state.update { it.copy(opensLoginPage = false) }
    }

    fun checkConnection(scope: CoroutineScope) {
        if (_state.value.connection == AudiobookshelfConnection.CHECKING) return
        scope.launch { refreshConnection() }
    }

    fun requestSignOut() {
        _state.update { it.copy(showSignOutConfirm = true) }
    }

    fun cancelSignOut() {
        _state.update { it.copy(showSignOutConfirm = false) }
    }

    fun confirmSignOut(scope: CoroutineScope) {
        _state.update {
            it.copy(showSignOutConfirm = false, isSignedIn = false, userName = "", itemCount = null, errorRes = null)
        }
        scope.launch { session.signOut() }
    }

    private fun saveAddress(scope: CoroutineScope, typed: String, onClosed: () -> Unit) {
        if (typed.isBlank()) {
            updateForm { it.copy(errorRes = R.string.settings_audiobookshelf_address_error_empty) }
            return
        }
        updateForm { it.copy(isBusy = true, errorRes = null) }
        scope.launch {
            val address = ServerAddress.resolve(typed) { api.status(it).isSuccess }
            api.status(address)
                .onSuccess { server ->
                    servers.setCurrentAddress(server.address)
                    hydrate()
                    showServer(server)
                    closeForm()
                    onClosed()
                    refreshConnection()
                }
                .onFailure { error -> updateForm { it.copy(isBusy = false, errorRes = messageFor(error)) } }
        }
    }

    private fun signIn(scope: CoroutineScope, username: String, password: String, onClosed: () -> Unit) {
        if (username.isBlank() || password.isBlank()) {
            updateForm { it.copy(errorRes = R.string.settings_audiobookshelf_password_error_empty) }
            return
        }
        updateForm { it.copy(isBusy = true, errorRes = null) }
        scope.launch {
            api.login(_state.value.serverUrl, username, password)
                .onSuccess { account ->
                    closeForm()
                    onClosed()
                    storeAccount(account)
                }
                .onFailure { error -> updateForm { it.copy(isBusy = false, errorRes = messageFor(error)) } }
        }
    }

    private suspend fun storeAccount(account: AudiobookshelfAccount) {
        servers.signIn(account)
        hydrate()
        refreshConnection()
    }

    private suspend fun refreshConnection() {
        hydrate()
        val server = _state.value.serverUrl
        if (server.isBlank()) return
        _state.update { it.copy(connection = AudiobookshelfConnection.CHECKING, errorRes = null) }
        val status = api.status(server).getOrElse { error ->
            showFailure(error)
            return
        }
        showServer(status)
        servers.setVersion(server, status.version)
        if (!_state.value.isSignedIn) {
            _state.update { it.copy(connection = AudiobookshelfConnection.CONNECTED) }
            return
        }
        session.itemCount()
            .onSuccess { count ->
                _state.update { it.copy(connection = AudiobookshelfConnection.CONNECTED, itemCount = count) }
            }
            .onFailure { error ->
                hydrate()
                showFailure(error)
            }
    }

    private fun showServer(server: AudiobookshelfServer) {
        _state.update {
            it.copy(
                serverVersion = server.version,
                allowsPassword = server.allowsPassword,
                allowsBrowser = server.allowsBrowser,
                browserLoginLabel = server.browserLoginLabel
            )
        }
    }

    private fun showFailure(error: Throwable) {
        _state.update {
            it.copy(connection = AudiobookshelfConnection.FAILED, itemCount = null, errorRes = messageFor(error))
        }
    }

    private fun updateForm(change: (AudiobookshelfForm) -> AudiobookshelfForm) {
        _state.update { it.copy(form = it.form?.let(change)) }
    }

    @StringRes
    private fun messageFor(error: Throwable): Int = when (error) {
        is NotAudiobookshelfException -> R.string.settings_audiobookshelf_error_other_server
        is AudiobookshelfSignedOutException -> R.string.settings_audiobookshelf_error_signed_out
        is AudiobookshelfReturnAddressException -> R.string.settings_audiobookshelf_error_return_address
        is AudiobookshelfLoginPageException -> R.string.settings_audiobookshelf_error_login_page
        is AudiobookshelfHttpException ->
            if (error.code >= HTTP_SERVER_ERROR) R.string.settings_audiobookshelf_error_server
            else R.string.settings_audiobookshelf_error_rejected
        else -> R.string.settings_audiobookshelf_error_unreachable
    }
}
