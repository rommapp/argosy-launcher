package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChangelogTest {

    @Test
    fun `the 3_6 entry covers its betas and patches and no other release`() {
        listOf("3.6.0-beta.4", "3.6.0", "3.6.2").forEach { assertEquals("3.6", Changelog.getEntry(it)?.version) }
        listOf("3.5.1", "3.7.0", "3.60.0", "13.6.0").forEach { assertNull(it, Changelog.getEntry(it)) }
    }

    @Test
    fun `an update from before or within 3_6 shows the entry`() {
        assertEquals("3.6", Changelog.entryToShow("3.6.0", "3.5.0", null)?.version)
        assertEquals("3.6", Changelog.entryToShow("3.6.0-beta.4", "3.6.0-beta.3", null)?.version)
    }

    @Test
    fun `an entry already shown stays away through later betas and patches`() {
        assertNull(Changelog.entryToShow("3.6.0-beta.5", "3.6.0-beta.4", "3.6"))
        assertNull(Changelog.entryToShow("3.6.1", "3.6.0", "3.6"))
    }

    @Test
    fun `a first install and a plain restart show nothing`() {
        assertNull(Changelog.entryToShow("3.6.0", null, null))
        assertNull(Changelog.entryToShow("3.6.0", "3.6.0", null))
    }
}
