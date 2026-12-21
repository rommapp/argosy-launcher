package com.nendo.argosy.hardware.pad

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.nendo.argosy.padshim.PadShim
import java.io.File
import java.io.IOException

/**
 * A Nintendo Switch Online pad as its hidraw node's uevent describes it. [inputDir] is the sysfs
 * folder holding the input devices the kernel made from the same HID device.
 */
data class NsoHidNode(
    val hidraw: String,
    val model: NsoPadModel,
    val bluetooth: Boolean,
    val hidName: String,
    val uniq: String,
    val inputDir: File
) {
    companion object {
        private const val BUS_BLUETOOTH = "0005"
        private val HID_ID = Regex("""HID_ID=(0003|0005):0000([0-9A-F]{4}):0000([0-9A-F]{4})""")
        private val HID_NAME = Regex("""HID_NAME=(.*)""")
        private val HID_UNIQ = Regex("""HID_UNIQ=(.*)""")

        /**
         * The NSO pad behind the `/sys/class/hidraw` entry [node], or null for any other device,
         * including the uhid gamepads Argosy itself publishes.
         */
        fun describe(node: File): NsoHidNode? {
            val uevent = runCatching { File(node, "device/uevent").readText() }.getOrNull() ?: return null
            return parse(uevent, "/dev/${node.name}", File(node, "device/input"))
        }

        internal fun parse(uevent: String, hidraw: String, inputDir: File): NsoHidNode? {
            if ("HID_PHYS=${UhidGamepad.PHYS}" in uevent) return null
            val ids = HID_ID.find(uevent) ?: return null
            if (ids.groupValues[2].toInt(16) != NsoPadModel.VENDOR_ID) return null
            val model = NsoPadModel.forProduct(ids.groupValues[3].toInt(16)) ?: return null
            return NsoHidNode(
                hidraw = hidraw,
                model = model,
                bluetooth = ids.groupValues[1] == BUS_BLUETOOTH,
                hidName = HID_NAME.find(uevent)?.groupValues?.get(1).orEmpty(),
                uniq = HID_UNIQ.find(uevent)?.groupValues?.get(1).orEmpty(),
                inputDir = inputDir
            )
        }
    }
}

/**
 * An open hidraw node of an NSO pad: wakes the pad, decodes its full input reports into
 * [VirtualPadState]s and lights its player LEDs. The node is non-blocking, so [fd] can sit in a
 * poll set beside evdev nodes.
 */
class NsoHidPad private constructor(
    val node: NsoHidNode,
    private val file: ParcelFileDescriptor
) : AutoCloseable {
    val fd: Int get() = file.fd

    private val report = ByteArray(NsoPadModel.REPORT_SIZE)
    private var center: StickCenter? = null
    private var last: VirtualPadState? = null
    private var counter = 1
    private var lit = 0
    private var lightsBroken = false

    /**
     * Sends the USB handshake, or selects full input reports over Bluetooth. Blocks for a few
     * hundred milliseconds.
     */
    fun wake() {
        if (node.bluetooth) {
            subcommand(SET_INPUT_MODE, NsoPadModel.FULL_INPUT_REPORT)
            Thread.sleep(HANDSHAKE_STEP_MS)
            return
        }
        HANDSHAKE.forEach { step ->
            val report = ByteArray(NsoPadModel.REPORT_SIZE)
            report[0] = USB_COMMAND.toByte()
            report[1] = step.toByte()
            write(report)
            Thread.sleep(HANDSHAKE_STEP_MS)
        }
    }

    /**
     * Every state change among the reports pending now, oldest first. Throws [IOException] once
     * the pad is gone.
     */
    fun read(): List<VirtualPadState> {
        val states = mutableListOf<VirtualPadState>()
        while (true) {
            val count = try {
                Os.read(file.fileDescriptor, report, 0, report.size)
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EAGAIN) return states
                throw IOException(e)
            }
            if (count <= 0) throw IOException("end of stream")
            if (count < MIN_REPORT || (report[0].toInt() and 0xFF) != NsoPadModel.FULL_INPUT_REPORT) continue
            if (center == null) center = node.model.centerOf(report)
            val state = node.model.decode(report, center)
            if (state != last) {
                states += state
                last = state
            }
        }
    }

    /**
     * Lights the LEDs of [player] once; does nothing for player 0, the player already lit, or
     * after a write the pad refused. Throws [IOException] on that refusal.
     */
    fun lightPlayer(player: Int) {
        if (player <= 0 || player == lit || lightsBroken) return
        try {
            subcommand(SET_PLAYER_LIGHTS, PLAYER_LIGHTS.getOrElse(player - 1) { PLAYER_LIGHTS.last() })
        } catch (e: IOException) {
            lightsBroken = true
            throw e
        }
        lit = player
    }

    override fun close() {
        runCatching { file.close() }
    }

    private fun subcommand(id: Int, argument: Int) {
        val report = ByteArray(NsoPadModel.REPORT_SIZE)
        report[0] = SUBCOMMAND_REPORT.toByte()
        report[1] = (counter++ and 0x0F).toByte()
        NEUTRAL_RUMBLE.forEachIndexed { index, value -> report[2 + index] = value.toByte() }
        report[2 + NEUTRAL_RUMBLE.size] = id.toByte()
        report[3 + NEUTRAL_RUMBLE.size] = argument.toByte()
        write(report)
    }

    private fun write(bytes: ByteArray) {
        try {
            Os.write(file.fileDescriptor, bytes, 0, bytes.size)
        } catch (e: ErrnoException) {
            throw IOException(e)
        }
    }

    companion object {
        private const val HANDSHAKE_STEP_MS = 120L
        private const val MIN_REPORT = 12
        private const val USB_COMMAND = 0x80
        private const val SUBCOMMAND_REPORT = 0x01
        private const val SET_INPUT_MODE = 0x03
        private const val SET_PLAYER_LIGHTS = 0x30
        private val HANDSHAKE = intArrayOf(0x02, 0x03, 0x02, 0x04)
        private val PLAYER_LIGHTS = intArrayOf(0x1, 0x3, 0x7, 0xF, 0x9, 0xA, 0xB, 0x6)
        private val NEUTRAL_RUMBLE = intArrayOf(0x00, 0x01, 0x40, 0x40, 0x00, 0x01, 0x40, 0x40)

        /**
         * Opens [node] read-write and non-blocking, or returns null when the kernel refuses.
         */
        fun open(node: NsoHidNode): NsoHidPad? {
            val fd = PadShim.openNode(node.hidraw, true)
            if (fd < 0) return null
            return NsoHidPad(node, ParcelFileDescriptor.adoptFd(fd))
        }
    }
}
