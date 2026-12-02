package com.nendo.argosy.data.download

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StagingVolumesTest {
    private val internalAppDir = File("/storage/emulated/0/Android/data/com.nendo.argosy/files")
    private val sdAppDir = File("/storage/75D7-DC5F/Android/data/com.nendo.argosy/files")
    private val volumes = mapOf(
        "/storage/emulated/0" to internalAppDir,
        "/storage/75D7-DC5F" to sdAppDir
    )

    @Test fun `volume root is the path before the app data segment`() {
        assertEquals("/storage/75D7-DC5F", StagingVolumes.volumeRootOf(sdAppDir.absolutePath))
        assertEquals("/storage/emulated/0", StagingVolumes.volumeRootOf(internalAppDir.absolutePath))
    }

    @Test fun `a path outside any app data folder has no volume root`() {
        assertNull(StagingVolumes.volumeRootOf("/data/user/0/com.nendo.argosy/files"))
    }

    @Test fun `an sd card destination stages in the sd card app folder`() {
        assertEquals(sdAppDir, StagingVolumes.appDirFor("/storage/75D7-DC5F/ROMs/snes", volumes))
    }

    @Test fun `an internal shared storage destination stages in the primary app folder`() {
        assertEquals(internalAppDir, StagingVolumes.appDirFor("/storage/emulated/0/ROMs/psx", volumes))
    }

    @Test fun `a destination at the volume root stages on that volume`() {
        assertEquals(sdAppDir, StagingVolumes.appDirFor("/storage/75D7-DC5F", volumes))
    }

    @Test fun `a volume whose name extends another does not claim its paths`() {
        assertNull(StagingVolumes.appDirFor("/storage/75D7-DC5F-other/ROMs", volumes))
    }

    @Test fun `the most specific mount wins when volumes nest`() {
        val nestedAppDir = File("/mnt/media_rw/usb/Android/data/com.nendo.argosy/files")
        val nested = mapOf("/mnt" to File("/mnt/app"), "/mnt/media_rw/usb" to nestedAppDir)
        assertEquals(nestedAppDir, StagingVolumes.appDirFor("/mnt/media_rw/usb/ROMs", nested))
    }

    @Test fun `a destination on no known volume has no app folder`() {
        assertNull(StagingVolumes.appDirFor("/mnt/usb_otg/ROMs", volumes))
    }
}
