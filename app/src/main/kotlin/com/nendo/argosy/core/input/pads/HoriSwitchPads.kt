package com.nendo.argosy.core.input.pads

import android.view.KeyEvent
import com.nendo.argosy.core.input.ControllerDetector

/**
 * HORI's wired Switch pads, which number their buttons Y, B, A, X, L, R, ZL, ZR, minus, plus, the
 * two stick presses, Home and Capture. Android ships a key layout for the HORIPAD (0f0d:00c1)
 * alone, so the others arrive under the wrong keycodes. [products] holds the ids with this order in
 * SDL's published mappings, plus the Taiko drum 0x00f0 as read from the pad itself.
 */
object HoriSwitchPads {
    private const val VENDOR_ID = 0x0f0d

    private val products = setOf(0x0092, 0x00aa, 0x00c1, 0x00c9, 0x00f0)

    private val keyCodes = mapOf(
        PadScanCodes.SOUTH to KeyEvent.KEYCODE_BUTTON_Y,
        PadScanCodes.EAST to KeyEvent.KEYCODE_BUTTON_B,
        PadScanCodes.C to KeyEvent.KEYCODE_BUTTON_A,
        PadScanCodes.NORTH to KeyEvent.KEYCODE_BUTTON_X,
        PadScanCodes.WEST to KeyEvent.KEYCODE_BUTTON_L1,
        PadScanCodes.Z to KeyEvent.KEYCODE_BUTTON_R1,
        PadScanCodes.TL to KeyEvent.KEYCODE_BUTTON_L2,
        PadScanCodes.TR to KeyEvent.KEYCODE_BUTTON_R2,
        PadScanCodes.TL2 to KeyEvent.KEYCODE_BUTTON_SELECT,
        PadScanCodes.TR2 to KeyEvent.KEYCODE_BUTTON_START,
        PadScanCodes.SELECT to KeyEvent.KEYCODE_BUTTON_THUMBL,
        PadScanCodes.START to KeyEvent.KEYCODE_BUTTON_THUMBR,
        PadScanCodes.MODE to KeyEvent.KEYCODE_BUTTON_MODE,
        PadScanCodes.THUMBL to KeyEvent.KEYCODE_UNKNOWN
    )

    fun matches(vendorId: Int, productId: Int, name: String?): Boolean =
        isDirect(vendorId, productId) || isMapperCopy(vendorId, productId, name)

    /**
     * A handheld's key mapper republishing the drum under the handheld's own pad ids, with the
     * drum's name and button order.
     */
    fun isMapperCopy(vendorId: Int, productId: Int, name: String?): Boolean {
        if (!ControllerDetector.isMapperId(vendorId, productId)) return false
        val padName = name.orEmpty()
        return padName.startsWith("HORI", ignoreCase = true) && padName.contains("taiko", ignoreCase = true)
    }

    /**
     * The keycode the printed button should send, [KeyEvent.KEYCODE_UNKNOWN] for Capture, or null
     * when [arrived] stands. A pad connected directly is corrected only while its buttons arrive
     * the way `Generic.kl` maps them, so one the system has a layout for is left alone.
     */
    fun keyCodeFor(vendorId: Int, productId: Int, name: String?, scanCode: Int, arrived: Int): Int? {
        val printed = keyCodes[scanCode] ?: return null
        if (isMapperCopy(vendorId, productId, name)) return printed
        if (!isDirect(vendorId, productId)) return null
        return printed.takeIf { arrived == GENERIC_KL_KEYCODES[scanCode] }
    }

    private fun isDirect(vendorId: Int, productId: Int): Boolean = vendorId == VENDOR_ID && productId in products
}
