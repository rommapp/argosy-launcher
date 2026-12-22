package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.pad.MutedPadDevices
import com.nendo.argosy.hardware.pad.NsoHidNode
import com.nendo.argosy.hardware.pad.NsoHidPad
import com.nendo.argosy.hardware.pad.PadDeviceIdentity
import com.nendo.argosy.hardware.pad.UhidGamepad
import com.nendo.argosy.hardware.pad.VirtualPadState
import com.nendo.argosy.padshim.PadShim
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Where [NsoPads] sends an NSO pad's decoded input. [attach] receives the pad with the
 * `/dev/input` nodes already grabbed for it, owned nodes first; returning false refuses the pad.
 * [tick] runs once a second.
 */
interface NsoOutput {
    fun attach(pad: NsoHidPad, kernelNodes: List<String>): Boolean
    fun send(pad: NsoHidPad, state: VirtualPadState)
    fun detach(pad: NsoHidPad)
    fun tick()
}

/**
 * The Nintendo Switch Online pads the daemon serves. It finds them among the hidraw nodes, grabs
 * every input node the kernel made from each (and any node carrying its name, such as a vendor
 * mapper's mirror) before waking it on a short-lived thread, lists those nodes in
 * [MutedPadDevices.FILE_NAME], and hands decoded states to [output]. A pad that goes away stays
 * listed for a second. Every other call runs on the daemon's poll thread.
 */
class NsoPads(
    private val mutedFile: File,
    private val output: NsoOutput,
    private val log: (String) -> Unit
) {
    private class Grabbed(val fd: Int, val identity: PadDeviceIdentity?)

    private class Claim(val node: NsoHidNode) {
        val grabbed = linkedMapOf<String, Grabbed>()
        val refused = mutableSetOf<String>()
    }

    private class Served(val pad: NsoHidPad, val claim: Claim)

    private val served = linkedMapOf<String, Served>()
    private val waking = linkedMapOf<String, Claim>()
    private val woken = ConcurrentLinkedQueue<Pair<String, NsoHidPad?>>()
    private val lingering = mutableMapOf<String, Pair<List<PadDeviceIdentity>, Long>>()
    private var published: List<PadDeviceIdentity>? = null

    val polled: List<NsoHidPad> get() = served.values.map { it.pad }

    val kernelNodes: Set<String> get() = claims().flatMapTo(mutableSetOf()) { it.grabbed.keys }

    /**
     * Replaces whatever an earlier daemon left in [MutedPadDevices.FILE_NAME] with an empty list.
     */
    fun start() = publish()

    /**
     * Claims NSO pads that appeared, grabbing their input nodes before waking them, and grabs
     * input nodes that appeared for pads already claimed.
     */
    fun discover() {
        File(HIDRAW_CLASS).listFiles()?.forEach { entry ->
            val path = "/dev/${entry.name}"
            if (path in served || path in waking) return@forEach
            val node = NsoHidNode.describe(entry) ?: return@forEach
            val claim = Claim(node)
            waking[path] = claim
            grabAll(claim)
            Thread({ woken += path to wake(node) }, "nso-wake-${entry.name}").apply {
                isDaemon = true
                start()
            }
        }
        claims().forEach(::grabAll)
        publish()
    }

    /**
     * [discover], then the once-a-second work of [output].
     */
    fun scan() {
        discover()
        output.tick()
    }

    /**
     * Serves the pads whose wake finished and drops lingering entries older than a second.
     */
    fun adoptWoken(now: Long) {
        var changed = false
        while (true) {
            val (path, pad) = woken.poll() ?: break
            val claim = waking.remove(path) ?: continue
            changed = true
            if (pad == null) {
                release(claim)
                continue
            }
            grabAll(claim)
            if (!output.attach(pad, claim.grabbed.keys.toList())) {
                release(claim)
                pad.close()
                continue
            }
            served[path] = Served(pad, claim)
            lingering.remove(path)
            log("serving ${pad.node.model} on $path, grabbed ${claim.grabbed.keys}")
        }
        if (lingering.entries.removeAll { it.value.second <= now }) changed = true
        if (changed) publish()
    }

    /**
     * Reads [pad] after poll reported it readable, or with [hangup] set when it reported an error
     * or hang-up.
     */
    fun onReadable(pad: NsoHidPad, hangup: Boolean, now: Long) {
        val states = try {
            pad.read()
        } catch (e: IOException) {
            lose(pad.node.hidraw, e.message, now)
            return
        }
        states.forEach { output.send(pad, it) }
        if (states.isEmpty() && hangup) lose(pad.node.hidraw, "hang-up", now)
    }

    /**
     * Stops serving every pad and publishes an empty list.
     */
    fun closeAll() {
        served.values.forEach { entry ->
            output.detach(entry.pad)
            release(entry.claim)
            entry.pad.close()
        }
        served.clear()
        waking.values.forEach(::release)
        waking.clear()
        lingering.clear()
        publish()
    }

    private fun wake(node: NsoHidNode): NsoHidPad? {
        val pad = NsoHidPad.open(node)
        if (pad == null) {
            log("${node.hidraw} not opened")
            return null
        }
        return try {
            pad.wake()
            pad
        } catch (e: Exception) {
            log("${node.hidraw} did not wake: ${e.message}")
            pad.close()
            null
        }
    }

    private fun lose(path: String, reason: String?, now: Long) {
        val entry = served.remove(path) ?: return
        output.detach(entry.pad)
        lingering[path] = entry.claim.grabbed.values.mapNotNull { it.identity } to now + UNPUBLISH_GRACE_NANOS
        release(entry.claim)
        entry.pad.close()
        log("$path closed: $reason")
        publish()
    }

    private fun claims(): List<Claim> = served.values.map { it.claim } + waking.values

    private fun grabAll(claim: Claim) {
        grab(claim, ownedInputs(claim.node))
        grab(claim, namedInputs(claim.node))
    }

    private fun grab(claim: Claim, inputs: List<File>) {
        claim.grabbed.keys.filter { !File(it).exists() }.forEach { path ->
            claim.grabbed.remove(path)?.let { PadShim.closeFd(it.fd) }
        }
        val taken = kernelNodes
        inputs.forEach { input ->
            val event = input.listFiles()?.firstOrNull { it.name.startsWith("event") } ?: return@forEach
            val path = "$INPUT_DEV/${event.name}"
            if (path in taken || path in claim.grabbed) return@forEach
            val fd = PadShim.openNode(path, false)
            if (fd < 0) return@forEach
            val result = PadShim.grab(fd, true)
            if (result != 0) {
                PadShim.closeFd(fd)
                if (claim.refused.add(path)) log("grab of $path for ${claim.node.hidraw} refused errno=${-result}")
                return@forEach
            }
            claim.grabbed[path] = Grabbed(fd, identityOf(input))
            log("grabbed $path for ${claim.node.hidraw}")
        }
    }

    private fun release(claim: Claim) {
        claim.grabbed.values.forEach {
            PadShim.grab(it.fd, false)
            PadShim.closeFd(it.fd)
        }
        claim.grabbed.clear()
    }

    private fun ownedInputs(node: NsoHidNode): List<File> =
        node.inputDir.listFiles().orEmpty().filter { it.name.startsWith("input") }.sortedBy { it.name }

    private fun namedInputs(node: NsoHidNode): List<File> {
        if (node.hidName.isEmpty()) return emptyList()
        return File(INPUT_CLASS).listFiles().orEmpty()
            .filter { it.name.startsWith("input") }
            .filter { readTrimmed(File(it, "name")) == node.hidName }
            .filter { readTrimmed(File(it, "phys"))?.contains(UhidGamepad.PHYS) != true }
            .sortedBy { it.name }
    }

    private fun publish() {
        val devices = (claims().flatMap { claim -> claim.grabbed.values.mapNotNull { it.identity } } +
            lingering.values.flatMap { it.first }).distinct()
        if (devices == published) return
        runCatching { MutedPadDevices.write(mutedFile, devices, MutedPadDevices.bootStartedAt()) }
            .onSuccess { published = devices }
            .onFailure { log("muted devices not published: ${it.message}") }
    }

    companion object {
        private const val HIDRAW_CLASS = "/sys/class/hidraw"
        private const val INPUT_CLASS = "/sys/class/input"
        private const val INPUT_DEV = "/dev/input"
        private const val UNPUBLISH_GRACE_NANOS = 1_000_000_000L

        /**
         * Empties [mutedFile] from any thread, for a daemon about to exit.
         */
        fun clearMuted(mutedFile: File) {
            runCatching { MutedPadDevices.write(mutedFile, emptyList(), MutedPadDevices.bootStartedAt()) }
        }

        private fun readTrimmed(file: File): String? = runCatching { file.readText().trim() }.getOrNull()

        private fun identityOf(inputDir: File): PadDeviceIdentity? = runCatching {
            PadDeviceIdentity(
                vendorId = File(inputDir, "id/vendor").readText().trim().toInt(16),
                productId = File(inputDir, "id/product").readText().trim().toInt(16),
                name = File(inputDir, "name").readText().trim()
            )
        }.getOrNull()
    }
}
