package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.libretro.LibretroCoreManager
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetroArchSideloadCoresTest {

    private val downloads = "/storage/emulated/0/RetroArch/downloads"
    private val corePath = "/data/user/0/app/files/libretro/cores/gba_ds_libretro_android.so"

    private val coreManager: LibretroCoreManager = mockk(relaxed = true) {
        every { getCorePathForCoreId("gba_ds") } returns corePath
    }
    private val configParser: RetroArchConfigParser = mockk {
        every { coreAssetsDirectory("com.retroarch.aarch64") } returns downloads
    }
    private val fileAccessLayer: FileAccessLayer = mockk(relaxed = true) {
        every { exists(downloads) } returns true
        every { copyFile(any(), any()) } returns true
    }
    private val rootInstaller: RetroArchRootCoreInstaller = mockk {
        every { isAvailable } returns false
    }
    private val cores = RetroArchSideloadCores(
        mockk(relaxed = true), coreManager, configParser, fileAccessLayer, rootInstaller
    )

    @Test
    fun `with root the core goes straight into RetroArch and no notice is raised`() = runTest {
        every { rootInstaller.isAvailable } returns true
        every { rootInstaller.install(corePath, "com.retroarch.aarch64", "gba_ds_libretro_android.so") } returns true

        cores.stageIfSideloaded("com.retroarch.aarch64", "gba_ds")

        verify(exactly = 0) { fileAccessLayer.copyFile(any(), any()) }
        assertNull(cores.notice.value)
    }

    @Test
    fun `a failed root install falls back to the downloads folder and the notice`() = runTest {
        every { rootInstaller.isAvailable } returns true
        every { rootInstaller.install(any(), any(), any()) } returns false

        cores.stageIfSideloaded("com.retroarch.aarch64", "gba_ds")

        verify { fileAccessLayer.copyFile(corePath, "$downloads/gba_ds_libretro_android.so") }
        assertEquals(true, cores.notice.value?.placed)
    }

    @Test
    fun `picking GBA DS for RetroArch copies the built-in core into RetroArch's downloads folder`() = runTest {
        cores.stageIfSideloaded("com.retroarch.aarch64", "gba_ds")

        verify { fileAccessLayer.copyFile(corePath, "$downloads/gba_ds_libretro_android.so") }
        coVerify(exactly = 0) { coreManager.downloadCoreById(any()) }
        assertEquals(SideloadCoreNotice("GBA DS", downloads, placed = true, "com.retroarch.aarch64"), cores.notice.value)
    }

    @Test
    fun `a core RetroArch downloads itself raises no notice and copies nothing`() = runTest {
        cores.stageIfSideloaded("com.retroarch.aarch64", "mgba")

        verify(exactly = 0) { fileAccessLayer.copyFile(any(), any()) }
        assertNull(cores.notice.value)
    }

    @Test
    fun `a failed copy still tells the player where the core belongs`() = runTest {
        every { fileAccessLayer.copyFile(any(), any()) } returns false

        cores.stageIfSideloaded("com.retroarch.aarch64", "gba_ds")

        assertEquals(false, cores.notice.value?.placed)
        assertEquals(downloads, cores.notice.value?.folder)
    }

    @Test
    fun `dismissing clears the notice`() = runTest {
        cores.stageIfSideloaded("com.retroarch.aarch64", "gba_ds")
        cores.dismiss()

        assertNull(cores.notice.value)
    }
}
