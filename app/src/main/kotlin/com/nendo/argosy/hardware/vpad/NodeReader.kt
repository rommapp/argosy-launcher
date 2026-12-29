package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.padshim.PadShim
import java.io.File

internal object NodeReader {
    private const val SYSFS_INPUT = "/sys/class/input"
    private const val EV_MAX = 0x1f
    private const val KEY_MAX = 0x2ff
    private const val ABS_MAX = 0x3f

    fun facts(path: String, fd: Int): NodeFacts? {
        val id = PadShim.identity(fd) ?: return null
        val types = PadShim.bits(fd, 0, EV_MAX) ?: return null
        val keys = PadShim.bits(fd, VirtualPadLayout.EV_KEY, KEY_MAX)
        val sysfs = runCatching { File("$SYSFS_INPUT/${path.substringAfterLast('/')}").canonicalPath }.getOrDefault("")
        return NodeFacts(
            path = path,
            name = PadShim.name(fd).orEmpty(),
            phys = PadShim.phys(fd).orEmpty(),
            vendor = id[1],
            product = id[2],
            keys = keys?.let(::setBits).orEmpty(),
            hasAbs = isSet(types, VirtualPadLayout.EV_ABS),
            underVirtualSysfs = "/devices/virtual/" in sysfs
        )
    }

    fun heldKeys(fd: Int): Set<Int> = PadShim.keyState(fd)?.let(::setBits).orEmpty()

    fun hasRumble(fd: Int): Boolean =
        PadShim.bits(fd, 0, EV_MAX)?.let { isSet(it, VirtualPadLayout.EV_FF) } == true

    fun ranges(fd: Int): Map<Int, AbsRange> {
        val abs = PadShim.bits(fd, VirtualPadLayout.EV_ABS, ABS_MAX) ?: return emptyMap()
        return setBits(abs).mapNotNull { code ->
            PadShim.absInfo(fd, code)?.let { code to AbsRange(it[1], it[2]) }
        }.toMap()
    }

    private fun isSet(bits: ByteArray, bit: Int): Boolean =
        bit / 8 < bits.size && (bits[bit / 8].toInt() shr (bit % 8)) and 1 == 1

    private fun setBits(bits: ByteArray): Set<Int> = buildSet {
        bits.forEachIndexed { index, byte ->
            for (b in 0 until 8) if ((byte.toInt() shr b) and 1 == 1) add(index * 8 + b)
        }
    }
}
