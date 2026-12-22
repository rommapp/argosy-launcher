package com.nendo.argosy.hardware.pad

import java.io.File

/**
 * The four-light player pattern Nintendo pads show for a seat, as a bit mask over lights one to
 * four, and the kernel LED class devices that carry it on a pad the kernel drives.
 */
object PlayerLights {
    private val MASKS = intArrayOf(0x1, 0x3, 0x7, 0xF, 0x9, 0xA, 0xB, 0x6)
    private val PLAYER_LED = Regex(":player-([1-4])$")

    fun mask(player: Int): Int = MASKS.getOrElse(player - 1) { MASKS.last() }

    /**
     * Lights [player] on every `player-N` LED under the HID device behind [inputNode], an evdev
     * path such as `/dev/input/event18`. Returns false when that device has no player LEDs.
     */
    fun light(inputNode: String, player: Int, sysfsInput: File = File("/sys/class/input")): Boolean {
        val leds = ledsFor(inputNode, sysfsInput)
        if (leds.isEmpty()) return false
        val mask = mask(player)
        leds.forEach { (index, dir) ->
            val on = mask and (1 shl (index - 1)) != 0
            runCatching { File(dir, "brightness").writeText(if (on) "1" else "0") }
        }
        return true
    }

    internal fun ledsFor(inputNode: String, sysfsInput: File): List<Pair<Int, File>> {
        val input = File(sysfsInput, inputNode.substringAfterLast('/')).canonicalFile
        val hidDevice = input.parentFile?.parentFile?.parentFile ?: return emptyList()
        val ledDir = File(hidDevice, "leds")
        return ledDir.listFiles().orEmpty().mapNotNull { dir ->
            PLAYER_LED.find(dir.name)?.groupValues?.get(1)?.toInt()?.let { it to dir }
        }.sortedBy { it.first }
    }
}
