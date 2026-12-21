package com.nendo.argosy.data.emulator.savepath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalStorageUriTest {

    private val romsTree = "content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fnds"

    @Test
    fun `a tree uri resolves to the folder it points at`() {
        assertEquals(
            "/storage/emulated/0/Flycast/VMU",
            ExternalStorageUri.pathOf("content://com.android.externalstorage.documents/tree/primary%3AFlycast%2FVMU")
        )
        assertEquals(
            "/storage/546B-6466/Games/dc",
            ExternalStorageUri.pathOf("content://com.android.externalstorage.documents/tree/546B-6466%3AGames%2Fdc")
        )
        assertEquals(
            "/storage/emulated/0",
            ExternalStorageUri.pathOf("content://com.android.externalstorage.documents/tree/primary%3A")
        )
    }

    @Test
    fun `a document link names the document`() {
        assertEquals(
            "/storage/emulated/0/ROMs/nds/Game.nds",
            ExternalStorageUri.pathOf("$romsTree/document/primary%3AROMs%2Fnds%2FGame.nds")
        )
    }

    @Test
    fun `a uri with no file path names nothing`() {
        assertNull(ExternalStorageUri.pathOf("content://media/external/file/12"))
        assertNull(ExternalStorageUri.pathOf("content://com.android.providers.downloads.documents/tree/downloads"))
    }
}
