package com.nendo.argosy.libretro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibretroCoreRegistryArcadeTest {

    private fun coreIds(slug: String) = LibretroCoreRegistry.getCoresForPlatform(slug).map { it.coreId }

    @Test
    fun `FBNeo is offered for MAME games`() {
        assertTrue("fbneo" in coreIds("mame"))
    }

    @Test
    fun `MAME games still default to MAME 2003-Plus`() {
        assertEquals("mame2003_plus", LibretroCoreRegistry.getDefaultCoreForPlatform("mame")?.coreId)
    }

    @Test
    fun `arcade, FBNeo and Neo Geo games still default to FBNeo`() {
        listOf("arcade", "fbneo", "neogeo").forEach { slug ->
            assertEquals(slug, "fbneo", LibretroCoreRegistry.getDefaultCoreForPlatform(slug)?.coreId)
        }
    }

    @Test
    fun `a suffixed FBNeo folder defaults to FBNeo`() {
        assertEquals("fbneo", LibretroCoreRegistry.getDefaultCoreForPlatform("fbneo-1003-best")?.coreId)
    }
}
