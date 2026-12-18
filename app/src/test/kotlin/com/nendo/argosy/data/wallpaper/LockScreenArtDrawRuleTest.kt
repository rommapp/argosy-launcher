package com.nendo.argosy.data.wallpaper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenArtDrawRuleTest {

    @Test
    fun `a play session with no art from its launch leaves the lock screen alone`() {
        assertFalse(LockScreenArtManager.mayDraw(gameId = 9981L, shownKey = null, isLaunch = false))
    }

    @Test
    fun `a play session showing another game's art leaves the lock screen alone`() {
        assertFalse(LockScreenArtManager.mayDraw(gameId = 9981L, shownKey = "game:13468:/art.jpg:1280x960", isLaunch = false))
    }

    @Test
    fun `a play session showing its own game's art may keep it`() {
        assertTrue(LockScreenArtManager.mayDraw(gameId = 9981L, shownKey = "game:9981:/art.jpg:1280x960", isLaunch = false))
    }

    @Test
    fun `a launch may always draw`() {
        assertTrue(LockScreenArtManager.mayDraw(gameId = 9981L, shownKey = null, isLaunch = true))
    }

    @Test
    fun `an external emulator in front at sleep shows the game`() {
        assertTrue(LockScreenArtManager.gameInFrontAtSleep("org.retroarch", isStream = false, emulatorOnScreen = true))
    }

    @Test
    fun `an external emulator the player backed out of puts the session on hold`() {
        assertFalse(LockScreenArtManager.gameInFrontAtSleep("org.retroarch", isStream = false, emulatorOnScreen = false))
    }

    @Test
    fun `no usage access keeps the game on the lock screen`() {
        assertTrue(LockScreenArtManager.gameInFrontAtSleep("org.retroarch", isStream = false, emulatorOnScreen = null))
    }

    @Test
    fun `built-in and streamed games are never put on hold by the emulator check`() {
        assertTrue(LockScreenArtManager.gameInFrontAtSleep("argosy.builtin.libretro", isStream = false, emulatorOnScreen = false))
        assertTrue(LockScreenArtManager.gameInFrontAtSleep("org.retroarch", isStream = true, emulatorOnScreen = false))
    }

    @Test
    fun `outside a play session the library art may draw`() {
        assertTrue(LockScreenArtManager.mayDraw(gameId = null, shownKey = null, isLaunch = false))
    }
}
