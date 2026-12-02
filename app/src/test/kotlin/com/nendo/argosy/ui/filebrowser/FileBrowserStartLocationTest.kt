package com.nendo.argosy.ui.filebrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileBrowserStartLocationTest {

    private val roots = listOf("/storage/emulated/0", "/storage/ABCD-1234")
    private val backdrop = "/storage/ABCD-1234/Wallpapers/forest.png"

    @Test
    fun `a current file opens its folder with the cursor on it, ahead of every fallback`() {
        val candidates = browserStartCandidates(backdrop, "/storage/emulated/0/Games", roots)

        assertEquals(
            listOf(
                BrowserLocation("/storage/ABCD-1234/Wallpapers", backdrop),
                BrowserLocation("/storage/emulated/0/Games"),
                BrowserLocation("/storage/emulated/0")
            ),
            candidates
        )
    }

    @Test
    fun `with no current file the remembered folder comes first`() {
        val candidates = browserStartCandidates(null, "/storage/emulated/0/Games", roots)

        assertEquals(BrowserLocation("/storage/emulated/0/Games"), candidates.first())
        assertEquals(BrowserLocation("/storage/emulated/0"), candidates.last())
    }

    @Test
    fun `with nothing remembered the browser opens at the first volume root`() {
        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), browserStartCandidates(null, "", roots))
        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), browserStartCandidates(null, null, roots))
    }

    @Test
    fun `a current file that is not an absolute path is ignored`() {
        val candidates = browserStartCandidates("content://media/42", null, roots)

        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), candidates)
    }

    @Test
    fun `a file directly under the filesystem root has no folder to open`() {
        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), browserStartCandidates("/cover.png", null, roots))
    }

    @Test
    fun `no volumes and nothing else leaves no place to open`() {
        assertTrue(browserStartCandidates(null, null, emptyList()).isEmpty())
    }

    @Test
    fun `the cursor lands on the current file once its folder is listed`() {
        val entries = listOf(
            FileEntry(name = "..", path = "/storage/ABCD-1234", isDirectory = true, isParentLink = true),
            FileEntry(name = "city.png", path = "/storage/ABCD-1234/Wallpapers/city.png", isDirectory = false),
            FileEntry(name = "forest.png", path = backdrop, isDirectory = false)
        )
        val start = browserStartCandidates(backdrop, null, roots).first()
        val listed = FileBrowserState(
            currentPath = start.folder,
            entries = entries,
            mode = FileBrowserMode.FILE_SELECTION
        ).withFocusOn(start.focusPath)

        assertEquals(entries[2], listed.focusedEntry)
    }
}
