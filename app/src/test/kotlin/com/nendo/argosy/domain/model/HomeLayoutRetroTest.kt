package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutRetroTest {

    private val changed = RetroConfig(
        accentFrom = RetroAccentFrom.COVER,
        accentStrength = 30,
        windowShade = 80,
        coverColors = RetroCoverColors.SIXTEEN,
        scanlines = true,
        shell = RetroShell.GENESIS,
        backdrop = RetroBackdropKind.GAME_ART,
        notices = RetroNotices.CARD
    )

    @Test
    fun `every 16-bit option survives a round trip`() {
        val settings = HomeLayoutSettings(selected = HomeLayoutKind.RETRO, retro = changed)

        val restored = HomeLayoutSettings.fromJson(settings.toJson())

        assertEquals(changed, restored.retro)
        assertEquals(changed, restored.active)
    }

    @Test
    fun `another layout keeps the 16-bit options for later`() {
        val away = HomeLayoutSettings(selected = HomeLayoutKind.RETRO, retro = changed).choosing(HomeLayoutKind.COLUMNS)

        assertEquals(changed, HomeLayoutSettings.fromJson(away.toJson()).choosing(HomeLayoutKind.RETRO).retro)
    }

    @Test
    fun `a layout stored before the options loads the usual ones`() {
        assertEquals(RetroConfig(), HomeLayoutSettings.fromJson("""{"selected":"RETRO"}""").retro)
    }

    @Test
    fun `a broken value falls back alone and a percentage stays in range`() {
        val stored = """{"retro":{"accentFrom":"MOON","accentStrength":900,"windowShade":-4,"scanlines":true}}"""

        val retro = HomeLayoutSettings.fromJson(stored).retro

        assertEquals(RetroConfig(accentStrength = 100, windowShade = 0, scanlines = true), retro)
    }
}
