package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.LinkIntroduction
import com.nendo.argosy.data.netplay.LinkRoom
import com.nendo.argosy.data.netplay.LinkRoomSession
import com.nendo.argosy.data.netplay.LinkRoomState
import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.PlayerClock
import com.nendo.argosy.data.netplay.RoomConnected
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.libretro.NetplayPingWatch
import com.nendo.argosy.libretro.linkplay.LinkMatchFolder.Settled
import com.nendo.argosy.libretro.netplayJoinedNotice
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.util.Logger
import com.swordfish.libretrodroid.ConsoleClock
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LinkedGames
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.nanoseconds

enum class LinkPlayStep { GETTING_CORE, OPENING, ASKING, CONNECTING, CHECKING, LOADING, SAVING }

enum class LinkPlayEnd {
    YOU_LEFT, PARTNER_LEFT, LOST, DIFFERENT, NO_START,
    YOU_LACK_GAME, PARTNER_LACKS_GAME, OTHER_CORE,
    HARDCORE_SAVE, NO_BACKUP, NO_CORE, ROOM
}

enum class LinkSaveNote { NONE, KEPT, IN_HISTORY, IN_DOUBT, NOT_KEPT }

sealed class LinkPlayState {
    data object Choosing : LinkPlayState()
    data class Working(val step: LinkPlayStep) : LinkPlayState()
    data class Open(val asking: NetplayPerson?) : LinkPlayState()
    data class Playing(val partner: String, val isWaiting: Boolean) : LinkPlayState()

    /**
     * [roomReason] is the server's word when [end] is [LinkPlayEnd.ROOM]. [isLastSaveLost] when the
     * game saved again after what [save] is about, and that counts for neither player.
     */
    data class Ended(
        val end: LinkPlayEnd,
        val partner: String,
        val save: LinkSaveNote = LinkSaveNote.NONE,
        val isLastSaveLost: Boolean = false,
        val game: String = "",
        val roomReason: String = ""
    ) : LinkPlayState()
    data object Closed : LinkPlayState()
}

/**
 * Shows the linked game of a [LinkPlayController]. [load] returns once both consoles can run, with
 * null when they can't.
 */
interface LinkPlayStage {
    suspend fun load(games: LinkedGames, core: LinkCore): GLRetroView?
    fun consolesIn(view: GLRetroView, localConsole: Int, own: OwnSave, core: LinkCore) = LinkedGame(view, localConsole, own, core)
    fun play(driver: LockstepDriver)
    fun stop()
}

/**
 * Where a player's save comes from as a match begins.
 */
fun interface LinkSaveSource {
    suspend fun load(game: LinkPlayGame): LinkPlayerSave
}

/**
 * Numbers matches, and brings each one's result into the player's save.
 */
interface LinkMatchKeeper {
    /**
     * The lowest number a new match in [room] can have on this device.
     */
    fun nextNumber(room: String): Int

    /**
     * Opens the folder of [match], or null when the player's save can't be backed up.
     */
    suspend fun begin(match: LinkMatch, live: ByteArray?): LinkMatchFolder?
    suspend fun finish(folder: LinkMatchFolder): Settled
}

/**
 * Counts a match as time played, and syncs the save after it.
 */
interface LinkPlaySession {
    fun start()
    suspend fun end()
}

/**
 * Takes one player from an opened or joined room through a link match, to this player's save being
 * where it belongs.
 */
class LinkPlayController(
    private val game: LinkPlayGame,
    private val join: LinkRoomToJoin?,
    private val parts: Parts,
    private val stage: LinkPlayStage,
    private val session: LinkPlaySession,
    openRoom: (onLink: (RoomConnected) -> Unit) -> LinkRoom
) {
    class Parts(
        val games: LinkGames,
        val saves: LinkSaveSource,
        val matches: LinkMatchKeeper,
        val clock: () -> PlayerClock = { PlayerClock.now() },
        val showNotice: (InGameNotice) -> Unit = {}
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val network = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val room = openRoom { connected -> scope.launch { onLink(connected) } }
    private val isHost = join == null
    private val core = requireNotNull(LinkCore.forPlatform(game.platformSlug)) { "no link core for ${game.platformSlug}" }

    private val _state = MutableStateFlow<LinkPlayState>(LinkPlayState.Working(LinkPlayStep.CHECKING))
    val state: StateFlow<LinkPlayState> = _state.asStateFlow()

    private val _partner = MutableStateFlow<LinkPartner?>(null)
    val partner: StateFlow<LinkPartner?> = _partner.asStateFlow()

    private var save: LinkPlayerSave? = null
    private var corePath: String? = null
    private var card: LinkGameCard? = null
    private val partnerName: String get() = _partner.value?.person?.name ?: join?.hostName.orEmpty()
    private val partnerId: String get() = _partner.value?.person?.userId.orEmpty()
    private var invited: String? = null
    private var roomId = join?.sessionId
    private var preparing: Job? = null
    private var beginning: Job? = null
    private var folder: LinkMatchFolder? = null
    private var linked: LinkedGame? = null
    private var driver: LockstepDriver? = null
    private var newestLinkWhileLoading: RoomConnected? = null
    private var hasStarted = false
    private var roomEnd: LinkPlayEnd? = null
    private var isLeaving = false
    private var finishing: Job? = null
    private val isFinishing: Boolean get() = finishing != null

    fun start() {
        scope.launch { room.state.collect(::onRoom) }
        preparing = scope.launch { prepare() }
    }

    private suspend fun prepare() {
        val own = parts.saves.load(game).also { save = it }
        if (own.isHardcore) return finish(LinkPlayEnd.HARDCORE_SAVE)
        val path = parts.games.corePath(core, join?.coreHash) { later { show(LinkPlayStep.GETTING_CORE) } }
            ?: return finish(if (join == null) LinkPlayEnd.NO_CORE else LinkPlayEnd.OTHER_CORE)
        show(LinkPlayStep.CHECKING)
        corePath = path
        card = parts.games.cardOf(game.gameId, game.romPath, path, core) ?: return finish(LinkPlayEnd.NO_START)
        if (join == null) _state.value = LinkPlayState.Choosing else room.join(join.sessionId, join.hasConfirmed)
    }

    fun open(access: NetplayAccess, isHidden: Boolean, friendId: String? = null) {
        val own = card ?: return
        invited = friendId
        _state.value = LinkPlayState.Working(LinkPlayStep.OPENING)
        room.open(own.toOpenPayload(core.coreId), access, isHidden)
    }

    fun invite(friendId: String) = room.invite(friendId)

    fun answer(person: NetplayPerson, isAccepted: Boolean) = room.answer(person.userId, isAccepted)

    private fun onRoom(next: LinkRoomState) {
        if (isFinishing) return
        when (next) {
            LinkRoomState.Idle -> Unit
            LinkRoomState.Opening -> show(if (isHost) LinkPlayStep.OPENING else LinkPlayStep.CONNECTING)
            is LinkRoomState.Open -> {
                roomId = next.sessionId
                invited?.let(room::invite)
                invited = null
                _partner.value = null
                _state.value = LinkPlayState.Open(next.requests.firstOrNull()?.person)
            }
            LinkRoomState.AskingHost -> show(LinkPlayStep.ASKING)
            is LinkRoomState.Connecting -> {
                learnPartner(next.partner, NetplayPlaceState.CONNECTING)
                if (driver == null && newestLinkWhileLoading == null) show(LinkPlayStep.CONNECTING)
            }
            is LinkRoomState.Connected -> learnPartner(next.partner, NetplayPlaceState.CONNECTED)
            is LinkRoomState.Ended -> onRoomEnded(next.reason)
        }
    }

    private fun learnPartner(person: NetplayPerson, place: NetplayPlaceState) = _partner.update {
        if (it?.person?.userId != person.userId) return@update LinkPartner(person, place)
        it.copy(person = person, state = if (it.state == NetplayPlaceState.RECONNECTING) it.state else place)
    }

    private fun followPing(running: LockstepDriver, measuredMs: Int) = network.launch {
        val watch = NetplayPingWatch().apply { startAt(measuredMs) }
        _partner.update { it?.copy(pingMs = measuredMs) }
        while (true) {
            delay(NetplayPingWatch.PAUSE)
            val ping = running.lastRttNanos.takeIf { it > 0 }?.nanoseconds?.inWholeMilliseconds?.toInt() ?: continue
            watch.onPing(ping)?.let(parts.showNotice)
            _partner.update { it?.copy(pingMs = ping, averagePingMs = watch.averageMs) }
        }
    }

    private fun onRoomEnded(reason: String) {
        roomEnd = endOf(reason)
        val current = _state.value
        when {
            driver == null -> finish(if (beginning == null) LinkPlayEnd.ROOM else LinkPlayEnd.PARTNER_LEFT, roomReason = reason)
            !hasStarted || (current as? LinkPlayState.Playing)?.isWaiting == true -> finish(endOf(reason))
        }
    }

    private fun endOf(reason: String) =
        if (reason == LinkRoomSession.REASON_LEFT || reason == REASON_CLOSED) LinkPlayEnd.PARTNER_LEFT else LinkPlayEnd.LOST

    private fun show(step: LinkPlayStep) {
        _state.value = LinkPlayState.Working(step)
    }

    private fun onLink(connected: RoomConnected) {
        if (isFinishing) return connected.link.close()
        driver?.let { return it.relink(connected.link) }
        newestLinkWhileLoading?.let {
            it.link.close()
            newestLinkWhileLoading = connected
            return
        }
        beginning?.cancel()
        beginning = scope.launch { begin(connected) }
    }

    private suspend fun begin(connected: RoomConnected) {
        val own = card ?: return
        val path = corePath ?: return
        val id = roomId ?: return finish(LinkPlayEnd.NO_START)
        show(LinkPlayStep.CHECKING)
        var checked = LinkGames.Checked(LinkAnswer.NO_GAME)
        val clock = parts.clock()
        val result = LinkIntroduction(connected.link, own, parts.matches.nextNumber(id), clock).run { theirs ->
            _partner.update { it?.copy(game = theirs.title) }
            parts.games.check(theirs, own, game.romPath, core).also { checked = it }.answer
        }
        when (result) {
            is LinkIntroduction.Result.Ready -> play(
                connected = connected,
                games = gamesFor(
                    corePath = path,
                    partnerRom = checked.romPath ?: return finish(LinkPlayEnd.NO_START),
                    clocks = clock to result.partnerClock
                ),
                with = LinkMatchPartner(id, result.number, isHost, partnerId, partnerName)
            )
            is LinkIntroduction.Result.Refused -> finish(
                end = when {
                    result.answer == LinkAnswer.OTHER_CORE -> LinkPlayEnd.OTHER_CORE
                    result.answer == LinkAnswer.IMPOSSIBLE_TIME || result.answer == LinkAnswer.CANNOT_LINK -> LinkPlayEnd.NO_START
                    result.isOwnAnswer -> LinkPlayEnd.YOU_LACK_GAME
                    else -> LinkPlayEnd.PARTNER_LACKS_GAME
                },
                game = result.partner.title
            )
            LinkIntroduction.Result.NoAnswer -> room.onLinkLost()
        }
    }

    private fun gamesFor(corePath: String, partnerRom: String, clocks: Pair<PlayerClock, PlayerClock>): LinkedGames {
        val roms = listOf(game.romPath, partnerRom)
        val times = clocks.toList().map { ConsoleClock(it.seconds, it.utcOffset) }
        return LinkedGames(
            corePath = corePath,
            gamePaths = if (isHost) roms else roms.reversed(),
            localConsole = if (isHost) 0 else 1,
            clocks = if (isHost) times else times.reversed()
        )
    }

    private suspend fun play(connected: RoomConnected, games: LinkedGames, with: LinkMatchPartner) {
        val own = save ?: return
        newestLinkWhileLoading = connected
        show(LinkPlayStep.LOADING)
        val match = LinkMatch(with, game.gameId, game.variantFileId, game.coreName, own.file.path, System.currentTimeMillis())
        val saves = parts.matches.begin(match, own.bytes) ?: return finish(LinkPlayEnd.NO_BACKUP)
        folder = saves
        val shown = stage.load(games, core) ?: return finish(LinkPlayEnd.NO_START)
        val consoles = stage.consolesIn(shown, games.localConsole, OwnSave(own.bytes, own.clockStart), core)
        val newest = newestLinkWhileLoading ?: return
        val measured = newest.measured
        val inputDelay = LockstepDriver.delayFor(measured.rttMs, measured.jitterMs, core.framesPerSecond)
        val side = LockstepDriver.Side(isHost, inputDelay, saves.saves, with.number)
        linked = consoles
        driver = LockstepDriver(consoles, newest.link, network, side, listener).also(stage::play).also { followPing(it, measured.rttMs) }
        newestLinkWhileLoading = null
    }

    private val listener = object : LockstepDriver.Listener {
        override fun onStarted() = later {
            hasStarted = true
            session.start()
            if (isHost) parts.showNotice(netplayJoinedNotice(_partner.value?.pingMs, NotificationText.Raw(partnerName)))
            _state.value = LinkPlayState.Playing(partnerName, isWaiting = false)
        }

        override fun onWaiting(isWaiting: Boolean) = later {
            val place = if (isWaiting) NetplayPlaceState.RECONNECTING else NetplayPlaceState.CONNECTED
            _partner.update { it?.copy(state = place) }
            if (isLeaving) return@later
            _state.value = LinkPlayState.Playing(partnerName, isWaiting)
            if (isWaiting) roomEnd?.let(::finish)
        }

        override fun onLinkLost() = later { roomEnd?.let(::finish) ?: room.onLinkLost() }

        override fun onEnded(end: LockstepDriver.End) = later {
            finish(
                when {
                    isLeaving -> LinkPlayEnd.YOU_LEFT
                    end == LockstepDriver.End.LEFT -> LinkPlayEnd.PARTNER_LEFT
                    end == LockstepDriver.End.DIFFERENT -> LinkPlayEnd.DIFFERENT
                    else -> LinkPlayEnd.NO_START
                }
            )
        }
    }

    private fun later(action: () -> Unit) {
        scope.launch { if (!isFinishing) action() }
    }

    /**
     * Leaves once a save in progress is finished on both devices, or after a while without that.
     */
    fun leave() {
        if (isLeaving || isFinishing) return
        isLeaving = true
        val running = driver?.takeIf { hasStarted }
        if (running == null) return finish(LinkPlayEnd.YOU_LEFT)
        show(LinkPlayStep.SAVING)
        running.leave()
    }

    private fun finish(end: LinkPlayEnd, game: String = "", roomReason: String = "") {
        if (isFinishing) return
        preparing?.cancel()
        beginning?.cancel()
        finishing = scope.launch {
            withContext(NonCancellable) {
                val clock = withContext(Dispatchers.IO) { runCatching { linked?.ownClockStart() }.getOrNull() }
                val note = settle(clock)
                val isQuiet = end == LinkPlayEnd.YOU_LEFT && !hasStarted
                val isLastSaveLost = driver?.hasUndecidedSave == true
                _state.value = if (isQuiet) LinkPlayState.Closed else LinkPlayState.Ended(end, partnerName, note, isLastSaveLost, game, roomReason)
            }
        }
    }

    private suspend fun settle(clock: Long?): LinkSaveNote {
        stage.stop()
        withContext(Dispatchers.IO) { driver?.stop() }
        newestLinkWhileLoading?.link?.close()
        room.leave()
        val kept = folder?.let { saves ->
            val hasSaved = saves.saves.decidedFrame != null
            val settled = parts.matches.finish(saves)
            if (hasSaved && settled == Settled.IN_PLACE) save?.keepClock(clock, System.currentTimeMillis() / 1000)
            Logger.info(TAG, "match over, saved=$hasSaved settled=$settled")
            when {
                settled == Settled.IN_DOUBT -> LinkSaveNote.IN_DOUBT
                settled == Settled.NOT_KEPT -> LinkSaveNote.NOT_KEPT
                settled == Settled.IN_HISTORY -> LinkSaveNote.IN_HISTORY
                hasSaved -> LinkSaveNote.KEPT
                else -> LinkSaveNote.NONE
            }
        }
        if (hasStarted) session.end()
        driver?.awaitFarewell()
        network.cancel()
        return kept ?: LinkSaveNote.NONE
    }

    /**
     * Ends everything once the screen is gone. The save is still settled, by the end of the returned job.
     */
    fun close(): Job {
        linked = null
        preparing?.cancel()
        beginning?.cancel()
        val ending = finishing ?: scope.launch { withContext(NonCancellable) { settle(clock = null) } }
        finishing = ending
        ending.invokeOnCompletion { scope.cancel() }
        return ending
    }

    private companion object {
        const val TAG = "LinkPlay"
        const val REASON_CLOSED = "host_closed"
    }
}
