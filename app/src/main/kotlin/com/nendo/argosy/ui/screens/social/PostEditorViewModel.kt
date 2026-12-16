package com.nendo.argosy.ui.screens.social

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.screens.doodle.GamePickerItem
import com.nendo.argosy.ui.screens.doodle.toGamePickerItems
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PostEditorSection {
    BODY, GAME, VISIBILITY, DISCARD, POST, DOODLE
}

data class PostEditorUiState(
    val body: String = "",
    val bodyKeyboardOpen: Boolean = false,
    val author: SocialUser? = null,
    val currentSection: PostEditorSection = PostEditorSection.BODY,
    val linkedGameId: Int? = null,
    val linkedGameTitle: String? = null,
    val linkedGameCoverPath: String? = null,
    val linkedGamePlayMinutes: Int = 0,
    val isPublic: Boolean = false,
    val isPosting: Boolean = false,
    val showPostConfirm: Boolean = false,
    val postConfirmFocusIndex: Int = 0,
    val showDiscardDialog: Boolean = false,
    val discardFocusIndex: Int = 0,
    val showGamePicker: Boolean = false,
    val gamePickerQuery: String = "",
    val gamePickerResults: List<GamePickerItem> = emptyList(),
    val gamePickerFocusIndex: Int = 0,
    val gamePickerSearchFocused: Boolean = true,
    val gamePickerKeyboardOpen: Boolean = false,
    val doodleData: String? = null,
    val doodleSize: Int? = null
) {
    val canPost: Boolean get() = body.isNotBlank() || doodleData != null
    val hasContent: Boolean get() = body.isNotBlank() || linkedGameId != null || doodleData != null
    val showVisibility: Boolean get() = linkedGameId != null
    val hasDoodle: Boolean get() = doodleData != null
    val anyModal: Boolean get() = showGamePicker || showPostConfirm || showDiscardDialog
}

sealed class PostEditorEvent {
    data object Posted : PostEditorEvent()
    data class Error(val message: String) : PostEditorEvent()
}

private const val TAG = "PostEditorViewModel"
private const val SEARCH_DEBOUNCE_MS = 300L
const val POST_BODY_MAX_LENGTH = 2000
private const val KEEP_EDITING_INDEX = 1

@HiltViewModel
class PostEditorViewModel @Inject constructor(
    private val socialRepository: SocialRepository,
    private val gameRepository: GameRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostEditorUiState())
    val uiState: StateFlow<PostEditorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<PostEditorEvent>()
    val events = _events.asSharedFlow()

    private var gameSearchJob: Job? = null
    private var lastBodySection: PostEditorSection = PostEditorSection.BODY

    init {
        viewModelScope.launch {
            socialRepository.connectionState.collect { connection ->
                _uiState.update { it.copy(author = (connection as? SocialConnectionState.Connected)?.user) }
            }
        }
    }

    fun setBody(text: String) {
        if (text.length <= POST_BODY_MAX_LENGTH) {
            _uiState.update { it.copy(body = text) }
        }
    }

    fun openBodyKeyboard() {
        lastBodySection = PostEditorSection.BODY
        _uiState.update { it.copy(currentSection = PostEditorSection.BODY, bodyKeyboardOpen = true) }
    }

    fun closeBodyKeyboard() {
        _uiState.update { it.copy(bodyKeyboardOpen = false) }
    }

    fun moveSection(direction: NavDirection) {
        _uiState.update { state ->
            val next = postEditorNavigate(state.currentSection, direction, state.showVisibility, lastBodySection)
            if (next != PostEditorSection.DOODLE) lastBodySection = next
            state.copy(currentSection = next)
        }
    }

    fun focusSection(section: PostEditorSection) {
        if (section != PostEditorSection.DOODLE) lastBodySection = section
        _uiState.update { it.copy(currentSection = section) }
    }

    fun togglePublic() {
        _uiState.update { it.copy(isPublic = !it.isPublic) }
    }

    fun showGamePicker() {
        _uiState.update {
            it.copy(
                showGamePicker = true,
                gamePickerQuery = "",
                gamePickerFocusIndex = 0,
                gamePickerSearchFocused = true,
                gamePickerKeyboardOpen = false
            )
        }
        viewModelScope.launch {
            val items = gameRepository.getRecentlyPlayed(10).toGamePickerItems(gameRepository)
            _uiState.update { it.copy(gamePickerResults = items) }
        }
    }

    fun hideGamePicker() {
        _uiState.update { it.copy(showGamePicker = false, gamePickerKeyboardOpen = false) }
    }

    fun openGamePickerKeyboard() {
        _uiState.update { it.copy(gamePickerSearchFocused = true, gamePickerKeyboardOpen = true) }
    }

    fun closeGamePickerKeyboard() {
        _uiState.update { it.copy(gamePickerKeyboardOpen = false) }
    }

    fun updateGamePickerQuery(query: String) {
        _uiState.update { it.copy(gamePickerQuery = query, gamePickerFocusIndex = 0) }
        gameSearchJob?.cancel()
        if (query.isBlank()) {
            viewModelScope.launch {
                val items = gameRepository.getRecentlyPlayed(10).toGamePickerItems(gameRepository)
                _uiState.update { it.copy(gamePickerResults = items) }
            }
            return
        }
        gameSearchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val items = gameRepository.searchForQuickMenu(query, 10).first().toGamePickerItems(gameRepository)
            _uiState.update { it.copy(gamePickerResults = items) }
        }
    }

    fun moveGamePickerFocus(delta: Int) {
        _uiState.update { state ->
            val maxIndex = state.gamePickerResults.size
            val newIndex = (state.gamePickerFocusIndex + delta).coerceIn(0, maxIndex)
            state.copy(gamePickerFocusIndex = newIndex)
        }
    }

    fun focusGamePickerSearch() {
        _uiState.update { it.copy(gamePickerSearchFocused = true) }
    }

    fun focusGamePickerList() {
        _uiState.update { it.copy(gamePickerSearchFocused = false, gamePickerFocusIndex = 0) }
    }

    fun selectGame() {
        val state = _uiState.value
        if (state.gamePickerFocusIndex == 0) {
            clearLinkedGame()
            hideGamePicker()
            return
        }
        val item = state.gamePickerResults.getOrNull(state.gamePickerFocusIndex - 1) ?: return
        setLinkedGame(item.igdbId, item.title, item.coverPath)
        hideGamePicker()
    }

    fun setLinkedGame(gameId: Int?, gameTitle: String?, gameCoverPath: String?) {
        _uiState.update {
            it.copy(
                linkedGameId = gameId,
                linkedGameTitle = gameTitle,
                linkedGameCoverPath = gameCoverPath,
                linkedGamePlayMinutes = 0
            )
        }
        if (gameId == null) return
        viewModelScope.launch {
            val minutes = gameRepository.getByIgdbId(gameId.toLong())?.playTimeMinutes ?: 0
            _uiState.update { if (it.linkedGameId == gameId) it.copy(linkedGamePlayMinutes = minutes) else it }
        }
    }

    fun clearLinkedGame() {
        _uiState.update {
            it.copy(
                linkedGameId = null,
                linkedGameTitle = null,
                linkedGameCoverPath = null,
                linkedGamePlayMinutes = 0,
                isPublic = false
            )
        }
    }

    fun attachDoodle(data: String, size: Int) {
        _uiState.update { it.copy(doodleData = data, doodleSize = size) }
    }

    fun removeDoodle() {
        _uiState.update { it.copy(doodleData = null, doodleSize = null) }
    }

    fun showPostConfirm() {
        _uiState.update { it.copy(showPostConfirm = true, postConfirmFocusIndex = 0) }
    }

    fun hidePostConfirm() {
        _uiState.update { it.copy(showPostConfirm = false) }
    }

    fun movePostConfirmFocus(delta: Int) {
        _uiState.update { state ->
            state.copy(postConfirmFocusIndex = (state.postConfirmFocusIndex + delta).coerceIn(0, 1))
        }
    }

    fun showDiscardDialog() {
        _uiState.update { it.copy(showDiscardDialog = true, discardFocusIndex = KEEP_EDITING_INDEX) }
    }

    fun hideDiscardDialog() {
        _uiState.update { it.copy(showDiscardDialog = false) }
    }

    fun moveDiscardFocus(delta: Int) {
        _uiState.update { state ->
            state.copy(discardFocusIndex = (state.discardFocusIndex + delta).coerceIn(0, 1))
        }
    }

    fun post() {
        val state = _uiState.value
        if (!state.canPost) return

        _uiState.update { it.copy(isPosting = true, showPostConfirm = false) }

        viewModelScope.launch {
            try {
                val sent = socialRepository.createPost(
                    body = state.body,
                    canvasSize = state.doodleSize,
                    doodleData = state.doodleData,
                    igdbId = state.linkedGameId,
                    gameTitle = state.linkedGameTitle,
                    public = state.isPublic
                )
                _uiState.update { it.copy(isPosting = false) }
                if (sent) _events.emit(PostEditorEvent.Posted)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create post", e)
                _uiState.update { it.copy(isPosting = false) }
                _events.emit(PostEditorEvent.Error("Failed to create post"))
            }
        }
    }
}
