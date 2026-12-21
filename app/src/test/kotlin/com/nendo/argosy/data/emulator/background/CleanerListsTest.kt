package com.nendo.argosy.data.emulator.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanerListsTest {

    private val self = "com.nendo.argosy"
    private val userList = listOf("com.android.settings", "com.nendo.fyleway")

    @Test
    fun `an unset or empty setting parses to no entries`() {
        assertEquals(emptyList<String>(), CleanerLists.parse(null))
        assertEquals(emptyList<String>(), CleanerLists.parse("null"))
        assertEquals(emptyList<String>(), CleanerLists.parse("  "))
    }

    @Test
    fun `parsing drops blanks and duplicates and keeps order`() {
        assertEquals(listOf("a", "b"), CleanerLists.parse(" a, ,b,a,"))
    }

    @Test
    fun `Argosy and the kept emulators are appended after the entries already there`() {
        val edit = CleanerLists.plan(userList, self, setOf("org.ppsspp.ppsspp"), emptySet())
        assertEquals(userList + self + "org.ppsspp.ppsspp", edit.next)
        assertEquals(setOf("org.ppsspp.ppsspp"), edit.ledger)
    }

    @Test
    fun `an emulator that leaves the kept set is removed when Argosy added it`() {
        val current = userList + self + "org.ppsspp.ppsspp"
        val edit = CleanerLists.plan(current, self, emptySet(), setOf("org.ppsspp.ppsspp"))
        assertEquals(userList + self, edit.next)
        assertEquals(emptySet<String>(), edit.ledger)
    }

    @Test
    fun `an entry the user put there stays and is never recorded`() {
        val current = userList + self
        val kept = CleanerLists.plan(current, self, setOf("com.nendo.fyleway"), emptySet())
        assertFalse(kept.changes(current))
        assertEquals(emptySet<String>(), kept.ledger)
        val released = CleanerLists.plan(current, self, emptySet(), kept.ledger)
        assertEquals(current, released.next)
    }

    @Test
    fun `Argosy itself is never removed and never recorded`() {
        val edit = CleanerLists.plan(userList + self, self, emptySet(), setOf(self))
        assertTrue(self in edit.next)
        assertFalse(self in edit.ledger)
    }

    @Test
    fun `an Argosy entry the user deleted while its game ran is added back`() {
        val edit = CleanerLists.plan(userList + self, self, setOf("org.ppsspp.ppsspp"), setOf("org.ppsspp.ppsspp"))
        assertEquals(userList + self + "org.ppsspp.ppsspp", edit.next)
        assertEquals(setOf("org.ppsspp.ppsspp"), edit.ledger)
    }

    @Test
    fun `the unlisted script strips the package from every list around the body and restores it`() {
        val script = CleanerLists.unlisted("org.ppsspp.ppsspp", "am force-stop org.ppsspp.ppsspp")
        val lines = script.lines()
        val body = lines.indexOf("am force-stop org.ppsspp.ppsspp")
        for (list in CleanerLists.ALL) {
            val strip = lines.indexOfFirst { "settings put system ${list.key} \"\$(echo" in it }
            val restore = lines.indexOfFirst { it.endsWith("settings put system ${list.key} \"\$s${CleanerLists.ALL.indexOf(list)}\";; esac") }
            assertTrue(strip in 0 until body)
            assertTrue(restore > body)
        }
        assertTrue("grep -vxF 'org.ppsspp.ppsspp'" in script)
    }

    @Test
    fun `nothing changes once the list already holds everything`() {
        val current = userList + self + "org.ppsspp.ppsspp"
        assertFalse(CleanerLists.plan(current, self, setOf("org.ppsspp.ppsspp"), setOf("org.ppsspp.ppsspp")).changes(current))
    }
}
