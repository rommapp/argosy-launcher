package com.nendo.argosy.data.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class AtomicFilesTest {

    @get:Rule
    val dir = TemporaryFolder()

    @Test
    fun `a write replaces the file and leaves nothing beside it`() {
        val card = dir.newFile("vmu.bin").apply { writeBytes(byteArrayOf(1, 1, 1)) }

        assertTrue(AtomicFiles.write(card, byteArrayOf(2, 2)))

        assertArrayEquals(byteArrayOf(2, 2), card.readBytes())
        assertEquals(listOf("vmu.bin"), dir.root.list()!!.toList())
    }

    @Test
    fun `a copy that fails partway keeps every byte the file held`() {
        val card = dir.newFile("shared.mcd").apply { writeBytes(ByteArray(64) { 7 }) }
        val failing = object : InputStream() {
            private var served = 0
            override fun read(): Int {
                if (served++ > 10) throw IOException("power cut")
                return 9
            }
        }

        val outcome = runCatching { AtomicFiles.copy(failing, card) }

        assertTrue(outcome.isFailure)
        assertArrayEquals(ByteArray(64) { 7 }, card.readBytes())
        assertFalse(AtomicFiles.tempOf(card).exists())
    }

    @Test
    fun `a temporary file left by an interrupted write is replaced, never kept`() {
        val card = dir.newFile("save.srm").apply { writeBytes(byteArrayOf(1)) }
        AtomicFiles.tempOf(card).writeBytes(byteArrayOf(6, 6, 6, 6))

        assertTrue(AtomicFiles.write(card, byteArrayOf(3)))

        assertArrayEquals(byteArrayOf(3), card.readBytes())
        assertFalse(AtomicFiles.tempOf(card).exists())
    }
}
