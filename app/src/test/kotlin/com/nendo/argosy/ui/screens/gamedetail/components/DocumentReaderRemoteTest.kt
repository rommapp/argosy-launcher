package com.nendo.argosy.ui.screens.gamedetail.components

import com.nendo.argosy.data.repository.DocumentHighlightStore
import com.nendo.argosy.data.repository.GameDocumentLoader
import com.nendo.argosy.ui.screens.gamedetail.GameDocument
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class DocumentReaderRemoteTest {

    private val manual = GameDocument(
        fileName = "manual.txt",
        title = "Manual",
        category = "manual",
        rommFileId = 7L
    )

    private class FakeRemote(private val localFile: File, private val progress: Float = 0f) : DocumentRemote {
        val saved = mutableListOf<Triple<Long, Long, Float>>()

        override suspend fun documents(gameId: Long): List<GameDocument> = emptyList()

        override suspend fun fetched(document: GameDocument): GameDocument =
            document.copy(localPath = localFile.path)

        override suspend fun readingProgress(romId: Long, fileId: Long): Float = progress

        override suspend fun saveReadingProgress(romId: Long, fileId: Long, progress: Float, lastPage: Int?) {
            saved += Triple(romId, fileId, progress)
        }
    }

    private fun highlightStore(): DocumentHighlightStore = mockk {
        coEvery { load(any()) } returns emptyList()
    }

    @Test
    fun `a document with no local copy opens from the file the remote fetched`() = runTest {
        val file = File.createTempFile("manual", ".txt").apply {
            writeText("Press START to begin.")
            deleteOnExit()
        }
        val controller = DocumentReaderController(
            scope = backgroundScope,
            loader = GameDocumentLoader(mockk(), mockk()),
            remote = FakeRemote(file),
            highlightStore = highlightStore()
        )

        controller.open(manual, romId = 3L)
        val loaded = controller.state.first { it?.isLoading == false }!!

        assertNull(loaded.errorReason)
        assertEquals("Press START to begin.", loaded.textPages.single().trim())
    }

    @Test
    fun `reading progress is saved through the remote`() = runTest {
        val file = File.createTempFile("manual", ".txt").apply {
            writeText("Press START to begin.")
            deleteOnExit()
        }
        val remote = FakeRemote(file)
        val controller = DocumentReaderController(
            scope = this,
            loader = GameDocumentLoader(mockk(), mockk()),
            remote = remote,
            highlightStore = highlightStore()
        )

        controller.open(manual, romId = 3L)
        controller.state.first { it?.isLoading == false }
        controller.dismiss()
        advanceUntilIdle()

        assertEquals(listOf(Triple(3L, 7L, 0f)), remote.saved)
    }

    @Test
    fun `a resumed page survives the page size changing while the reader settles`() = runTest {
        val file = File.createTempFile("walkthrough", ".txt").apply {
            writeText((1..1650).joinToString("\n") { "line $it" })
            deleteOnExit()
        }
        val controller = DocumentReaderController(
            scope = backgroundScope,
            loader = GameDocumentLoader(mockk(), mockk()),
            remote = FakeRemote(file, progress = 5f / 164),
            highlightStore = highlightStore()
        )
        controller.setLinesPerPage(10)

        controller.open(manual, romId = 3L)
        controller.state.first { it?.isLoading == false }
        controller.setLinesPerPage(30)
        controller.setLinesPerPage(10)

        assertEquals(5, controller.state.value!!.pageIndex)
    }

    @Test
    fun `a turned page is where a later page size change starts from`() = runTest {
        val file = File.createTempFile("walkthrough", ".txt").apply {
            writeText((1..1650).joinToString("\n") { "line $it" })
            deleteOnExit()
        }
        val controller = DocumentReaderController(
            scope = backgroundScope,
            loader = GameDocumentLoader(mockk(), mockk()),
            remote = FakeRemote(file),
            highlightStore = highlightStore()
        )
        controller.setLinesPerPage(10)
        controller.open(manual, romId = 3L)
        controller.state.first { it?.isLoading == false }

        controller.turnPage(5)
        controller.setLinesPerPage(30)
        controller.setLinesPerPage(10)

        assertEquals(5, controller.state.value!!.pageIndex)
    }
}
