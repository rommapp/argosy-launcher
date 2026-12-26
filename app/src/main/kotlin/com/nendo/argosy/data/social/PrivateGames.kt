package com.nendo.argosy.data.social

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.ArgosSocialService.ConnectionState
import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage.PrivateGameRefused
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PrivateGames"
private const val PENDING_CHANGE_MS = 500L

/**
 * The signed-in player's Private games, kept in step with the Social server.
 */
@Singleton
class PrivateGames @Inject constructor(
    private val socialService: ArgosSocialService,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val finder: PrivateGameFinder,
    private val notificationManager: NotificationManager
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private val lock = Any()

    private val _marks = MutableStateFlow(PrivateGameMarks())
    val marks: StateFlow<PrivateGameMarks> = _marks.asStateFlow()

    private var pending: PrivateGameChange? = null
    private var pendingJob: Job? = null
    private var unconfirmed: PrivateGameChange? = null

    private var connection = 0
    private val changedByPlayer = mutableSetOf<SocialGameKey>()
    private val repeatedHides = mutableMapOf<Long, SocialGameKey>()

    fun start() {
        scope.launch {
            load()
            socialService.hiddenGames.filterNotNull().collect(::onListed)
        }
        scope.launch {
            socialService.incomingMessages.filterIsInstance<PrivateGameRefused>().collect { onRefused(it.change) }
        }
        scope.launch {
            socialService.connectionState.collect { if (it != ConnectionState.Connected) onDisconnected() }
        }
    }

    suspend fun load() {
        val stored = syncPreferencesRepository.privateGameMarks().first()
        synchronized(lock) { _marks.value = stored }
    }

    fun forgetUnconfirmed() = synchronized(lock) {
        pendingJob?.cancel()
        pending = null
        unconfirmed = null
    }

    fun toggle(game: SocialGameKey, title: String): Boolean {
        synchronized(lock) {
            val current = _marks.value
            if (!current.canMark(game)) return false
            val change = PrivateGameChange(game, isHide = !current.isPrivate(game))
            if (!send(change, title, current)) {
                notificationManager.showError(sendFailure(change, current))
                return false
            }
            startNewConnection()
            changedByPlayer += game
            if (game.igdbId == null) {
                unconfirmed = change
            } else {
                _marks.value = change.appliedTo(current)
                keepPending(change)
            }
        }
        return true
    }

    private fun send(change: PrivateGameChange, title: String, marks: PrivateGameMarks): Boolean {
        if (!socialService.isConnected()) return false
        if (marks.coversAllIds) return socialService.sendPrivateGameChange(change, title)
        val steamOnly = GameIds(steamAppId = change.game.otherIds.steamAppId)
        val knownIds = change.game.copy(otherIds = steamOnly)
        return socialService.sendPrivateGameChange(change.copy(game = knownIds), gameTitle = null)
    }

    private fun keepPending(change: PrivateGameChange) {
        pending = change
        pendingJob?.cancel()
        pendingJob = scope.launch {
            delay(PENDING_CHANGE_MS)
            syncPreferencesRepository.setPrivateGameMarks(_marks.value)
            synchronized(lock) { if (pending === change) pending = null }
        }
    }

    private suspend fun onListed(answer: ArgosSocialService.HiddenGames) {
        val merged = synchronized(lock) {
            if (socialService.hiddenGames.value !== answer) return
            startNewConnection()
            unconfirmed = unconfirmed?.takeIf { answer.marks.isPrivate(it.game) != it.isHide }
            val merged = pending?.appliedTo(answer.marks) ?: answer.marks
            _marks.value = merged
            merged
        }
        syncPreferencesRepository.setPrivateGameMarks(merged)
        if (answer.marks.coversAllIds) completeMarks(answer)
    }

    private suspend fun completeMarks(answer: ArgosSocialService.HiddenGames) {
        finder.privateGames(answer.marks)
            .filter { answer.marks.lacksAnIdOf(SocialGameKey.of(it)) }
            .distinctBy(SocialGameKey::of)
            .filterNot { finder.sharesIdWithVisibleGame(SocialGameKey.of(it), answer.marks) }
            .forEach { repeatHide(it, answer) }
    }

    private fun repeatHide(game: GameEntity, answer: ArgosSocialService.HiddenGames) {
        val key = SocialGameKey.of(game)
        synchronized(lock) {
            val isLatestAnswer = socialService.hiddenGames.value === answer
            val isPlayersChoice = changedByPlayer.any { it.sharesIdWith(key) }
            if (!isLatestAnswer || isPlayersChoice || game.id in repeatedHides) return
            repeatedHides[game.id] = key
            send(PrivateGameChange(key, isHide = true), game.title, answer.marks)
        }
    }

    private suspend fun onRefused(change: PrivateGameChange) {
        val restored = synchronized(lock) {
            val isPlayersChoice = changedByPlayer.any { it.sharesIdWith(change.game) }
            if (!isPlayersChoice && repeatedHides.values.any { it.sharesIdWith(change.game) }) return
            unconfirmed = unconfirmed?.takeUnless { it.isSameAs(change) }
            if (pending?.isSameAs(change) == true) {
                pendingJob?.cancel()
                pending = null
            }
            val undone = change.copy(isHide = !change.isHide)
            val before = socialService.hiddenGames.value?.marks ?: undone.appliedTo(_marks.value)
            val restored = pending?.appliedTo(before) ?: before
            _marks.value = restored
            restored
        }
        syncPreferencesRepository.setPrivateGameMarks(restored)
        notificationManager.showError(failureOf(change))
    }

    private fun onDisconnected() {
        val lost = synchronized(lock) { unconfirmed.also { unconfirmed = null } } ?: return
        notificationManager.showError(failureOf(lost))
    }

    private fun startNewConnection() {
        if (connection == socialService.signInCount) return
        connection = socialService.signInCount
        changedByPlayer.clear()
        repeatedHides.clear()
    }

    private fun PrivateGameChange.isSameAs(other: PrivateGameChange): Boolean =
        isHide == other.isHide && game.sharesIdWith(other.game)

    private fun sendFailure(change: PrivateGameChange, marks: PrivateGameMarks): NotificationText =
        if (marks.coversAllIds) failureOf(change) else NotificationText.Res(R.string.notif_social_error_offline)

    private fun failureOf(change: PrivateGameChange): NotificationText = NotificationText.Res(
        if (change.isHide) R.string.notif_private_game_error_hide else R.string.notif_private_game_error_show
    )
}
