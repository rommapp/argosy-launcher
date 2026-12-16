package com.nendo.argosy.ui.screens.quaypass

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.local.entity.QuayPassEncounterEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.quaypass.QuayPassLedController
import com.nendo.argosy.data.quaypass.QuayPassRepository
import com.nendo.argosy.data.quaypass.QuayPassService
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.FriendshipStatus
import com.nendo.argosy.data.social.QuayPassCheckin
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class CheckInCard(
    val key: String,
    val accountId: String?,
    val username: String,
    val displayName: String?,
    val avatarPngBase64: String?,
    val greeting: String?,
    val lastGameTitle: String?,
    val coverThumbUrl: String?,
    val encounteredAt: Instant,
    val meetCount: Int,
    val isFriend: Boolean,
    val isBlocked: Boolean,
    val requestSent: Boolean,
    val requestReceived: Boolean
) {
    val action: CheckInAction?
        get() = when {
            accountId == null || isBlocked || isFriend || requestSent -> null
            requestReceived -> CheckInAction.ACCEPT
            else -> CheckInAction.ADD_FRIEND
        }
}

enum class CheckInAction { ACCEPT, ADD_FRIEND }

data class ArrivalPopup(
    val name: String,
    val greeting: String?,
    val avatarPngBase64: String?
)

internal fun checkInGridStep(index: Int, dx: Int, dy: Int, count: Int, columns: Int): Int? {
    if (index !in 0 until count || columns < 1) return null
    if (dx != 0) {
        val target = index + dx
        return target.takeIf { it in 0 until count && it / columns == index / columns }
    }
    val target = index + dy * columns
    return when {
        target < 0 -> null
        target < count -> target
        index / columns < (count - 1) / columns -> count - 1
        else -> null
    }
}

data class QuayPassCheckInUiState(
    val focusedIndex: Int = 0,
    val greetingFocused: Boolean = false,
    val pendingArrivals: List<String> = emptyList(),
    val revealedArrivals: Set<String> = emptySet(),
    val rushedArrivals: Set<String> = emptySet(),
    val showGreetingEditor: Boolean = false,
    val ticketAwardPerEncounter: Int = QuayPassCheckInViewModel.TICKETS_PER_ENCOUNTER
) {
    val arrivalSequenceRunning: Boolean get() = pendingArrivals.isNotEmpty()
}

@HiltViewModel
class QuayPassCheckInViewModel @Inject constructor(
    private val repository: QuayPassRepository,
    private val service: QuayPassService,
    private val socialRepository: SocialRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val ledController: QuayPassLedController,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuayPassCheckInUiState())
    val uiState: StateFlow<QuayPassCheckInUiState> = _uiState.asStateFlow()

    private val sessionSentAccountIds = MutableStateFlow<Set<String>>(emptySet())

    private val _arrivals = MutableSharedFlow<ArrivalPopup>(extraBufferCapacity = 8)
    val arrivals: SharedFlow<ArrivalPopup> = _arrivals.asSharedFlow()

    private val encounters: StateFlow<List<QuayPassEncounterEntity>> =
        repository.observeEncounters()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cards: StateFlow<List<CheckInCard>> =
        combine(
            encounters,
            socialRepository.quayPassCheckins,
            socialRepository.friends,
            syncPreferencesRepository.quayPassPendingFriendRequests(),
            sessionSentAccountIds
        ) { encounters, checkins, friends, queued, sessionSent ->
            buildCards(encounters, checkins, friends, queued, sessionSent)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ticketBalance: StateFlow<Int> =
        preferencesRepository.userPreferences
            .map { it.sync.quayPassTicketBalance }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val greeting: StateFlow<String> =
        preferencesRepository.userPreferences
            .map { it.sync.quayPassGreeting ?: "" }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val serviceState: StateFlow<QuayPassService.QuayPassRunState> = service.runState

    fun setGreeting(text: String) {
        viewModelScope.launch {
            syncPreferencesRepository.setQuayPassGreeting(text)
        }
    }

    private val trackedArrivals = mutableSetOf<String>()
    private var arrivalJob: Job? = null

    init {
        socialRepository.requestQuayPassCheckins()
        viewModelScope.launch {
            encounters.collect { list -> onEncountersChanged(list) }
        }
        viewModelScope.launch {
            cards.collect { list ->
                val maxIndex = (list.size - 1).coerceAtLeast(0)
                _uiState.update { it.copy(focusedIndex = it.focusedIndex.coerceIn(0, maxIndex)) }
            }
        }
    }

    private fun buildCards(
        encounters: List<QuayPassEncounterEntity>,
        checkins: List<QuayPassCheckin>,
        friends: List<Friend>,
        queued: Set<String>,
        sessionSent: Set<String>
    ): List<CheckInCard> {
        val acceptedFriends = friends.filter { it.friendshipStatus == FriendshipStatus.ACCEPTED }
        val friendIds = acceptedFriends.mapTo(mutableSetOf()) { it.id }
        val friendAvatarById = acceptedFriends.associate { it.id to it.quayPassAvatar }

        val manifestByAccount = checkins.associateBy { it.userId }

        val localAccounts = encounters.mapNotNullTo(mutableSetOf()) { it.accountId }
        val localCards = encounters.map { enc ->
            val manifest = enc.accountId?.let { manifestByAccount[it] }
            val isFriend = manifest?.isFriend ?: (enc.accountId in friendIds)
            CheckInCard(
                key = enc.credentialFingerprint,
                accountId = enc.accountId,
                username = enc.username,
                displayName = enc.displayName,
                avatarPngBase64 = (if (isFriend) enc.accountId?.let { friendAvatarById[it] } else null)
                    ?: enc.avatarBlobBase64,
                greeting = manifest?.message ?: enc.greeting,
                lastGameTitle = if (manifest != null) manifest.lastGameTitle else enc.lastGameTitle,
                coverThumbUrl = manifest?.coverThumbUrl,
                encounteredAt = enc.encounteredAt,
                meetCount = manifest?.passCount ?: enc.meetCount,
                isFriend = isFriend,
                isBlocked = manifest?.isBlocked ?: false,
                requestSent = manifest?.requestSent
                    ?: (enc.accountId != null && (enc.accountId in sessionSent || enc.accountId in queued)),
                requestReceived = manifest?.requestReceived ?: false
            )
        }

        val manifestOnly = manifestByAccount
            .filterKeys { it !in localAccounts }
            .map { (userId, manifest) ->
                CheckInCard(
                    key = "m:$userId",
                    accountId = userId,
                    username = manifest.username,
                    displayName = manifest.displayName,
                    avatarPngBase64 = (if (manifest.isFriend) friendAvatarById[userId] else null)
                        ?: manifest.avatarPng,
                    greeting = manifest.message,
                    lastGameTitle = manifest.lastGameTitle,
                    coverThumbUrl = manifest.coverThumbUrl,
                    encounteredAt = Instant.ofEpochSecond(manifest.lastMetAtEpochSec),
                    meetCount = manifest.passCount,
                    isFriend = manifest.isFriend,
                    isBlocked = manifest.isBlocked,
                    requestSent = manifest.requestSent,
                    requestReceived = manifest.requestReceived
                )
            }

        return (localCards + manifestOnly).sortedByDescending { it.encounteredAt }
    }

    fun createInputHandler(onExit: () -> Unit): InputHandler = object : InputHandler {
        override fun onUp(): InputResult {
            if (_uiState.value.greetingFocused) return InputResult.HANDLED
            if (!stepGrid(dx = 0, dy = -1)) _uiState.update { it.copy(greetingFocused = true) }
            return InputResult.HANDLED
        }

        override fun onDown(): InputResult {
            if (_uiState.value.greetingFocused) {
                if (cards.value.isNotEmpty()) _uiState.update { it.copy(greetingFocused = false) }
                return InputResult.HANDLED
            }
            stepGrid(dx = 0, dy = 1)
            return InputResult.HANDLED
        }

        override fun onLeft(): InputResult {
            if (_uiState.value.greetingFocused) return InputResult.UNHANDLED
            return if (stepGrid(dx = -1, dy = 0)) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onRight(): InputResult {
            if (!_uiState.value.greetingFocused) stepGrid(dx = 1, dy = 0)
            return InputResult.HANDLED
        }

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            if (state.greetingFocused) {
                if (!state.arrivalSequenceRunning) openGreetingEditor()
                return InputResult.HANDLED
            }
            return if (activateCard(state.focusedIndex)) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onSecondaryAction(): InputResult {
            if (!_uiState.value.arrivalSequenceRunning) openGreetingEditor()
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            onExit()
            return InputResult.HANDLED
        }
    }

    fun openGreetingEditor() = _uiState.update { it.copy(showGreetingEditor = true) }

    fun dismissGreetingEditor() = _uiState.update { it.copy(showGreetingEditor = false) }

    private fun stepGrid(dx: Int, dy: Int): Boolean {
        val target = checkInGridStep(
            index = _uiState.value.focusedIndex,
            dx = dx,
            dy = dy,
            count = cards.value.size,
            columns = ComponentDefaults.CheckIn.columns
        ) ?: return false
        _uiState.update { it.copy(focusedIndex = target) }
        return true
    }

    fun onCardTapped(index: Int) {
        if (index in cards.value.indices) {
            _uiState.update { it.copy(focusedIndex = index, greetingFocused = false) }
        }
        activateCard(index)
    }

    fun activateCard(index: Int): Boolean {
        if (_uiState.value.arrivalSequenceRunning) {
            rushArrivals()
            return true
        }
        val card = cards.value.getOrNull(index) ?: return false
        val accountId = card.accountId ?: return false
        return when (card.action) {
            null -> false
            CheckInAction.ACCEPT -> {
                socialRepository.acceptFriend(accountId)
                socialRepository.requestQuayPassCheckins()
                true
            }
            CheckInAction.ADD_FRIEND -> {
                if (socialRepository.isConnected()) {
                    if (socialRepository.sendFriendRequest(accountId)) {
                        sessionSentAccountIds.update { it + accountId }
                    }
                } else {
                    viewModelScope.launch {
                        syncPreferencesRepository.addQuayPassPendingFriendRequest(accountId)
                    }
                }
                true
            }
        }
    }

    fun rushArrivals() {
        arrivalJob?.cancel()
        var rushed: List<String> = emptyList()
        _uiState.update {
            rushed = it.pendingArrivals
            it.copy(
                pendingArrivals = emptyList(),
                revealedArrivals = it.revealedArrivals + it.pendingArrivals,
                rushedArrivals = it.rushedArrivals + it.pendingArrivals
            )
        }
        rushed.forEach { fingerprint ->
            viewModelScope.launch { repository.markSeen(fingerprint) }
        }
    }

    fun markAllSeen() {
        viewModelScope.launch { repository.markAllSeen() }
    }

    fun delete(fingerprint: String) {
        viewModelScope.launch { repository.deleteEncounter(fingerprint) }
    }

    private fun onEncountersChanged(list: List<QuayPassEncounterEntity>) {
        val fresh = list.filter { !it.seenByUser && it.credentialFingerprint !in trackedArrivals }
        if (fresh.isNotEmpty()) {
            trackedArrivals.addAll(fresh.map { it.credentialFingerprint })
            _uiState.update { it.copy(pendingArrivals = it.pendingArrivals + fresh.map { e -> e.credentialFingerprint }) }
            startArrivalSequence()
            fresh.forEach { _arrivals.tryEmit(it.toArrivalPopup()) }
            ledController.playNewPassAnimation()
        }
    }


    private fun QuayPassEncounterEntity.toArrivalPopup() = ArrivalPopup(
        name = displayName ?: "@$username",
        greeting = greeting,
        avatarPngBase64 = avatarBlobBase64
    )

    private fun startArrivalSequence() {
        if (arrivalJob?.isActive == true) return
        arrivalJob = viewModelScope.launch {
            while (true) {
                val next = _uiState.value.pendingArrivals.firstOrNull() ?: break
                _uiState.update {
                    it.copy(
                        pendingArrivals = it.pendingArrivals - next,
                        revealedArrivals = it.revealedArrivals + next,
                        rushedArrivals = it.rushedArrivals - next
                    )
                }
                viewModelScope.launch { repository.markSeen(next) }
                delay(ARRIVAL_STAGGER_MS)
            }
        }
    }

    companion object {
        const val TICKETS_PER_ENCOUNTER = 1
        private val ARRIVAL_STAGGER_MS = MotionTokens.Tween.fastMs.toLong()
    }
}
