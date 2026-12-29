package com.nendo.argosy.ui.common

import android.content.Context
import android.os.Build
import android.view.InputDevice
import androidx.annotation.DrawableRes
import com.nendo.argosy.R
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.domain.model.DeviceKind
import com.nendo.argosy.util.ScreenCatalog

enum class ControllerKind(@DrawableRes val iconRes: Int) {
    MODERN(R.drawable.ic_pad_modern),
    PLAYSTATION(R.drawable.ic_pad_playstation),
    XBOX(R.drawable.ic_pad_xbox),
    SWITCH_PRO(R.drawable.ic_pad_switch_pro),
    JOYCON(R.drawable.ic_pad_joycon),
    JOYCON_LEFT(R.drawable.ic_pad_joycon_left),
    JOYCON_RIGHT(R.drawable.ic_pad_joycon_right),
    NES(R.drawable.ic_pad_nes),
    SNES(R.drawable.ic_pad_snes),
    N64(R.drawable.ic_pad_n64),
    GAMECUBE(R.drawable.ic_pad_gamecube),
    RETRO(R.drawable.ic_pad_retro),
    TAIKO(R.drawable.ic_pad_taiko),
    HANDHELD(R.drawable.ic_pad_handheld),
    HANDHELD_PORTRAIT(R.drawable.ic_pad_handheld_portrait),
    DUAL_SCREEN(R.drawable.ic_pad_dual_screen)
}

/**
 * Picks the silhouette that stands in for a controller. A pad built into the device shows the
 * handheld itself. A Taiko drum is matched by HORI product id or by name; any other external pad is
 * matched by Nintendo product id, then by USB vendor and product id against SDL's controller table,
 * then by name, and falls back to a modern twin-stick pad.
 */
object ControllerArt {
    private const val TABLE_ASSET = "controllers/sdl_controller_list.h"

    private const val NINTENDO = 0x057e
    private const val HORI = 0x0f0d

    private val horiTaikoProducts = setOf(0x00c9, 0x00f0, 0x01b0, 0x01b1, 0x01b2)

    private val taikoNames = listOf("taiko", "tatacon")

    private val nintendoProducts = mapOf(
        0x2017 to ControllerKind.SNES,
        0x2019 to ControllerKind.N64,
        0x201e to ControllerKind.RETRO,
        0x0306 to ControllerKind.RETRO,
        0x0330 to ControllerKind.RETRO,
        0x2066 to ControllerKind.JOYCON_RIGHT,
        0x2067 to ControllerKind.JOYCON_LEFT,
        0x2068 to ControllerKind.JOYCON
    )

    private val kindBySdlType = mapOf(
        "PS3Controller" to ControllerKind.PLAYSTATION,
        "PS4Controller" to ControllerKind.PLAYSTATION,
        "XInputPS4Controller" to ControllerKind.PLAYSTATION,
        "PS5Controller" to ControllerKind.PLAYSTATION,
        "PS5EdgeController" to ControllerKind.PLAYSTATION,
        "XBox360Controller" to ControllerKind.XBOX,
        "XBoxOneController" to ControllerKind.XBOX,
        "XBoxEliteController" to ControllerKind.XBOX,
        "SwitchProController" to ControllerKind.SWITCH_PRO,
        "Switch2ProController" to ControllerKind.SWITCH_PRO,
        "SwitchJoyConLeft" to ControllerKind.JOYCON_LEFT,
        "SwitchJoyConRight" to ControllerKind.JOYCON_RIGHT,
        "SwitchJoyConPair" to ControllerKind.JOYCON
    )

    private val kindByName = listOf(
        "dualsense" to ControllerKind.PLAYSTATION,
        "dualshock" to ControllerKind.PLAYSTATION,
        "playstation" to ControllerKind.PLAYSTATION,
        "xbox" to ControllerKind.XBOX,
        "joy-con" to ControllerKind.JOYCON,
        "gamecube" to ControllerKind.GAMECUBE,
        "n64" to ControllerKind.N64,
        "snes" to ControllerKind.SNES,
        "sn30" to ControllerKind.SNES,
        "sf30" to ControllerKind.SNES,
        "nes" to ControllerKind.NES,
        "genesis" to ControllerKind.RETRO,
        "mega drive" to ControllerKind.RETRO,
        "m30" to ControllerKind.RETRO,
        "wii remote" to ControllerKind.RETRO,
        "rvl-cnt" to ControllerKind.RETRO
    )

    private val tableLine = Regex(
        """^\s*\{\s*MAKE_CONTROLLER_ID\(\s*0x([0-9a-fA-F]+),\s*0x([0-9a-fA-F]+)\s*\),\s*k_eControllerType_(\w+)"""
    )

    @Volatile private var table: Map<Int, String>? = null

    /**
     * The kind of the seated controller [controllerId], held as [device].
     */
    fun kindOf(context: Context, controllerId: String?, device: InputDevice?): ControllerKind =
        if (controllerId != null && JoyConIds.isPair(controllerId)) ControllerKind.JOYCON else kindOf(context, device)

    fun kindOf(context: Context, device: InputDevice?): ControllerKind = when {
        device == null -> ControllerKind.MODERN
        ControllerDetector.isBuiltInPad(device) ->
            handheldKind(builtInScreenCount(context), "${Build.MANUFACTURER} ${Build.MODEL}")
        else -> {
            val held = VirtualPads.physicalBehind(device)
            externalKind(
                held?.vendorId ?: device.vendorId,
                held?.productId ?: device.productId,
                held?.name ?: device.name,
                sdlTable(context)
            )
        }
    }

    fun handheldKind(builtInScreens: Int, deviceName: String): ControllerKind {
        val deviceKind = DeviceKind.classify(deviceName, "android", null)
        return when {
            builtInScreens > 1 || deviceKind == DeviceKind.DUAL_SCREEN -> ControllerKind.DUAL_SCREEN
            deviceKind == DeviceKind.HANDHELD_VERTICAL -> ControllerKind.HANDHELD_PORTRAIT
            else -> ControllerKind.HANDHELD
        }
    }

    private fun builtInScreenCount(context: Context): Int =
        ScreenCatalog(context.applicationContext).attachedScreens().count { it.builtIn }

    fun externalKind(vendorId: Int, productId: Int, name: String?, sdlTypes: Map<Int, String>): ControllerKind {
        if (isTaikoDrum(vendorId, productId, name)) return ControllerKind.TAIKO
        if (vendorId == NINTENDO) nintendoProducts[productId]?.let { return it }
        sdlTypes[controllerKey(vendorId, productId)]?.let { type -> kindBySdlType[type]?.let { return it } }
        return kindByName.firstOrNull { (pattern, _) -> name.hasWord(pattern) }?.second ?: ControllerKind.MODERN
    }

    private fun isTaikoDrum(vendorId: Int, productId: Int, name: String?): Boolean =
        (vendorId == HORI && productId in horiTaikoProducts) || taikoNames.any { name.hasWord(it) }

    private fun String?.hasWord(word: String): Boolean =
        this != null && Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(lowercase())

    fun parseSdlTable(lines: Sequence<String>): Map<Int, String> =
        lines.mapNotNull { line ->
            tableLine.find(line)?.destructured?.let { (vid, pid, type) ->
                controllerKey(vid.toInt(16), pid.toInt(16)) to type
            }
        }.toMap()

    private fun controllerKey(vendorId: Int, productId: Int): Int = (vendorId shl 16) or (productId and 0xffff)

    private fun sdlTable(context: Context): Map<Int, String> {
        table?.let { return it }
        synchronized(this) {
            table?.let { return it }
            val parsed = runCatching {
                context.assets.open(TABLE_ASSET).bufferedReader().useLines { parseSdlTable(it) }
            }.getOrDefault(emptyMap())
            table = parsed
            return parsed
        }
    }
}
