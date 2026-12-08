package com.nendo.argosy.data.emulator.cover

import com.nendo.argosy.util.RootShell

enum class CoverDrop { PICTURE, EXITED, INPUT, CAP, LEFT }

/**
 * Why a cover held over a starting game comes down, or null to keep holding: the emulator left
 * the foreground, the game drew a picture at [minLitPoints] or more sampled points after the
 * screen beneath had gone dark ([darkSeen]; the emulator's own loading screen is still lit when
 * the cover goes up), its executable left the process list after being seen in it
 * ([executableSeen]; the log names it before the process exists), the player pressed something
 * after the cover went up, or [capMs] passed.
 */
fun coverDrop(
    emulatorInFront: Boolean,
    litPoints: Int,
    minLitPoints: Int,
    darkSeen: Boolean,
    executableSeen: Boolean,
    executableRunning: Boolean?,
    newestInputAgeMs: Long?,
    heldForMs: Long,
    capMs: Long
): CoverDrop? = when {
    !emulatorInFront -> CoverDrop.LEFT
    darkSeen && litPoints >= minLitPoints -> CoverDrop.PICTURE
    executableSeen && executableRunning == false -> CoverDrop.EXITED
    newestInputAgeMs != null && newestInputAgeMs < heldForMs -> CoverDrop.INPUT
    heldForMs >= capMs -> CoverDrop.CAP
    else -> null
}

/**
 * One root round trip while a cover waits on or holds over a game: the script to run and the
 * reading of its output.
 */
object CoverTick {
    private const val LOG_PREFIX = "LOG:"
    private const val EXECUTABLE_PREFIX = "EXE:"
    private const val AGE_PREFIX = "AGE:"

    /**
     * Prints every line logged since [sinceEpochSeconds] containing [marker], prefixed `LOG:`.
     */
    fun waitScript(sinceEpochSeconds: String, marker: String): String =
        "logcat -d -v epoch -T ${RootShell.quote(sinceEpochSeconds)} 2>/dev/null | " +
            "grep -iF ${RootShell.quote(marker)} | sed 's/^/$LOG_PREFIX/'"

    /**
     * Captures the screen to [capturePath], prints how many processes carry [executable] and the
     * age of every event the input dispatcher recently delivered.
     */
    fun holdScript(capturePath: String, executable: String): String = listOf(
        "screencap ${RootShell.quote(capturePath)} && chmod 644 ${RootShell.quote(capturePath)}",
        "echo \"$EXECUTABLE_PREFIX\$(ps -A -o NAME | grep -cF ${RootShell.quote(executable)})\"",
        "dumpsys input | grep -E '^ +(KeyEvent|MotionEvent), age=' | " +
            "sed -E 's/.*age=([0-9]+)ms.*/$AGE_PREFIX\\1/'"
    ).joinToString("\n")

    data class Reading(
        val logLines: List<String>,
        val executableCount: Int?,
        val newestInputAgeMs: Long?
    )

    fun read(output: List<String>): Reading = Reading(
        logLines = output.filter { it.startsWith(LOG_PREFIX) }.map { it.removePrefix(LOG_PREFIX) },
        executableCount = output.lastOrNull { it.startsWith(EXECUTABLE_PREFIX) }
            ?.removePrefix(EXECUTABLE_PREFIX)?.trim()?.toIntOrNull(),
        newestInputAgeMs = output.filter { it.startsWith(AGE_PREFIX) }
            .mapNotNull { it.removePrefix(AGE_PREFIX).trim().toLongOrNull() }
            .minOrNull()
    )
}
