package com.nendo.argosy.data.social.milestones

import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.preferences.MilestonePreferencesRepository
import com.nendo.argosy.data.preferences.PinChange
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UnsentMilestones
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
import kotlinx.coroutines.flow.updateAndGet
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

    @Volatile
    private var ownerId: String? = null
    private val unsent = MutableStateFlow(UnsentMilestones())
    private val storingUnsent = Mutex()
    private val sendingPins = Mutex()

    @Volatile
    private var serverPins: List<String>? = null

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

    private val _pinsRefused = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    /**
     * Each time the server was there and didn't take a change of the pins.
     */
    val pinsRefused: SharedFlow<Unit> = _pinsRefused.asSharedFlow()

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
                MilestoneWire.PINS_CHANGED -> MilestoneWire.pins(message.payload)?.let {
                    serverPins = it
                    changeUnsent { unsent -> unsent.copy(pins = null) }
                    applyPins(it)
                }
            }
        }
    }

    private suspend fun onAccount(userId: String?, isConnected: Boolean) {
        if (userId != ownerId) {
            _own.value = null
            _friends.value = emptyMap()
            serverPins = null
            storingUnsent.withLock {
                unsent.value = userId?.let { preferences.unsent(it) } ?: UnsentMilestones()
                ownerId = userId
            }
        }
        if (userId == null) return
        val stored = if (_own.value == null) preferences.storedList(userId) else null
        _own.update { (it ?: stored)?.copy(isLive = false) }
        if (isConnected) {
            sendSeenAgain()
            if (refreshOwn() != null) sendPins()
        }
    }

    private suspend fun sendSeenAgain() {
        val seen = unsent.value.seen
        if (seen.isNotEmpty() && markSeen(seen) != null) changeUnsent { it.copy(seen = it.seen - seen) }
    }

    private suspend fun changeUnsent(change: (UnsentMilestones) -> UnsentMilestones) {
        unsent.update(change)
        withContext(NonCancellable) {
            storingUnsent.withLock { ownerId?.let { preferences.storeUnsent(it, unsent.value) } }
        }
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
        serverPins = list.pinned
        changeUnsent { if (it.pins?.basedOn?.contains(list.pinned) == false) it.copy(pins = null) else it }
        val own = list.copy(pinned = unsent.value.pins?.keys ?: list.pinned)
        keepOwn(userId, OwnMilestones(own, nowMillis(), isLive = true))
        return own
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
     * again on the next connection, also after the app was closed.
     */
    fun reportSeen(steps: Collection<MilestoneStepKey>) {
        if (steps.isEmpty()) return
        scope.launch {
            changeUnsent { it.copy(seen = it.seen + steps) }
            if (markSeen(steps) != null) changeUnsent { it.copy(seen = it.seen - steps.toSet()) }
        }
    }

    /**
     * Pins [keys] in this order. The list shows them at once. When the connection was lost they are
     * sent on the next one, also after the app was closed, unless the pins were changed elsewhere
     * meanwhile. When the server was there and didn't take them they go back and [pinsRefused] says so.
     */
    fun changePins(keys: List<String>) {
        val known = serverPins
        if (_own.value?.isLive != true || known == null) {
            _pinsRefused.tryEmit(Unit)
            return
        }
        unsent.update { before ->
            val basedOn = before.pins?.let { it.basedOn + setOf(it.keys) } ?: setOf(known)
            before.copy(pins = PinChange(keys, basedOn))
        }
        _own.update { own -> own?.copy(list = own.list.copy(pinned = keys)) }
        scope.launch {
            changeUnsent { it }
            applyPins(keys)
            sendPins()
        }
    }

    private suspend fun sendPins() = sendingPins.withLock {
        if (_own.value?.isLive != true) return
        val change = unsent.value.pins ?: return
        val answer = ask(MilestoneWire.SET_PINS, MilestoneWire.pinsPayload(change.keys), MilestoneWire.PINS_SET)
        if (answer == Answer.ConnectionLost) return
        val taken = (answer as? Answer.Payload)?.payload?.let(MilestoneWire::pins)
        val isOverruled = unsent.value.pins == null
        if (taken != null) serverPins = taken
        changeUnsent { now ->
            val newer = now.pins?.takeIf { it != change }
            now.copy(pins = if (taken == null) newer else newer?.copy(basedOn = setOf(taken)))
        }
        serverPins?.let { applyPins(it) }
        if (taken == null && !isOverruled) _pinsRefused.emit(Unit)
    }

    private suspend fun applyPins(keys: List<String>) = changeOwn { it.copy(pinned = unsent.value.pins?.keys ?: keys) }

    private suspend fun changeOwn(change: (MilestoneList) -> MilestoneList) {
        val userId = signedInUserId.first() ?: return
        _own.updateAndGet { own -> own?.copy(list = change(own.list)) }?.let { store(userId, it) }
    }

    private suspend fun keepOwn(userId: String, own: OwnMilestones) {
        _own.value = own
        store(userId, own)
    }

    private suspend fun store(userId: String, own: OwnMilestones) {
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
