package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroCoversFillTest {

    private val covers = RetroCovers(mockk(relaxed = true), null, { emptyMap() }, { _, _ -> }, falls = true)
    private val waiting = game(isDownloaded = false)
    private val here = game(isDownloaded = true)

    private fun game(isDownloaded: Boolean) = HomeRowItem.Game(
        mockk<HomeGameUi>(relaxed = true) {
            every { id } returns 7L
            every { this@mockk.isDownloaded } returns isDownloaded
            every { needsInstall } returns false
        }
    )

    private fun run(seconds: Float, target: Float?) = repeat((seconds * 60).toInt()) { covers.step(1 / 60f) { target } }

    private fun downloadMostOfIt() {
        covers.watch(waiting, GameDownloadIndicator(isDownloading = true))
        run(8f, target = 0.99f)
        covers.watch(waiting, GameDownloadIndicator.NONE)
    }

    @Test
    fun `the blocks run round while the server converts and stop once bytes come in`() {
        covers.watch(waiting, GameDownloadIndicator(isDownloading = true, isConverting = true))
        val places = mutableSetOf<Int?>()
        repeat(120) {
            covers.step(1 / 60f, isConverting = { true }) { 0f }
            places += covers.runnerAt(waiting, 13)
        }
        assertEquals((0..12).toSet<Int?>(), places)

        covers.step(1 / 60f, isConverting = { false }) { 0.1f }
        assertNull(covers.runnerAt(waiting, 13))
        assertNotNull(covers.fill(waiting))
    }

    @Test
    fun `a cover stays filled between the end of the download and the game being here`() {
        downloadMostOfIt()
        run(1f, target = null)
        covers.watch(here, GameDownloadIndicator.NONE)

        assertTrue(covers.fill(here)!!.landed > 0.98f)
        run(1.5f, target = 1f)
        assertNull(covers.fill(here))
    }

    @Test
    fun `a game that takes longer to be here fills on from where it was`() {
        downloadMostOfIt()
        run(4f, target = null)
        assertNull(covers.fill(waiting))

        covers.watch(here, GameDownloadIndicator.NONE)

        assertEquals(0.99f, covers.fill(here)!!.dropped, 0.01f)
    }

    @Test
    fun `a game that is suddenly here fills from empty`() {
        covers.watch(waiting, GameDownloadIndicator.NONE)
        covers.watch(here, GameDownloadIndicator.NONE)

        assertNotNull(covers.fill(here))
        assertEquals(0f, covers.fill(here)!!.dropped, 0f)
    }
}
