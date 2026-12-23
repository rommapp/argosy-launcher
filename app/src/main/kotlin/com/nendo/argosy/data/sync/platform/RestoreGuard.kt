package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.util.RootShell

internal class RestoreGuard(
    private val hasRoot: () -> Boolean,
    private val runAsRoot: (String) -> String?,
    private val playingPackage: () -> String?
) {
    constructor(context: Context) : this(
        hasRoot = { RootShell.isAvailable },
        runAsRoot = { RootShell.execute(it).getOrNull() },
        playingPackage = {
            SessionStateStore(context).run { if (hasActiveSession()) getEmulatorPackage() else null }
        }
    )

    fun blocker(layout: String, emulatorPackage: String?): String? = when (layout) {
        in WHOLE_APP_LAYOUTS -> EMULATOR_OPEN.takeIf { emulatorPackage == null || isRunning(emulatorPackage) != false }
        GAME_PROCESS_LAYOUT -> GAME_OPEN.takeIf { emulatorPackage == null || isGameRunning(emulatorPackage) }
        else -> null
    }

    private fun isGameRunning(emulatorPackage: String): Boolean =
        isRunning("$emulatorPackage:game") ?: (playingPackage() == emulatorPackage)

    private fun isRunning(process: String): Boolean? {
        if (!hasRoot()) return null
        val lines = runAsRoot("pidof ${RootShell.quote(process)}; echo $CHECKED")?.trim()?.lines() ?: return null
        if (lines.last().trim() != CHECKED) return null
        return lines.dropLast(1).any { it.isNotBlank() }
    }

    companion object {
        const val EMULATOR_OPEN = "the emulator must be closed before its saves are restored"
        const val GAME_OPEN = "the game must be closed before its saves are restored"
        private const val GAME_PROCESS_LAYOUT = "peanuts"
        private const val CHECKED = "checked"
        private val WHOLE_APP_LAYOUTS = setOf("ryujinx", "kenjinx")
    }
}
