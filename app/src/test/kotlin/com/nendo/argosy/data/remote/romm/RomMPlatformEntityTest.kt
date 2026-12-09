package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.entity.PlatformEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomMPlatformEntityTest {

    private val remote = RomMPlatform(id = 7L, slug = "snes", name = "Super Nintendo", fsSlug = "snes", romCount = 12)

    private fun stored(id: Long) = PlatformEntity(
        id = id,
        slug = "snes",
        fsSlug = "snes",
        name = "Super Nintendo",
        shortName = "SNES",
        romExtensions = "",
        sortOrder = 3,
        isVisible = false,
        syncEnabled = false,
        customRomPath = "/roms/snes",
        combineContent = true,
        decompressNsw = false,
        skipFullSync = true,
        logoPath = "/cache/logo.png"
    )

    @Test
    fun `a stored server row keeps the user owned fields`() {
        val entity = remote.toPlatformEntity(logoUrl = null, existing = stored(7L))

        assertEquals(7L, entity.id)
        assertEquals(3, entity.sortOrder)
        assertFalse(entity.isVisible)
        assertFalse(entity.syncEnabled)
        assertEquals("/roms/snes", entity.customRomPath)
        assertTrue(entity.combineContent)
        assertFalse(entity.decompressNsw)
        assertTrue(entity.skipFullSync)
        assertEquals("/cache/logo.png", entity.logoPath)
        assertEquals(12, entity.gameCount)
    }

    @Test
    fun `a local row of the same system lends nothing`() {
        val entity = remote.toPlatformEntity(logoUrl = null, existing = stored(-1001L), defaultSyncEnabled = true)

        assertEquals(7L, entity.id)
        assertTrue(entity.isVisible)
        assertTrue(entity.syncEnabled)
        assertNull(entity.customRomPath)
        assertFalse(entity.combineContent)
        assertTrue(entity.decompressNsw)
        assertFalse(entity.skipFullSync)
        assertNull(entity.logoPath)
    }

    @Test
    fun `a new platform takes the requested sync default`() {
        assertFalse(remote.toPlatformEntity(logoUrl = null, existing = null, defaultSyncEnabled = false).syncEnabled)
    }

    @Test
    fun `a server logo replaces a stored one`() {
        val entity = remote.toPlatformEntity(logoUrl = "http://romm.local/logo.png", existing = stored(7L))

        assertEquals("http://romm.local/logo.png", entity.logoPath)
    }
}
