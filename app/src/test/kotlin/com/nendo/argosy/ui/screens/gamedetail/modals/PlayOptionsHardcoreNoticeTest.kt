package com.nendo.argosy.ui.screens.gamedetail.modals

import com.nendo.argosy.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayOptionsHardcoreNoticeTest {

    private fun options(hardcoreAvailable: Boolean, hasSaves: Boolean = false) = buildPlayOptions(
        hasSaves = hasSaves,
        hasHardcoreSave = false,
        hasRASupport = true,
        hardcoreAvailable = hardcoreAvailable,
        isOnline = true,
        canSkipSync = false
    )

    @Test
    fun noticeShowsWithHardcoreRowsWhileHardcoreIsNotAccepted() {
        assertEquals(
            R.string.gamedetail_play_options_hardcore_softcore_notice,
            playOptionsHardcoreNoticeRes(options(hardcoreAvailable = true), hardcoreAccepted = false)
        )
    }

    @Test
    fun noticeShowsWhenOnlyTheContinueHardcoreRowIsOffered() {
        val continueOnly = options(hardcoreAvailable = true, hasSaves = true)
            .filterNot { it.action == PlayOptionAction.NewHardcore }

        assertEquals(
            R.string.gamedetail_play_options_hardcore_softcore_notice,
            playOptionsHardcoreNoticeRes(continueOnly, hardcoreAccepted = false)
        )
    }

    @Test
    fun noticeIsHiddenOnceHardcoreIsAccepted() {
        assertNull(playOptionsHardcoreNoticeRes(options(hardcoreAvailable = true), hardcoreAccepted = true))
    }

    @Test
    fun noticeIsHiddenWhenNoHardcoreRowIsOffered() {
        assertNull(playOptionsHardcoreNoticeRes(options(hardcoreAvailable = false), hardcoreAccepted = false))
    }
}
