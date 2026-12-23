package com.nendo.argosy.data.sync.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RestoreGuardTest {

    private val peanuts = "dev.nxnative.android.peanuts"
    private val ryujinx = "org.ryujinx.android"

    private fun guard(
        root: Boolean = true,
        running: Set<String> = emptySet(),
        playing: String? = null,
        answers: Boolean = true
    ) = RestoreGuard(
        hasRoot = { root },
        runAsRoot = { command ->
            val process = command.substringAfter("pidof '").substringBefore("'")
            if (!answers) null else (if (process in running) "4242\n" else "") + "checked\n"
        },
        playingPackage = { playing }
    )

    @Test
    fun `an open Peanuts menu doesn't block a restore`() {
        assertNull(guard(running = setOf(peanuts)).blocker("peanuts", peanuts))
    }

    @Test
    fun `a running Peanuts game does, with or without the menu`() {
        assertEquals(RestoreGuard.GAME_OPEN, guard(running = setOf("$peanuts:game")).blocker("peanuts", peanuts))
        assertEquals(
            RestoreGuard.GAME_OPEN,
            guard(running = setOf(peanuts, "$peanuts:game")).blocker("peanuts", peanuts)
        )
    }

    @Test
    fun `without root only a Peanuts game Argosy has open blocks it`() {
        assertNull(guard(root = false).blocker("peanuts", peanuts))
        assertNull(guard(root = false, playing = "dev.eden.eden_emulator").blocker("peanuts", peanuts))
        assertEquals(RestoreGuard.GAME_OPEN, guard(root = false, playing = peanuts).blocker("peanuts", peanuts))
    }

    @Test
    fun `root that doesn't answer counts as no root`() {
        assertNull(guard(answers = false).blocker("peanuts", peanuts))
        assertEquals(RestoreGuard.GAME_OPEN, guard(answers = false, playing = peanuts).blocker("peanuts", peanuts))
        assertEquals(RestoreGuard.EMULATOR_OPEN, guard(answers = false).blocker("ryujinx", ryujinx))
    }

    @Test
    fun `Ryujinx has to be seen closed`() {
        assertNull(guard().blocker("ryujinx", ryujinx))
        assertEquals(RestoreGuard.EMULATOR_OPEN, guard(running = setOf(ryujinx)).blocker("ryujinx", ryujinx))
        assertEquals(RestoreGuard.EMULATOR_OPEN, guard(root = false).blocker("kenjinx", ryujinx))
    }

    @Test
    fun `an unknown package blocks, and other emulators are never checked`() {
        assertEquals(RestoreGuard.GAME_OPEN, guard().blocker("peanuts", null))
        assertNull(guard(root = false, playing = peanuts).blocker("eden", null))
    }
}
