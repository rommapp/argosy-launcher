package com.nendo.argosy.ui.notification.milestones

import android.content.Context
import android.provider.Settings
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.core.notification.MilestoneNoticeReports
import com.nendo.argosy.core.notification.NoticeRoute
import com.nendo.argosy.core.notification.Notification
import com.nendo.argosy.core.notification.NotificationCategory
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.MilestoneIntroduction
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.preferences.MilestonePreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneRepository
import com.nendo.argosy.data.social.milestones.ReachedMilestone
import com.nendo.argosy.libretro.slot.ResumedGameRouter
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val SETTLE_MS = 900L
private const val REPORT_GRACE_MS = 1_000L
private const val GAME_REPORT_GRACE_MS = 8_000L

/**
 * How long after a built-in game a milestone still counts as reached in it, without root.
 */
const val AFTER_BUILT_IN_GAME_MS = 5 * 60_000L

/**
 * Turns what the server says about milestones into notices: one at a time, where
 * [milestonePlace] allows them, and marked as seen only once they were.
 */
@Singleton
class MilestoneNoticePoster @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MilestoneRepository,
    private val preferences: MilestonePreferencesRepository,
    private val syncPreferences: SyncPreferencesRepository,
    private val notificationManager: NotificationManager,
    private val tracker: PlaySessionTracker
) {
    private class Shown(val id: String, val named: CompletableDeferred<Int> = CompletableDeferred())

    private val scope = SafeCoroutineScope(Dispatchers.Main.immediate, "MilestoneNoticePoster")
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val queue = MilestoneQueue()
    private val stage = MutableStateFlow(MilestoneStage())
    private var recordOf: String? = null
    private var introduction = emptyList<ReachedMilestone>()
    private var showing: Shown? = null

    fun start() {
        MilestoneNoticeReports.listen { noticeId, named -> scope.launch { onEnded(noticeId, named) } }
        scope.launch {
            repository.reached.collect {
                if (stage.value.takesPushes) queue.addReached(it)
                wake.trySend(Unit)
                launch { repository.refreshOwn() }
            }
        }
        scope.launch {
            repository.own.collect { own ->
                if (own == null) forgetEverything() else if (own.isLive) onList(own.list)
            }
        }
        observeStage()
        observeEndOfBuiltInGames()
        scope.launch {
            repository.pinsRefused.collect {
                notificationManager.show(title = NotificationText.Res(R.string.milestone_pins_failed), type = NotificationType.ERROR)
            }
        }
        scope.launch { repository.noticeMode.collect { wake.trySend(Unit) } }
        scope.launch { for (signal in wake) showNext() }
    }

    private fun observeStage() {
        val session = combine(tracker.activeSession, tracker.gameAway) { active, away ->
            active != null && !away && active.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE
        }.distinctUntilChanged()
        scope.launch {
            combine(
                notificationManager.argosyVisible,
                ResumedGameRouter.gameInFront,
                session,
                RootShell.routes.map { it.root }
            ) { visible, builtIn, otherGame, root ->
                MilestoneStage(
                    argosyVisible = visible,
                    builtInGameInFront = builtIn,
                    otherGameRunning = otherGame,
                    hasRoot = root
                )
            }.collect { next ->
                stage.update { next.copy(afterBuiltInGame = next.builtInGameInFront || it.afterBuiltInGame) }
                wake.trySend(Unit)
            }
        }
    }

    private fun observeEndOfBuiltInGames() = scope.launch {
        stage.map { it.builtInGameInFront }.distinctUntilChanged().collectLatest { inFront ->
            if (inFront || !stage.value.afterBuiltInGame) return@collectLatest
            delay(AFTER_BUILT_IN_GAME_MS)
            stage.update { it.copy(afterBuiltInGame = false) }
            if (!stage.value.takesPushes) {
                queue.leaveForCollection()
                storeRecord()
            }
        }
    }

    private fun forgetEverything() {
        queue.clear()
        recordOf = null
        introduction = emptyList()
    }

    private suspend fun restoreRecord() {
        val userId = syncPreferences.preferences.first().socialUserId ?: return
        if (userId == recordOf) return
        if (recordOf != null) queue.clear()
        queue.restore(preferences.noticeRecord(userId))
        recordOf = userId
    }

    private suspend fun storeRecord() {
        recordOf?.let { preferences.storeNoticeRecord(it, queue.record) }
    }

    private fun placeNow(): MilestonePlace? = milestonePlace(
        stage.value.copy(
            gameOnOtherScreen = DualScreenManagerHolder.instance?.presentationSlot?.value is PresentationSlot.InGame,
            canDrawOverApps = Settings.canDrawOverlays(context)
        )
    )

    private suspend fun onList(list: MilestoneList) {
        noteIntroduction(list)
        restoreRecord()
        val shownUnmarked = queue.onList(list)
        wake.trySend(Unit)
        if (shownUnmarked.isNotEmpty()) repository.markSeen(shownUnmarked)
    }

    private suspend fun noteIntroduction(list: MilestoneList) {
        val userId = syncPreferences.preferences.first().socialUserId ?: return
        val earned = list.alreadyReached()
        val stored = preferences.introduction(userId) ?: run {
            val first = if (earned.isEmpty()) MilestoneIntroduction.DONE else MilestoneIntroduction.WAITING
            preferences.setIntroduction(userId, first)
            first
        }
        introduction = if (stored == MilestoneIntroduction.WAITING) earned else emptyList()
    }

    private fun candidates(place: MilestonePlace): List<WaitingMilestone> =
        queue.waitingFor(place).filter { stage.value.hasRoot || it.marking != MilestoneMarking.BEFORE }

    private suspend fun showNext() {
        val mode = repository.noticeMode.first()
        if (mode == MilestoneNoticeMode.OFF || !notificationManager.preferences.value.enabled) return
        val place = placeNow() ?: return
        val introduces = place == MilestonePlace.LAUNCHER && introduction.isNotEmpty()
        if (!introduces && candidates(place).isEmpty()) return
        delay(SETTLE_MS)
        if (placeNow() != place) {
            wake.trySend(Unit)
            return
        }
        if (introduces) introduce(mode) else showWaiting(place, mode)
    }

    private suspend fun introduce(mode: MilestoneNoticeMode) {
        val items = introduction
        val named = show(MilestoneNotice(newId(), items, mode, isIntroduction = true), MilestonePlace.LAUNCHER)
        if (named > 0) {
            introduction = emptyList()
            syncPreferences.preferences.first().socialUserId?.let { preferences.setIntroduction(it, MilestoneIntroduction.DONE) }
        }
        wake.trySend(Unit)
    }

    private suspend fun showWaiting(place: MilestonePlace, mode: MilestoneNoticeMode) {
        val (missed, live) = candidates(place).partition { it.marking == MilestoneMarking.BEFORE }
        val entries = live + (claim(missed) ?: return)
        if (entries.isEmpty()) return
        queue.beginShowing(entries)
        val named = show(MilestoneNotice(newId(), entries.map { it.milestone }, mode), place)
        queue.endShowing(named, closed = place == MilestonePlace.LAUNCHER && placeNow() == MilestonePlace.LAUNCHER)
        storeRecord()
        if (entries.take(named).any { it.marking == MilestoneMarking.AFTER }) repository.refreshOwn()
        wake.trySend(Unit)
    }

    private fun newId(): String = UUID.randomUUID().toString()

    private suspend fun claim(missed: List<WaitingMilestone>): List<WaitingMilestone>? {
        if (missed.isEmpty()) return emptyList()
        val marked = repository.markSeen(missed.flatMap { it.steps }) ?: return null
        queue.remove(missed)
        return keepMarked(missed, marked)
    }

    private suspend fun show(notice: MilestoneNotice, place: MilestonePlace): Int {
        val current = Shown(notice.id)
        showing = current
        val notification = Notification(
            title = NotificationText.Plural(R.plurals.milestone_notice_count, notice.items.size, listOf(notice.items.size)),
            category = NotificationCategory.SOCIAL,
            milestones = notice
        )
        notificationManager.deliver(
            notification,
            when (place) {
                MilestonePlace.LAUNCHER -> NoticeRoute.IN_APP
                MilestonePlace.BUILT_IN_GAME -> NoticeRoute.BUILT_IN_GAME
                MilestonePlace.OVER_GAME -> NoticeRoute.OVER_APP
            }
        )
        return coroutineScope {
            val lost = launch {
                stage.first { placeNow() != place }
                delay(if (place == MilestonePlace.LAUNCHER) REPORT_GRACE_MS else GAME_REPORT_GRACE_MS)
                current.named.complete(0)
            }
            current.named.await().also {
                lost.cancel()
                showing = null
                notificationManager.dismiss(notification.id)
            }
        }
    }

    private fun onEnded(noticeId: String, named: Int) {
        showing?.takeIf { it.id == noticeId }?.named?.complete(named)
    }
}
