package com.nendo.argosy.ui.input

import android.view.KeyEvent
import android.view.MotionEvent

/**
 * Identity of one Android input event, equal for two deliveries of the same one, which
 * [InputDedupBuffer] drops. For a motion event [keyCode] holds the edge flags: zero on every pad but
 * a Joy-Con, where they name the half ([com.nendo.argosy.core.input.pads.PadInput]).
 */
data class InputSignature(
    val eventTime: Long,
    val deviceId: Int,
    val keyCode: Int,
    val action: Int
) {
    companion object {
        fun of(event: KeyEvent): InputSignature = InputSignature(
            eventTime = event.eventTime,
            deviceId = event.deviceId,
            keyCode = event.keyCode,
            action = event.action
        )

        fun of(event: MotionEvent): InputSignature = InputSignature(
            eventTime = event.eventTime,
            deviceId = event.deviceId,
            keyCode = event.edgeFlags,
            action = event.actionMasked
        )
    }
}
