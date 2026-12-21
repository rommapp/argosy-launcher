package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.hardware.vpad.VpadStartRefusal
import com.nendo.argosy.hardware.vpad.VpadState

/**
 * The label of a pad daemon [state] token. A running daemon outside the gatekeeper serves NSO
 * pads only.
 */
@StringRes
fun virtualPadStateLabelRes(state: String, gatekeeper: Boolean): Int = when (state) {
    VpadState.RUNNING -> if (gatekeeper) R.string.about_tools_vpad_state_running else R.string.about_tools_vpad_state_nso_only
    VpadState.STARTING -> R.string.about_tools_vpad_state_starting
    VpadState.STOPPED -> R.string.about_tools_vpad_state_stopped
    VpadState.SUSPENDED -> R.string.about_tools_vpad_state_suspended
    VpadState.FAILED -> R.string.about_tools_vpad_state_failed
    VpadState.STALE_APK -> R.string.about_tools_vpad_state_stale_apk
    VpadState.PACKAGE_GONE -> R.string.about_tools_vpad_state_package_gone
    VpadState.OWNED_BY_OTHER_BUILD -> R.string.about_tools_vpad_state_other_build
    else -> R.string.about_tools_vpad_state_unknown
}

@get:StringRes
val VpadStartRefusal.messageRes: Int
    get() = when (this) {
        VpadStartRefusal.NO_ROOT -> R.string.about_tools_vpad_refusal_no_root
        VpadStartRefusal.NOT_64_BIT -> R.string.about_tools_vpad_refusal_not_64_bit
        VpadStartRefusal.LIBRARY_MISSING -> R.string.about_tools_vpad_refusal_library_missing
        VpadStartRefusal.ROOT_FAILED -> R.string.about_tools_vpad_refusal_root_failed
    }
