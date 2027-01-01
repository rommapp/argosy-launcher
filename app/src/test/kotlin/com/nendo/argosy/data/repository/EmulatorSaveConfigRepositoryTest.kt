package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.entity.EmulatorSaveConfigEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val SHARED = "/storage/emulated/0/PSP/SAVEDATA"
private const val CHOSEN = "/sd/psp-saves"
private const val DAISY_SAVES = "/storage/emulated/0/Android/data/com.pokedaisy.app/files/saves"
private const val DAISY_3DS = "/storage/emulated/0/Android/data/com.pokedaisy.app/files/n3ds/sdmc/Nintendo 3DS"

/**
 * The evaluated default lives in the same row as the user's choice, told apart by the two flags.
 * These pin down that the flags never blur: a user choice is never overwritten by evaluation,
 * and clearing one kind of value never throws away the other.
 */
class EmulatorSaveConfigRepositoryTest {

    private val dao: EmulatorSaveConfigDao = mockk(relaxed = true)
    private val configFolders = io.mockk.mockk<com.nendo.argosy.data.emulator.savepath.EmulatorConfigSaveFolders> {
        io.mockk.coEvery { saveRootFor(any(), any()) } returns null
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

    private fun evaluatedRow(path: String = SHARED) = EmulatorSaveConfigEntity(
        emulatorId = "ppsspp", savePathPattern = path, isAutoDetected = true, isUserOverride = false
    )

    private fun userRow(path: String = CHOSEN) = EmulatorSaveConfigEntity(
        emulatorId = "ppsspp", savePathPattern = path, isAutoDetected = false, isUserOverride = true
    )

    private fun upserted(): EmulatorSaveConfigEntity {
        val captured = slot<EmulatorSaveConfigEntity>()
        coVerify { dao.upsert(capture(captured)) }
        return captured.captured
    }

    @Test
    fun `an evaluated row answers only when it is not a user choice`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow()
        assertEquals(SHARED, repo.resolveEvaluatedSavePath("ppsspp", "psp", null))

        coEvery { dao.getByEmulator("ppsspp") } returns userRow()
        assertNull(repo.resolveEvaluatedSavePath("ppsspp", "psp", null))

        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow(path = "")
        assertNull(repo.resolveEvaluatedSavePath("ppsspp", "psp", null))
    }

    @Test
    fun `the effective path is the user choice first and the evaluated folder second`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns userRow()
        assertEquals(CHOSEN, repo.resolveEffectiveSavePath("ppsspp", "psp", null))

        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow()
        assertEquals(SHARED, repo.resolveEffectiveSavePath("ppsspp", "psp", null))

        coEvery { dao.getByEmulator("ppsspp") } returns null
        coEvery { dao.getAll() } returns emptyList()
        assertNull(repo.resolveEffectiveSavePath("ppsspp", "psp", null))
    }

    @Test
    fun `evaluation never overwrites a user choice`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns userRow()

        repo.setEvaluatedSavePath("ppsspp", "psp", SHARED)

        coVerify(exactly = 0) { dao.upsert(any()) }
    }

    @Test
    fun `evaluation writes an auto-detected row that keeps the other columns`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns EmulatorSaveConfigEntity(
            emulatorId = "ppsspp", savePathPattern = "", isAutoDetected = true,
            statePathPattern = "/sd/states", isUserStateOverride = true, selectedMemcardPath = "/sd/card"
        )

        repo.setEvaluatedSavePath("ppsspp", "psp", SHARED)

        val row = upserted()
        assertEquals(SHARED, row.savePathPattern)
        assertTrue(row.isAutoDetected)
        assertFalse(row.isUserOverride)
        assertEquals("/sd/states", row.statePathPattern)
        assertTrue(row.isUserStateOverride)
        assertEquals("/sd/card", row.selectedMemcardPath)
    }

    @Test
    fun `a user choice with no platform replaces the evaluated folder in place`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow()

        repo.setSavePath("ppsspp", null, CHOSEN)

        val row = upserted()
        assertEquals(CHOSEN, row.savePathPattern)
        assertTrue(row.isUserOverride)
        assertFalse(row.isAutoDetected)
    }

    @Test
    fun `reset clears the evaluated folder and deletes the row when nothing else is in it`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow()

        repo.resetSavePath("ppsspp", "psp")

        coVerify { dao.delete("ppsspp") }
    }

    @Test
    fun `clearing the user choice clears the row that supplied it and nothing when there is none`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns userRow()
        repo.resetUserSavePath("ppsspp", "psp")
        coVerify { dao.delete("ppsspp") }

        coEvery { dao.getByEmulator("eden") } returns null
        coEvery { dao.getAll() } returns emptyList()
        repo.resetUserSavePath("eden", "switch")
        coVerify(exactly = 0) { dao.delete("eden") }
    }

    @Test
    fun `reset keeps a state override alongside a cleared save folder`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow().copy(
            statePathPattern = "/sd/states", isUserStateOverride = true
        )

        repo.resetSavePath("ppsspp", "psp")

        val row = upserted()
        assertEquals("", row.savePathPattern)
        assertFalse(row.isUserOverride)
        assertEquals("/sd/states", row.statePathPattern)
    }

    @Test
    fun `clearing the state override keeps the evaluated folder`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow().copy(
            statePathPattern = "/sd/states", isUserStateOverride = true
        )

        repo.resetStatePath("ppsspp")

        coVerify(exactly = 0) { dao.delete(any()) }
        val row = upserted()
        assertEquals(SHARED, row.savePathPattern)
        assertNull(row.statePathPattern)
    }

    @Test
    fun `clearing the memory card keeps the evaluated folder`() = runTest {
        coEvery { dao.getByEmulator("ppsspp") } returns evaluatedRow().copy(selectedMemcardPath = "/sd/card")

        repo.clearMemcardPath("ppsspp")

        coVerify(exactly = 0) { dao.delete(any()) }
        val row = upserted()
        assertEquals(SHARED, row.savePathPattern)
        assertNull(row.selectedMemcardPath)
    }

    private fun daisyRow(platformSlug: String, path: String, isUserOverride: Boolean) = EmulatorSaveConfigEntity(
        emulatorId = "pokedaisy", platformSlug = platformSlug, savePathPattern = path,
        isAutoDetected = !isUserOverride, isUserOverride = isUserOverride
    )

    @Test
    fun `a folder chosen for one platform is followed only by platforms saved in the same place`() = runTest {
        coEvery { dao.getByEmulator("pokedaisy") } returns null
        coEvery { dao.getPlatformRows("pokedaisy") } returns listOf(daisyRow("gba", DAISY_SAVES, isUserOverride = true))

        assertEquals(DAISY_SAVES, repo.resolveUserSavePath("pokedaisy", "gbc", null))
        assertNull(repo.resolveUserSavePath("pokedaisy", "3ds", null))
        assertFalse(repo.hasUserSavePath("pokedaisy", "3ds"))

        coEvery { dao.getPlatformRows("pokedaisy") } returns listOf(daisyRow("3ds", DAISY_3DS, isUserOverride = true))
        assertEquals(DAISY_3DS, repo.resolveUserSavePath("pokedaisy", "3ds", null))
        assertNull(repo.resolveUserSavePath("pokedaisy", "gb", null))
    }

    @Test
    fun `a shared row holding one platform's own folder answers for no other`() = runTest {
        coEvery { dao.getPlatformRows("pokedaisy") } returns emptyList()
        coEvery { dao.getByEmulator("pokedaisy") } returns daisyRow("", DAISY_3DS, isUserOverride = false)

        assertEquals(DAISY_3DS, repo.resolveEvaluatedSavePath("pokedaisy", "3ds", null))
        assertNull(repo.resolveEvaluatedSavePath("pokedaisy", "gba", null))

        coEvery { dao.getByEmulator("pokedaisy") } returns daisyRow("", DAISY_3DS, isUserOverride = true)
        assertEquals(DAISY_3DS, repo.resolveUserSavePath("pokedaisy", "3ds", null))
        assertNull(repo.resolveUserSavePath("pokedaisy", "gba", null))

        coEvery { dao.getByEmulator("pokedaisy") } returns daisyRow("", "/sd/my-saves", isUserOverride = true)
        assertEquals("/sd/my-saves", repo.resolveUserSavePath("pokedaisy", "gba", null))
    }

    @Test
    fun `a platform with a folder of its own is evaluated apart from the others`() = runTest {
        coEvery { dao.getPlatformRows("pokedaisy") } returns emptyList()
        coEvery { dao.getByEmulator("pokedaisy") } returns null

        repo.setEvaluatedSavePath("pokedaisy", "3ds", DAISY_3DS)

        assertEquals("3ds", upserted().platformSlug)
    }

    @Test
    fun `a family base never borrows an unrelated emulator's folder`() = runTest {
        coEvery { dao.getByEmulator("eden") } returns null
        coEvery { dao.getAll() } returns listOf(
            EmulatorSaveConfigEntity(
                emulatorId = "citron",
                savePathPattern = "/sd/citron-saves",
                isAutoDetected = false,
                isUserOverride = true
            )
        )

        assertNull(repo.resolveUserSavePath("eden", "switch", null))
    }

    private fun edenRow(path: String, userChoice: Boolean) = EmulatorSaveConfigEntity(
        emulatorId = "eden", savePathPattern = path, isAutoDetected = !userChoice, isUserOverride = userChoice
    )

    @Test
    fun `a folder chosen while on Eden stable is read in Eden nightly's own folder`() = runTest {
        coEvery { dao.getByEmulator("eden") } returns edenRow(EDEN_STABLE_SAVES, userChoice = true)

        assertEquals(EDEN_NIGHTLY_SAVES, repo.resolveUserSavePath("eden", "switch", EDEN_NIGHTLY))
        assertEquals(EDEN_NIGHTLY_SAVES, repo.resolveEffectiveSavePath("eden", "switch", EDEN_NIGHTLY))
        assertEquals(EDEN_STABLE_SAVES, repo.resolveEffectiveSavePath("eden", "switch", EDEN_STABLE))
    }

    @Test
    fun `an evaluated Eden folder follows the build switched to, in both directions`() = runTest {
        coEvery { dao.getByEmulator("eden") } returns edenRow(EDEN_NIGHTLY_SAVES, userChoice = false)

        assertEquals(EDEN_STABLE_SAVES, repo.resolveEvaluatedSavePath("eden", "switch", EDEN_STABLE))
        assertEquals(EDEN_STABLE_SAVES, repo.resolveEffectiveSavePath("eden", "switch", EDEN_STABLE))
        assertEquals(EDEN_NIGHTLY_SAVES, repo.resolveEffectiveSavePath("eden", "switch", EDEN_NIGHTLY))
    }

    @Test
    fun `a memory card picked for NetherSX2 is the one read for AetherSX2, which is the same app`() = runTest {
        coEvery { dao.getByEmulator(any()) } returns null
        coEvery { dao.getByEmulator("nethersx2") } returns EmulatorSaveConfigEntity(
            emulatorId = "nethersx2", savePathPattern = "", isAutoDetected = true, selectedMemcardPath = "/cards/MemC.ps2"
        )

        assertEquals("/cards/MemC.ps2", repo.selectedMemcardPath("aethersx2"))
        assertEquals("/cards/MemC.ps2", repo.selectedMemcardPath("nethersx2"))
        assertNull(repo.selectedMemcardPath("armsx2_refresh"))
    }

    @Test
    fun `picking another card under the app's other id leaves no older pick behind`() = runTest {
        coEvery { dao.getByEmulator(any()) } returns null
        coEvery { dao.getByEmulator("nethersx2") } returns EmulatorSaveConfigEntity(
            emulatorId = "nethersx2", savePathPattern = "", isAutoDetected = true, selectedMemcardPath = "/cards/MemC.ps2"
        )

        repo.setMemcardPath("aethersx2", "/cards/Mcd001.ps2")

        coVerify(exactly = 1) { dao.delete("nethersx2") }
        assertEquals("/cards/Mcd001.ps2", upserted().selectedMemcardPath)
    }

    private companion object {
        const val EDEN_STABLE = "dev.eden.eden_emulator"
        const val EDEN_NIGHTLY = "dev.eden.eden_emulator.nightly"
        const val EDEN_STABLE_SAVES = "/storage/emulated/0/Android/data/$EDEN_STABLE/files/nand/user/save"
        const val EDEN_NIGHTLY_SAVES = "/storage/emulated/0/Android/data/$EDEN_NIGHTLY/files/nand/user/save"
    }
}
