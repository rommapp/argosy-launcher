package com.nendo.argosy.data.preferences

import com.nendo.argosy.data.local.dao.CoreOptionOverrideDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.local.entity.CoreOptionOverrideEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BuiltinSetupBackupTest {

    private fun platform(id: Long, slug: String) = PlatformEntity(
        id = id, slug = slug, fsSlug = null, name = slug, shortName = slug, romExtensions = "zip"
    )

    private val everything = PlatformLibretroSettingsEntity(
        id = 4, platformId = 3, shader = "crt", shaderChain = "[]", filter = "linear", aspectRatio = "4:3",
        portraitPosition = "top", rotation = 90, overscanCrop = 2, blackFrameInsertion = true, frame = "psx-frame",
        fastForwardEnabled = false, fastForwardSpeed = 4, rewindEnabled = true, skipDuplicateFrames = true,
        lowLatencyAudio = false, audioVolume = 80, audioLatencyMs = 128, analogAsDpad = true, dpadAsAnalog = false,
        rumbleEnabled = true, rewindSpeed = 2, rewindBufferDuration = 30, vsync = false, savePath = "/sd/saves",
        statePath = "/sd/states", autoSaveState = true, autoRestoreState = false, hwCoreSaveStates = true,
        frameOffsetX = 1f, frameOffsetY = 2f, frameZoom = 3f, preferNewerServerSave = true, graphicsApi = "vulkan",
        gpuDriver = "custom:turnip", motionEnabled = true, blurredFill = false
    )

    private fun source(): BuiltinSetupBackup {
        val settings = mockk<PlatformLibretroSettingsDao> { coEvery { getAll() } returns listOf(everything) }
        val options = mockk<CoreOptionOverrideDao> {
            coEvery { getAll() } returns listOf(CoreOptionOverrideEntity("dolphin", "dolphin_efb_scale", "x2"))
        }
        val platforms = mockk<PlatformDao> { coEvery { getAllPlatforms() } returns listOf(platform(3, "psx")) }
        return BuiltinSetupBackup(settings, options, platforms)
    }

    private class Target(existing: PlatformLibretroSettingsEntity?, platform: PlatformEntity?) {
        val saved = mutableListOf<PlatformLibretroSettingsEntity>()
        val options = mutableListOf<CoreOptionOverrideEntity>()
        val backup = BuiltinSetupBackup(
            mockk {
                coEvery { getByPlatformId(any()) } returns existing
                coEvery { upsert(capture(saved)) } returns 1L
            },
            mockk { coEvery { upsert(capture(options)) } returns Unit },
            mockk { coEvery { getBySlugAndFsSlug("psx", null) } returns platform }
        )
    }

    @Test
    fun `every carried setting survives the round trip onto the platform's new id`() = runTest {
        val target = Target(existing = null, platform = platform(30, "psx"))

        val result = target.backup.import(JSONObject(source().export().toString()))

        val expected = everything.copy(
            id = 0, platformId = 30, frame = null, savePath = null, statePath = null, gpuDriver = null,
            frameOffsetX = null, frameOffsetY = null, frameZoom = null
        )
        assertEquals(listOf(expected), target.saved)
        assertEquals(listOf(CoreOptionOverrideEntity("dolphin", "dolphin_efb_scale", "x2")), target.options)
        assertEquals(PlatformSetupImport(applied = 2, skipped = 0), result)
    }

    @Test
    fun `the device keeps its own folders, driver and frame`() = runTest {
        val own = PlatformLibretroSettingsEntity(
            id = 9, platformId = 30, shader = "lcd", frame = "mine", savePath = "/mine", gpuDriver = "system"
        )
        val target = Target(existing = own, platform = platform(30, "psx"))

        target.backup.import(source().export())

        val saved = target.saved.single()
        assertEquals(9L, saved.id)
        assertEquals("crt", saved.shader)
        assertEquals(listOf("mine", "/mine", "system"), listOf(saved.frame, saved.savePath, saved.gpuDriver))
    }

    @Test
    fun `the export never names folders, drivers or frames`() = runTest {
        val text = source().export().toString()

        listOf("/sd/", "turnip", "psx-frame").forEach { assertFalse(it, text.contains(it.replace("/", "\\/"))) }
        assertFalse(text.contains("/sd/"))
    }

    @Test
    fun `a platform this device does not have is skipped`() = runTest {
        val target = Target(existing = null, platform = null)

        val result = target.backup.import(source().export())

        assertEquals(emptyList<PlatformLibretroSettingsEntity>(), target.saved)
        assertEquals(PlatformSetupImport(applied = 1, skipped = 1), result)
    }
}
