package com.nendo.argosy.data.social.milestones

import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.preferences.MilestonePreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.ArgosSocialService.ConnectionState
import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "MilestoneRepository"
private const val ANSWER_TIMEOUT_MS = 8_000L
private const val UNKNOWN_TYPE = "unknown_type"

/**
 * The player's milestones and their friends'. [own] is null when nobody is signed in, and when the
 * server has no milestones.
 */
@Singleton
class MilestoneRepository internal constructor(
    private val service: ArgosSocialService,
    private val preferences: MilestonePreferencesRepository,
    private val signedInUserId: Flow<String?>,
    private val scope: CoroutineScope,
    private val answerTimeoutMs: Long = ANSWER_TIMEOUT_MS,
    private val nowMillis: () -> Long
) {
    @Inject
    constructor(
        service: ArgosSocialService,
        preferences: MilestonePreferencesRepository,
        syncPreferences: SyncPreferencesRepository
    ) : this(
        service = service,
        preferences = preferences,
        signedInUserId = syncPreferences.preferences.map { it.socialUserId },
        scope = SafeCoroutineScope(Dispatchers.IO, TAG),
        nowMillis = System::currentTimeMillis
    )

    private val requests = Mutex()
    private var ownerId: String? = null
    private val unsentSeen = MutableStateFlow<Set<MilestoneStepKey>>(emptySet())

    @Volatile
    private var unsentPins: List<String>? = null

    private val _own = MutableStateFlow<OwnMilestones?>(null)
    val own: StateFlow<OwnMilestones?> = _own.asStateFlow()

    private val _friends = MutableStateFlow<Map<String, MilestoneList>>(emptyMap())

    /**
     * The lists asked for with [requestFriend], by user id.
     */
    val friends: StateFlow<Map<String, MilestoneList>> = _friends.asStateFlow()

    private val _reached = MutableSharedFlow<List<ReachedMilestone>>(extraBufferCapacity = 16)

    /**
     * What the server says the player reached while connected.
     */
    val reached: SharedFlow<List<ReachedMilestone>> = _reached.asSharedFlow()

    val noticeMode: Flow<MilestoneNoticeMode> = preferences.noticeMode

    private sealed interface Answer {
        data class Payload(val payload: JSONObject) : Answer
        data object UnknownType : Answer
        data object ConnectionLost : Answer
    }

    fun start() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { observePushes() }
        scope.launch {
            val connected = service.connectionState.map { it is ConnectionState.Connected }
            combine(signedInUserId.distinctUntilChanged(), connected.distinctUntilChanged(), ::Pair)
                .collectLatest { (userId, isConnected) -> onAccount(userId, isConnected) }
        }
    }

    suspend fun setNoticeMode(mode: MilestoneNoticeMode) = preferences.setNoticeMode(mode)

    private suspend fun observePushes() {
        service.incomingMessages.filterIsInstance<IncomingMessage.Milestones>().collect { message ->
            when (message.type) {
                MilestoneWire.REACHED ->
                    MilestoneWire.reached(message.payload).takeIf { it.isNotEmpty() }?.let { _reached.emit(it) }
                MilestoneWire.PINS_CHANGED -> MilestoneWire.pins(message.payload)?.let { applyPins(it) }
            }
        }
    }

    private suspend fun onAccount(userId: String?, isConnected: Boolean) {
        if (userId != ownerId) {
            ownerId = userId
            _own.value = null
            _friends.value = emptyMap()
            unsentSeen.value = emptySet()
            unsentPins = null
        }
        if (userId == null) return
        val known = _own.value ?: preferences.storedList(userId)
        _own.value = known?.copy(isLive = false)
        if (isConnected) {
            sendAgain()
            refreshOwn()
        }
    }

    private suspend fun sendAgain() {
        val seen = unsentSeen.value
        if (markSeen(seen) != null) unsentSeen.update { it - seen }
        val pins = unsentPins ?: return
        if (askForPins(pins) is Answer.Payload && unsentPins == pins) unsentPins = null
    }

    /**
     * Asks for the player's list again. Null when the server gave none.
     */
    suspend fun refreshOwn(): MilestoneList? {
        val userId = signedInUserId.first() ?: return null
        val answer = ask(MilestoneWire.GET, emptyMap(), MilestoneWire.LIST) { !isSomebodyElses(it) }
        if (answer == Answer.UnknownType) {
            Logger.debug(TAG, "The server has no milestones")
            preferences.forgetList()
            _own.value = null
            return null
        }
        val list = (answer as? Answer.Payload)?.payload?.let(MilestoneWire::list) ?: return null
        keepOwn(userId, OwnMilestones(list, nowMillis(), isLive = true))
        return list
    }

    suspend fun requestFriend(userId: String) {
        if (_own.value?.isLive != true) return
        val answer = ask(MilestoneWire.GET, mapOf("user_id" to userId), MilestoneWire.LIST, ::isSomebodyElses)
        val list = (answer as? Answer.Payload)?.payload?.let(MilestoneWire::list) ?: return
        _friends.update { it + (userId to list) }
    }

    /**
     * Marks [steps] as seen. The answer is the ones only this call marked, or null when the server
     * gave none.
     */
    suspend fun markSeen(steps: Collection<MilestoneStepKey>): List<MilestoneStepKey>? {
        if (steps.isEmpty()) return emptyList()
        val answer = ask(MilestoneWire.MARK_SEEN, MilestoneWire.stepsPayload(steps), MilestoneWire.SEEN)
        val marked = (answer as? Answer.Payload)?.payload?.let(MilestoneWire::steps) ?: return null
        changeOwn { it.withSeen(steps) }
        return marked
    }

    /**
     * [markSeen] for a caller that doesn't wait for the answer. Without one, the steps are sent
     * again on the next connection.
     */
    fun reportSeen(steps: Collection<MilestoneStepKey>) {
        if (steps.isEmpty()) return
        unsentSeen.update { it + steps }
        scope.launch { if (markSeen(steps) != null) unsentSeen.update { it - steps.toSet() } }
    }

    /**
     * Pins [keys] in this order. The list shows them at once. They stay and are sent again when the
     * connection was lost, and go back when the server was there and didn't take them.
     */
    suspend fun setPins(keys: List<String>): Boolean {
        val before = _own.value?.takeIf { it.isLive }?.list?.pinned ?: return false
        unsentPins = keys
        applyPins(keys)
        val answer = askForPins(keys)
        if (answer == Answer.ConnectionLost) return true
        val pinned = (answer as? Answer.Payload)?.payload?.let(MilestoneWire::pins)
        if (unsentPins == keys) unsentPins = null
        applyPins(pinned ?: before)
        return pinned != null
    }

    private suspend fun askForPins(keys: List<String>): Answer? =
        ask(MilestoneWire.SET_PINS, MilestoneWire.pinsPayload(keys), MilestoneWire.PINS_SET)

    private suspend fun applyPins(keys: List<String>) = changeOwn { it.copy(pinned = keys) }

    private suspend fun changeOwn(change: (MilestoneList) -> MilestoneList) {
        val userId = signedInUserId.first() ?: return
        val current = _own.value ?: return
        keepOwn(userId, current.copy(list = change(current.list)))
    }

    private suspend fun keepOwn(userId: String, own: OwnMilestones) {
        _own.value = own
        withContext(NonCancellable) { preferences.storeList(userId, own.list, own.updatedAtMillis) }
    }

    private suspend fun ask(
        type: String,
        payload: Map<String, Any?>,
        answerType: String,
        isAnswer: (JSONObject) -> Boolean = { true }
    ): Answer? = requests.withLock {
        withTimeoutOrNull(answerTimeoutMs) {
            coroutineScope {
                val answers = service.incomingMessages.drop(service.incomingMessages.replayCache.size).mapNotNull { message ->
                    when (message) {
                        is IncomingMessage.Error -> Answer.UnknownType.takeIf { message.refuses(type) }
                        is IncomingMessage.Milestones ->
                            message.payload.takeIf { message.type == answerType && isAnswer(it) }?.let(Answer::Payload)
                        else -> null
                    }
                }
                val lost = service.connectionState.filter { it !is ConnectionState.Connected }.map { Answer.ConnectionLost }
                val answer = async(Dispatchers.Unconfined) { merge(answers, lost).first() }
                if (service.isConnected() && service.send(type, payload)) {
                    answer.await()
                } else {
                    answer.cancel()
                    Answer.ConnectionLost
                }
            }
        }
    }

    private fun IncomingMessage.Error.refuses(type: String): Boolean =
        code == UNKNOWN_TYPE && message.substringAfter(':', type).trim() == type

    private fun isSomebodyElses(payload: JSONObject): Boolean =
        MilestoneWire.list(payload)?.milestones?.let { all -> all.isNotEmpty() && all.none { it.count != null } } == true
}
