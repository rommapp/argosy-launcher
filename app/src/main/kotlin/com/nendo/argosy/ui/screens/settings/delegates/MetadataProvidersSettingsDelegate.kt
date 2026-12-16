package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.metadata.IgdbCredentialResult
import com.nendo.argosy.data.metadata.IgdbCredentialVerifier
import com.nendo.argosy.data.metadata.LocalMetadataService
import com.nendo.argosy.data.metadata.LocalRescanMode
import com.nendo.argosy.data.metadata.LocalRescanResult
import com.nendo.argosy.data.metadata.MissingCheckOutcome
import com.nendo.argosy.data.preferences.MetadataProviderPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.RAWebApiKeyRepository
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.screens.settings.IgdbConnectionStatus
import com.nendo.argosy.ui.screens.settings.IgdbCredentialEditor
import com.nendo.argosy.ui.screens.settings.IgdbCredentialField
import com.nendo.argosy.ui.screens.settings.IgdbEditorAction
import com.nendo.argosy.ui.screens.settings.MetadataProvidersState
import com.nendo.argosy.ui.screens.settings.RescanNotice
import com.nendo.argosy.ui.util.ClipboardTextReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The metadata sources section: IGDB credentials and their verified status, the free-source
 * toggles, and the refresh job's progress.
 */
class MetadataProvidersSettingsDelegate @Inject constructor(
    private val prefsRepository: UserPreferencesRepository,
    private val providerPrefs: MetadataProviderPreferencesRepository,
    private val verifier: IgdbCredentialVerifier,
    private val metadataService: LocalMetadataService,
    private val clipboard: ClipboardTextReader
) {
    private val _state = MutableStateFlow(MetadataProvidersState())
    val state: StateFlow<MetadataProvidersState> = _state.asStateFlow()

    private var verifyJob: Job? = null

    fun initialize(scope: CoroutineScope) {
        scope.launch {
            prefsRepository.userPreferences
                .map { StoredProviders(it.metadataProviders.igdbClientId, it.metadataProviders.igdbClientSecret, it.metadataProviders.hasheousEnabled, it.metadataProviders.libretroThumbnailsEnabled) }
                .distinctUntilChanged()
                .collect { stored -> _state.update { it.withStored(stored) } }
        }
        scope.launch {
            metadataService.progress.collect { progress ->
                _state.update {
                    it.copy(
                        refreshRunning = progress.running && !progress.rescan,
                        rescanRunning = progress.running && progress.rescan,
                        refreshEvaluated = progress.evaluated,
                        refreshTotal = progress.total
                    )
                }
            }
        }
        scope.launch {
            metadataService.lastRescan.collect { result ->
                _state.update { it.copy(rescanNotice = result.toNotice()) }
            }
        }
        scope.launch {
            prefsRepository.userPreferences
                .map { !it.storage.romStoragePath.isNullOrBlank() }
                .distinctUntilChanged()
                .collect { set -> _state.update { it.copy(romFolderSet = set) } }
        }
    }

    fun openScanChooser() {
        _state.update { state ->
            if (state.jobRunning || !state.romFolderSet) state
            else state.copy(showScanChooser = true, scanChooserFocus = 0)
        }
    }

    fun closeScanChooser() {
        _state.update { it.copy(showScanChooser = false) }
    }

    fun moveScanChooser(delta: Int) {
        _state.update { it.copy(scanChooserFocus = (it.scanChooserFocus + delta).mod(LocalRescanMode.entries.size)) }
    }

    fun confirmScanChooser() {
        chooseScanMode(LocalRescanMode.entries[_state.value.scanChooserFocus])
    }

    fun chooseScanMode(mode: LocalRescanMode) {
        _state.update { it.copy(showScanChooser = false) }
        metadataService.rescan(mode)
    }

    fun verifyStored(scope: CoroutineScope) {
        verifyJob?.cancel()
        verifyJob = scope.launch {
            val prefs = prefsRepository.userPreferences.first()
            val clientId = prefs.metadataProviders.igdbClientId?.trim().orEmpty()
            val secret = prefs.metadataProviders.igdbClientSecret?.trim().orEmpty()
            if (clientId.isEmpty() || secret.isEmpty()) {
                _state.update { it.copy(igdbStatus = IgdbConnectionStatus.NOT_SET_UP) }
                return@launch
            }
            _state.update { it.copy(igdbStatus = IgdbConnectionStatus.CHECKING) }
            val result = withContext(Dispatchers.IO) { verifier.verify(clientId, secret) }
            _state.update { it.copy(igdbStatus = result.toStatus()) }
        }
    }

    fun setHasheousEnabled(scope: CoroutineScope, enabled: Boolean) {
        _state.update { it.copy(hasheousEnabled = enabled) }
        scope.launch { providerPrefs.setHasheousEnabled(enabled) }
    }

    fun setLibretroThumbnailsEnabled(scope: CoroutineScope, enabled: Boolean) {
        _state.update { it.copy(libretroThumbnailsEnabled = enabled) }
        scope.launch { providerPrefs.setLibretroThumbnailsEnabled(enabled) }
    }

    fun refresh() {
        if (_state.value.jobRunning) return
        metadataService.refresh()
    }

    fun openEditor(field: IgdbCredentialField) {
        _state.update { state ->
            val stored = when (field) {
                IgdbCredentialField.CLIENT_ID -> state.igdbClientId.isNotBlank()
                IgdbCredentialField.SECRET -> state.hasIgdbSecret
            }
            state.copy(
                igdbEditor = IgdbCredentialEditor(
                    field = field,
                    actions = IgdbCredentialEditor.actionsFor(stored),
                    draft = if (field == IgdbCredentialField.CLIENT_ID) state.igdbClientId else ""
                )
            )
        }
    }

    fun closeEditor() {
        _state.update { it.copy(igdbEditor = null) }
    }

    fun setDraft(text: String) {
        updateEditor { it.copy(draft = text, clipboardEmpty = false) }
    }

    fun moveEditorRow(row: TextEntryRow) {
        updateEditor { it.copy(row = row) }
    }

    fun moveEditorButton(delta: Int) {
        updateEditor { editor ->
            if (editor.row != TextEntryRow.BUTTONS) editor
            else editor.copy(buttonIndex = (editor.buttonIndex + delta).mod(editor.actions.size))
        }
    }

    /**
     * The A press inside the editor: on the field it reopens the keyboard, on a button it runs it.
     */
    fun confirmEditor(scope: CoroutineScope) {
        val editor = _state.value.igdbEditor ?: return
        val action = editor.focusedAction
        if (action == null) {
            updateEditor { it.copy(keyboardRequest = it.keyboardRequest + 1) }
            return
        }
        runEditorAction(scope, action)
    }

    fun runEditorAction(scope: CoroutineScope, action: IgdbEditorAction) {
        val editor = _state.value.igdbEditor ?: return
        when (action) {
            IgdbEditorAction.PASTE -> paste()
            IgdbEditorAction.CLEAR -> store(scope, editor.field, null)
            IgdbEditorAction.CANCEL -> closeEditor()
            IgdbEditorAction.SAVE -> editor.draft.trim().takeIf { it.isNotEmpty() }?.let { store(scope, editor.field, it) }
        }
    }

    private fun paste() {
        val text = clipboard.read()?.trim()?.takeIf { it.isNotEmpty() }
        updateEditor { editor ->
            if (text == null) editor.copy(clipboardEmpty = true)
            else editor.copy(draft = text, clipboardEmpty = false)
        }
    }

    private fun store(scope: CoroutineScope, field: IgdbCredentialField, value: String?) {
        _state.update { it.copy(igdbEditor = null) }
        scope.launch {
            val prefs = prefsRepository.userPreferences.first()
            when (field) {
                IgdbCredentialField.CLIENT_ID -> providerPrefs.setIgdbCredentials(value, prefs.metadataProviders.igdbClientSecret)
                IgdbCredentialField.SECRET -> providerPrefs.setIgdbCredentials(prefs.metadataProviders.igdbClientId, value)
            }
            verifyStored(scope)
        }
    }

    private fun updateEditor(transform: (IgdbCredentialEditor) -> IgdbCredentialEditor) {
        _state.update { state ->
            val editor = state.igdbEditor ?: return@update state
            state.copy(igdbEditor = transform(editor))
        }
    }

    private fun MetadataProvidersState.withStored(stored: StoredProviders): MetadataProvidersState {
        val clientId = stored.clientId?.trim().orEmpty()
        val secret = stored.secret?.trim().orEmpty()
        val configured = clientId.isNotEmpty() && secret.isNotEmpty()
        return copy(
            igdbClientId = clientId,
            hasIgdbSecret = secret.isNotEmpty(),
            igdbSecretSuffix = RAWebApiKeyRepository.lastCharsOf(secret),
            igdbStatus = when {
                !configured -> IgdbConnectionStatus.NOT_SET_UP
                igdbStatus == IgdbConnectionStatus.NOT_SET_UP -> IgdbConnectionStatus.CHECKING
                else -> igdbStatus
            },
            hasheousEnabled = stored.hasheousEnabled,
            libretroThumbnailsEnabled = stored.libretroThumbnailsEnabled
        )
    }

    private data class StoredProviders(
        val clientId: String?,
        val secret: String?,
        val hasheousEnabled: Boolean,
        val libretroThumbnailsEnabled: Boolean
    )
}

internal fun LocalRescanResult?.toNotice(): RescanNotice = when (this) {
    null -> RescanNotice.NONE
    LocalRescanResult.NoRomFolder -> RescanNotice.NO_FOLDER
    is LocalRescanResult.Completed -> when (missing.outcome) {
        MissingCheckOutcome.CHECKED -> RescanNotice.NONE
        MissingCheckOutcome.FOLDER_UNREACHABLE -> RescanNotice.FOLDER_UNREACHABLE
        MissingCheckOutcome.ALL_MISSING -> RescanNotice.ALL_MISSING
    }
}

internal fun IgdbCredentialResult.toStatus(): IgdbConnectionStatus = when (this) {
    IgdbCredentialResult.Valid -> IgdbConnectionStatus.CONNECTED
    IgdbCredentialResult.Invalid -> IgdbConnectionStatus.INVALID
    IgdbCredentialResult.NetworkError -> IgdbConnectionStatus.UNREACHABLE
}
