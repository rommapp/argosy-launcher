package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XboxSaveHandlerTest {

    private val fal = realFsFal()
    private val handler = XboxSaveHandler(
        mockk<Context>(relaxed = true),
        fal,
        SaveArchiver(mockk<AndroidDataAccessor>(relaxed = true), fal)
    )
    private val config = BundledEmulatorDefinitions.layer().saveConfigs.getValue("hakux")

    @Test
    fun `a save path override never moves hakuX off its native UDATA folder`() {
        val resolved = handler.resolveBasePath(
            config,
            "/storage/emulated/0/Android/data/com.rfandango.haku_x/files/x1box"
        )

        assertEquals(UDATA, resolved)
        assertEquals(UDATA, handler.resolveBasePath(config, null))
    }

    @Test
    fun `a package template expands to the selected fork`() {
        val custom = SavePathConfig(
            emulatorId = "custom-xbox-fork",
            defaultPaths = listOf("/data/data/{package}/files/native/hdd/Partition1/UDATA"),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true,
            requiresRoot = true
        )

        assertEquals(
            "/data/data/com.example.fork/files/native/hdd/Partition1/UDATA",
            handler.udataPath(custom, "com.example.fork")
        )
        assertNull(handler.resolveBasePath(custom, "/storage/emulated/0/somewhere"))
    }

    private companion object {
        const val UDATA = "/data/data/com.rfandango.haku_x/files/native/hdd/Partition1/UDATA"
    }
}
