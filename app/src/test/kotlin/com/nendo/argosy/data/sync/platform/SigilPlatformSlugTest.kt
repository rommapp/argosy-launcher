package com.nendo.argosy.data.sync.platform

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
}
