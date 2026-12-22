package com.nendo.argosy.data.emulator.config.binding

/**
 * How Argosy P1-P4 reach an emulator: Argosy writes its controller binding ([WRITTEN]), the
 * emulator reads keycodes from any pad as one player ([KEYCODE_ONLY]), it seats pads in the order
 * they are first pressed ([PRESS_ORDER]), the player maps P1-P4 once inside it ([MANUAL]), or it
 * takes no gamepad binding at all ([EXEMPT]).
 */
enum class BindingClass(val token: String) {
    WRITTEN("written"),
    KEYCODE_ONLY("keycode_only"),
    PRESS_ORDER("press_order"),
    MANUAL("manual"),
    EXEMPT("exempt")
}

/**
 * Where one emulator's binding stands. [token] is the stored and compared form.
 */
enum class BindingState(val token: String) {
    BOUND("bound"),
    PENDING("pending"),
    KEYCODE_ONLY("keycode_only"),
    PRESS_ORDER("press_order"),
    MANUAL("manual"),
    FAILED("failed")
}

enum class BindingFailure(val token: String) {
    NO_ROOT("no_root"),
    EMULATOR_RUNNING("emulator_running"),
    GAME_RUNNING("game_running"),
    UNREADABLE("unreadable"),
    WRITE_FAILED("write_failed"),
    VERIFY_FAILED("verify_failed")
}

object EmulatorBindingClasses {
    private val KEYCODE_ONLY_IDS = setOf(
        "ppsspp", "ppsspp_gold", "ppsspp_legacy", "azahar", "azaharplus", "borked3ds", "psx2", "vita3k"
    )
    private val PRESS_ORDER_IDS = setOf("armsx1", "mame4droid")
    private val EXEMPT_IDS = setOf("magic_dosbox", "dosbox_turbo", "scummvm")

    fun classOf(emulatorId: String): BindingClass = when {
        ControllerBindingSpecs.forEmulator(emulatorId) != null -> BindingClass.WRITTEN
        emulatorId in KEYCODE_ONLY_IDS -> BindingClass.KEYCODE_ONLY
        emulatorId in PRESS_ORDER_IDS -> BindingClass.PRESS_ORDER
        emulatorId in EXEMPT_IDS -> BindingClass.EXEMPT
        else -> BindingClass.MANUAL
    }

    fun stateOf(bindingClass: BindingClass): BindingState? = when (bindingClass) {
        BindingClass.KEYCODE_ONLY -> BindingState.KEYCODE_ONLY
        BindingClass.PRESS_ORDER -> BindingState.PRESS_ORDER
        BindingClass.MANUAL -> BindingState.MANUAL
        BindingClass.WRITTEN, BindingClass.EXEMPT -> null
    }
}
