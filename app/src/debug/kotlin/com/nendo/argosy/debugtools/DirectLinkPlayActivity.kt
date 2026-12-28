package com.nendo.argosy.debugtools

import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.netplay.LinkRoom
import com.nendo.argosy.data.netplay.LinkRoomState
import com.nendo.argosy.data.netplay.NetplayMeasuredLink
import com.nendo.argosy.data.netplay.NetplayTransport
import com.nendo.argosy.data.netplay.PacketCrypto
import com.nendo.argosy.data.netplay.PlayerClock
import com.nendo.argosy.data.netplay.RoomConnected
import com.nendo.argosy.data.netplay.RoomLink
import com.nendo.argosy.data.netplay.TransportRoomLink
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.libretro.linkplay.LinkPlayActivity
import com.nendo.argosy.libretro.linkplay.LinkPlayController
import com.nendo.argosy.libretro.linkplay.LinkPlaySession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.net.DatagramSocket
import java.net.InetSocketAddress

/**
 * The link match screen for tests, with a partner at a known address (`--es peer <address>`), or with
 * a room on the test server without one. A match leaves nothing behind but [TrialMatches]' folder.
 * `--el ahead <seconds>` puts this player's clock ahead of the device's. `--ez sync true` runs a match
 * with a known address on the app's own saves and match records. No test match counts as time played.
 * `lag`, `swing` and `loss` make the connection worse, as in [LinkMatchTrial].
 */
class DirectLinkPlayActivity : LinkPlayActivity() {

    private val peer: String? get() = intent.getStringExtra("peer")
    private val isReal: Boolean get() = intent.getBooleanExtra("sync", false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val isAllowed = if (peer == null) !isReal && TestServer.isUsed else true
        Log.i("LinkTrial", "peer=$peer real=$isReal server=${BuildConfig.SOCIAL_API_URL} allowed=$isAllowed")
        if (!isAllowed) intent = Intent()
        super.onCreate(savedInstanceState)
    }

    override fun parts(): LinkPlayController.Parts =
        if (isReal) super.parts()
        else LinkPlayController.Parts(games, TrialSaves, TrialMatches(File(filesDir, "link_trial_matches")), ::clock)

    private fun clock(): PlayerClock = PlayerClock.now().let { it.copy(seconds = it.seconds + intent.getLongExtra("ahead", 0)) }
        .also { Log.i("LinkTrial", "own clock ${it.seconds},${it.utcOffset}") }

    override fun room(onLink: (RoomConnected) -> Unit): LinkRoom =
        peer?.let { DirectLinkRoom(it, intent.getStringExtra("partner") ?: "Partner", ::weakened, onLink) } ?: super.room(onLink)

    private fun weakened(link: RoomLink, scope: CoroutineScope): RoomLink {
        if (!intent.hasExtra("lag")) return link
        return Weakness(intent.getIntExtra("lag", 0), intent.getIntExtra("swing", 0), intent.getIntExtra("loss", 0), scope).around(link)
    }

    override fun session(): LinkPlaySession = NoPlaySession
}

/**
 * Keeps a test match out of the play history, which a debug build sends to the live server.
 */
internal object NoPlaySession : LinkPlaySession {
    override fun start() = Unit
    override suspend fun end() = Unit
}

private class DirectLinkRoom(
    private val peer: String,
    name: String,
    private val weakened: (RoomLink, CoroutineScope) -> RoomLink,
    private val onLink: (RoomConnected) -> Unit
) : LinkRoom {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val partner = NetplayPerson("partner", name, avatarColor = null)
    override val state = MutableStateFlow<LinkRoomState>(LinkRoomState.Idle)

    override fun open(game: NetplayOpenPayload, access: NetplayAccess, isHidden: Boolean) {
        state.value = LinkRoomState.Open("direct", emptyList())
        connect(PacketCrypto.Direction.HostToGuest)
    }

    override fun join(sessionId: String, hasConfirmed: Boolean) = connect(PacketCrypto.Direction.GuestToHost)

    private fun connect(direction: PacketCrypto.Direction) {
        scope.launch(Dispatchers.IO) {
            val transport = NetplayTransport(PacketCrypto.fromMasterKey(ByteArray(KEY_BYTES)), DatagramSocket(PORT), direction, scope)
            state.value = LinkRoomState.Connected(partner)
            val link = weakened(TransportRoomLink(partner.userId, transport, InetSocketAddress(peer, PORT)), scope)
            onLink(RoomConnected(link, NetplayMeasuredLink(20, 5, "direct")))
        }
    }

    override fun answer(userId: String, isAccepted: Boolean) = Unit
    override fun invite(userId: String) = Unit

    override fun onLinkLost() {
        state.value = LinkRoomState.Ended("disconnected")
    }

    override fun leave() {
        state.value = LinkRoomState.Ended("guest_left")
    }

    private companion object {
        const val PORT = 47_322
        const val KEY_BYTES = 32
    }
}
