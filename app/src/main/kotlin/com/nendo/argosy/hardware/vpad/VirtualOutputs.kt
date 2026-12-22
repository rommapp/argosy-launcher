package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.padshim.PadShim

/**
 * The four Argosy Pn uinput pads and the `Argosy Keys` device, created together and destroyed
 * together. Closing the process destroys them as well.
 */
class VirtualOutputs private constructor(
    val padFds: IntArray,
    val keysFd: Int
) {
    private val buffer = IntArray(MAX_BATCH * PadShim.EVENT_FIELDS)

    /**
     * Writes [events] to `Argosy Keys`, then to Pn [player]. Pad and action events are dropped when
     * [player] is 0, an unseated pad.
     */
    fun emit(player: Int, events: List<OutEvent>) {
        val keys = events.mapNotNull { event ->
            when (event.target) {
                OutEvent.Target.KEYS -> event
                OutEvent.Target.ACTION -> ActionCodes.encode(player, event.code)?.let { event.copy(code = it) }
                OutEvent.Target.PAD -> null
            }
        }
        emitTo(keysFd, keys)
        if (player in 1..padFds.size) emitTo(padFds[player - 1], events.filter { it.target == OutEvent.Target.PAD })
    }

    fun destroy() {
        padFds.forEach(PadShim::destroyUinput)
        PadShim.destroyUinput(keysFd)
    }

    private fun emitTo(fd: Int, events: List<OutEvent>) {
        if (events.isEmpty()) return
        events.chunked(MAX_BATCH - 1).forEach { chunk ->
            var i = 0
            chunk.forEach { event ->
                buffer[i++] = event.type
                buffer[i++] = event.code
                buffer[i++] = event.value
            }
            buffer[i++] = VirtualPadLayout.EV_SYN
            buffer[i++] = VirtualPadLayout.SYN_REPORT
            buffer[i] = 0
            PadShim.emit(fd, buffer, chunk.size + 1)
        }
    }

    companion object {
        private const val MAX_BATCH = 64

        /**
         * Creates P1..P4 and `Argosy Keys`, or returns the negative errno of the first failure
         * after destroying whatever was created. `Argosy Keys` declares [ActionCodes.ALL] only
         * when [withActionCodes].
         */
        fun create(withActionCodes: Boolean): Result<VirtualOutputs> {
            val created = mutableListOf<Int>()
            val buttons = VirtualPadLayout.BUTTON_CODES.values.toIntArray()
            val axes = VirtualPadLayout.padAxes()
            for (player in 1..VirtualPadLayout.PAD_COUNT) {
                val fd = PadShim.createUinput(
                    VirtualPadLayout.padName(player),
                    VirtualPadLayout.BUS_USB,
                    VirtualPadLayout.VENDOR_ID,
                    player,
                    VirtualPadLayout.VERSION,
                    VirtualPadLayout.padPhys(player),
                    buttons,
                    axes,
                    VirtualPadLayout.FF_EFFECTS
                )
                if (fd < 0) return failed(created, "P$player", fd)
                created += fd
            }
            val keys = PadShim.createUinput(
                VirtualPadLayout.KEYS_NAME,
                VirtualPadLayout.BUS_VIRTUAL,
                VirtualPadLayout.VENDOR_ID,
                VirtualPadLayout.KEYS_PRODUCT_ID,
                VirtualPadLayout.VERSION,
                VirtualPadLayout.KEYS_PHYS,
                (VirtualPadLayout.PASSTHROUGH_CODES.values + if (withActionCodes) ActionCodes.ALL else emptyList()).toIntArray(),
                IntArray(0),
                0
            )
            if (keys < 0) return failed(created, "keys", keys)
            return Result.success(VirtualOutputs(created.toIntArray(), keys))
        }

        private fun failed(created: List<Int>, which: String, errno: Int): Result<VirtualOutputs> {
            created.forEach(PadShim::destroyUinput)
            return Result.failure(IllegalStateException("uinput $which failed errno=${-errno}"))
        }
    }
}
