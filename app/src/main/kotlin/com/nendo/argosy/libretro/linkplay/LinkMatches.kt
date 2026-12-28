package com.nendo.argosy.libretro.linkplay

import android.content.Context
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationCategory
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.SessionSaveFinalizer
import com.nendo.argosy.data.emulator.SessionSaveInput
import com.nendo.argosy.data.emulator.background.RunningGames
import com.nendo.argosy.data.netplay.SaveAgreement
import com.nendo.argosy.data.repository.LinkSaveDoubts
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveCacheManager.CacheResult
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.MessageTypes
import com.nendo.argosy.data.sync.SaveRecoveryGate
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.libretro.linkplay.LinkMatchFolder.Settled
import com.nendo.argosy.util.Logger
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The link matches whose result isn't in the player's save yet, or whose partner may still have to
 * hear which saves count. A folder goes once both are done.
 */
@Singleton
class LinkMatches @Inject constructor(
    @ApplicationContext context: Context,
    private val saveCacheManager: Lazy<SaveCacheManager>,
    private val saveVersionKeys: SaveVersionKeys,
    private val saveFinalizer: Lazy<SessionSaveFinalizer>,
    private val recoveryGate: SaveRecoveryGate,
    private val playSessions: Lazy<PlaySessionTracker>,
    private val runningGames: Lazy<RunningGames>,
    private val social: Lazy<ArgosSocialService>,
    private val doubts: LinkSaveDoubts,
    private val notifications: NotificationManager
) : LinkMatchKeeper {
    private val root = File(context.filesDir, "link_matches")
    private val numbers = context.getSharedPreferences("link_match_numbers", Context.MODE_PRIVATE)
    private val settling = Mutex()

    @Volatile private var playing: String? = null

    override fun nextNumber(room: String): Int = numbers.getInt(room, 0) + 1

    override suspend fun begin(match: LinkMatch, live: ByteArray?): LinkMatchFolder? = withContext(Dispatchers.IO) {
        settling.withLock {
            if (!keep(match)) return@withLock null
            val edit = numbers.edit()
            if (numbers.all.size > KEPT_NUMBERS) edit.clear()
            edit.putInt(match.with.room, match.with.number).commit()
            playing = match.key
            LinkMatchFolder(File(root, match.key)).also { it.begin(match, live) }
        }
    }

    override suspend fun finish(folder: LinkMatchFolder): Settled = withContext(Dispatchers.IO) {
        settling.withLock {
            val settled = settle(folder)
            playing = null
            settled
        }.also { tellOrAsk(folder) }
    }

    /**
     * Settles what a match left behind when the app died, or when its partner's word came later.
     * With [gameId] only that game's. A game that is running keeps its save until it closes.
     */
    suspend fun settleLeftovers(gameId: Long? = null) = withContext(Dispatchers.IO) {
        for (folder in root.listFiles().orEmpty().filter { it.name != playing }.map(::LinkMatchFolder)) {
            val match = folder.match
            when {
                match == null -> folder.delete()
                gameId == null || match.gameId == gameId -> settling.withLock { settleFromWord(folder, match) }
            }
        }
    }

    private suspend fun settleLeftover(folder: LinkMatchFolder, match: LinkMatch): Settled? {
        val settled = when {
            folder.isApplied -> null
            isRunning(match) -> return null
            else -> settle(folder)
        }
        if (settled == Settled.IN_PLACE && folder.saves.decidedFrame != null) sync(match)
        if (settled == Settled.IN_HISTORY) tell(match, R.string.link_play_notice_in_history_title, R.string.link_play_notice_in_history_body)
        tellOrAsk(folder)
        return settled
    }

    private suspend fun isRunning(match: LinkMatch): Boolean {
        recoveryGate.awaitSettled()
        return playSessions.get().activeSession.value?.gameId == match.gameId ||
            runningGames.get().refresh().any { it.game?.gameId == match.gameId }
    }

    private suspend fun settle(folder: LinkMatchFolder): Settled = trying(folder, Settled.NOT_KEPT) { folder.settle(::keep, ::keepUncertain) }
        .also { Logger.info(TAG, "[SaveSync] LINK ${folder.folder.name} | settled=$it frame=${folder.saves.decidedFrame}") }

    private suspend fun <T> trying(folder: LinkMatchFolder, otherwise: T, work: suspend () -> T): T = try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.error(TAG, "[SaveSync] LINK ${folder.folder.name} | the match's save isn't in place, trying again later", e)
        otherwise
    }

    private suspend fun keep(match: LinkMatch): Boolean = keepLive(match) !is CacheResult.Failed

    private suspend fun keepUncertain(match: LinkMatch): Boolean {
        val hash = when (val kept = keepLive(match)) {
            is CacheResult.Created -> saveCacheManager.get().contentHashOf(kept.cacheId)
            is CacheResult.Duplicate -> kept.contentHash
            CacheResult.Absent, CacheResult.Failed -> null
        } ?: return false
        return doubts.add(hash, match.key, match.with.partnerName)
    }

    private suspend fun keepLive(match: LinkMatch): CacheResult = saveCacheManager.get().keepBeforeOverwrite(
        saveVersionKeys.versionOfSession(match.gameId, match.variantFileId), EmulatorRegistry.BUILTIN_ID, match.savePath
    )

    private suspend fun sync(match: LinkMatch) {
        saveFinalizer.get().finalize(
            SessionSaveInput(
                gameId = match.gameId,
                emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
                coreName = match.coreName,
                isHardcore = false,
                channelName = null,
                startTime = Instant.ofEpochMilli(match.startedAtMs),
                variantFileId = match.variantFileId,
                isNetplayGuest = false
            )
        )
    }

    private fun tellOrAsk(folder: LinkMatchFolder) {
        val match = folder.match ?: return
        when {
            match.with.isHost && folder.isApplied -> send(MessageTypes.NETPLAY_LINK_SAVES, match) {
                put("guest_user_id", match.with.partnerId)
                put("frame", folder.saves.decidedFrame ?: JSONObject.NULL)
            }
            match.with.isHost -> Unit
            folder.isApplied -> folder.delete()
            else -> send(MessageTypes.GET_NETPLAY_LINK_SAVES, match) {}
        }
    }

    private fun send(type: String, match: LinkMatch, fields: JSONObject.() -> Unit) {
        val payload = JSONObject().put("session_id", match.with.room).put("match", match.with.number).apply(fields)
        social.get().sendText(JSONObject().put("type", type).put("payload", payload).toString())
    }

    /**
     * Settles leftovers now, after every sign-in, after every game and when a partner's word comes.
     * Never returns.
     */
    suspend fun follow() = coroutineScope {
        recoveryGate.await()
        settleLeftovers()
        launch {
            playSessions.get().activeSession.map { it == null }.distinctUntilChanged().drop(1).filter { it }.collect { settleLeftovers() }
        }
        social.get().sessionMessages.buffer(Channel.UNLIMITED).collect { message ->
            val payload = message.payload
            when {
                message.type == MessageTypes.NETPLAY_STATUS -> settleLeftovers()
                payload == null -> Unit
                message.type == MessageTypes.NETPLAY_LINK_SAVES_DATA && payload.optBoolean("is_final") -> onWord(payload, isKnown = true)
                message.type == MessageTypes.ERROR && isLastWord(payload) -> onWord(payload, isKnown = false)
            }
        }
    }

    private fun isLastWord(error: JSONObject): Boolean = when (error.optString("request")) {
        MessageTypes.NETPLAY_LINK_SAVES -> error.optString("code") in setOf("not_found", "result_limit_reached")
        MessageTypes.GET_NETPLAY_LINK_SAVES -> error.optString("code") == "not_found"
        else -> false
    }

    private suspend fun onWord(word: JSONObject, isKnown: Boolean) = withContext(Dispatchers.IO) {
        val key = "${File(word.optString("session_id")).name}-${word.optInt("match")}"
        val folder = LinkMatchFolder(File(root, key))
        val match = folder.match ?: return@withContext
        val frame = if (word.isNull("frame")) null else word.getLong("frame")
        settling.withLock {
            if (isKnown && !match.with.isHost) trying(folder, Unit) { folder.hear(frame) }
            when {
                key == playing -> Unit
                !isKnown && match.with.isHost != (word.optString("request") == MessageTypes.NETPLAY_LINK_SAVES) -> Unit
                match.with.isHost -> if (folder.isApplied) onHostAnswered(folder, isKnown, frame)
                isKnown || folder.hostWord != null -> settleFromWord(folder, match)
                isRunning(match) -> Unit
                else -> onUnknown(folder, match)
            }
        }
    }

    private suspend fun settleFromWord(folder: LinkMatchFolder, match: LinkMatch) {
        val word = folder.hostWord?.takeUnless { match.with.isHost || folder.isApplied }
        when {
            word == null -> settleLeftover(folder, match)
            !isRunning(match) -> onDecision(folder, match, word.frame)
        }
    }

    private fun onHostAnswered(folder: LinkMatchFolder, isKnown: Boolean, stored: Long?) {
        val own = folder.saves.decidedFrame
        if (isKnown && stored != own) Logger.error(TAG, "[SaveSync] LINK ${folder.folder.name} | the server has frame $stored, this device $own")
        folder.delete()
    }

    private suspend fun onDecision(folder: LinkMatchFolder, match: LinkMatch, frame: Long?) {
        val wasInDoubt = folder.saves.preparedFrames.isNotEmpty()
        val counts = frame != null && frame in folder.saves.preparedFrames
        val lastCounts = counts && frame == folder.saves.preparedFrames.last()
        if (wasInDoubt && !counts && !trying(folder, false) { folder.fileUncertain(::keep, ::keepUncertain) }) return
        SaveAgreement.settle(folder.saves, frame)
        if (lastCounts) doubts.clear(match.key)
        val settled = settleLeftover(folder, match)
        when {
            !wasInDoubt -> Unit
            !counts -> tell(match, R.string.link_play_notice_not_counted_title, R.string.link_play_notice_not_counted_body)
            settled == Settled.IN_PLACE -> tell(match, R.string.link_play_notice_counts_title, R.string.link_play_notice_counts_body)
        }
    }

    private suspend fun onUnknown(folder: LinkMatchFolder, match: LinkMatch) {
        if (settle(folder) != Settled.IN_DOUBT) return
        folder.delete()
        tell(match, R.string.link_play_notice_unknown_title, R.string.link_play_notice_unknown_body)
    }

    private fun tell(match: LinkMatch, @StringRes title: Int, @StringRes body: Int) {
        notifications.show(
            title = NotificationText.Res(title),
            subtitle = NotificationText.Res(body, listOf(match.with.partnerName)),
            duration = NotificationDuration.LONG,
            category = NotificationCategory.SAVE
        )
    }

    private companion object {
        const val TAG = "LinkMatches"
        const val KEPT_NUMBERS = 200
    }
}
