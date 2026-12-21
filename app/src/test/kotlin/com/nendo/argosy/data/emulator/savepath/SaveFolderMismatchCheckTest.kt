package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SaveFolderMismatchCheckTest {

    private val platformSlug = "3ds"
    private val emulatorId = "azahar"
    private val emulatorPackage = "io.github.azahar"
    private val configId = "azahar"
    private val chosen = "/storage/emulated/0/Documents/azaharrf/sdmc/Nintendo 3DS"
    private val reported = "/storage/emulated/0/Azahar/sdmc/Nintendo 3DS"

    private val authority: SavePathAuthority = mockk {
        every { configIdFor(SavePathRequest(platformSlug, emulatorId, emulatorPackage)) } returns configId
    }
    private val repository: EmulatorSaveConfigRepository = mockk(relaxed = true)
    private val kept = FakeKeptSaveFolders()
    private val check = SaveFolderMismatchCheck(authority, repository, kept)

    private class FakeKeptSaveFolders : KeptSaveFolders {
        val folders = mutableMapOf<String, String>()
        override fun keptOver(configId: String): String? = folders[configId]
        override fun keep(configId: String, reportedFolder: String) {
            folders[configId] = reportedFolder
        }
    }

    private fun folders(chosenFolder: String?, reportedFolder: String?) {
        coEvery { repository.resolveUserSavePath(configId, platformSlug, emulatorPackage) } returns chosenFolder
        coEvery { repository.resolveConfigSavePath(configId, emulatorPackage) } returns reportedFolder
    }

    private suspend fun find() = check.find(platformSlug, emulatorId, emulatorPackage)

    private fun mismatch(reportedFolder: String = reported) =
        SaveFolderMismatch(configId, platformSlug, chosen, reportedFolder)

    @Test
    fun `different folders are a mismatch`() = runTest {
        folders(chosen, reported)

        assertEquals(mismatch(), find())
    }

    @Test
    fun `the same folder is no mismatch`() = runTest {
        folders(chosen, chosen)

        assertNull(find())
    }

    @Test
    fun `folders differing only in case are no mismatch`() = runTest {
        folders(chosen, chosen.uppercase())

        assertNull(find())
    }

    @Test
    fun `the sdcard alias of shared storage is no mismatch`() = runTest {
        folders(chosen.replace("/storage/emulated/0", "/sdcard"), chosen)

        assertNull(find())
    }

    @Test
    fun `a folder whose name only starts like sdcard is still a mismatch`() = runTest {
        folders("/sdcardx/Azahar/sdmc/Nintendo 3DS", "/storage/emulated/0/x/Azahar/sdmc/Nintendo 3DS")

        assertEquals(
            SaveFolderMismatch(configId, platformSlug, "/sdcardx/Azahar/sdmc/Nintendo 3DS", "/storage/emulated/0/x/Azahar/sdmc/Nintendo 3DS"),
            find()
        )
    }

    @Test
    fun `folders differing only by a trailing slash are no mismatch`() = runTest {
        folders("$chosen/", chosen)

        assertNull(find())
    }

    @Test
    fun `no chosen folder is no mismatch`() = runTest {
        folders(null, reported)

        assertNull(find())
    }

    @Test
    fun `no reported folder is no mismatch`() = runTest {
        folders(chosen, null)

        assertNull(find())
    }

    @Test
    fun `no config id is no mismatch`() = runTest {
        every { authority.configIdFor(any()) } returns null
        folders(chosen, reported)

        assertNull(find())
    }

    @Test
    fun `keeping the chosen folder silences that reported folder`() = runTest {
        folders(chosen, reported)
        check.keepChosen(mismatch())

        assertNull(find())
    }

    @Test
    fun `a newly reported folder asks again after keeping the chosen one`() = runTest {
        folders(chosen, reported)
        check.keepChosen(mismatch())
        val moved = "/storage/emulated/0/Azahar2/sdmc/Nintendo 3DS"
        folders(chosen, moved)

        assertEquals(mismatch(moved), find())
    }

    @Test
    fun `using the reported folder clears the chosen one`() = runTest {
        check.useReported(mismatch())

        coVerify { repository.resetUserSavePath(configId, platformSlug) }
    }
}
