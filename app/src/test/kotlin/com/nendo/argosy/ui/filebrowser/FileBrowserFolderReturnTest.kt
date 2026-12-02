package com.nendo.argosy.ui.filebrowser

import com.nendo.argosy.core.storage.StorageVolume
import com.nendo.argosy.core.storage.StorageVolumeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileBrowserFolderReturnTest {

    private val entries = listOf(
        FileEntry(name = "..", path = "/storage/emulated/0", isDirectory = true, isParentLink = true),
        FileEntry(name = "Music", path = "/storage/emulated/0/Games/Music", isDirectory = true),
        FileEntry(name = "roms", path = "/storage/emulated/0/Games/roms", isDirectory = true),
        FileEntry(name = "cover.png", path = "/storage/emulated/0/Games/cover.png", isDirectory = false)
    )

    private fun state(mode: FileBrowserMode = FileBrowserMode.FILE_SELECTION) =
        FileBrowserState(currentPath = "/storage/emulated/0/Games", entries = entries, mode = mode)

    @Test
    fun `going up lands on the folder you came from`() {
        val listed = state().withFocusOn("/storage/emulated/0/Games/roms")

        assertEquals(entries[2], listed.focusedEntry)
    }

    @Test
    fun `the folder you came from is found with or without a trailing slash`() {
        assertEquals(entries[2], state().withFocusOn("/storage/emulated/0/Games/roms/").focusedEntry)
    }

    @Test
    fun `the return index counts the pinned action rows`() {
        val listed = state(FileBrowserMode.FOLDER_SELECTION).withFocusOn("/storage/emulated/0/Games/roms")

        assertEquals(2 + 2, listed.fileFocusIndex)
        assertEquals(entries[2], listed.focusedEntry)
    }

    @Test
    fun `entering a folder with nothing remembered opens on its first entry`() {
        assertEquals(entries.first(), state().withFocusOn(null).focusedEntry)
        assertEquals(entries.first(), state(FileBrowserMode.FOLDER_SELECTION).withFocusOn(null).focusedEntry)
    }

    @Test
    fun `a remembered entry that is gone falls back to the first entry`() {
        assertEquals(entries.first(), state().withFocusOn("/storage/emulated/0/Games/deleted").focusedEntry)
    }

    @Test
    fun `the parent link is never the return target`() {
        assertEquals(entries.first(), state().withFocusOn("/storage/emulated/0").focusedEntry)
        assertEquals(0, state().withFocusOn("/storage/emulated/0").fileFocusIndex)
    }

    @Test
    fun `parent path strips one level and stops at the root`() {
        assertEquals("/storage/emulated/0", parentPathOf("/storage/emulated/0/Games"))
        assertEquals("/storage/emulated/0", parentPathOf("/storage/emulated/0/Games/"))
        assertNull(parentPathOf("/storage"))
        assertNull(parentPathOf("/"))
    }

    @Test
    fun `a confirm opens folders and chooses files outside folder selection`() {
        assertEquals(FileBrowserConfirm.OPEN, state().withFocusOn(entries[1].path).confirmAction)
        assertEquals(FileBrowserConfirm.CHOOSE, state().withFocusOn(entries[3].path).confirmAction)
        assertNull(state(FileBrowserMode.FOLDER_SELECTION).withFocusOn(entries[3].path).confirmAction)
    }

    @Test
    fun `a confirm on the pinned rows chooses the folder or opens the new folder dialog`() {
        val folder = state(FileBrowserMode.FOLDER_SELECTION)

        assertEquals(FileBrowserConfirm.CHOOSE, folder.copy(fileFocusIndex = 0).confirmAction)
        assertEquals(FileBrowserConfirm.OPEN, folder.copy(fileFocusIndex = 1).confirmAction)
    }

    @Test
    fun `the volume root is recognised whatever its trailing slash`() {
        val volume = StorageVolume(
            id = "primary",
            displayName = "Internal",
            path = "/storage/emulated/0/",
            type = StorageVolumeType.INTERNAL
        )
        val withVolume = state().copy(volumes = listOf(volume))

        assertFalse(withVolume.isAtVolumeRoot)
        assertTrue(withVolume.copy(currentPath = "/storage/emulated/0").isAtVolumeRoot)
    }
}
