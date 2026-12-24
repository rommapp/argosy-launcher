package com.nendo.argosy.data.remote.playstore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayStorePageTest {

    private val host = "https://play-lh.googleusercontent.com"

    private val page = """
        <meta content="website" property="og:type">
        <meta property="og:title" content="Tom &amp; Co - Apps on Google Play">
        <meta name="description" property="og:description" content="A short tagline">
        <meta property="og:image" content="$host/icon=s0-br30">
        <meta name="twitter:image" content="$host/icon=s0-br30=w600-h300-pc0xffffff-pd">
        <img src="$host/icon=w240-h480" srcset="$host/icon=w480-h960 2x" class="T75of" alt="Icon image" itemprop="image" />
        <div data-screenshot-index="0" class="x"><img src="$host/one=w526-h296-rw" srcset="$host/one=w1052-h592-rw 2x" alt="Screenshot image"></div>
        <div data-screenshot-index="1" class="x"><img class="y" alt="Screenshot image" src="$host/two=w526-h296-rw"></div>
        <div class="bARER" data-g-id="description" inert>First line. <br><br>&quot;Great&quot; - someone</div>
        <div>not the description</div>
    """.trimIndent()

    private fun detailsOf(html: String) = PlayStorePage(html).details()

    @Test
    fun `the cover is the icon at full size, then a screenshot`() {
        val details = detailsOf(page)

        assertEquals("$host/icon=s512", details.iconUrl)
        assertEquals(listOf("$host/icon=s512", "$host/one=w1280-rw"), details.coverUrls)
        assertEquals(listOf("$host/one=w1280-rw", "$host/two=w1280-rw"), details.screenshotUrls)
    }

    @Test
    fun `the full description is read, as plain text`() {
        val details = detailsOf(page)

        assertEquals("Tom & Co", details.title)
        assertEquals("First line. \n\n\"Great\" - someone", details.description)
    }

    @Test
    fun `a page without the full description gives its tagline`() {
        assertEquals("A short tagline", detailsOf(page.replace("data-g-id", "data-other")).description)
    }

    @Test
    fun `the icon is found in each place the page carries it`() {
        val withoutMeta = page.replace("og:image", "og:other")
        assertEquals("$host/icon=s512", detailsOf(withoutMeta).iconUrl)
        assertEquals("$host/icon=s512", detailsOf(withoutMeta.replace("Icon image", "")).iconUrl)
    }

    @Test
    fun `screenshots are found by their alt text when they are not numbered`() {
        val details = detailsOf(page.replace("data-screenshot-index", "data-other"))

        assertEquals(listOf("$host/one=w1280-rw", "$host/two=w1280-rw"), details.screenshotUrls)
    }

    @Test
    fun `a page with no images gives none`() {
        val details = detailsOf("<html><body></body></html>")

        assertNull(details.iconUrl)
        assertNull(details.description)
        assertTrue(details.coverUrls.isEmpty())
        assertTrue(details.screenshotUrls.isEmpty())
    }

    @Test
    fun `only a link that asks for two sizes is repaired`() {
        assertEquals("$host/icon=s512", PlayStoreImage.repairedIcon("$host/icon=s1280-br30=w1280-pc0xffffff-pd"))
        assertNull(PlayStoreImage.repairedIcon("$host/icon=s512"))
        assertNull(PlayStoreImage.repairedIcon("https://romm.example/cover.png?a=1&b=2"))
    }
}
