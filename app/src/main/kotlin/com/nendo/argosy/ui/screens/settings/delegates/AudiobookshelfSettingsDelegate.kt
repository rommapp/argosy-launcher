package com.nendo.argosy.ui.screens.settings.delegates

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.audiobook.AudiobookFolder
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.data.download.AudiobookDownloadManager
import com.nendo.argosy.data.download.AudiobookServerRemoval
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfAccount
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfBrowserSignIn
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfHttpException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfLoginPageException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfOutOfReachException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfReturnAddressException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfRoutes
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerAccount
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSignedOutException
import com.nendo.argosy.data.remote.audiobookshelf.NotAudiobookshelfException
import com.nendo.argosy.ui.screens.settings.AudiobookLocationChange
import com.nendo.argosy.ui.screens.settings.AudiobookServerExit
import com.nendo.argosy.ui.screens.settings.AudiobookServerLeaving
import com.nendo.argosy.ui.screens.settings.AudiobookServerPage
import com.nendo.argosy.ui.screens.settings.AudiobookServerUi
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
 * Owns the Audiobookshelf settings pages. A server is stored once Audiobookshelf answers at its
 * address, and an account once the server has accepted it.
 */
class AudiobookshelfSettingsDelegate @Inject constructor(
    private val servers: AudiobookshelfServerStore,
    private val api: AudiobookshelfApiClient,
    private val session: AudiobookshelfSession,
    private val routes: AudiobookshelfRoutes,
    private val browserSignIn: AudiobookshelfBrowserSignIn,
    private val repository: AudiobookRepository,
    private val removal: AudiobookServerRemoval,
    private val downloads: AudiobookDownloadManager,
    private val folder: AudiobookFolder,
    private val storagePreferences: StoragePreferencesRepository,
    private val notifications: NotificationManager
) {
    private val _state = MutableStateFlow(AudiobookshelfState())

    val state: Flow<AudiobookshelfState> = combine(
        _state,
        servers.accounts.map { all -> all.map { it.toUi() } }.distinctUntilChanged(),
        downloads.downloads,
        downloads.isMoving,
        storagePreferences.preferences.map { it.audiobookStoragePath }.distinctUntilChanged()
    ) { state, servers, books, isMoving, location ->
        state.copy(servers = servers, downloads = books, isMovingBooks = isMoving, location = location)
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

    /**
     * Shows the page of a server and asks the server how it is.
     */
    fun openServer(scope: CoroutineScope, serverId: String) {
        _state.update { it.copy(page = AudiobookServerPage(serverId)) }
        checkConnection(scope)
    }

    fun checkConnection(scope: CoroutineScope) {
        val page = _state.value.page ?: return
        if (page.connection == AudiobookshelfConnection.CHECKING) return
        scope.launch { refreshConnection(page.serverId) }
    }

    fun openAddressForm() = _state.update { it.copy(form = AudiobookshelfForm(AudiobookshelfFormKind.ADDRESS)) }

    fun openSecondAddressForm(current: String?) = _state.update {
        it.copy(form = AudiobookshelfForm(AudiobookshelfFormKind.SECOND_ADDRESS, address = current.orEmpty()))
    }

    fun openPasswordForm() = _state.update { it.copy(form = AudiobookshelfForm(AudiobookshelfFormKind.PASSWORD)) }

    fun closeForm() = _state.update { it.copy(form = null) }

    fun openField(field: Int?) = updateForm { it.copy(openField = field) }

    fun setAddress(address: String) = updateForm { it.copy(address = address, errorRes = null) }

    fun setUsername(username: String) = updateForm { it.copy(username = username, errorRes = null) }

    fun setPassword(password: String) = updateForm { it.copy(password = password, errorRes = null) }

    /**
     * Sends the open form. [onAdded] gets the id of a server whose address was accepted, which is one
     * already there when the address is another way to it. [onSaved] runs once a password or a second
     * address was accepted.
     */
    fun submitForm(scope: CoroutineScope, onAdded: (serverId: String) -> Unit, onSaved: () -> Unit) {
        val form = _state.value.form ?: return
        if (form.isBusy) return
        when (form.kind) {
            AudiobookshelfFormKind.ADDRESS -> addServer(scope, form.address.trim(), onAdded)
            AudiobookshelfFormKind.SECOND_ADDRESS -> saveSecondAddress(scope, form.address.trim(), onSaved)
            AudiobookshelfFormKind.PASSWORD -> signIn(scope, form.username.trim(), form.password, onSaved)
        }
    }

    fun startBrowserSignIn(scope: CoroutineScope) {
        val page = _state.value.page ?: return
        if (page.isBrowserSignInRunning) return
        val serverId = page.serverId
        updatePage(serverId) { it.copy(isBrowserSignInRunning = true, errorRes = null) }
        scope.launch {
            val answer = browserAccount(serverId)
            updatePage(serverId) { it.copy(isBrowserSignInRunning = false) }
            _state.update { it.copy(opensLoginPage = false) }
            answer
                .onSuccess { if (it != null) storeAccount(serverId, it) }
                .onFailure { error -> updatePage(serverId) { it.copy(errorRes = messageFor(error)) } }
        }
    }

    fun loginPageOpened() = _state.update { it.copy(opensLoginPage = false) }

    /**
     * Asks whether to sign out of the open server or remove it, and tries to send what it is owed
     * in the meantime.
     */
    fun requestExit(scope: CoroutineScope, exit: AudiobookServerExit) {
        val serverId = _state.value.page?.serverId ?: return
        scope.launch {
            val stored = downloads.downloads.value.count { it.ref.serverId == serverId }
            val unsent = repository.unsentBooks(serverId)
            _state.update { it.copy(leaving = AudiobookServerLeaving(serverId, exit, stored, unsent)) }
            if (unsent == 0) return@launch
            repository.sendPending(serverId)
            val left = repository.unsentBooks(serverId)
            _state.update { state ->
                state.copy(leaving = state.leaving?.let { if (it.serverId == serverId) it.copy(unsentBooks = left) else it })
            }
        }
    }

    fun cancelExit() = _state.update { it.copy(leaving = null) }

    fun confirmExit(scope: CoroutineScope, onRemoved: () -> Unit) {
        val leaving = _state.value.leaving ?: return
        cancelExit()
        scope.launch {
            when (leaving.exit) {
                AudiobookServerExit.SIGN_OUT -> {
                    session.signOut(leaving.serverId)
                    refreshConnection(leaving.serverId)
                }
                AudiobookServerExit.REMOVE ->
                    if (removal.remove(leaving.serverId)) {
                        onRemoved()
                    } else {
                        notifications.showError(NotificationText.Res(R.string.settings_audiobookshelf_remove_error))
                    }
            }
        }
    }

    private suspend fun reachableAddress(serverId: String): String? =
        servers.account(serverId)?.server?.let { routes.addressOf(it) }

    private suspend fun browserAccount(serverId: String): Result<AudiobookshelfAccount?> {
        val address = reachableAddress(serverId) ?: return Result.failure(AudiobookshelfOutOfReachException())
        browserSignIn.begin(address).onFailure { return Result.failure(it) }
        _state.update { it.copy(opensLoginPage = true) }
        return browserSignIn.finish()
    }

    private fun addServer(scope: CoroutineScope, typed: String, onAdded: (String) -> Unit) {
        if (typed.isBlank()) {
            updateForm { it.copy(errorRes = R.string.settings_audiobookshelf_address_error_empty) }
            return
        }
        updateForm { it.copy(isBusy = true, errorRes = null) }
        scope.launch {
            val address = ServerAddress.resolve(typed) { api.status(it).isSuccess }
            api.status(address)
                .onSuccess { server ->
                    val known = routes.knownServerAt(server.address)
                    known?.let { servers.setSecondAddress(it.id, server.address) }
                    val serverId = known?.id ?: servers.add(server.address)
                    if (_state.value.form?.kind != AudiobookshelfFormKind.ADDRESS) return@onSuccess
                    closeForm()
                    onAdded(serverId)
                }
                .onFailure { error -> updateForm { it.copy(isBusy = false, errorRes = messageFor(error)) } }
        }
    }

    private fun saveSecondAddress(scope: CoroutineScope, typed: String, onSaved: () -> Unit) {
        val serverId = _state.value.page?.serverId ?: return
        updateForm { it.copy(isBusy = true, errorRes = null) }
        scope.launch {
            val server = servers.account(serverId)?.server ?: return@launch closeForm()
            val resolved = ServerAddress.resolve(typed) { api.status(it).isSuccess }.trimEnd('/')
            val address = api.status(resolved).getOrNull()?.address ?: resolved
            if (address.isNotBlank() && routes.leadsElsewhere(server, address)) {
                updateForm { it.copy(isBusy = false, errorRes = R.string.settings_audiobookshelf_second_error_elsewhere) }
                return@launch
            }
            servers.setSecondAddress(serverId, address.ifBlank { null })
            closeForm()
            onSaved()
            refreshConnection(serverId)
        }
    }

    private fun signIn(scope: CoroutineScope, username: String, password: String, onSignedIn: () -> Unit) {
        if (username.isBlank() || password.isBlank()) {
            updateForm { it.copy(errorRes = R.string.settings_audiobookshelf_password_error_empty) }
            return
        }
        val serverId = _state.value.page?.serverId ?: return
        updateForm { it.copy(isBusy = true, errorRes = null) }
        scope.launch {
            val address = reachableAddress(serverId)
            val answer = if (address == null) {
                Result.failure(AudiobookshelfOutOfReachException())
            } else {
                api.login(address, username, password)
            }
            answer
                .onSuccess { account ->
                    closeForm()
                    onSignedIn()
                    storeAccount(serverId, account)
                }
                .onFailure { error -> updateForm { it.copy(isBusy = false, errorRes = messageFor(error)) } }
        }
    }

    private suspend fun storeAccount(serverId: String, account: AudiobookshelfAccount) {
        val accountId = servers.signIn(serverId, account) ?: return
        updatePage(serverId) { it.copy(serverId = accountId) }
        refreshConnection(accountId)
    }

    private suspend fun refreshConnection(serverId: String) {
        val server = servers.account(serverId)?.server ?: return
        updatePage(serverId) { it.copy(connection = AudiobookshelfConnection.CHECKING, errorRes = null) }
        val address = routes.lookAgain(server) ?: return showFailure(serverId, AudiobookshelfOutOfReachException())
        val status = api.status(address).getOrElse { error -> return showFailure(serverId, error) }
        servers.setVersion(server.address, status.version)
        updatePage(serverId) {
            it.copy(
                reachedAt = address,
                version = status.version,
                allowsPassword = status.allowsPassword,
                allowsBrowser = status.allowsBrowser,
                browserLoginLabel = status.browserLoginLabel
            )
        }
        val isSignedIn = servers.account(serverId)?.isSignedIn == true
        val count = if (isSignedIn) {
            session.itemCount(serverId).getOrElse { error -> return showFailure(serverId, error) }
        } else {
            null
        }
        updatePage(serverId) { it.copy(connection = AudiobookshelfConnection.CONNECTED, itemCount = count) }
    }

    private fun showFailure(serverId: String, error: Throwable) = updatePage(serverId) {
        it.copy(connection = AudiobookshelfConnection.FAILED, itemCount = null, errorRes = messageFor(error))
    }

    private fun updatePage(serverId: String, change: (AudiobookServerPage) -> AudiobookServerPage) =
        _state.update { state ->
            state.copy(page = state.page?.let { if (it.serverId == serverId) change(it) else it })
        }

    private fun updateForm(change: (AudiobookshelfForm) -> AudiobookshelfForm) =
        _state.update { it.copy(form = it.form?.let(change)) }

    private fun AudiobookshelfServerAccount.toUi() = AudiobookServerUi(
        id = server.id,
        address = server.address,
        userName = server.username,
        isSignedIn = isSignedIn,
        needsSignIn = server.needsSignIn,
        secondAddress = server.secondAddress
    )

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
