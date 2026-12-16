package com.nendo.argosy.data.remote.jellyfin

import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.dao.MediaLibraryDao
import com.nendo.argosy.data.local.entity.MediaCollectionType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyfinLibrarySyncMusicViewTest {

    @Test
    fun `music is not a media collection type`() {
        assertNull(MediaCollectionType.fromWire(COLLECTION_TYPE_MUSIC))
    }

    @Test
    fun `a music user view never becomes a media library`() = runTest {
        val apiClient = mockk<JellyfinApiClient>()
        every { apiClient.getCapabilities() } returns JellyfinCapabilities.NONE
        coEvery { apiClient.getUserViews("u1") } returns JellyfinResult.Success(
            JellyfinItemsResponse(
                items = listOf(JellyfinItem(id = "mv", name = "Music", collectionType = COLLECTION_TYPE_MUSIC))
            )
        )
        val connection = mockk<JellyfinConnectionManager>()
        every { connection.getUserId() } returns "u1"
        every { connection.connectionState } returns MutableStateFlow(JellyfinConnectionState.Disconnected)
        val libraryDao = mockk<MediaLibraryDao>(relaxed = true)
        val service = JellyfinLibrarySyncService(
            apiClient,
            connection,
            mockk<ALauncherDatabase>(),
            libraryDao,
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true)
        )

        val result = service.syncLibraries()

        assertTrue(result is JellyfinResult.Success)
        assertEquals(0, (result as JellyfinResult.Success).data.librariesSynced)
        coVerify(exactly = 0) { libraryDao.insertAll(any()) }
        coVerify(exactly = 0) { apiClient.getItems(any()) }
    }
}
