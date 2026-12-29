package com.nendo.argosy.hardware.vpad

import android.os.Build
import android.util.Log
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.hardware.pad.MutedPadDevices
import com.nendo.argosy.hardware.pad.NsoHidNode
import com.nendo.argosy.hardware.pad.NsoHidPad
import com.nendo.argosy.hardware.pad.NsoPadModel
import com.nendo.argosy.hardware.pad.PlayerLights
import com.nendo.argosy.hardware.pad.VirtualPadState
import com.nendo.argosy.libretro.SeatPolicy
import com.nendo.argosy.padshim.PadShim
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.system.exitProcess

/**
 * Entry point of the pad daemon, run as root by the parent loop (`loop.sh`) under `app_process`
 * with Argosy's APK on the class path. Arguments: the `vpad` directory, the path of
 * `libargosypad.so`, and the heartbeat fifo the loop reads. The mode comes from `config.json` at
 * start.
 */
object VpadDaemonMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val dir = File(args[0])
        PadShim.load(args[1])
        runCatching { File("/proc/self/oom_score_adj").writeText("-1000") }
        val heartbeat = FileOutputStream(args[2])
        exitProcess(PadDaemon(dir, heartbeat, VpadConfig.mode(VpadConfig.read(dir))).run())
    }
}

private class PadDaemon(
    private val dir: File,
    private val heartbeat: FileOutputStream,
    private val mode: VpadMode
) {
    private val pads = mutableListOf<SourcePad>()
    private val nodeOwners = mutableMapOf<String, SourcePad>()
    private val skipped = mutableMapOf<String, NodeVerdict>()
    private val skippedNames = mutableMapOf<String, String>()
    private val unseated = mutableSetOf<String>()
    private var hidden: Set<String> = emptySet()
    private val deferred = mutableMapOf<String, Pair<List<String>, Long>>()
    private var hubDevices: Map<String, EventHubDevice> = emptyMap()
    private val policy = SeatPolicy { pads.map { it.facts() } }
    private val joyCons = JoyConPads(pads, JoyConSeats())
    private var outputs: VirtualOutputs? = null
    private var lastScan = 0L
    private var lastNsoDiscover = 0L
    private var lastStatus = ""
    private var lastError = ""
    private var appliedOrder: Map<String, Int>? = null
    private var session = VpadSessionConfig()
    private var configStamp = 0L to 0L
    private var actionCodesFree = false
    private val ownApk: String = System.getProperty("java.class.path").orEmpty()
    private val readBuffer = IntArray(READ_BATCH * PadShim.EVENT_FIELDS)
    private val mutedFile = File(dir.parentFile, MutedPadDevices.FILE_NAME)
    private val genericLayout by lazy { loadLayout("") }
    private val nso = NsoPads(
        mutedFile,
        if (mode == VpadMode.GATEKEEPER) SeatedNsoOutput() else UhidNsoOutput(dir.parentFile, ::controllerNumberOf, ::log),
        ::log
    )

    @Volatile
    private var lastTick = System.nanoTime()

    fun run(): Int {
        writeStatus(VpadState.STARTING)
        nso.start()
        if (mode == VpadMode.GATEKEEPER) {
            actionCodesFree = ActionCodes.ALL.none { genericLayout.keyLabel(it) != null }
            if (!actionCodesFree) {
                lastError = VpadError.ACTION_CODES_MAPPED
                log("Generic.kl maps a raw hotkey code, raw hotkeys are off")
            }
            outputs = VirtualOutputs.create(actionCodesFree).getOrElse {
                lastError = VpadError.UINPUT_FAILED
                log("virtual pads not created: ${it.message}")
                writeStatus(VpadState.FAILED)
                return VpadFiles.EXIT_FAILED
            }
        }
        startSupervisor()
        log("daemon up mode=${mode.token} pid=${android.os.Process.myPid()} pads=${outputs?.padFds?.toList()} keys=${outputs?.keysFd}")
        writeStatus(VpadState.RUNNING)
        while (true) {
            val now = System.nanoTime()
            val nsoReady = mode == VpadMode.NSO_ONLY || virtualPadsListed()
            if (now - lastScan >= SCAN_INTERVAL_NANOS) {
                lastScan = now
                lastNsoDiscover = now
                dueRestart()?.let { return restart(it) }
                if (mode == VpadMode.GATEKEEPER) scan()
                if (nsoReady) nso.scan()
            } else if (nsoReady && now - lastNsoDiscover >= NSO_DISCOVER_INTERVAL_NANOS) {
                lastNsoDiscover = now
                nso.discover()
            }
            nso.adoptWoken(System.nanoTime())
            if (!joyCons.isEmpty) {
                refreshSession()
                joyCons.update(now)
            }
            pollOnce()
            lastTick = System.nanoTime()
            if (pads.any { it.player > 0 && it.chord.update(it.held, lastTick) }) return panic()
            writeStatus(VpadState.RUNNING)
        }
    }

    private fun pollOnce() {
        val sources = pads.flatMap { pad -> pad.nodes.map { pad to it } }
        val hids = nso.polled
        val padFds = outputs?.padFds ?: IntArray(0)
        val fds = IntArray(sources.size + hids.size + padFds.size)
        sources.forEachIndexed { i, (_, node) -> fds[i] = node.fd }
        hids.forEachIndexed { i, hid -> fds[sources.size + i] = hid.fd }
        padFds.forEachIndexed { i, fd -> fds[sources.size + hids.size + i] = fd }
        val revents = IntArray(fds.size)
        if (PadShim.pollFds(fds, POLL_TIMEOUT_MS, revents) <= 0) return
        refreshSession()
        sources.forEachIndexed { i, (pad, node) ->
            if (revents[i] != 0) readSource(pad, node, revents[i])
        }
        hids.forEachIndexed { i, hid ->
            val event = revents[sources.size + i]
            if (event != 0) nso.onReadable(hid, event and (POLLERR or POLLHUP) != 0, System.nanoTime())
        }
        padFds.forEachIndexed { i, fd ->
            if (revents[sources.size + hids.size + i] and POLLIN != 0) readForceFeedback(i + 1, fd)
        }
    }

    private fun readSource(pad: SourcePad, node: SourceNode, revents: Int) {
        while (true) {
            val count = PadShim.readEvents(node.fd, readBuffer)
            if (count < 0 || (count == 0 && revents and (POLLERR or POLLHUP) != 0)) {
                dropNode(pad, node)
                return
            }
            if (count == 0) return
            for (i in 0 until count) {
                val base = i * PadShim.EVENT_FIELDS
                val out = node.onEvent(readBuffer[base], readBuffer[base + 1], readBuffer[base + 2])
                if (out.isNotEmpty()) deliver(pad, out)
            }
            if (count < READ_BATCH) return
        }
    }

    private fun deliver(pad: SourcePad, events: List<OutEvent>) {
        if (pad.player == 0 && !pad.isJoyCon && events.any(::claimsSeat)) seat(pad)
        outputs?.emit(pad.player, events)
    }

    private fun claimsSeat(event: OutEvent): Boolean =
        event.target == OutEvent.Target.PAD && event.value != 0 &&
            (event.type == VirtualPadLayout.EV_KEY ||
                event.code == VirtualPadLayout.ABS_HAT0X || event.code == VirtualPadLayout.ABS_HAT0Y)

    private fun seat(pad: SourcePad) {
        policy.setBenched(pads.filter { it.isJoyCon }.mapTo(mutableSetOf()) { it.controllerId })
        val seat = policy.claim(pad.facts(), isGamepad = true)
        if (seat !in 0 until VirtualPadLayout.PAD_COUNT) {
            log("${pad.name} unseated: all ${VirtualPadLayout.PAD_COUNT} players taken")
            if (pad.hid != null) return
            pad.nodes.forEach { unseated += it.path }
            removePad(pad, releaseSeat = true)
            return
        }
        assignPlayers()
    }

    private fun assignPlayers() {
        val out = outputs ?: return
        val changes = PadSeating.changes(pads, policy::seatOf)
        changes.leaving.forEach(::unseat)
        changes.moving.forEach { (pad, player) ->
            if (pad.player > 0) {
                out.emit(pad.player, pad.neutral())
                PadShim.ffForget(out.padFds[pad.player - 1])
            }
            PadShim.ffForget(out.padFds[player - 1])
            log("${pad.name} seated as P$player")
            pad.player = player
            pad.hid?.let { lightPlayer(it.pad, player) }
                ?: pad.nodes.forEach { PlayerLights.light(it.copyOf ?: it.path, player) }
        }
    }

    private fun lightPlayer(pad: NsoHidPad, player: Int) {
        try {
            pad.lightPlayer(player)
        } catch (e: IOException) {
            log("${pad.node.hidraw} lights not set: ${e.message}")
        }
    }

    private fun readForceFeedback(player: Int, padFd: Int) {
        val rumbleFd = pads.firstOrNull { it.player == player }?.rumbleFd ?: -1
        while (true) {
            val count = PadShim.readEvents(padFd, readBuffer)
            if (count <= 0) return
            for (i in 0 until count) {
                val base = i * PadShim.EVENT_FIELDS
                val type = readBuffer[base]
                val code = readBuffer[base + 1]
                val value = readBuffer[base + 2]
                when {
                    type == VirtualPadLayout.EV_UINPUT && code == VirtualPadLayout.UI_FF_UPLOAD ->
                        PadShim.ffUpload(padFd, value, rumbleFd)
                    type == VirtualPadLayout.EV_UINPUT && code == VirtualPadLayout.UI_FF_ERASE ->
                        PadShim.ffErase(padFd, value, rumbleFd)
                    type == VirtualPadLayout.EV_FF -> PadShim.ffPlay(padFd, rumbleFd, code, value)
                }
            }
            if (count < READ_BATCH) return
        }
    }

    private fun scan() {
        val present = File(INPUT_DIR).list().orEmpty()
            .filter { it.startsWith("event") }
            .map { "$INPUT_DIR/$it" }
            .toSet()
        (skipped.keys - present).forEach { skipped.remove(it); skippedNames.remove(it) }
        unseated.retainAll(present)
        hidden = (nodeOwners.keys + joyCons.grabbedPaths).filter { it !in present && MapperCopies.isAlive(it) }.toSet()
        val gone = nodeOwners.filter { (path, pad) ->
            (path !in present && path !in hidden) || pad.nodes.any { it.path == path && it.copyOf in present }
        }
        gone.forEach { (path, pad) -> pad.nodes.firstOrNull { it.path == path }?.let { dropNode(pad, it) } }
        joyCons.missingFrom(present + hidden).forEach(::dropJoyCon)
        reconsiderCopies(present)
        val nsoNodes = nso.kernelNodes
        val fresh = present.filter {
            it !in nodeOwners && it !in skipped && it !in unseated && it !in nsoNodes && !joyCons.owns(it)
        }
        if (fresh.isEmpty()) return
        hubDevices = hubDevices.filterKeys { it in present }
        if (fresh.any { it !in hubDevices } || !virtualPadsListed()) hubDevices = readEventHub()
        if (!virtualPadsListed()) return
        fresh.sorted().forEach { consider(it, present) }
    }

    private fun isHidden(pad: SourcePad): Boolean = pad.nodes.any { it.path in hidden }

    private fun reconsiderCopies(present: Set<String>) {
        val copies = skipped.filterValues { it == NodeVerdict.MAPPER_CLONE }.keys
        if (copies.isEmpty()) return
        val inputs = MapperCopies.kernelInputs()
        copies.filter { originalOf(skippedNames[it].orEmpty(), inputs, present) != null }.forEach(skipped::remove)
    }

    private fun originalOf(copyName: String, inputs: List<KernelInput>, present: Set<String>): KernelInput? {
        val read = nodeOwners.keys + joyCons.grabbedPaths + pads.flatMap { pad -> pad.nodes.mapNotNull { it.copyOf } }
        return MapperCopies.originalOf(copyName, inputs, present, read)
    }

    private fun virtualPadsListed(): Boolean {
        val names = hubDevices.values.map { it.name }.toSet()
        return (1..VirtualPadLayout.PAD_COUNT).all { VirtualPadLayout.padName(it) in names }
    }

    private fun consider(path: String, present: Set<String>) {
        val fd = PadShim.openNode(path, true).takeIf { it >= 0 } ?: PadShim.openNode(path, false)
        if (fd < 0) return
        val facts = NodeReader.facts(path, fd)
        if (facts == null) {
            PadShim.closeFd(fd)
            return
        }
        val verdict = NodeFilter.verdict(facts, Build.MODEL, Build.MANUFACTURER)
        val original = facts.name.takeIf { verdict == NodeVerdict.MAPPER_CLONE }
            ?.let { originalOf(it, MapperCopies.kernelInputs(), present) }
        if (verdict != NodeVerdict.CANDIDATE && original == null) {
            PadShim.closeFd(fd)
            if (verdict != NodeVerdict.NOT_GAMEPAD) log("skipped $path ${facts.name}: $verdict")
            skipped[path] = verdict
            skippedNames[path] = facts.name
            return
        }
        if (hubDevices[path]?.describes(facts) != true) hubDevices = readEventHub()
        val hub = hubDevices[path]?.takeIf { it.describes(facts) }
        if (hub == null) {
            PadShim.closeFd(fd)
            return
        }
        val ranges = NodeReader.ranges(fd)
        JoyConNode.of(facts, fd, hub.descriptor, ranges, NodeReader.hasRumble(fd))?.let { half ->
            joyCons.adopt(half)
            log("found $path ${facts.name} descriptor=${hub.descriptor}")
            return assignPlayers()
        }
        val layout = loadLayout(hub.keyLayoutFile).correctedFor(facts)
        val held = NodeReader.heldKeys(fd).mapNotNull(layout::keyLabel)
        val now = System.nanoTime()
        val since = deferred[path]?.takeIf { it.first == held }?.second
        if (held.isNotEmpty() && (since == null || now - since < STALE_HOLD_NANOS)) {
            if (since == null) {
                deferred[path] = held to now
                log("deferring $path ${facts.name}: held $held")
            }
            PadShim.closeFd(fd)
            return
        }
        if (held.isNotEmpty()) log("grabbing $path with stale held $held")
        deferred.remove(path)
        val grabbed = PadShim.grab(fd, true)
        if (grabbed != 0) {
            log("grab of $path refused errno=${-grabbed}")
            PadShim.closeFd(fd)
            skipped[path] = NodeVerdict.OTHER_VIRTUAL
            return
        }
        val node = SourceNode(path, fd, PadTranslator(layout, ranges), NodeReader.hasRumble(fd), copyOf = original?.path)
        val pad = pads.firstOrNull { it.descriptor == hub.descriptor && !it.isJoyCon && !isHidden(it) } ?: SourcePad(
            descriptor = hub.descriptor,
            controllerId = idFor(facts, hub.descriptor, original),
            name = facts.name,
            isBuiltIn = NodeFilter.isBuiltIn(facts, Build.MODEL, Build.MANUFACTURER),
            nodes = mutableListOf(),
            hasSelect = layout.scanCodeFor("BUTTON_SELECT")?.let { it in facts.keys } == true
        ).also { pads += it }
        pad.nodes += node
        nodeOwners[path] = pad
        configure(pad)
        log("grabbed $path ${facts.name} descriptor=${hub.descriptor} layout=${hub.keyLayoutFile.ifEmpty { "Generic" }}")
        if (pad.player == 0 && policy.seatOf(pad.controllerId) != null) {
            policy.releaseDisconnected(pads.mapTo(mutableSetOf()) { it.controllerId })
            assignPlayers()
        }
    }

    private fun idFor(facts: NodeFacts, descriptor: String, original: KernelInput?): String {
        val taken = pads.map { it.controllerId }
        val named = original?.takeIf { JoyConIds.sideOf(it.vendor, it.product) == null }
            ?: return PadSeating.freeId(facts.vendor, facts.product, "", descriptor, taken)
        val real = InputDescriptor.of(named.vendor, named.product, named.uniq)
        return PadSeating.freeId(named.vendor, named.product, named.uniq, real, taken)
    }

    private fun loadLayout(path: String): KeyLayout {
        val file = path.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.canRead() } ?: File(GENERIC_KL)
        return runCatching { KeyLayout.parse(file.readText()) }.getOrElse { KeyLayout(emptyMap(), emptyMap()) }
    }

    private fun readEventHub(): Map<String, EventHubDevice> = runCatching {
        val dump = ProcessBuilder("dumpsys", "input").redirectErrorStream(true).start()
            .inputStream.bufferedReader().readLines()
        EventHubDevices.parse(dump).associateBy { it.path }
    }.getOrElse {
        log("dumpsys input failed: ${it.message}")
        hubDevices
    }

    private fun controllerNumberOf(path: String): Int {
        hubDevices = readEventHub()
        return hubDevices[path]?.controllerNumber ?: 0
    }

    private fun nsoDescriptor(node: NsoHidNode, kernelNodes: List<String>): String {
        if (kernelNodes.any { it !in hubDevices }) hubDevices = readEventHub()
        kernelNodes.firstNotNullOfOrNull { hubDevices[it]?.descriptor?.takeIf(String::isNotEmpty) }?.let { return it }
        val taken = pads.map { it.descriptor }.toSet()
        return generateSequence(0) { it + 1 }
            .map { InputDescriptor.of(NsoPadModel.VENDOR_ID, node.model.productId, node.uniq, nonce = it) }
            .first { it !in taken }
    }

    private fun dropJoyCon(path: String) {
        joyCons.drop(path)
        hubDevices -= path
        policy.releaseDisconnected(pads.mapTo(mutableSetOf()) { it.controllerId })
        assignPlayers()
    }

    private fun dropNode(pad: SourcePad, node: SourceNode) {
        if (pad.isJoyCon) return dropJoyCon(node.path)
        if (pad.player > 0) outputs?.emit(pad.player, node.translator.neutral())
        PadShim.closeFd(node.fd)
        pad.nodes.remove(node)
        nodeOwners.remove(node.path)
        hubDevices -= node.path
        log("released ${node.path} (${pad.name})")
        if (pad.nodes.isEmpty() && pad.hid == null) removePad(pad, releaseSeat = true)
    }

    private fun removePad(pad: SourcePad, releaseSeat: Boolean) {
        val out = outputs
        if (pad.player > 0 && out != null) {
            out.emit(pad.player, pad.neutral())
            PadShim.ffForget(out.padFds[pad.player - 1])
        }
        pad.nodes.forEach { nodeOwners.remove(it.path) }
        pad.release()
        pads.remove(pad)
        if (releaseSeat) policy.releaseDisconnected(pads.map { it.controllerId }.toSet())
        pad.player = 0
        assignPlayers()
    }

    private fun panic(): Int {
        log("panic chord held: releasing every pad")
        pads.toList().forEach { removePad(it, releaseSeat = false) }
        nso.closeAll()
        outputs?.destroy()
        writeStatus(VpadState.SUSPENDED)
        return VpadFiles.EXIT_SUSPENDED
    }

    private fun dueRestart(): VpadRestart.Due? {
        val config = VpadConfig.read(dir)
        VpadRestart.due(config, ownApk, dir, mode)?.let { return it }
        if (mode == VpadMode.GATEKEEPER) {
            applySavedOrder(VpadConfig.savedOrder(config))
            applySession(config)
        }
        return null
    }

    private fun refreshSession() {
        if (mode != VpadMode.GATEKEEPER) return
        val file = File(dir, VpadFiles.CONFIG)
        val stamp = file.lastModified() to file.length()
        if (stamp == configStamp) return
        configStamp = stamp
        applySession(VpadConfig.read(dir))
    }

    private fun applySession(configJson: String?) {
        val next = VpadSessionJson.parse(configJson)
        if (next == session) return
        val remapsBefore = session.foreground.remaps
        session = next
        joyCons.seatScreenOpen = next.seatScreenOpen
        if (remapsBefore != next.foreground.remaps) log("session remaps ${if (next.foreground.remaps) "on" else "off"}")
        pads.forEach(::configure)
    }

    private fun configure(pad: SourcePad) {
        val keys = if (actionCodesFree) session.hotkeys else emptySet()
        val combos = if (actionCodesFree) session.combosFor(pad.controllerId) else emptyList()
        val events = pad.configure(session.remapFor(pad.controllerId), keys, combos)
        if (events.isNotEmpty() && pad.player > 0) outputs?.emit(pad.player, events)
    }

    private fun applySavedOrder(order: Map<String, Int>) {
        if (order == appliedOrder) return
        appliedOrder = order
        val seats = order.filterValues { it in 0 until VirtualPadLayout.PAD_COUNT }
        policy.setSavedOrder(seats)
        joyCons.onSavedOrder(seats.keys)
        val leftOut = pads.filter { it.player > 0 && it.controllerId !in seats }
        policy.releaseClaims(leftOut.mapTo(mutableSetOf()) { it.controllerId })
        leftOut.forEach(::unseat)
        log("saved order now ${order.size} pads")
        assignPlayers()
    }

    private fun unseat(pad: SourcePad) {
        val out = outputs?.takeIf { pad.player > 0 } ?: return
        out.emit(pad.player, pad.neutral())
        PadShim.ffForget(out.padFds[pad.player - 1])
        log("${pad.name} unseated from P${pad.player}")
        pad.player = 0
    }

    private fun restart(due: VpadRestart.Due): Int {
        log("restarting from mode ${mode.token} on $ownApk for ${due.reason}")
        pads.toList().forEach { removePad(it, releaseSeat = false) }
        nso.closeAll()
        outputs?.destroy()
        writeStatus(VpadState.STARTING)
        return due.exit
    }

    private fun startSupervisor() {
        Thread({
            var lastBeat = 0L
            while (true) {
                Thread.sleep(SUPERVISOR_MS)
                val now = System.nanoTime()
                if (now - lastTick > WEDGED_NANOS) {
                    log("main loop silent for ${(now - lastTick) / 1_000_000} ms, exiting")
                    NsoPads.clearMuted(mutedFile)
                    writeFinalStatus(VpadState.FAILED, VpadError.WEDGED)
                    Runtime.getRuntime().halt(VpadFiles.EXIT_FAILED)
                }
                if (now - lastBeat >= HEARTBEAT_NANOS) {
                    lastBeat = now
                    try {
                        heartbeat.write('\n'.code)
                        heartbeat.flush()
                    } catch (e: IOException) {
                        log("parent loop gone (${e.message}), exiting")
                        NsoPads.clearMuted(mutedFile)
                        writeFinalStatus(VpadState.STOPPED, VpadError.LOOP_GONE)
                        writeLoopState(VpadState.STOPPED)
                        Runtime.getRuntime().halt(VpadFiles.EXIT_STOPPED)
                    }
                }
            }
        }, "vpad-supervisor").apply {
            isDaemon = true
            start()
        }
    }

    private fun writeStatus(state: String) {
        val json = JSONObject()
            .put("schema", 1)
            .put("state", state)
            .put("mode", mode.token)
            .put("pid", android.os.Process.myPid())
            .put("lastError", lastError)
            .put("apk", ownApk)
            .put("actionKeys", actionCodesFree && outputs != null)
            .put("pads", JSONArray().apply {
                pads.forEach { pad ->
                    put(JSONObject()
                        .put("controllerId", pad.controllerId)
                        .put("descriptor", if (isHidden(pad)) "" else pad.descriptor)
                        .put("name", pad.name)
                        .put("builtIn", pad.isBuiltIn)
                        .put("player", pad.player)
                        .put("nodes", JSONArray(pad.nodes.map { it.path } + listOfNotNull(pad.hid?.pad?.node?.hidraw))))
                }
            })
            .put("nsoPads", JSONArray(nso.polled.map { "${it.node.model.name} ${it.node.hidraw}" }))
            .put("unseated", JSONArray(unseated.sorted()))
            .put("mapperClones", JSONArray(
                skipped.filterValues { it == NodeVerdict.MAPPER_CLONE }.keys.mapNotNull { skippedNames[it] }.distinct()
            ))
            .toString()
        if (json == lastStatus) return
        lastStatus = json
        runCatching {
            val tmp = File(dir, "${VpadFiles.STATUS}.tmp")
            tmp.writeText(json)
            tmp.setReadable(true, false)
            if (!tmp.renameTo(File(dir, VpadFiles.STATUS))) throw IOException("rename failed")
        }.onFailure { log("status not written: ${it.message}") }
    }

    private fun writeFinalStatus(state: String, error: String) {
        val json = JSONObject()
            .put("schema", 1)
            .put("state", state)
            .put("mode", mode.token)
            .put("pid", android.os.Process.myPid())
            .put("lastError", error)
            .put("apk", ownApk)
            .put("pads", JSONArray())
            .toString()
        runCatching {
            val tmp = File(dir, "${VpadFiles.STATUS}.final.tmp")
            tmp.writeText(json)
            tmp.setReadable(true, false)
            tmp.renameTo(File(dir, VpadFiles.STATUS))
        }
    }

    private fun writeLoopState(state: String) {
        val owner = runCatching { File(VpadFiles.OWNER).readText().trim().split(' ') }.getOrNull()
        val ownerPid = owner?.getOrNull(2)
        val liveLoop = ownerPid != null && runCatching {
            File("/proc/$ownerPid/cmdline").readText().contains("${VpadFiles.DIR}/${VpadFiles.LOOP_SCRIPT}")
        }.getOrDefault(false)
        if (liveLoop) return
        runCatching {
            val tmp = File(dir, "${VpadFiles.LOOP_STATE}.tmp")
            tmp.writeText("$state\n")
            tmp.setReadable(true, false)
            tmp.renameTo(File(dir, VpadFiles.LOOP_STATE))
        }
    }

    private fun log(message: String) {
        Log.i(TAG, message)
        println(message)
    }

    private inner class JoyConSeats : JoyConHost {
        override fun unseat(pad: SourcePad) = this@PadDaemon.unseat(pad)

        override fun release(pad: SourcePad) {
            if (pad.player > 0) outputs?.emit(pad.player, pad.neutral())
        }

        override fun configure(pad: SourcePad) = this@PadDaemon.configure(pad)
        override fun log(message: String) = this@PadDaemon.log(message)
    }

    private inner class SeatedNsoOutput : NsoOutput {
        override fun attach(pad: NsoHidPad, kernelNodes: List<String>): Boolean {
            val descriptor = nsoDescriptor(pad.node, kernelNodes)
            val source = SourcePad(
                descriptor = descriptor,
                controllerId = "${NsoPadModel.VENDOR_ID}:${pad.node.model.productId}:$descriptor",
                name = pad.node.hidName.ifEmpty { pad.node.model.virtualName },
                isBuiltIn = false,
                nodes = mutableListOf(),
                hasSelect = pad.node.model.hasSelect,
                hid = HidSource(pad, PadTranslator(genericLayout, NsoEvdev.RANGES))
            )
            pads += source
            configure(source)
            log("${pad.node.model} on ${pad.node.hidraw} is a source pad, descriptor=$descriptor")
            return true
        }

        override fun send(pad: NsoHidPad, state: VirtualPadState) {
            val source = sourceOf(pad) ?: return
            val events = source.hid?.onState(state).orEmpty()
            if (events.isNotEmpty()) deliver(source, events)
        }

        override fun detach(pad: NsoHidPad) {
            sourceOf(pad)?.let { removePad(it, releaseSeat = true) }
        }

        override fun tick() = Unit

        private fun sourceOf(pad: NsoHidPad): SourcePad? = pads.firstOrNull { it.hid?.pad === pad }
    }

    private companion object {
        const val TAG = "VpadDaemon"
        const val INPUT_DIR = "/dev/input"
        const val GENERIC_KL = "/system/usr/keylayout/Generic.kl"
        const val READ_BATCH = 64
        const val POLL_TIMEOUT_MS = 250
        const val POLLIN = 0x1
        const val POLLERR = 0x8
        const val POLLHUP = 0x10
        const val SCAN_INTERVAL_NANOS = 1_000_000_000L
        const val NSO_DISCOVER_INTERVAL_NANOS = 250_000_000L
        const val SUPERVISOR_MS = 250L
        const val WEDGED_NANOS = 2_000_000_000L
        const val HEARTBEAT_NANOS = 1_000_000_000L
        const val STALE_HOLD_NANOS = 2_000_000_000L
    }
}
