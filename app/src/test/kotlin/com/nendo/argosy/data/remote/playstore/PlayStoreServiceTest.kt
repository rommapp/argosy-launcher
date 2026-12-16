package com.nendo.argosy.data.remote.playstore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayStoreServiceTest {

    private val service = PlayStoreService()

    @Test
    fun `the icon and screenshots are read whichever side of src the alt text sits`() {
        val page = """
            <meta property="og:title" content="Some Game - Apps on Google Play">
            <img src="https://host/icon=w240-h480-rw" srcset="https://host/icon2 2x" class="T75of" alt="Icon image" itemprop="image">
            <div data-screenshot-index="0" class="x"><img src="https://host/one=w526-h296-rw" srcset="https://host/one2 2x" alt="Screenshot image"></div>
            <div data-screenshot-index="1" class="x"><img class="y" alt="Screenshot image" src="https://host/two=w526-h296-rw"></div>
        """.trimIndent()

        val details = service.parseAppDetails(page)

        assertEquals("Some Game", details.title)
        assertEquals("https://host/icon=w1280-rw", details.iconUrl)
        assertEquals(listOf("https://host/one=w1280-rw", "https://host/two=w1280-rw"), details.screenshotUrls)
        assertEquals("https://host/one=w1280-rw", details.coverUrl)
    }

    @Test
    fun `a page with no images gives none`() {
        val details = service.parseAppDetails("<html><body></body></html>")

        assertNull(details.iconUrl)
        assertNull(details.coverUrl)
        assertTrue(details.screenshotUrls.isEmpty())
    }
}
