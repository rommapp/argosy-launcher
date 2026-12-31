package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.TITLE_CARD_KEY
import com.nendo.argosy.data.model.isTitleCardPick
import com.nendo.argosy.ui.common.LandscapeArtSource
import com.nendo.argosy.ui.screens.gamedetail.ArtCandidate
import com.nendo.argosy.ui.screens.gamedetail.stepped
import com.nendo.argosy.ui.screens.gamedetail.withRevertTile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkDelegateTest {

    private val imageCacheManager = mockk<ImageCacheManager>(relaxed = true)
    private val notificationManager = mockk<NotificationManager>(relaxed = true)
    private val landscapeArt = mockk<LandscapeArtSource>(relaxed = true)
    private val delegate = ArtworkDelegate(
        imageCacheManager = imageCacheManager,
        notificationManager = notificationManager,
        landscapeArt = landscapeArt
    )

    private val found = listOf(ArtCandidate(source = "https://example.test/a.png"))

    @Test
    fun `slot tabs cycle in order and wrap at both ends`() {
        assertEquals(ArtSlot.BACKGROUND, ArtSlot.COVER.stepped(1))
        assertEquals(ArtSlot.BOX_3D, ArtSlot.COVER.stepped(-1))
        assertEquals(ArtSlot.BOX_3D, ArtSlot.LOGO.stepped(1))
        assertEquals(ArtSlot.COVER, ArtSlot.BOX_3D.stepped(1))
    }

    @Test
    fun `slot tabs never land on the box spine or back scans`() {
        val visited = generateSequence(ArtSlot.COVER) { it.stepped(1) }.take(ArtSlot.entries.size * 2).toSet()

        assertEquals(setOf(ArtSlot.COVER, ArtSlot.BACKGROUND, ArtSlot.LOGO, ArtSlot.BOX_3D), visited)
    }

    @Test
    fun `an overridden slot leads with a revert tile`() {
        val listed = withRevertTile(ArtSlot.LOGO, setOf(ArtSlot.LOGO), found)

        assertTrue(listed.first().isRevert)
        assertEquals(found, listed.drop(1))
    }

    @Test
    fun `a slot showing server art has no revert tile`() {
        assertEquals(found, withRevertTile(ArtSlot.COVER, setOf(ArtSlot.LOGO), found))
    }

    @Test
    fun `a failed download raises the artwork error notice`() = runTest {
        coEvery { imageCacheManager.applyArtOverride(7L, ArtSlot.LOGO, any()) } returns false
        var finished = false

        delegate.applyOverride(this, 7L, ArtSlot.LOGO, ArtCandidate("https://example.test/logo.png"), null) { finished = true }
        advanceUntilIdle()

        assertTrue(finished)
        verify {
            notificationManager.show(
                any(),
                NotificationText.Res(R.string.gamedetail_notice_artwork_failed),
                NotificationType.ERROR,
                any(), any(), any(), any(), any(), any(), any()
            )
        }
    }

    @Test
    fun `a local path is read as a file and a success raises no notice`() = runTest {
        coEvery { imageCacheManager.applyArtOverrideFromFile(7L, ArtSlot.BACKGROUND, any()) } returns true

        delegate.applyOverride(this, 7L, ArtSlot.BACKGROUND, ArtCandidate("/storage/emulated/0/Pictures/bg.png"), null) {}
        advanceUntilIdle()

        coVerify { imageCacheManager.applyArtOverrideFromFile(7L, ArtSlot.BACKGROUND, "/storage/emulated/0/Pictures/bg.png") }
        coVerify(exactly = 0) { imageCacheManager.applyArtOverride(any(), any(), any()) }
        verify(exactly = 0) { notificationManager.show(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a placed picture keeps its position`() = runTest {
        coEvery { imageCacheManager.applyArtOverride(7L, ArtSlot.COLUMNS, any(), 0.4f) } returns true

        delegate.applyOverride(this, 7L, ArtSlot.COLUMNS, found.first(), 0.4f) {}
        advanceUntilIdle()

        coVerify { imageCacheManager.applyArtOverride(7L, ArtSlot.COLUMNS, found.first().source, 0.4f) }
    }

    @Test
    fun `a title card is drawn from the cover and stored so it can be told apart`() = runTest {
        coEvery { landscapeArt.titleCard("/covers/a.jpg") } returns "/cache/card.jpg"
        coEvery { imageCacheManager.applyArtOverrideFromFile(any(), any(), any(), any(), any()) } returns true

        delegate.applyOverride(this, 7L, ArtSlot.COLUMNS, ArtCandidate("titlecard", titleCardCover = "/covers/a.jpg"), null) {}
        advanceUntilIdle()

        coVerify { imageCacheManager.applyArtOverrideFromFile(7L, ArtSlot.COLUMNS, "/cache/card.jpg", null, TITLE_CARD_KEY) }
        assertTrue(isTitleCardPick("/images/snes/backgrounds/columns_override_7_$TITLE_CARD_KEY.jpg"))
        assertFalse(isTitleCardPick("/images/snes/backgrounds/columns_override_7_0a1b2c.jpg"))
    }

    @Test
    fun `revert clears only the chosen slot`() = runTest {
        delegate.revertOverride(this, 7L, ArtSlot.COVER) {}
        advanceUntilIdle()

        coVerify(exactly = 1) { imageCacheManager.clearArtOverride(7L, ArtSlot.COVER) }
        coVerify(exactly = 0) { imageCacheManager.clearArtOverride(7L, ArtSlot.BACKGROUND) }
        coVerify(exactly = 0) { imageCacheManager.clearArtOverride(7L, ArtSlot.LOGO) }
    }
}
