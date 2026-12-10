package com.nendo.argosy.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GroupedCountsTest {

    @Test
    fun `plain and positional integers take the grouping flag`() {
        assertEquals("%,d games", groupIntegerPlaceholders("%d games"))
        assertEquals("%2$,d new, %1$,d games", groupIntegerPlaceholders("%2\$d new, %1\$d games"))
    }

    @Test
    fun `other placeholders and grouped ones are left alone`() {
        assertEquals("%1\$s, %2$,d of %3$,d", groupIntegerPlaceholders("%1\$s, %2$,d of %3\$d"))
        assertEquals("%,d%% of %s", groupIntegerPlaceholders("%d%% of %s"))
    }

    @Test
    fun `a rewritten pattern prints a grouped count`() {
        val pattern = groupIntegerPlaceholders("%1\$d of %2\$d")

        assertEquals("1,300 of 3,033", String.format(Locale.US, pattern, 1300, 3033))
    }
}
