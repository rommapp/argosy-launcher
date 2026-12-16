package com.nendo.argosy.ui.filebrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileBrowserStartLocationTest {

    private val roots = listOf("/storage/emulated/0", "/storage/ABCD-1234")
    private val backdrop = "/storage/ABCD-1234/Wallpapers/forest.png"
    private val romFolder = "/storage/ABCD-1234/Roms/snes"

    @Test
    fun `a current path is tried as a folder, then as an entry of its parent, ahead of every fallback`() {
        val candidates = browserStartCandidates(backdrop, "/storage/emulated/0/Games", roots)

        assertEquals(
            listOf(
                BrowserLocation(backdrop),
                BrowserLocation("/storage/ABCD-1234/Wallpapers", backdrop),
                BrowserLocation("/storage/emulated/0/Games"),
                BrowserLocation("/storage/emulated/0")
            ),
            candidates
        )
    }

    @Test
    fun `a current folder opens itself before its parent`() {
        val candidates = browserStartCandidates(romFolder, null, roots)

        assertEquals(BrowserLocation(romFolder), candidates[0])
        assertEquals(BrowserLocation("/storage/ABCD-1234/Roms", romFolder), candidates[1])
    }

    @Test
    fun `a current folder written with a trailing slash opens without it`() {
        val candidates = browserStartCandidates("$romFolder/", null, roots)

        assertEquals(BrowserLocation(romFolder), candidates.first())
    }

    @Test
    fun `with no current path the remembered folder comes first`() {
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
    fun `a current path that is not absolute is ignored`() {
        val candidates = browserStartCandidates("content://media/42", null, roots)

        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), candidates)
    }

    @Test
    fun `a current path outside every volume is skipped`() {
        val cached = "/data/user/0/com.nendo.argosy/files/images/nes/covers/cover_5314.jpg"

        assertEquals(
            listOf(BrowserLocation("/storage/emulated/0/Games"), BrowserLocation("/storage/emulated/0")),
            browserStartCandidates(cached, "/storage/emulated/0/Games", roots)
        )
        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), browserStartCandidates("/cover.png", null, roots))
    }

    @Test
    fun `a volume root is a current path inside that volume`() {
        assertEquals(BrowserLocation("/storage/ABCD-1234"), browserStartCandidates("/storage/ABCD-1234/", null, roots).first())
    }

    @Test
    fun `a sibling folder sharing a volume's prefix is outside it`() {
        assertEquals(
            listOf(BrowserLocation("/storage/emulated/0")),
            browserStartCandidates("/storage/ABCD-12345/Roms", null, roots)
        )
    }

    @Test
    fun `the filesystem root itself adds no candidate`() {
        assertEquals(listOf(BrowserLocation("/storage/emulated/0")), browserStartCandidates("/", null, roots))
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
        val start = browserStartCandidates(backdrop, null, roots).first { it.focusPath != null }
        val listed = FileBrowserState(
            currentPath = start.folder,
            entries = entries,
            mode = FileBrowserMode.FILE_SELECTION
        ).withFocusOn(start.focusPath)

        assertEquals(entries[2], listed.focusedEntry)
    }
}
