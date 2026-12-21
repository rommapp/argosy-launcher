package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.pad.NsoHidPad
import com.nendo.argosy.hardware.pad.NsoPadModel
import com.nendo.argosy.hardware.pad.PadSeats
import com.nendo.argosy.hardware.pad.UhidGamepad
import com.nendo.argosy.hardware.pad.VirtualPadState
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The NSO_ONLY output: republishes each NSO pad as a uhid gamepad named after its model, with uniq
 * `argosy-<pad uniq>` and Nintendo's ids, and lights the player that [PadSeats] in [filesDir]
 * give the gamepad's controller number. [controllerNumberOf] reads Android's controller number for
 * a `/dev/input` path, 0 while Android has none.
 */
class UhidNsoOutput(
    private val filesDir: File,
    private val controllerNumberOf: (String) -> Int,
    private val log: (String) -> Unit
) : NsoOutput {
    private class Republished(val gamepad: UhidGamepad, val uniq: String) {
        var controllerNumber = 0
    }

    private val republished = mutableMapOf<NsoHidPad, Republished>()

    override fun attach(pad: NsoHidPad, kernelNodes: List<String>): Boolean {
        val gamepad = try {
            UhidGamepad(FileOutputStream(UHID_NODE))
        } catch (e: IOException) {
            log("uhid not opened for ${pad.node.hidraw}: ${e.message}")
            return false
        }
        val uniq = "argosy-${pad.node.uniq}"
        try {
            gamepad.create(
                name = pad.node.model.virtualName,
                uniq = uniq,
                vendorId = NsoPadModel.VENDOR_ID,
                productId = pad.node.model.productId
            )
        } catch (e: IOException) {
            log("uhid gamepad not created for ${pad.node.hidraw}: ${e.message}")
            gamepad.close()
            return false
        }
        republished[pad] = Republished(gamepad, uniq)
        return true
    }

    override fun send(pad: NsoHidPad, state: VirtualPadState) {
        val out = republished[pad] ?: return
        try {
            out.gamepad.send(state)
        } catch (e: IOException) {
            log("${out.uniq} report not sent: ${e.message}")
        }
    }

    override fun detach(pad: NsoHidPad) {
        republished.remove(pad)?.gamepad?.close()
    }

    override fun tick() {
        if (republished.isEmpty()) return
        val live = PadSeats.read(File(filesDir, PadSeats.FILE_NAME))
        val saved = PadSeats.read(File(filesDir, PadSeats.SAVED_FILE_NAME))
        republished.forEach { (pad, out) ->
            if (out.controllerNumber == 0) out.controllerNumber = eventPathOf(out.uniq)?.let(controllerNumberOf) ?: 0
            val player = PadSeats.playerFor(out.controllerNumber, live, saved)
            try {
                pad.lightPlayer(player)
            } catch (e: IOException) {
                log("${out.uniq} lights not set: ${e.message}")
            }
        }
    }

    private fun eventPathOf(uniq: String): String? {
        val input = File(INPUT_CLASS).listFiles().orEmpty().firstOrNull { node ->
            runCatching {
                File(node, "uniq").readText().trim() == uniq && File(node, "phys").readText().trim() == UhidGamepad.PHYS
            }.getOrDefault(false)
        } ?: return null
        val event = input.listFiles()?.firstOrNull { it.name.startsWith("event") } ?: return null
        return "/dev/input/${event.name}"
    }

    private companion object {
        const val UHID_NODE = "/dev/uhid"
        const val INPUT_CLASS = "/sys/class/input"
    }
}
