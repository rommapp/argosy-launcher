package com.nendo.argosy.data.download.transfer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PartFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `a part holding bytes is deleted instead of truncated`() {
        val part = folder.newFile("game.bin.tmp").apply { writeBytes(ByteArray(4096) { 1 }) }

        PartFiles.startOver(part)

        assertFalse(part.exists())
    }

    @Test fun `an empty part is left in place`() {
        val part = folder.newFile("game.bin.tmp")

        PartFiles.startOver(part)

        assertTrue(part.isFile)
        assertEquals(0L, part.length())
    }

    @Test fun `a missing part stays missing`() {
        val part = File(folder.root, "game.bin.tmp")

        PartFiles.startOver(part)

        assertFalse(part.exists())
    }
}
