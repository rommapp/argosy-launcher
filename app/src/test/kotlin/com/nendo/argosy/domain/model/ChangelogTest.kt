package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChangelogTest {

    private val entries = listOf(ChangelogEntry(version = "3.6", highlights = ReleaseHighlight.entries))

    @Test
    fun `an entry covers its betas and patches and no other release`() {
        listOf("3.6.0-beta.4", "3.6.0", "3.6.2").forEach { assertEquals("3.6", Changelog.getEntry(it, entries)?.version) }
        listOf("3.5.1", "3.7.0", "3.60.0", "13.6.0").forEach { assertNull(it, Changelog.getEntry(it, entries)) }
    }

    @Test
    fun `an update from before or within 3_6 shows the entry`() {
        assertEquals("3.6", Changelog.entryToShow("3.6.0", "3.5.0", null, entries)?.version)
        assertEquals("3.6", Changelog.entryToShow("3.6.0-beta.4", "3.6.0-beta.3", null, entries)?.version)
    }

    @Test
    fun `an entry already shown stays away through later betas and patches`() {
        assertNull(Changelog.entryToShow("3.6.0-beta.5", "3.6.0-beta.4", "3.6", entries))
        assertNull(Changelog.entryToShow("3.6.1", "3.6.0", "3.6", entries))
    }

    @Test
    fun `a first install and a plain restart show nothing`() {
        assertNull(Changelog.entryToShow("3.6.0", null, null, entries))
        assertNull(Changelog.entryToShow("3.6.0", "3.6.0", null, entries))
    }

    @Test
    fun `a release with no entry of its own shows nothing`() {
        assertNull(Changelog.entryToShow("3.6.0-beta.4", "3.6.0-beta.3", null))
    }
}
