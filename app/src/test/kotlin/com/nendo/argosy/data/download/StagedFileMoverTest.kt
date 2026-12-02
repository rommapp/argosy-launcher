package com.nendo.argosy.data.download

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StagedFileMoverTest {
    @get:Rule val folder = TemporaryFolder()
    private val bytes = ByteArray(300_000) { ((it * 13 + 5) % 251).toByte() }

    @Test fun `a shorter partial is appended from its own length`() {
        assertEquals(PartialPlan.Append(100), planPartial(existingBytes = 100, expectedBytes = 500))
    }

    @Test fun `an equal partial is verified before it is trusted`() {
        assertEquals(PartialPlan.VerifyComplete, planPartial(existingBytes = 500, expectedBytes = 500))
    }

    @Test fun `a longer partial is recreated`() {
        assertEquals(PartialPlan.Recreate, planPartial(existingBytes = 501, expectedBytes = 500))
    }

    @Test fun `a missing or empty partial is recreated`() {
        assertEquals(PartialPlan.Recreate, planPartial(existingBytes = 0, expectedBytes = 500))
    }

    @Test fun `an empty source with an empty partial is recreated`() {
        assertEquals(PartialPlan.Recreate, planPartial(existingBytes = 0, expectedBytes = 0))
    }

    @Test fun `an empty source with a non-empty partial is recreated`() {
        assertEquals(PartialPlan.Recreate, planPartial(existingBytes = 10, expectedBytes = 0))
    }

    @Test fun `copy resumes a correct prefix without rewriting it`() = runBlocking {
        val source = folder.newFile("source.bin").apply { writeBytes(bytes) }
        val partial = File(folder.root, "target.bin.partial").apply { writeBytes(bytes.copyOf(120_000)) }
        val reported = mutableListOf<Long>()

        val written = StagedFileMover().copyToPartial(source, partial) { reported += it }

        assertEquals(bytes.size.toLong(), written)
        assertArrayEquals(bytes, partial.readBytes())
        assertTrue(reported.first() > 120_000L)
    }

    @Test fun `copy replaces a partial longer than its source`() = runBlocking {
        val source = folder.newFile("source.bin").apply { writeBytes(bytes) }
        val partial = File(folder.root, "target.bin.partial").apply { writeBytes(bytes + bytes) }

        val written = StagedFileMover().copyToPartial(source, partial) {}

        assertEquals(bytes.size.toLong(), written)
        assertArrayEquals(bytes, partial.readBytes())
    }

    @Test fun `copy replaces a full length partial whose content differs`() = runBlocking {
        val source = folder.newFile("source.bin").apply { writeBytes(bytes) }
        val partial = File(folder.root, "target.bin.partial").apply { writeBytes(ByteArray(bytes.size)) }

        StagedFileMover().copyToPartial(source, partial) {}

        assertArrayEquals(bytes, partial.readBytes())
    }

    @Test fun `copy keeps a full length partial that matches`() = runBlocking {
        val source = folder.newFile("source.bin").apply { writeBytes(bytes) }
        val partial = File(folder.root, "target.bin.partial").apply { writeBytes(bytes) }
        val modified = partial.lastModified() - 60_000
        partial.setLastModified(modified)
        val reported = mutableListOf<Long>()

        val written = StagedFileMover().copyToPartial(source, partial) { reported += it }

        assertEquals(bytes.size.toLong(), written)
        assertEquals(listOf(bytes.size.toLong()), reported)
        assertEquals(modified, partial.lastModified())
    }

    @Test fun `promote falls back to a copy when the rename is refused`() {
        val partial = File(folder.root, "target.bin.partial").apply { writeBytes(bytes) }
        val target = File(folder.root, "target.bin")

        assertTrue(StagedFileMover(renameFile = { _, _ -> false }).promote(partial, target))

        assertArrayEquals(bytes, target.readBytes())
        assertFalse(partial.exists())
    }
}
