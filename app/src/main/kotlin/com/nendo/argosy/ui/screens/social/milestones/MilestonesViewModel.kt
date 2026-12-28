package com.nendo.argosy.ui.screens.social.milestones

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeGlyph
import com.nendo.argosy.core.notification.Notification
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.milestones.MilestoneRepository
import com.nendo.argosy.data.social.milestones.MilestoneStepKey
import com.nendo.argosy.data.social.milestones.OwnMilestones
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.social.NavDirection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PINS_FULL_KEY = "milestone-pins-full"

@HiltViewModel
class MilestonesViewModel @Inject constructor(
    private val repository: MilestoneRepository,
    private val socialRepository: SocialRepository,
    private val syncPreferences: SyncPreferencesRepository,
    private val notificationManager: NotificationManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val userId: String? = savedStateHandle.get<String>(Screen.Milestones.ARG_USER_ID)?.ifBlank { null }

    private val _uiState = MutableStateFlow(MilestonePageState(isOwn = userId == null))
    val uiState: StateFlow<MilestonePageState> = _uiState.asStateFlow()

    private var columns = 1
    private val seenOnPage = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            combine(
                repository.own,
                repository.friends,
                syncPreferences.preferences.map { it.socialUserId }.distinctUntilChanged(),
                ::Triple
            ).collect { (own, friends, ownerId) ->
                val isOwn = userId == null || userId == ownerId
                _uiState.update {
                    it.copy(
                        isOwn = isOwn,
                        list = if (isOwn) own?.list else friends[userId],
                        ownList = own?.list,
                        isLive = own?.isLive == true,
                        updatedAtMillis = own?.updatedAtMillis.takeIf { isOwn },
                        gap = when {
                            ownerId == null -> MilestoneGap.SIGNED_OUT
                            it.gap == MilestoneGap.SIGNED_OUT -> MilestoneGap.LOADING
                            else -> it.gap
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(socialRepository.friends, socialRepository.userProfile) { friends, profile ->
                friends.firstOrNull { it.id == userId }?.displayName
                    ?: profile?.user?.takeIf { it.id == userId }?.displayName
            }.distinctUntilChanged().collect { name -> _uiState.update { it.copy(ownerName = name) } }
        }
        viewModelScope.launch {
            repository.own.map { it?.isLive == true }.distinctUntilChanged().collect { load() }
        }
    }

    private suspend fun load() {
        val ownerId = syncPreferences.preferences.first().socialUserId ?: return
        if (userId == null || userId == ownerId) {
            if (repository.own.value == null) repository.refreshOwn()
        } else {
            repository.requestFriend(userId)
        }
        _uiState.update { if (it.gap == MilestoneGap.LOADING) it.copy(gap = MilestoneGap.UNREACHABLE) else it }
    }

    fun setColumns(count: Int) {
        columns = count
    }

    /**
     * Remembers which milestones were on the screen. Leaving the page marks only those as seen.
     */
    fun onShown(keys: Collection<String>) {
        seenOnPage += keys
    }

    override fun onCleared() {
        reportSeen(seenOnPage)
    }

    private fun reportSeen(keys: Collection<String>) {
        val state = _uiState.value
        if (state.isOwn) repository.reportSeen(state.list?.unseen.orEmpty().filter { it.key in keys })
    }

    fun enterTouchMode() {
        _uiState.update { if (it.isTouchMode) it else it.copy(isTouchMode = true) }
    }

    fun exitTouchMode() {
        _uiState.update { if (it.isTouchMode) it.copy(isTouchMode = false) else it }
    }

    fun move(direction: NavDirection) {
        val state = _uiState.value
        val key = state.focused?.key ?: return
        if (state.isLifted) {
            val at = state.pins.indexOf(key)
            when (direction) {
                NavDirection.LEFT -> moveLifted(at - 1)
                NavDirection.RIGHT -> moveLifted(at + 1)
                else -> Unit
            }
        } else {
            focus(milestoneNeighbor(state.sections, key, direction, columns))
        }
    }

    private fun focus(key: String) {
        val before = _uiState.value.focused?.key
        if (before != null && before != key) reportSeen(listOf(before))
        _uiState.update { it.copy(focusedKey = key) }
    }

    /**
     * A tap on [key]. While a pin is lifted, a tap on another pin moves it there.
     */
    fun tap(key: String, opensDetail: Boolean) {
        enterTouchMode()
        val state = _uiState.value
        if (state.isLifted) {
            if (key in state.pins) moveLifted(state.pins.indexOf(key))
            return
        }
        focus(key)
        if (opensDetail) openDetail()
    }

    fun openDetail() {
        _uiState.update { if (it.focused == null) it else it.copy(focusedKey = it.focused?.key, isDetailOpen = true) }
    }

    fun closeDetail() {
        _uiState.value.focused?.key?.let { reportSeen(listOf(it)) }
        _uiState.update { it.copy(isDetailOpen = false) }
    }

    fun togglePin() {
        val state = _uiState.value
        val key = state.focused?.key ?: return
        if (!state.canPin || state.isLifted) return
        val limit = state.list?.maxPins ?: 0
        when {
            state.isFocusedPinned -> savePins(state.pins - key)
            state.pins.size < limit -> savePins(state.pins + key)
            else -> sayPinsAreFull(state.pins.size, limit)
        }
        _uiState.update { it.copy(focusedKey = key) }
    }

    private fun sayPinsAreFull(used: Int, limit: Int) {
        notificationManager.dismissByKey(PINS_FULL_KEY)
        notificationManager.post(
            Notification(
                key = PINS_FULL_KEY,
                title = NotificationText.Res(R.string.milestone_pins_full_title, listOf(used, limit)),
                subtitle = NotificationText.Res(R.string.milestone_pins_full_body),
                glyph = NoticeGlyph.PIN
            )
        )
    }

    fun lift() {
        _uiState.update { state ->
            val key = state.focused?.key
            if (!state.canReorder || state.isLifted) state else state.copy(focusedKey = key, liftedOrder = state.pins)
        }
    }

    private fun moveLifted(index: Int) {
        _uiState.update { state ->
            val key = state.focused?.key
            val order = state.liftedOrder
            if (key == null || order == null) state else state.copy(liftedOrder = movedPin(order, key, index))
        }
    }

    fun drop() {
        val state = _uiState.value
        val order = state.liftedOrder ?: return
        _uiState.update { it.copy(liftedOrder = null, list = it.list?.copy(pinned = order)) }
        if (order != state.list?.pinned) savePins(order)
    }

    fun cancelLift() {
        _uiState.update { it.copy(liftedOrder = null) }
    }

    private fun savePins(keys: List<String>) {
        viewModelScope.launch {
            if (!repository.setPins(keys)) {
                notificationManager.show(title = NotificationText.Res(R.string.milestone_pins_failed), type = NotificationType.ERROR)
            }
        }
    }
}
