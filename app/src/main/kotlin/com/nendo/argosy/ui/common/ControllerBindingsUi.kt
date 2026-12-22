package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.config.binding.BindingFailure
import com.nendo.argosy.data.emulator.config.binding.BindingState

@get:StringRes
val BindingState.labelRes: Int
    get() = when (this) {
        BindingState.BOUND -> R.string.settings_vpad_binding_state_bound
        BindingState.PENDING -> R.string.settings_vpad_binding_state_pending
        BindingState.KEYCODE_ONLY -> R.string.settings_vpad_binding_state_keycode_only
        BindingState.PRESS_ORDER -> R.string.settings_vpad_binding_state_press_order
        BindingState.MANUAL -> R.string.settings_vpad_binding_state_manual
        BindingState.FAILED -> R.string.settings_vpad_binding_state_failed
    }

@get:StringRes
val BindingFailure.labelRes: Int
    get() = when (this) {
        BindingFailure.NO_ROOT -> R.string.settings_vpad_failure_no_root
        BindingFailure.EMULATOR_RUNNING -> R.string.settings_vpad_failure_emulator_running
        BindingFailure.GAME_RUNNING -> R.string.settings_vpad_failure_game_running
        BindingFailure.UNREADABLE -> R.string.settings_vpad_failure_unreadable
        BindingFailure.WRITE_FAILED -> R.string.settings_vpad_failure_write_failed
        BindingFailure.VERIFY_FAILED -> R.string.settings_vpad_failure_verify_failed
    }
