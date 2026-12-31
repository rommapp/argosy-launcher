package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsNewTest {

    private val highlights = ChangelogEntry(version = "3.6", highlights = ReleaseHighlight.entries)
    private val required = ChangelogEntry("3.6", emptyList(), requiredActions = listOf(RequiredAction.ResyncLibrary))

    @Test
    fun `an upgrader sees the tour once`() {
        val entry = Changelog.entryToShow("3.6.0", "3.5.2", null, listOf(highlights))
        assertEquals(WhatsNew.InputTour, WhatsNew.pick(entry, tourSeen = false, setupPending = false))
        assertNull(WhatsNew.pick(entry = null, tourSeen = true, setupPending = false))
    }

    @Test
    fun `a new install sees the tour only after setup completes`() {
        assertNull(Changelog.entryToShow("3.6.0", null, null, listOf(highlights)))
        assertNull(WhatsNew.pick(entry = null, tourSeen = false, setupPending = true))
        assertEquals(WhatsNew.InputTour, WhatsNew.pick(entry = null, tourSeen = false, setupPending = false))
    }

    @Test
    fun `the tour never shows twice`() {
        listOf(null, highlights, required).forEach { entry ->
            listOf(true, false).forEach { setupPending ->
                assertNotEquals(WhatsNew.InputTour, WhatsNew.pick(entry, tourSeen = true, setupPending = setupPending))
            }
        }
    }

    @Test
    fun `a fresh install of a later release sees the tour`() {
        assertNull(Changelog.entryToShow("3.7.0", null, null, listOf(highlights)))
        assertEquals(WhatsNew.InputTour, WhatsNew.pick(entry = null, tourSeen = false, setupPending = false))
    }

    @Test
    fun `the tour takes the place of a release entry and never shows beside it`() {
        assertEquals(WhatsNew.InputTour, WhatsNew.pick(highlights, tourSeen = false, setupPending = false))
        assertEquals(WhatsNew.Release(highlights), WhatsNew.pick(highlights, tourSeen = true, setupPending = false))
    }

    @Test
    fun `an entry with a required action goes before the tour`() {
        assertEquals(WhatsNew.Release(required), WhatsNew.pick(required, tourSeen = false, setupPending = false))
    }

    @Test
    fun `the Classic offer waits for the release entry, the tour and setup`() {
        fun pick(entry: ChangelogEntry? = null, tourSeen: Boolean = true, setupPending: Boolean = false) =
            WhatsNew.pick(entry, tourSeen, setupPending, classicDue = true)

        assertEquals(WhatsNew.ClassicOffer, pick())
        assertEquals(WhatsNew.Release(highlights), pick(entry = highlights))
        assertEquals(WhatsNew.InputTour, pick(tourSeen = false))
        assertNull(pick(setupPending = true))
    }

    @Test
    fun `setup holds the tour back but not a release entry`() {
        assertEquals(WhatsNew.Release(highlights), WhatsNew.pick(highlights, tourSeen = false, setupPending = true))
    }
}
