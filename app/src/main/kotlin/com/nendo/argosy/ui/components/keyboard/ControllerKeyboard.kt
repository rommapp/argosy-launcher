package com.nendo.argosy.ui.components.keyboard

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * [onTopEdge] runs when Up is pressed on the topmost stop of the keyboard; returning true means the
 * field took focus above the keyboard, so the keyboard does not wrap to its bottom row. [accessory]
 * draws directly above a docked sheet, inside the keyboard's own layer, and is skipped full screen.
 * [multiLine] adds a Return key that types a line break into a text field; submit stays on Enter.
 */
class ControllerKeyboardRequest(
    val owner: Any,
    val label: String,
    val placeholder: String?,
    val initialText: String,
    val fieldType: KeyboardFieldType,
    val submitLabel: String,
    val maxLength: Int?,
    val onTextChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onClose: () -> Unit,
    val onSystemKeyboard: (() -> Unit)? = null,
    val onTopEdge: (() -> Boolean)? = null,
    val accessory: (@Composable () -> Unit)? = null,
    val multiLine: Boolean = false
)

/**
 * [focusOutside] is true while the field holds focus above the keyboard, which hides the key focus.
 */
data class ControllerKeyboardLiveProps(
    val text: String? = null,
    val error: String? = null,
    val canSubmit: Boolean = true,
    val enabled: Boolean = true,
    val focusOutside: Boolean = false
)

class ActiveControllerKeyboard(
    val request: ControllerKeyboardRequest,
    val props: ControllerKeyboardLiveProps,
    val generation: Long
)

/**
 * The one open Argosy keyboard in this process. Fields publish a [ControllerKeyboardRequest] while
 * their keyboard is open; the host at each rendered surface draws and drives whichever request is
 * current. A newer request replaces an older one, whose [ControllerKeyboardRequest.onClose] runs.
 */
object ControllerKeyboard {
    private val _active = MutableStateFlow<ActiveControllerKeyboard?>(null)
    val active: StateFlow<ActiveControllerKeyboard?> = _active.asStateFlow()
    private val _dockedHeightPx = MutableStateFlow(0)
    val dockedHeightPx: StateFlow<Int> = _dockedHeightPx.asStateFlow()
    private var generation = 0L

    fun reportDockedHeight(px: Int) {
        _dockedHeightPx.value = px
    }

    fun open(request: ControllerKeyboardRequest, props: ControllerKeyboardLiveProps) {
        val replaced = _active.value
        _active.value = ActiveControllerKeyboard(request, props, ++generation)
        if (replaced != null && replaced.request.owner != request.owner) replaced.request.onClose()
    }

    fun update(owner: Any, props: ControllerKeyboardLiveProps) {
        _active.update { current ->
            if (current == null || current.request.owner != owner || current.props == props) current
            else ActiveControllerKeyboard(current.request, props, current.generation)
        }
    }

    fun close(owner: Any) {
        val current = _active.value ?: return
        if (current.request.owner != owner) return
        _active.value = null
    }

    fun dismissActive() {
        val current = _active.value ?: return
        _active.value = null
        current.request.onClose()
    }

    private class PhysicalKeys(val host: Any, val type: (keyCode: Int, unicodeChar: Int) -> Boolean)

    @Volatile
    private var physicalKeys: PhysicalKeys? = null

    fun attachPhysicalKeys(host: Any, type: (keyCode: Int, unicodeChar: Int) -> Boolean) {
        physicalKeys = PhysicalKeys(host, type)
    }

    fun detachPhysicalKeys(host: Any) {
        if (physicalKeys?.host === host) physicalKeys = null
    }

    /**
     * Types [event] into the open keyboard when it comes from a typing keyboard: Bluetooth, USB or
     * adb's virtual one, never a gamepad. True when the event is used up: a typed key down, or the
     * key up of a key the keyboard takes.
     */
    fun typePhysicalKey(event: android.view.KeyEvent): Boolean {
        val sink = physicalKeys ?: return false
        if (!isTypingKeyboard(event)) return false
        val unicode = event.getUnicodeChar(event.metaState)
        return when (event.action) {
            android.view.KeyEvent.ACTION_DOWN -> sink.type(event.keyCode, unicode)
            android.view.KeyEvent.ACTION_UP -> takesKey(event.keyCode, unicode)
            else -> false
        }
    }

    internal fun takesKey(keyCode: Int, unicodeChar: Int): Boolean =
        keyCode in TYPING_KEYS || (unicodeChar > 0 && !Character.isISOControl(unicodeChar))

    private fun isTypingKeyboard(event: android.view.KeyEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD) ||
            event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK)
        ) return false
        if (event.deviceId == android.view.KeyCharacterMap.VIRTUAL_KEYBOARD) return true
        return event.device?.keyboardType == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC
    }

    private val TYPING_KEYS = setOf(
        android.view.KeyEvent.KEYCODE_DEL,
        android.view.KeyEvent.KEYCODE_ENTER,
        android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
        android.view.KeyEvent.KEYCODE_DPAD_LEFT,
        android.view.KeyEvent.KEYCODE_DPAD_RIGHT
    )
}
