package com.nendo.argosy.data.sync.platform

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import org.junit.Assert.assertEquals
import org.junit.Test

class SigilPlatformSlugTest {

    @Test
    fun `every spelling of Switch 2 reaches Sigil as switch2`() {
        listOf("switch-2", "switch_2", "switch2", "nintendo-switch-2").forEach {
            assertEquals(it, "switch2", SigilSaveHandler.sigilPlatformSlug(it))
        }
    }

    @Test
    fun `other slugs reach Sigil exactly as stored`() {
        listOf("ngc", "switch", "gba", "psx", "nintendo-switch").forEach {
            assertEquals(it, it, SigilSaveHandler.sigilPlatformSlug(it))
        }
    }

    private fun game(slug: String, titleId: String?, saveId: String?) = GameEntity(
        id = 1L,
        platformId = 1L,
        platformSlug = slug,
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = 100L,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        titleId = titleId,
        saveId = saveId
    )

    @Test
    fun `a Switch game with no save id is identified by its application id`() {
        assertEquals("0100A3501946E000", SigilSaveHandler.saveIdOf(game("switch", "0100A3501946E000", null)))
        assertEquals("0100A3501946E000", SigilSaveHandler.saveIdOf(game("switch", "0100A3501946E800", "")))
    }

    @Test
    fun `a stored save id is used as it is`() {
        assertEquals("stored", SigilSaveHandler.saveIdOf(game("switch", "0100A3501946E000", "stored")))
    }

    @Test
    fun `a game with no usable id has an empty save id`() {
        assertEquals("", SigilSaveHandler.saveIdOf(game("switch", null, null)))
        assertEquals("", SigilSaveHandler.saveIdOf(game("ps2", "SLUS-21050", null)))
    }
}
