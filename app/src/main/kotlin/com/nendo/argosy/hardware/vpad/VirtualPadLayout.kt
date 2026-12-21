package com.nendo.argosy.hardware.vpad

/**
 * The evdev codes and ranges the Argosy P1..P4 uinput pads and the `Argosy Keys` device declare.
 * Pn codes are the ones AOSP `Generic.kl` maps to each Android button and axis, since a Pn has no
 * vendor key layout.
 */
object VirtualPadLayout {
    const val VENDOR_ID = 0xE1C4
    const val KEYS_PRODUCT_ID = 0x0010
    const val PAD_COUNT = 4
    const val BUS_USB = 0x03
    const val BUS_VIRTUAL = 0x06
    const val VERSION = 1
    const val FF_EFFECTS = 16
    const val NAME_PREFIX = "Argosy P"
    const val KEYS_NAME = "Argosy Keys"
    const val PHYS_PREFIX = "argosy-"
    const val STICK_MAX = 32767
    const val TRIGGER_MAX = 32767
    const val STICK_FLAT = 15

    const val EV_SYN = 0x00
    const val EV_KEY = 0x01
    const val EV_ABS = 0x03
    const val EV_FF = 0x15
    const val EV_UINPUT = 0x0101
    const val SYN_REPORT = 0
    const val UI_FF_UPLOAD = 1
    const val UI_FF_ERASE = 2

    const val ABS_X = 0x00
    const val ABS_Y = 0x01
    const val ABS_Z = 0x02
    const val ABS_RZ = 0x05
    const val ABS_GAS = 0x09
    const val ABS_BRAKE = 0x0a
    const val ABS_HAT0X = 0x10
    const val ABS_HAT0Y = 0x11

    val BUTTON_CODES: Map<String, Int> = linkedMapOf(
        "BUTTON_A" to 304,
        "BUTTON_B" to 305,
        "BUTTON_C" to 306,
        "BUTTON_X" to 307,
        "BUTTON_Y" to 308,
        "BUTTON_Z" to 309,
        "BUTTON_L1" to 310,
        "BUTTON_R1" to 311,
        "BUTTON_L2" to 312,
        "BUTTON_R2" to 313,
        "BUTTON_SELECT" to 314,
        "BUTTON_START" to 315,
        "BUTTON_MODE" to 316,
        "BUTTON_THUMBL" to 317,
        "BUTTON_THUMBR" to 318
    )

    val STICK_AXES: Map<String, Int> = linkedMapOf(
        "X" to ABS_X,
        "Y" to ABS_Y,
        "Z" to ABS_Z,
        "RZ" to ABS_RZ
    )

    val TRIGGER_AXES: Map<String, Int> = linkedMapOf(
        "LTRIGGER" to ABS_BRAKE,
        "BRAKE" to ABS_BRAKE,
        "RTRIGGER" to ABS_GAS,
        "GAS" to ABS_GAS
    )

    val HAT_AXES: Map<String, Int> = linkedMapOf(
        "HAT_X" to ABS_HAT0X,
        "HAT_Y" to ABS_HAT0Y
    )

    val DPAD_LABELS = setOf("DPAD_UP", "DPAD_DOWN", "DPAD_LEFT", "DPAD_RIGHT")

    /**
     * Keys re-emitted on `Argosy Keys`, with the `Generic.kl` scan code of each. None is a letter
     * key, so Android never classifies the device as an alphabetic keyboard.
     */
    val PASSTHROUGH_CODES: Map<String, Int> = linkedMapOf(
        "HOME" to 172,
        "MOVE_HOME" to 102,
        "BACK" to 158,
        "MENU" to 139,
        "APP_SWITCH" to 580,
        "VOLUME_UP" to 115,
        "VOLUME_DOWN" to 114,
        "VOLUME_MUTE" to 113,
        "MEDIA_PLAY_PAUSE" to 164,
        "MEDIA_NEXT" to 163,
        "MEDIA_PREVIOUS" to 165
    )

    fun productIds(): List<Int> = (1..PAD_COUNT).toList() + KEYS_PRODUCT_ID

    fun padName(player: Int) = "$NAME_PREFIX$player"

    fun padPhys(player: Int) = "${PHYS_PREFIX}vpad-$player"

    const val KEYS_PHYS = "${PHYS_PREFIX}keys"

    /**
     * (code, min, max, fuzz, flat) groups for [com.nendo.argosy.padshim.PadShim.createUinput].
     */
    fun padAxes(): IntArray = buildList {
        STICK_AXES.values.forEach { addAll(listOf(it, -STICK_MAX, STICK_MAX, 0, STICK_FLAT)) }
        listOf(ABS_GAS, ABS_BRAKE).forEach { addAll(listOf(it, 0, TRIGGER_MAX, 0, 0)) }
        HAT_AXES.values.forEach { addAll(listOf(it, -1, 1, 0, 0)) }
    }.toIntArray()
}
