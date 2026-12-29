package com.nendo.argosy.libretro.linkplay

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.core.input.isArgosyKeys
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.seatedControllerIdOf
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.libretro.ControllerInputMapper
import com.nendo.argosy.libretro.ControllerPortResolver
import com.nendo.argosy.libretro.ControllerSeating
import com.nendo.argosy.libretro.InputConfigCoordinator
import com.nendo.argosy.libretro.JoyConWaitGate
import com.nendo.argosy.libretro.touch.TouchControlActions
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs

/**
 * Sends this player's pads and keys to the linked game, with the mappings they use for the system.
 * The menu hotkey is the only one that works in a match.
 */
class LinkPlayInput(
    repository: InputConfigRepository,
    game: LinkPlayGame,
    coreId: String,
    scope: CoroutineScope,
    private val onMenu: () -> Unit
) {
    private val ports = ControllerPortResolver()
    private val mapper = ControllerInputMapper().apply { platformSlug = game.platformSlug }
    private val config = InputConfigCoordinator(
        inputConfigRepository = repository,
        portResolver = ports,
        inputMapper = mapper,
        platformSlug = game.platformSlug,
        coreId = coreId,
        gameId = null,
        limitHotkeysToPlayer1 = false,
        controllerTypeForPort = { null },
        scope = scope,
        beforePortMove = { releaseHeldButtons() }
    ).also { it.initialize() }
    private var view: GLRetroView? = null
    private val waitGate = JoyConWaitGate(isMenuOpen = { false }, openMenu = onMenu)

    init {
        JoyCons.onGameStarted()
    }

    val touch = TouchControlActions(
        onKey = { action, keyCode -> view?.let { sendTouchKey(it, KeyEvent(action, keyCode)) } },
        onHotkey = { action, isPressed -> if (isPressed && action == HotkeyAction.IN_GAME_MENU) onMenu() },
        onMotion = { source, x, y -> view?.sendMotionEvent(source, x, y) }
    )

    private fun sendTouchKey(target: GLRetroView, event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_UP) target.onKeyUp(event.keyCode, event) else target.onKeyDown(event.keyCode, event)
    }

    fun attach(target: GLRetroView) {
        target.portResolver = ports
        target.keyMapper = mapper
        view = target
    }

    fun onKey(event: KeyEvent): Boolean {
        val target = view ?: return false
        if (event.device?.isArgosyKeys() == true) return false
        if (event.action != KeyEvent.ACTION_UP && waitGate.holdsBack(event)) return true
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val hotkey = config.hotkeyManager.onKeyDown(event.keyCode, event.device?.let(::seatedControllerIdOf))
            if (hotkey?.action == HotkeyAction.IN_GAME_MENU) {
                config.hotkeyManager.clearState()
                onMenu()
                return true
            }
        } else if (event.action == KeyEvent.ACTION_UP) {
            config.hotkeyManager.onKeyUp(event.keyCode)
        }
        return if (event.action == KeyEvent.ACTION_UP) target.onKeyUp(event.keyCode, event) else target.onKeyDown(event.keyCode, event)
    }

    fun onMotion(event: MotionEvent): Boolean {
        val target = view ?: return false
        if (waitGate.holdsBack(event)) return true
        for (key in mapper.processMotionEvent(event)) target.sendKeyEvent(key.action, key.keyCode, key.port)
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) return false
        val port = event.device?.let(ports::getPort) ?: 0
        if (port < 0) return false
        val x = strongest(event, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_X)
        val y = strongest(event, MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_Y)
        target.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, x, y, port)
        return true
    }

    private fun strongest(event: MotionEvent, hat: Int, stick: Int): Float {
        val onHat = event.getAxisValue(hat)
        val onStick = event.getAxisValue(stick)
        return if (abs(onStick) > abs(onHat)) onStick else onHat
    }

    fun releaseHeldButtons() {
        val target = view ?: return
        config.hotkeyManager.clearState()
        repeat(ControllerSeating.PORT_COUNT) { port ->
            target.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, 0f, 0f, port)
            GBA_KEYS.forEach { target.sendKeyEvent(KeyEvent.ACTION_UP, it, port) }
        }
    }

    private companion object {
        val GBA_KEYS = listOf(
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
