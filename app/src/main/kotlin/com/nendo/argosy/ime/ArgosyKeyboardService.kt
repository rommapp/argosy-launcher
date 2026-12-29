package com.nendo.argosy.ime

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.data.preferences.SystemKeyboardPreferencesRepository
import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.data.preferences.step
import com.nendo.argosy.ui.components.keyboard.placement
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.hardware.ComposeWindowOwner
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardLiveProps
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardPanel
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardRequest
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldState
import com.nendo.argosy.ui.components.keyboard.KeyboardPlacement
import com.nendo.argosy.ui.input.AxisDirectionTracker
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.GamepadInput
import com.nendo.argosy.ui.input.HapticFeedbackManager
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.LONG_PRESS_THRESHOLD_MS
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.input.TriggerAxisKeyEmitter
import com.nendo.argosy.ui.input.buttonGlyphs
import com.nendo.argosy.ui.input.gamepadEventFor
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.ui.theme.ThemeViewModel
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

@AndroidEntryPoint
class ArgosyKeyboardService : InputMethodService() {

    @Inject lateinit var systemKeyboards: SystemKeyboards
    @Inject lateinit var keyboardPreferences: SystemKeyboardPreferencesRepository
    @Inject lateinit var preferencesRepository: UserPreferencesRepository
    @Inject lateinit var controlsPreferencesRepository: ControlsPreferencesRepository
    @Inject lateinit var displayPreferencesRepository: DisplayPreferencesRepository
    @Inject lateinit var hapticManager: HapticFeedbackManager
    @Inject lateinit var soundManager: SoundFeedbackManager
    @Inject lateinit var ambientLedManager: AmbientLedManager
    @Inject lateinit var controllerTracker: ConnectedControllerTracker

    private class FieldSession(
        val request: ControllerKeyboardRequest,
        val bridge: KeyboardTextBridge,
        val field: KeyboardFieldState
    )

    private val owner = ComposeWindowOwner()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val session = MutableStateFlow<FieldSession?>(null)
    private val triggers = TriggerAxisKeyEmitter()
    private val leftStick = AxisDirectionTracker()
    private val hat = AxisDirectionTracker()
    private val rightStick = AxisDirectionTracker()
    private var generation = 0L
    private var dockedHeightPx = 0
    private var confirmHeld = false
    private var confirmLongFired = false
    private val longConfirm = Runnable {
        confirmLongFired = true
        dispatch(GamepadEvent.LongConfirm)
    }

    private lateinit var prefs: StateFlow<ControlsPreferences>
    private lateinit var size: StateFlow<SystemKeyboardSize>
    private lateinit var dispatcher: InputDispatcher
    private lateinit var theme: ThemeViewModel

    override fun onCreate() {
        super.onCreate()
        owner.start()
        prefs = controlsPreferencesRepository.preferences.stateIn(scope, SharingStarted.Eagerly, ControlsPreferences())
        size = keyboardPreferences.size.stateIn(scope, SharingStarted.Eagerly, SystemKeyboardSize.COMFORT)
        dispatcher = InputDispatcher(hapticManager, soundManager)
        theme = ViewModelProvider(owner.viewModelStore, ThemeFactory())[ThemeViewModel::class.java]
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        owner.stop()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        window?.window?.decorView?.let(::ownTree)
        return ComposeView(this).apply {
            ownTree(this)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setContent { KeyboardContent() }
        }
    }

    private fun ownTree(view: View) {
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!SecondaryHomeComponent.isDefaultHome(this)) {
            handBackToPreviousKeyboard()
            systemKeyboards.setArgosyKeyboardOffered(false)
            return
        }
        fillWindow()
        session.value = openSession(info)
    }

    private fun handBackToPreviousKeyboard() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            switchToPreviousInputMethod()
        } else {
            @Suppress("DEPRECATION")
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.switchToLastInputMethod(window.window?.attributes?.token)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        session.value = null
        releaseInput()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        val current = session.value ?: return
        if (!current.bridge.isForeignSelection(newSelStart, newSelEnd)) return
        val shared = readField() ?: return
        current.bridge.adopt(shared.text, shared.caret)
        session.value = FieldSession(current.request, current.bridge, shared.copy(generation = ++generation).toState())
    }

    override fun onComputeInsets(outInsets: InputMethodService.Insets) {
        super.onComputeInsets(outInsets)
        val height = window?.window?.decorView?.height ?: return
        val top = if (dockedHeightPx > 0) (height - dockedHeightPx).coerceAtLeast(0) else 0
        outInsets.contentTopInsets = top
        outInsets.visibleTopInsets = top
        outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_CONTENT
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        handleKey(event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        handleKey(event) || super.onKeyUp(keyCode, event)

    override fun onGenericMotionEvent(received: MotionEvent): Boolean {
        if (!isInputViewShown || session.value == null) return super.onGenericMotionEvent(received)
        val event = PadInput.translate(received)
        triggers.emitByAxis(event).forEach { (_, key) -> handleKey(key) }
        hat.update(event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y))
            ?.let(::dispatch)
        leftStick.update(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y))
            ?.let(::dispatch)
        rightStick.update(event.getAxisValue(MotionEvent.AXIS_Z), event.getAxisValue(MotionEvent.AXIS_RZ))
            ?.let { direction ->
                when (direction) {
                    GamepadEvent.Left -> dispatch(GamepadEvent.RightStickLeft)
                    GamepadEvent.Right -> dispatch(GamepadEvent.RightStickRight)
                    GamepadEvent.Up -> dispatch(GamepadEvent.RightStickUp)
                    GamepadEvent.Down -> dispatch(GamepadEvent.RightStickDown)
                    else -> Unit
                }
            }
        return true
    }

    private fun handleKey(received: KeyEvent): Boolean {
        if (!isInputViewShown || session.value == null) return false
        val event = PadInput.translate(received) ?: return true
        val mapped = prefs.value.controllerProfiles.forDevice(event.deviceId).gamepadEventFor(event.keyCode)
            ?: return false
        if (mapped == GamepadEvent.Confirm) return handleConfirm(event)
        if (event.action == KeyEvent.ACTION_DOWN) dispatch(mapped, isRepeat = event.repeatCount > 0)
        return true
    }

    private fun handleConfirm(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                confirmHeld = true
                confirmLongFired = false
                handler.postDelayed(longConfirm, LONG_PRESS_THRESHOLD_MS)
            }
            KeyEvent.ACTION_UP -> if (confirmHeld) {
                confirmHeld = false
                handler.removeCallbacks(longConfirm)
                if (!confirmLongFired) dispatch(GamepadEvent.Confirm)
            }
        }
        return true
    }

    private fun dispatch(event: GamepadEvent, isRepeat: Boolean = false) {
        dispatcher.dispatch(GamepadInput(event, isRepeat))
    }

    private fun releaseInput() {
        handler.removeCallbacks(longConfirm)
        confirmHeld = false
        leftStick.reset()
        hat.reset()
        rightStick.reset()
        dockedHeightPx = 0
    }

    private fun openSession(info: EditorInfo): FieldSession {
        val shared = readField()
        val action = editorActionFor(info.imeOptions)
        val field = (shared ?: SharedField("", 0, offset = null)).copy(generation = ++generation)
        val bridge = KeyboardTextBridge(
            sink = ConnectionSink(),
            initialText = field.text,
            initialCaret = field.caret,
            fieldOffset = shared?.offset
        )
        val request = ControllerKeyboardRequest(
            owner = Any(),
            label = appLabel(info.packageName),
            placeholder = info.hintText?.toString(),
            initialText = field.text,
            fieldType = keyboardFieldTypeFor(info.inputType),
            submitLabel = info.actionLabel?.toString() ?: getString(enterLabelFor(action)),
            maxLength = null,
            onTextChange = {},
            onSubmit = { submit(action) },
            onClose = {},
            onSystemKeyboard = { handBackToPreviousKeyboard() },
            multiLine = isMultiLineField(info.inputType)
        )
        return FieldSession(request, bridge, field.toState())
    }

    private data class SharedField(val text: String, val caret: Int, val offset: Int?, val generation: Long = 0) {
        fun toState() = KeyboardFieldState(text, caret, generation)
    }

    private fun readField(): SharedField? {
        val extracted = currentInputConnection
            ?.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = MAX_SHARED_CHARS }, 0)
            ?: return null
        val text = extracted.text?.toString() ?: return null
        return SharedField(text, extracted.selectionStart.coerceIn(0, text.length), extracted.startOffset)
    }

    private fun submit(action: Int?) {
        val connection = currentInputConnection ?: return
        if (action != null) {
            connection.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun appLabel(packageName: String?): String {
        if (packageName == null) return ""
        return runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    private fun fillWindow() {
        window?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    private fun cycleSize() {
        val next = size.value.step()
        scope.launch { keyboardPreferences.setSize(next) }
    }

    @Composable
    private fun KeyboardContent() {
        val current by session.collectAsState()
        val chosenSize by size.collectAsState()
        val preferences by prefs.collectAsState()
        val activePad by controllerTracker.activePad.collectAsState()
        val glyphs = remember(preferences, activePad) {
            preferences.buttonGlyphs(activePad)
        }
        val open = current ?: return
        ALauncherTheme(viewModel = theme) {
            CompositionLocalProvider(
                LocalInputDispatcher provides dispatcher,
                LocalButtonGlyphs provides glyphs
            ) {
                key(open.request) {
                    ControllerKeyboardPanel(
                        request = open.request,
                        props = ControllerKeyboardLiveProps(),
                        placement = chosenSize.placement,
                        onDismiss = { requestHideSelf(0) },
                        onHandOff = {},
                        routeInput = { handler ->
                            if (handler != null) dispatcher.subscribeDrawer(handler) else dispatcher.unsubscribeDrawer()
                        },
                        field = open.field,
                        onEdit = { text, caret -> open.bridge.onEdit(text, caret) },
                        onCaretMove = { caret -> open.bridge.onCaretChanged(caret) },
                        onCycleSize = ::cycleSize,
                        onDockedHeight = { px ->
                            dockedHeightPx = px
                            window?.window?.decorView?.requestLayout()
                        }
                    )
                }
            }
        }
    }

    private inner class ConnectionSink : EditorSink {
        override fun replaceRange(start: Int, end: Int, text: String) {
            val connection = currentInputConnection ?: return
            connection.batch {
                setSelection(start, end)
                commitText(text, 1)
            }
        }

        override fun replaceAroundCursor(before: Int, after: Int, text: String) {
            val connection = currentInputConnection ?: return
            connection.batch {
                if (before > 0 || after > 0) deleteSurroundingText(before, after)
                if (text.isNotEmpty()) commitText(text, 1)
            }
        }

        override fun select(index: Int) {
            currentInputConnection?.setSelection(index, index)
        }

        override fun moveCursor(delta: Int) {
            val key = if (delta < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            repeat(abs(delta)) { sendDownUpKeyEvents(key) }
        }

        private inline fun InputConnection.batch(edit: InputConnection.() -> Unit) {
            beginBatchEdit()
            try {
                edit()
            } finally {
                endBatchEdit()
            }
        }
    }

    private inner class ThemeFactory : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ThemeViewModel(preferencesRepository, displayPreferencesRepository, ambientLedManager, controllerTracker) as T
    }

    private companion object {
        const val MAX_SHARED_CHARS = 10_000
    }
}
