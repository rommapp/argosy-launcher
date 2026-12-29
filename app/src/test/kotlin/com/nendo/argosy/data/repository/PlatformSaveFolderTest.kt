package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.emulator.savepath.EmulatorConfigSaveFolders
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.entity.EmulatorSaveConfigEntity
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val DS = "/sd/saves/nds"
private const val DSI = "/sd/saves/dsi"
private const val OLD = "/sd/saves/old"
private const val EMULATOR = "melonds"

class PlatformSaveFolderTest {

    private class InMemoryDao : EmulatorSaveConfigDao {
        val rows = mutableListOf<EmulatorSaveConfigEntity>()
        private var nextId = 1L

        override suspend fun getByEmulator(emulatorId: String) =
            rows.firstOrNull { it.emulatorId == emulatorId && it.platformSlug.isEmpty() }

        override suspend fun getPlatformRows(emulatorId: String) =
            rows.filter { it.emulatorId == emulatorId && it.platformSlug.isNotEmpty() }

        override suspend fun getAll() = rows.toList()

        override fun observeAll(): Flow<List<EmulatorSaveConfigEntity>> = flowOf(rows.toList())

        override suspend fun getUserOverrides() = rows.filter { it.isUserOverride }

        override suspend fun upsert(entity: EmulatorSaveConfigEntity) {
            rows.removeAll { it.emulatorId == entity.emulatorId && it.platformSlug == entity.platformSlug }
            rows += if (entity.id == 0L) entity.copy(id = nextId++) else entity
        }

        override suspend fun delete(emulatorId: String) = deletePlatformRow(emulatorId, "")

        override suspend fun deletePlatformRow(emulatorId: String, platformSlug: String) {
            rows.removeAll { it.emulatorId == emulatorId && it.platformSlug == platformSlug }
        }

        override suspend fun clearAutoDetected() {
            rows.removeAll { it.isAutoDetected }
        }
    }

    private val dao = InMemoryDao()
    private val configFolders = mockk<EmulatorConfigSaveFolders> {
        coEvery { saveRootFor(any(), any()) } returns null
    }
    private val repo = EmulatorSaveConfigRepository(dao, configFolders)

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private suspend fun folder(platformSlug: String, emulatorId: String = EMULATOR) =
        repo.resolveEffectiveSavePath(emulatorId, platformSlug, null)

    private suspend fun choiceFromAnOlderVersion(path: String) = dao.upsert(
        EmulatorSaveConfigEntity(
            emulatorId = EMULATOR, savePathPattern = path, isAutoDetected = false, isUserOverride = true
        )
    )

    @Test
    fun `two platforms on one emulator keep a folder each, whichever is set first`() = runTest {
        repo.setSavePath(EMULATOR, "nds", DS)
        repo.setSavePath(EMULATOR, "dsi", DSI)

        assertEquals(DS, folder("nds"))
        assertEquals(DSI, folder("dsi"))

        repo.setSavePath(EMULATOR, "nds", OLD)

        assertEquals(OLD, folder("nds"))
        assertEquals(DSI, folder("dsi"))
    }

    @Test
    fun `a platform with no folder of its own follows the first one chosen`() = runTest {
        repo.setSavePath(EMULATOR, "nds", DS)

        assertEquals(DS, folder("dsi"))
        assertTrue(repo.hasUserSavePath(EMULATOR, "dsi"))
    }

    @Test
    fun `a folder chosen before platforms were separate covers both until one is changed`() = runTest {
        choiceFromAnOlderVersion(OLD)
        assertEquals(OLD, folder("nds"))
        assertEquals(OLD, folder("dsi"))

        repo.setSavePath(EMULATOR, "dsi", DSI)

        assertEquals(OLD, folder("nds"))
        assertEquals(DSI, folder("dsi"))
    }

    @Test
    fun `resetting one platform leaves the other's folder alone`() = runTest {
        repo.setSavePath(EMULATOR, "nds", DS)
        repo.setSavePath(EMULATOR, "dsi", DSI)

        repo.resetSavePath(EMULATOR, "dsi")

        assertNull(folder("dsi"))
        assertFalse(repo.hasUserSavePath(EMULATOR, "dsi"))
        assertEquals(DS, folder("nds"))
    }

    @Test
    fun `resetting the only chosen platform leaves nothing behind`() = runTest {
        repo.setSavePath(EMULATOR, "nds", DS)

        repo.resetSavePath(EMULATOR, "nds")

        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `a reset platform can settle on a default while the older shared folder stays`() = runTest {
        choiceFromAnOlderVersion(OLD)
        repo.setSavePath(EMULATOR, "dsi", DSI)
        repo.resetSavePath(EMULATOR, "dsi")

        repo.setEvaluatedSavePath(EMULATOR, "dsi", DS)

        assertEquals(DS, folder("dsi"))
        assertFalse(repo.hasUserSavePath(EMULATOR, "dsi"))
        assertEquals(OLD, folder("nds"))
    }

    @Test
    fun `saving beside the ROM is per platform and keeps the folder that was in use`() = runTest {
        repo.setSavePath(EMULATOR, "nds", DS)

        repo.setSavesBesideRom(EMULATOR, "dsi", true)
        assertTrue(repo.userSavesBesideRom(EMULATOR, "dsi"))
        assertFalse(repo.userSavesBesideRom(EMULATOR, "nds"))

        repo.setSavesBesideRom(EMULATOR, "dsi", false)
        assertEquals(DS, folder("dsi"))
    }

    @Test
    fun `other names for a platform reach the same folder`() = runTest {
        repo.setSavePath(EMULATOR, "nds", DS)
        repo.setSavePath(EMULATOR, "nintendo-dsi", DSI)

        assertEquals(DSI, folder("dsi"))
    }

    @Test
    fun `retroarch keeps one folder for every platform`() = runTest {
        repo.setSavePath("retroarch", "nds", DS)
        repo.setSavePath("retroarch", "snes", OLD)

        assertEquals(OLD, dao.getByEmulator("retroarch")?.savePathPattern)
        assertEquals(1, dao.rows.size)
    }
}
