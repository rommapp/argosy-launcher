package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.R
import org.junit.Assert.assertEquals
import org.junit.Test

class RAPlayModeSubtitleTest {

    @Test
    fun hardcoreSubtitleCarriesTheSoftcoreNoticeWhileHardcoreIsNotAccepted() {
        assertEquals(
            R.string.settings_ra_play_mode_subtitle_hardcore_softcore_unlocks,
            raPlayModeSubtitleRes("hardcore", hardcoreAccepted = false)
        )
    }

    @Test
    fun hardcoreSubtitleDropsTheNoticeOnceHardcoreIsAccepted() {
        assertEquals(
            R.string.settings_ra_play_mode_subtitle_hardcore,
            raPlayModeSubtitleRes("hardcore", hardcoreAccepted = true)
        )
    }

    @Test
    fun otherModesIgnoreTheGate() {
        for (accepted in listOf(true, false)) {
            assertEquals(R.string.settings_ra_play_mode_subtitle_ask, raPlayModeSubtitleRes("ask", accepted))
            assertEquals(R.string.settings_ra_play_mode_subtitle_casual, raPlayModeSubtitleRes("casual", accepted))
            assertEquals(R.string.settings_ra_play_mode_subtitle_default, raPlayModeSubtitleRes("other", accepted))
        }
    }
}
