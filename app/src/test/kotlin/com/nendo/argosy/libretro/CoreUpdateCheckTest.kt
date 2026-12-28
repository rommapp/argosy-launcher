package com.nendo.argosy.libretro

import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.data.local.entity.CoreVersionEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoreUpdateCheckTest {

    private val cores = mockk<LibretroCoreManager>()
    private val versions = mockk<CoreVersionDao>(relaxUnitFun = true)
    private val gpsp = requireNotNull(LibretroCoreRegistry.getCoreById("gpsp"))

    private fun check(latest: String?, blocked: String? = null): Boolean? = runBlocking {
        coEvery { cores.latestVersion(gpsp) } returns latest
        coEvery { versions.getByCoreId("gpsp") } returns CoreVersionEntity("gpsp", installedVersion = "monday", blockedVersion = blocked)
        CoreUpdateCheck(cores, versions).hasUpdate(gpsp)
    }

    @Test
    fun `a newer build is an update, and that is remembered`() {
        assertEquals(true, check(latest = "tuesday"))
        coVerify { versions.updateVersionCheck("gpsp", "tuesday", any(), updateAvailable = true) }
    }

    @Test
    fun `the installed build and one the player went back from are no updates`() {
        assertEquals(false, check(latest = "monday"))
        assertEquals(false, check(latest = "tuesday", blocked = "tuesday"))
        coVerify(exactly = 0) { versions.updateVersionCheck(any(), any(), any(), updateAvailable = true) }
    }

    @Test
    fun `a source that can't be asked changes nothing`() {
        assertNull(check(latest = null))
        coVerify(exactly = 0) { versions.updateVersionCheck(any(), any(), any(), any()) }
    }
}
