package com.nendo.argosy.core.input.pads

import android.view.KeyEvent

internal object PadScanCodes {
    const val SOUTH = 304
    const val EAST = 305
    const val C = 306
    const val NORTH = 307
    const val WEST = 308
    const val Z = 309
    const val TL = 310
    const val TR = 311
    const val TL2 = 312
    const val TR2 = 313
    const val SELECT = 314
    const val START = 315
    const val MODE = 316
    const val THUMBL = 317
    const val THUMBR = 318
    const val DPAD_UP = 544
    const val DPAD_DOWN = 545
    const val DPAD_LEFT = 546
    const val DPAD_RIGHT = 547
}

internal val GENERIC_KL_KEYCODES: Map<Int, Int> = mapOf(
    PadScanCodes.SOUTH to KeyEvent.KEYCODE_BUTTON_A,
    PadScanCodes.EAST to KeyEvent.KEYCODE_BUTTON_B,
    PadScanCodes.C to KeyEvent.KEYCODE_BUTTON_C,
    PadScanCodes.NORTH to KeyEvent.KEYCODE_BUTTON_X,
    PadScanCodes.WEST to KeyEvent.KEYCODE_BUTTON_Y,
    PadScanCodes.Z to KeyEvent.KEYCODE_BUTTON_Z,
    PadScanCodes.TL to KeyEvent.KEYCODE_BUTTON_L1,
    PadScanCodes.TR to KeyEvent.KEYCODE_BUTTON_R1,
    PadScanCodes.TL2 to KeyEvent.KEYCODE_BUTTON_L2,
    PadScanCodes.TR2 to KeyEvent.KEYCODE_BUTTON_R2,
    PadScanCodes.SELECT to KeyEvent.KEYCODE_BUTTON_SELECT,
    PadScanCodes.START to KeyEvent.KEYCODE_BUTTON_START,
    PadScanCodes.MODE to KeyEvent.KEYCODE_BUTTON_MODE,
    PadScanCodes.THUMBL to KeyEvent.KEYCODE_BUTTON_THUMBL,
    PadScanCodes.THUMBR to KeyEvent.KEYCODE_BUTTON_THUMBR
)
