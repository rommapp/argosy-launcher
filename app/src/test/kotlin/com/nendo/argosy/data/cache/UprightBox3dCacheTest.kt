package com.nendo.argosy.data.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UprightBox3dCacheTest {

    @get:Rule
    val temp = TemporaryFolder()

    private var redraws = 0

    private fun redrawAs(outcome: UprightBox3dRedraw): (File, File) -> UprightBox3dRedraw = { _, target ->
        redraws++
        if (outcome == UprightBox3dRedraw.UPRIGHT) target.writeBytes(ByteArray(UPRIGHT_BYTES))
        outcome
    }

    private fun source(bytes: Int = SOURCE_BYTES, modified: Long = MODIFIED): File =
        File(temp.root, "box_3d_42_abc.png").apply {
            writeBytes(ByteArray(bytes))
            setLastModified(modified)
        }

    @Test
    fun `a recognised box is redrawn once and the cached file is used after`() {
        val box = source()

        val first = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.UPRIGHT))
        val second = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.UPRIGHT))

        assertEquals(1, redraws)
        assertEquals(File(temp.root, uprightBox3dName(box.name, uprightBox3dKey(box.length(), box.lastModified()))), first)
        assertEquals(first, second)
        assertEquals(UPRIGHT_BYTES.toLong(), first.length())
        assertTrue(temp.root.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun `a rejected box records the result and is not analysed again`() {
        val box = source()

        val first = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.FLAT))
        val second = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.UPRIGHT))

        assertEquals(1, redraws)
        assertEquals(box, first)
        assertEquals(box, second)
        val marker = File(temp.root, flatBox3dMarkerName(box.name, uprightBox3dKey(box.length(), box.lastModified())))
        assertTrue(marker.exists())
        assertTrue(isFlatBox3dMarker(marker.name))
    }

    @Test
    fun `a source with a new modification time is analysed again`() {
        val box = source()
        val before = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.UPRIGHT))

        box.setLastModified(MODIFIED + 60_000L)
        val after = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.UPRIGHT))

        assertEquals(2, redraws)
        assertNotEquals(before, after)
    }

    @Test
    fun `a source with a new length is analysed again after a rejection`() {
        val box = source()
        resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.FLAT))

        source(bytes = SOURCE_BYTES + 1)
        val after = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.UPRIGHT))

        assertEquals(2, redraws)
        assertNotEquals(box, after)
    }

    @Test
    fun `a failed redraw records nothing and retries on the next load`() {
        val box = source()

        val first = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.FAILED))
        val second = resolveUprightBox3d(box, redrawAs(UprightBox3dRedraw.FAILED))

        assertEquals(2, redraws)
        assertEquals(box, first)
        assertEquals(box, second)
        assertEquals(listOf(box.name), temp.root.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun `a missing source is returned without analysis`() {
        val missing = File(temp.root, "box_3d_9_gone.png")

        assertEquals(missing, resolveUprightBox3d(missing, redrawAs(UprightBox3dRedraw.UPRIGHT)))
        assertEquals(0, redraws)
    }

    @Test
    fun `sibling names parse back to their source and key`() {
        val key = uprightBox3dKey(2_048L, MODIFIED)
        val upright = requireNotNull(parseUprightBox3dSibling(uprightBox3dName("box_3d_42_abc.png", key)))
        val flat = requireNotNull(parseUprightBox3dSibling(flatBox3dMarkerName("box_3d_42_abc.jpg", key)))
        val pending = requireNotNull(parseUprightBox3dSibling(uprightBox3dName("box_3d_42_abc.png", key) + ".tmp"))

        assertEquals("box_3d_42_abc.png", upright.sourceName)
        assertEquals(key, upright.key)
        assertEquals(UprightBox3dSiblingKind.UPRIGHT, upright.kind)
        assertEquals("box_3d_42_abc.jpg", flat.sourceName)
        assertEquals(UprightBox3dSiblingKind.FLAT, flat.kind)
        assertEquals(UprightBox3dSiblingKind.TEMP, pending.kind)
        assertEquals(null, parseUprightBox3dSibling("box_3d_42_abc.png"))
        assertFalse(isFlatBox3dMarker(uprightBox3dName("box_3d_42_abc.png", key)))
    }

    private companion object {
        const val SOURCE_BYTES = 2_048
        const val UPRIGHT_BYTES = 4_096
        const val MODIFIED = 1_700_000_000_000L
    }
}
