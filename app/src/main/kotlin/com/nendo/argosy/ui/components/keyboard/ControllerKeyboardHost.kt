package com.nendo.argosy.ui.components.keyboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.data.preferences.SystemKeyboardPreferencesRepository
import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.data.preferences.step
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.input.ModalPresenceEffect
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ControllerKeyboardEntryPoint {
    fun keyboardLayouts(): KeyboardLayoutRepository
    fun keyboardPreferences(): SystemKeyboardPreferencesRepository
}

private object KeyboardLayoutMemory {
    var lastLayoutId: String? = null
}

/**
 * Draws and drives the open Argosy keyboard for this surface. Place it last in the surface's root
 * box so the sheet lies above every modal it serves. A surface outside the app's input dispatcher
 * passes [routeInput], which receives the keyboard's handler while it is open and null after.
 */
@Composable
fun ControllerKeyboardHost(routeInput: ((InputHandler?) -> Unit)? = null) {
    val active by ControllerKeyboard.active.collectAsState()
    val current = active ?: return
    DisposableEffect(Unit) {
        onDispose { ControllerKeyboard.reportDockedHeight(0) }
    }
    val context = LocalContext.current
    val preferences = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, ControllerKeyboardEntryPoint::class.java)
            .keyboardPreferences()
    }
    val size by preferences.size.collectAsState(initial = SystemKeyboardSize.COMFORT)
    val scope = rememberCoroutineScope()
    ControllerKeyboardPanel(
        request = current.request,
        props = current.props,
        placement = size.placement,
        onDismiss = { ControllerKeyboard.dismissActive() },
        onHandOff = { ControllerKeyboard.close(current.request.owner) },
        routeInput = routeInput,
        onCycleSize = { scope.launch { preferences.setSize(size.step()) } }
    )
}

/**
 * The text and caret a field reports for itself. Each new [generation] moves the keyboard onto
 * them, even when they equal an earlier report.
 */
data class KeyboardFieldState(val text: String, val caret: Int, val generation: Long)

/**
 * One keyboard session for a window that owns it, outside [ControllerKeyboard]. [onEdit] gets the
 * text and caret after each edit, [onCaretMove] each caret move, and [field] moves the keyboard
 * onto the field's own text and caret.
 */
@Composable
fun ControllerKeyboardPanel(
    request: ControllerKeyboardRequest,
    props: ControllerKeyboardLiveProps,
    placement: KeyboardPlacement,
    onDismiss: () -> Unit,
    onHandOff: () -> Unit,
    routeInput: ((InputHandler?) -> Unit)? = null,
    field: KeyboardFieldState? = null,
    onEdit: ((text: String, caret: Int) -> Unit)? = null,
    onCaretMove: ((Int) -> Unit)? = null,
    onCycleSize: (() -> Unit)? = null,
    onDockedHeight: (Int) -> Unit = ControllerKeyboard::reportDockedHeight
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val repository = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, ControllerKeyboardEntryPoint::class.java)
            .keyboardLayouts()
    }
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    var engine by remember(request) { mutableStateOf<KeyboardEngine?>(null) }
    var choices by remember(request) { mutableStateOf<List<KeyboardLayoutChoice>>(emptyList()) }
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnCaretMove by rememberUpdatedState(onCaretMove)

    LaunchedEffect(request) {
        val fallbackTag = configuration.locales[0]?.toLanguageTag() ?: "en"
        val enabled = keyboardLayoutChoices(
            enabledKeyboardLanguageTags(context),
            fallbackTag,
            systemKeyboardAvailable = request.onSystemKeyboard != null
        )
        choices = enabled
        val forced = request.fieldType.requiredLayoutId
        val argosyLayouts = enabled.filter { it.layoutId != SYSTEM_KEYBOARD_CHOICE_ID }
        val choice = forced?.let { id -> enabled.firstOrNull { it.layoutId == id } ?: KeyboardLayoutChoice(id, fallbackTag) }
            ?: argosyLayouts.firstOrNull { it.layoutId == KeyboardLayoutMemory.lastLayoutId }
            ?: argosyLayouts.first()
        val layout = repository.layout(choice.layoutId)
            ?: repository.layout(KeyboardLayout.QWERTY_LAYOUT_ID)
            ?: return@LaunchedEffect
        var built: KeyboardEngine? = null
        built = KeyboardEngine(
            layout = layout,
            session = KeyboardSession(
                label = request.label,
                submitLabel = request.submitLabel,
                languageLabel = languageDisplayName(choice.languageTag),
                initialText = request.initialText,
                placeholder = request.placeholder,
                error = props.error,
                fieldType = request.fieldType,
                canSubmit = props.canSubmit,
                enabled = props.enabled,
                maxLength = request.maxLength,
                multiLine = request.multiLine
            ),
            doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
            onTextChange = { text ->
                request.onTextChange(text)
                built?.let { currentOnEdit?.invoke(text, it.state.value.caret) }
            },
            readClipboard = { clipboard.firstText(context) }
        )
        engine = built
    }

    val keyboard = engine ?: return

    LaunchedEffect(keyboard, props) {
        keyboard.updateSession(props.error, props.canSubmit, props.enabled)
        keyboard.setFocusOutside(props.focusOutside)
        props.text?.let(keyboard::syncText)
    }

    LaunchedEffect(keyboard, field?.generation) {
        val reported = field ?: return@LaunchedEffect
        keyboard.syncText(reported.text)
        keyboard.setCaret(reported.caret)
    }

    LaunchedEffect(keyboard) {
        keyboard.state.map { it.caret }.distinctUntilChanged().collect { caret ->
            currentOnCaretMove?.invoke(caret)
        }
    }

    val cycleLayout: () -> KeyboardFeedback = {
        val layoutId = keyboard.state.value.layoutId
        if (request.fieldType.requiredLayoutId != null || choices.size < 2) {
            KeyboardFeedback.BOUNDARY
        } else {
            val index = choices.indexOfFirst { it.layoutId == layoutId }
            val next = choices[(index + 1).mod(choices.size)]
            if (next.layoutId == SYSTEM_KEYBOARD_CHOICE_ID) {
                request.onSystemKeyboard?.invoke()
                onHandOff()
            } else scope.launch {
                repository.layout(next.layoutId)?.let { layout ->
                    KeyboardLayoutMemory.lastLayoutId = next.layoutId
                    keyboard.switchLayout(layout, languageDisplayName(next.languageTag))
                }
            }
            KeyboardFeedback.LAYOUT_REQUESTED
        }
    }
    val onFeedback: (KeyboardFeedback) -> Unit = { feedback ->
        when (feedback) {
            KeyboardFeedback.SUBMITTED -> request.onSubmit()
            KeyboardFeedback.CLOSED -> onDismiss()
            KeyboardFeedback.LAYOUT_REQUESTED -> cycleLayout()
            else -> Unit
        }
    }
    DisposableEffect(keyboard, clipboard) {
        keyboard.setPasteAvailable(clipboard.holdsText())
        val listener = ClipboardManager.OnPrimaryClipChangedListener { keyboard.setPasteAvailable(clipboard.holdsText()) }
        clipboard?.addPrimaryClipChangedListener(listener)
        onDispose { clipboard?.removePrimaryClipChangedListener(listener) }
    }
    val currentOnFeedback by rememberUpdatedState(onFeedback)
    DisposableEffect(keyboard) {
        val host = Any()
        ControllerKeyboard.attachPhysicalKeys(host) { keyCode, unicodeChar ->
            keyboard.typeKey(keyCode, unicodeChar)?.also { currentOnFeedback(it) } != null
        }
        onDispose { ControllerKeyboard.detachPhysicalKeys(host) }
    }
    val currentOnCycleSize by rememberUpdatedState(onCycleSize)
    val cyclesSize = onCycleSize != null
    val handler = remember(keyboard, cyclesSize) {
        ControllerKeyboardInputHandler(
            keyboard,
            onFeedback,
            cycleLayout,
            request.onTopEdge,
            onCycleSize = if (cyclesSize) ({ currentOnCycleSize?.invoke() }) else null
        )
    }
    if (routeInput != null) {
        val currentRouteInput by rememberUpdatedState(routeInput)
        DisposableEffect(handler) {
            currentRouteInput(handler)
            onDispose { currentRouteInput(null) }
        }
    } else {
        ModalPresenceEffect()
        ModalInputEffect(active = true, handler = handler)
    }

    val state by keyboard.state.collectAsState()
    ControllerKeyboardSheet(
        state = state,
        placement = placement,
        onKeyTap = { position -> onFeedback(keyboard.tapKey(position)) },
        onKeyLongPress = { position -> onFeedback(keyboard.longTapKey(position)) },
        onAccentTap = { index -> onFeedback(keyboard.tapAccent(index)) },
        onDismissTap = onDismiss,
        onCaretTap = { index -> keyboard.setCaret(index) },
        onPasteTap = { onFeedback(keyboard.pasteClipboard()) },
        modifier = Modifier.fillMaxSize(),
        accessory = request.accessory,
        onDockedHeight = onDockedHeight
    )
}

private fun ClipboardManager?.firstText(context: Context): String? =
    this?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()

private fun ClipboardManager?.holdsText(): Boolean =
    this?.primaryClipDescription?.let {
        it.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || it.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) ||
            it.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST)
    } == true
