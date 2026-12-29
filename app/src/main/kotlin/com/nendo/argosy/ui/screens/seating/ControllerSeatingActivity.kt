package com.nendo.argosy.ui.screens.seating

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.ControllerProfiles
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.JoyConStickKeys
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.input.RawInputInterceptor
import com.nendo.argosy.ui.input.buttonGlyphs
import com.nendo.argosy.ui.input.gamepadEventFor
import com.nendo.argosy.ui.screens.settings.components.ControllerOrderModal
import com.nendo.argosy.ui.screens.settings.components.ControllerSeatController
import com.nendo.argosy.ui.screens.settings.components.seatsHeldBy
import com.nendo.argosy.hardware.SaveScreenshotCapture
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.util.hideSystemBars
import com.nendo.argosy.util.installImmersiveMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "ControllerSeating"

/**
 * The controller seat screen in a translucent window of its own, over a game running in another
 * app or over the launcher. The game behind it stays visible under a shade and takes onPause; it
 * finishes when the players are seated or the screen is dismissed, and sends the game nothing.
 */
@AndroidEntryPoint
class ControllerSeatingActivity : ComponentActivity(), RawInputInterceptor {

    private var languageTag: String = com.nendo.argosy.core.locale.LocaleHelper.SYSTEM_LANGUAGE_TAG

    override fun attachBaseContext(newBase: Context) {
        languageTag = com.nendo.argosy.data.preferences.SessionStateStore(newBase).getAppLanguage()
        super.attachBaseContext(com.nendo.argosy.core.locale.LocaleHelper.wrap(newBase, languageTag))
    }

    override fun applyOverrideConfiguration(overrideConfiguration: android.content.res.Configuration?) {
        super.applyOverrideConfiguration(
            com.nendo.argosy.core.locale.LocaleHelper.overrideConfiguration(overrideConfiguration, languageTag)
        )
    }

    @Inject
    lateinit var inputConfigRepository: InputConfigRepository

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var connectedControllerTracker: ConnectedControllerTracker

    @Inject
    lateinit var saveScreenshotCapture: SaveScreenshotCapture

    private val seats by lazy { ControllerSeatController(inputConfigRepository, lifecycleScope) }
    private val joyConStickKeys = JoyConStickKeys(lifecycleScope, ::dispatchKeyEvent)
    private var gameFrame by mutableStateOf<Bitmap?>(null)
    private var closing by mutableStateOf(false)
    private var awaitingFrame by mutableStateOf(false)

    @Volatile
    private var controllerProfiles = ControllerProfiles()
    private var glyphs by mutableStateOf(ButtonGlyphs())
    private var rawKeyListener: ((KeyEvent) -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        installImmersiveMode()
        observeButtonSwaps()
        seats.open(keeping = seatsHeldBy(VirtualPads.status.value.pads).takeIf { intent.getBooleanExtra(EXTRA_KEEP_SEATS, false) })
        Log.d(TAG, "Seating on display ${window.decorView.display?.displayId}")
        captureGameBehind()
        val content = ComposeView(this).apply {
            setContent {
                ALauncherTheme {
                    CompositionLocalProvider(
                        LocalButtonGlyphs provides glyphs,
                        LocalGamepadInputHandler provides this@ControllerSeatingActivity
                    ) {
                        ControllerOrderModal(
                            controller = seats,
                            onDismiss = { closing = true },
                            drawsOwnFooter = true,
                            overGame = true,
                            gameFrame = gameFrame,
                            awaitingFrame = awaitingFrame,
                            closing = closing,
                            onClosed = ::finishWithoutTransition
                        )
                    }
                }
            }
        }
        val keySink = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            addView(content)
        }
        setContentView(keySink)
        keySink.requestFocus()
    }

    private fun captureGameBehind() {
        val emulatorPackage = intent.getStringExtra(EXTRA_EMULATOR_PACKAGE) ?: return
        val displayId = intent.getIntExtra(EXTRA_DISPLAY_ID, Display.DEFAULT_DISPLAY)
        awaitingFrame = true
        lifecycleScope.launch {
            gameFrame = saveScreenshotCapture.currentFrame(emulatorPackage, displayId)
            awaitingFrame = false
        }
    }

    private fun finishWithoutTransition() {
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onResume() {
        super.onResume()
        window.hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) joyConStickKeys.clear()
    }

    override fun onDestroy() {
        seats.close()
        super.onDestroy()
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(received: KeyEvent): Boolean {
        val event = PadInput.translate(received) ?: return true
        if (event.keyCode in PASSED_KEYS) return super.dispatchKeyEvent(event)
        val dsm = DualScreenManagerHolder.instance
        if (dsm != null && !dsm.claimInput(event)) return true
        connectedControllerTracker.noteInput(event)
        val listener = rawKeyListener ?: return super.dispatchKeyEvent(event)
        return listener(event) || super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        joyConStickKeys.onMotion(PadInput.translate(event)) || super.dispatchGenericMotionEvent(event)

    override fun setRawKeyEventListener(listener: ((KeyEvent) -> Boolean)?) {
        rawKeyListener = listener
    }

    override fun setRawKeyEventFilter(filter: ((KeyEvent) -> Boolean)?) {
        rawKeyListener = filter
    }

    override fun setRawMotionEventListener(listener: ((MotionEvent) -> Boolean)?) = Unit

    override fun mapKeyToEvent(keyCode: Int, deviceId: Int): GamepadEvent? =
        controllerProfiles.forDevice(deviceId).gamepadEventFor(keyCode)

    private fun observeButtonSwaps() {
        lifecycleScope.launch {
            userPreferencesRepository.preferences
                .combine(connectedControllerTracker.activePad) { prefs, pad -> prefs to pad }
                .collectLatest { (prefs, pad) ->
                    controllerProfiles = prefs.controls.controllerProfiles
                    glyphs = prefs.buttonGlyphs(pad)
                }
        }
    }

    companion object {
        private val PASSED_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE
        )

        private const val EXTRA_KEEP_SEATS = "keep_seats"
        private const val EXTRA_EMULATOR_PACKAGE = "emulator_package"
        private const val EXTRA_DISPLAY_ID = "display_id"

        /**
         * Opens the seat screen on [displayId] above whatever holds that display. [keepSeats] starts
         * it with the seats the pads hold now. Given [emulatorPackage], the screen blurs a root
         * capture of that emulator's window behind it.
         */
        fun launchOnDisplay(
            context: Context,
            displayId: Int,
            keepSeats: Boolean = false,
            emulatorPackage: String? = null
        ) {
            val intent = Intent(context, ControllerSeatingActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(EXTRA_KEEP_SEATS, keepSeats)
                emulatorPackage?.let { putExtra(EXTRA_EMULATOR_PACKAGE, it) }
                putExtra(EXTRA_DISPLAY_ID, displayId)
            }
            val options = ActivityOptions.makeCustomAnimation(context, 0, 0).setLaunchDisplayId(displayId).toBundle()
            runCatching { context.startActivity(intent, options) }
                .onFailure { Log.w(TAG, "Seat screen not opened on display $displayId: ${it.message}") }
        }
    }
}
