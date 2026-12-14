package com.nendo.argosy.data.sync.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class SigilPushNameTest {

    private fun unit(artifact: String, shape: String) = SigilCollect.Found(
        bytes = null,
        size = 1L,
        artifact = artifact,
        contentHash = "c",
        identityHash = "i",
        shape = shape
    )

    @Test
    fun `a single-file game boy family unit is pushed under the neutral name`() {
        listOf("gb", "gbc", "gba", "gameboy", "game_boy_color").forEach { slug ->
            assertEquals(slug, "save.sram", SigilSaveHandler.pushName(slug, unit("Pokemon Red.srm", SigilCollect.SHAPE_SINGLE)))
        }
    }

    @Test
    fun `a zipped game boy unit keeps its artifact name`() {
        assertEquals(
            "Pokemon Gold.zip",
            SigilSaveHandler.pushName("gbc", unit("Pokemon Gold.zip", SigilCollect.SHAPE_MULTI))
        )
    }

    @Test
    fun `other platforms keep their artifact name`() {
        assertEquals("Mario 64.zip", SigilSaveHandler.pushName("n64", unit("Mario 64.zip", SigilCollect.SHAPE_MULTI)))
        assertEquals("BLUS30001.zip", SigilSaveHandler.pushName("ps3", unit("BLUS30001.zip", SigilCollect.SHAPE_SINGLE)))
    }
}
