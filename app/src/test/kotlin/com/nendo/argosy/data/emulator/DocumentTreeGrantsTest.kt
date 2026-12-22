package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentTreeGrantsTest {

    private val zsnes = "com.zsnes.superzsnes"

    private fun grant(
        uri: String,
        targetPkg: String = zsnes,
        targetUserId: Int = 0,
        prefix: Boolean = true,
        modeFlags: Int = 3
    ) = "<uri-grant sourceUserId=\"0\" targetUserId=\"$targetUserId\" sourcePkg=\"com.android.externalstorage\" " +
        "targetPkg=\"$targetPkg\" uri=\"$uri\" prefix=\"$prefix\" modeFlags=\"$modeFlags\" createdTime=\"1734800000000\" />"

    private fun grantsFile(vararg grants: String) =
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<uri-grants>\n" +
            grants.joinToString("\n") + "\n</uri-grants>\n"

    private val tree = "content://com.android.externalstorage.documents/tree/"

    @Test
    fun `tree grants decode their encoded document ids on every volume`() {
        val xml = grantsFile(
            grant("${tree}primary%3AGames%2Fsnes"),
            grant("${tree}1A2B-3C4D%3AROMs%2FSuper%20Nintendo%20(USA)"),
            grant("${tree}primary%3A")
        )

        assertEquals(
            listOf(
                GrantedTree("primary:Games/snes", "primary", "Games/snes"),
                GrantedTree("1A2B-3C4D:ROMs/Super Nintendo (USA)", "1A2B-3C4D", "ROMs/Super Nintendo (USA)"),
                GrantedTree("primary:", "primary", "")
            ),
            parsePersistedTreeGrants(xml, zsnes, userId = 0)
        )
    }

    @Test
    fun `grants held by other packages or other users are ignored`() {
        val xml = grantsFile(
            grant("${tree}primary%3AGames%2Fnes", targetPkg = "com.other.emulator"),
            grant("${tree}primary%3AGames%2Fgba", targetUserId = 10),
            grant("${tree}primary%3AGames%2Fsnes")
        )

        assertEquals(
            listOf(GrantedTree("primary:Games/snes", "primary", "Games/snes")),
            parsePersistedTreeGrants(xml, zsnes, userId = 0)
        )
    }

    @Test
    fun `grants that are not readable tree roots are ignored`() {
        val xml = grantsFile(
            grant("content://com.android.externalstorage.documents/document/primary%3AGames%2Fsnes%2Fgame.sfc"),
            grant("${tree}primary%3AGames%2Fsnes/document/primary%3AGames%2Fsnes%2Fgame.sfc"),
            grant("content://com.android.providers.downloads.documents/tree/downloads"),
            grant("${tree}primary%3AGames%2Fnes", prefix = false),
            grant("${tree}primary%3AGames%2Fgba", modeFlags = 2),
            grant("${tree}primary%3AGames%2Fsnes", modeFlags = 1)
        )

        assertEquals(
            listOf(GrantedTree("primary:Games/snes", "primary", "Games/snes")),
            parsePersistedTreeGrants(xml, zsnes, userId = 0)
        )
    }

    @Test
    fun `a file with no grants or no grants file gives no trees`() {
        assertEquals(emptyList<GrantedTree>(), parsePersistedTreeGrants(grantsFile(), zsnes, userId = 0))
        assertEquals(emptyList<GrantedTree>(), parsePersistedTreeGrants("", zsnes, userId = 0))
    }

    @Test
    fun `the deepest granted ancestor of the folder wins`() {
        val volumeRoot = GrantedTree("primary:", "primary", "")
        val games = GrantedTree("primary:Games", "primary", "Games")
        val snes = GrantedTree("primary:Games/snes", "primary", "Games/snes")
        val sdCard = GrantedTree("1A2B-3C4D:Games/snes", "1A2B-3C4D", "Games/snes")
        val grants = listOf(volumeRoot, sdCard, snes, games)

        assertEquals(snes, nearestGrantedTree(grants, "primary", "Games/snes/Super Mario World"))
        assertEquals(snes, nearestGrantedTree(grants, "primary", "Games/snes"))
        assertEquals(games, nearestGrantedTree(grants, "primary", "Games/nes/Zelda"))
        assertEquals(volumeRoot, nearestGrantedTree(grants, "primary", "Other"))
        assertEquals(sdCard, nearestGrantedTree(grants, "1A2B-3C4D", "Games/snes/Super Mario World"))
    }

    @Test
    fun `no grant on the volume or above the folder leaves nothing to root at`() {
        val grants = listOf(
            GrantedTree("primary:Games/snes", "primary", "Games/snes"),
            GrantedTree("primary:Games/snes/Super Mario World", "primary", "Games/snes/Super Mario World")
        )

        assertNull(nearestGrantedTree(grants, "primary", "Games/snesx/Zelda"))
        assertNull(nearestGrantedTree(grants, "primary", "Games"))
        assertNull(nearestGrantedTree(grants, "1A2B-3C4D", "Games/snes/Super Mario World"))
        assertNull(nearestGrantedTree(emptyList(), "primary", "Games/snes"))
    }

    @Test
    fun `tree and document ids are encoded as the external storage provider builds them`() {
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3AGames%2Fsnes" +
                "/document/primary%3AGames%2Fsnes%2FSuper%20Mario%20World%2FSuper%20Mario%20World%20(USA).sfc",
            treeDocumentUriString("primary:Games/snes", "primary:Games/snes/Super Mario World/Super Mario World (USA).sfc")
        )
        assertEquals("a-b_c.d~e!f'g(h)i*j", encodeUriSegment("a-b_c.d~e!f'g(h)i*j"))
        assertEquals("%5B1%5D%20%26%20%2B%23%C3%A9", encodeUriSegment("[1] & +#é"))
    }

    @Test
    fun `an encoded grant round trips to the same tree uri`() {
        val granted = "${tree}primary%3AGames%2FSuper%20Nintendo%20(USA)"
        val parsed = parsePersistedTreeGrants(grantsFile(grant(granted)), zsnes, userId = 0).single()

        assertEquals(
            "$granted/document/primary%3AGames%2FSuper%20Nintendo%20(USA)%2Fgame.sfc",
            treeDocumentUriString(parsed.documentId, "primary:Games/Super Nintendo (USA)/game.sfc")
        )
    }
}
