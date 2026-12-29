package com.nendo.argosy.core.input

import android.os.FileObserver
import android.view.InputDevice
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.hardware.pad.MutedPadDevices
import com.nendo.argosy.hardware.pad.PadDeviceIdentity
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import com.nendo.argosy.hardware.vpad.VpadFiles
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * A physical pad the gatekeeper daemon has grabbed, as `status.json` names it. [player] is the
 * Argosy Pn it drives, or 0 until its first press claims one. [descriptor] is that of the device
 * Android lists for it, which for a handheld mapper's copy is not the pad named by [controllerId],
 * [vendorId] and [productId].
 */
data class GrabbedPad(
    val player: Int,
    val vendorId: Int,
    val productId: Int,
    val descriptor: String,
    val name: String,
    val isBuiltIn: Boolean,
    val controllerId: String = "$vendorId:$productId:$descriptor"
) {
    val isCopy: Boolean = !controllerId.endsWith(":$descriptor")
}

/**
 * The controller id of the pad a player is holding: the physical pad seated behind [device] while
 * it is an Argosy Pn, else [device] itself. Saved profiles, controller order, mappings and
 * hotkeys are keyed by it.
 */
fun seatedControllerIdOf(device: InputDevice): String =
    VirtualPads.physicalBehind(device)?.controllerId ?: controllerIdOf(device)

/**
 * The input device a player is holding: the grabbed physical pad behind [device] while it is an
 * Argosy Pn and Android still lists that pad, else [device]. Battery and other hardware facts are
 * read from it.
 */
fun heldDeviceOf(device: InputDevice): InputDevice {
    val pad = VirtualPads.physicalBehind(device) ?: return device
    return physicalDeviceOf(pad.descriptor) ?: device
}

/**
 * The input device Android lists for a grabbed pad's [descriptor], or null when it lists none. For
 * a Joy-Con pair it is the left half's.
 */
fun physicalDeviceOf(descriptor: String): InputDevice? {
    val own = JoyConIds.descriptorsOf(descriptor).first()
    return InputDevice.getDeviceIds().asSequence()
        .mapNotNull { InputDevice.getDevice(it) }
        .firstOrNull { it.descriptor == own && !it.isArgosyVirtual() }
}

/**
 * The pads a seating counts right now, built-in pads included: the gatekeeper's grabbed pads while
 * it runs, else every connected physical gamepad. Ids match [seatedControllerIdOf].
 */
fun currentSeatPads(): List<ConnectedPad> {
    val gatekeeper = VirtualPads.status.value
    val pads = if (gatekeeper.running) {
        gatekeeper.pads.map { ConnectedPad(it.controllerId, it.name, it.isBuiltIn) } + untakenPads().map { it.toConnectedPad() }
    } else {
        InputDevice.getDeviceIds().toList()
            .mapNotNull { InputDevice.getDevice(it) }
            .filter { it.isPhysicalGamepad() }
            .map { ConnectedPad(controllerIdOf(it), JoyCons.nameOf(it).orEmpty(), ControllerDetector.isBuiltInPad(it)) }
    }
    return pads.distinctBy { it.controllerId }
}

/**
 * Whether the gatekeeper runs and can't put this gamepad on an Argosy Pn, so it plays as itself.
 */
fun InputDevice.isUntakenPad(): Boolean =
    VirtualPads.status.value.leavesAlone(descriptor.orEmpty()) && !isArgosyVirtual() && isPhysicalGamepad()

private fun untakenPads(): List<InputDevice> =
    InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.filter { it.isUntakenPad() }

/**
 * The pad daemon as this process last read it. [state] is a [VpadState] token, [otherPackage] the
 * build that owns the device. [actionKeys] says `Argosy Keys` carries raw hotkeys. [silentCopies]
 * names a mapper's copies of pads read directly, [untaken] the descriptors of pads on no Pn.
 */
data class VirtualPadStatus(
    val state: String = VpadState.STOPPED,
    val mode: VpadMode = VpadMode.NSO_ONLY,
    val pads: List<GrabbedPad> = emptyList(),
    val otherPackage: String? = null,
    val actionKeys: Boolean = false,
    val silentCopies: Set<String> = emptySet(),
    val untaken: Set<String> = emptySet()
) {
    /**
     * Whether Argosy P1-P4 stand in for every grabbed pad: the daemon is up in
     * [VpadMode.GATEKEEPER].
     */
    val running: Boolean = state == VpadState.RUNNING && mode == VpadMode.GATEKEEPER

    /**
     * Whether in-game hotkey readers take their keys from the raw hotkey channel in place of the
     * Pn keys, which may carry a remap.
     */
    val readsActionKeys: Boolean = running && actionKeys

    val seatedIdentities: Set<PadDeviceIdentity> = pads
        .filter { it.player > 0 }
        .mapTo(mutableSetOf()) { PadDeviceIdentity(it.vendorId, it.productId, it.name) }

    /**
     * The seated Joy-Con halves by their own controller ids, as two alike may be seated apart.
     */
    val seatedJoyCons: Set<String> = pads
        .filter { it.player > 0 && JoyConIds.isJoyCon(it.controllerId) }
        .flatMapTo(mutableSetOf()) { JoyConIds.padsOf(it.controllerId) }

    /**
     * The id of the pad a handheld mapper's copy stands for, or null for any device but a copy the
     * gatekeeper reads.
     */
    fun originalIdOf(descriptor: String): String? =
        if (running) pads.firstOrNull { it.isCopy && it.descriptor == descriptor }?.controllerId else null

    fun leavesAlone(descriptor: String): Boolean = running && descriptor in untaken

    /**
     * The ports the seated Argosy Pn play on.
     */
    val heldPorts: Set<Int> = pads.filter { it.player > 0 }.mapTo(mutableSetOf()) { it.player - 1 }

    fun padOf(player: Int): GrabbedPad? = pads.firstOrNull { it.player == player }
}

/**
 * Follows the pad daemon's `status.json` and the parent loop's `loop.state` in every Argosy
 * process. Files written in an earlier boot read as a stopped daemon.
 */
object VirtualPads {
    private const val WATCHED_EVENTS = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or
        FileObserver.DELETE or FileObserver.CREATE
    private const val BOOT_SLACK_MS = 2_000L

    private val _status = MutableStateFlow(VirtualPadStatus())
    val status: StateFlow<VirtualPadStatus> = _status.asStateFlow()

    val running: Boolean get() = _status.value.running

    @Volatile
    private var observer: FileObserver? = null

    /**
     * Loads the vpad folder under [filesDir] and follows its changes. Blocking; call it off the
     * main thread, once per process.
     */
    fun watch(filesDir: File) {
        if (observer != null) return
        val directory = File(filesDir, VpadFiles.DIR).apply { mkdirs() }
        @Suppress("DEPRECATION")
        val watcher = object : FileObserver(directory.absolutePath, WATCHED_EVENTS) {
            override fun onEvent(event: Int, path: String?) {
                if (path == VpadFiles.STATUS || path == VpadFiles.LOOP_STATE) reload(directory)
            }
        }
        watcher.startWatching()
        observer = watcher
        reload(directory)
    }

    /**
     * The physical pad seated behind [device] while the gatekeeper runs and [device] is an
     * Argosy Pn, else null.
     */
    fun physicalBehind(device: InputDevice): GrabbedPad? {
        val current = _status.value
        if (!current.running || !device.isArgosyVirtual()) return null
        return current.padOf(device.productId)
    }

    internal fun parse(statusJson: String?, loopState: String?): VirtualPadStatus {
        val root = statusJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val mode = VpadMode.fromToken(root?.optString("mode"))
        val loop = loopState?.trim().orEmpty().split(' ', limit = 2)
        val loopToken = loop.first()
        if (loopToken.isNotEmpty() && loopToken != VpadState.RUNNING) {
            val owner = loop.getOrNull(1)?.trim()?.takeIf { loopToken == VpadState.OWNED_BY_OTHER_BUILD && it.isNotEmpty() }
            return VirtualPadStatus(state = loopToken, mode = mode, otherPackage = owner)
        }
        val state = root?.optString("state")?.takeIf { it.isNotEmpty() } ?: VpadState.STOPPED
        val pads = if (state == VpadState.RUNNING) padsOf(root) else emptyList()
        fun textsOf(field: String): Set<String> =
            root?.optJSONArray(field)?.let { texts -> (0 until texts.length()).mapTo(mutableSetOf(), texts::optString) }.orEmpty()
        return VirtualPadStatus(
            state = state,
            mode = mode,
            pads = pads,
            actionKeys = root?.optBoolean("actionKeys") == true,
            silentCopies = textsOf("mapperClones"),
            untaken = textsOf("untaken")
        )
    }

    private fun padsOf(root: JSONObject?): List<GrabbedPad> {
        val pads = root?.optJSONArray("pads") ?: return emptyList()
        return (0 until pads.length()).mapNotNull { index ->
            val pad = pads.optJSONObject(index) ?: return@mapNotNull null
            val ids = pad.optString("controllerId").split(':')
            val vendor = ids.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val product = ids.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            GrabbedPad(
                player = pad.optInt("player").takeIf { it in 1..VirtualPadLayout.PAD_COUNT } ?: 0,
                vendorId = vendor,
                productId = product,
                descriptor = pad.optString("descriptor"),
                name = pad.optString("name"),
                isBuiltIn = pad.optBoolean("builtIn"),
                controllerId = pad.optString("controllerId")
            )
        }
    }

    @Synchronized
    private fun reload(directory: File) {
        val bootStartedAt = MutedPadDevices.bootStartedAt() - BOOT_SLACK_MS
        _status.value = parse(
            readThisBoot(File(directory, VpadFiles.STATUS), bootStartedAt),
            readThisBoot(File(directory, VpadFiles.LOOP_STATE), bootStartedAt)
        )
    }

    private fun readThisBoot(file: File, bootStartedAt: Long): String? =
        runCatching { file.takeIf { it.lastModified() >= bootStartedAt }?.readText() }.getOrNull()
}
