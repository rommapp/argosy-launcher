package com.nendo.argosy.ui.common

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PlatformEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformSourceUiTest {

    private fun platform(id: Long, slug: String) =
        PlatformEntity(id = id, slug = slug, name = slug, shortName = slug, romExtensions = "")

    @Test
    fun `only rows sharing a slug carry a source label`() {
        val labels = listOf(platform(7, "snes"), platform(-1001, "snes"), platform(-1002, "gba"), platform(9, "nes"))
            .sourceLabelsWhereShared()

        assertEquals(
            mapOf(
                7L to R.string.settings_emulators_platform_source_server,
                -1001L to R.string.settings_emulators_platform_source_device
            ),
            labels
        )
    }
}
