package com.nendo.argosy.ui.filebrowser

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SystemPickerPathsTest {

    private val primary = "/storage/emulated/0"

    @Test
    fun `a primary storage document maps under the primary root`() {
        assertEquals(
            "/storage/emulated/0/Roms/snes",
            storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "primary:Roms/snes", primary)
        )
    }

    @Test
    fun `the primary root itself maps to the root`() {
        assertEquals(primary, storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "primary:", primary))
        assertEquals(primary, storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "primary:", "$primary/"))
    }

    @Test
    fun `an SD card document maps under its volume`() {
        assertEquals(
            "/storage/ABCD-1234/Covers/zelda.png",
            storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "ABCD-1234:Covers/zelda.png", primary)
        )
        assertEquals("/storage/ABCD-1234", storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "ABCD-1234:", primary))
    }

    @Test
    fun `the documents shortcut maps to the primary Documents folder`() {
        assertEquals(
            "/storage/emulated/0/Documents/notes",
            storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "home:notes", primary)
        )
    }

    @Test
    fun `a raw download maps to its path and any other download has none`() {
        assertEquals(
            "/storage/emulated/0/Download/cover.png",
            storageDocumentPath(DOWNLOADS_AUTHORITY, "raw:/storage/emulated/0/Download/cover.png", primary)
        )
        assertNull(storageDocumentPath(DOWNLOADS_AUTHORITY, "msf:42", primary))
        assertNull(storageDocumentPath(DOWNLOADS_AUTHORITY, "42", primary))
    }

    @Test
    fun `documents from other providers or with malformed ids have no path`() {
        assertNull(storageDocumentPath("com.google.android.apps.docs.storage", "doc=abc", primary))
        assertNull(storageDocumentPath("com.android.providers.media.documents", "image:12", primary))
        assertNull(storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "no-colon", primary))
        assertNull(storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, "a/b:c", primary))
        assertNull(storageDocumentPath(EXTERNAL_STORAGE_AUTHORITY, null, primary))
        assertNull(storageDocumentPath(null, "primary:Roms", primary))
    }

    private val types = mapOf("png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg")

    @Test
    fun `extensions with known types offer those types once each`() {
        assertArrayEquals(
            arrayOf("image/png", "image/jpeg"),
            systemPickerMimeTypes(FileFilter(extensions = linkedSetOf("png", "jpg", "jpeg")), types::get)
        )
    }

    @Test
    fun `an extension with no known type offers any type`() {
        assertArrayEquals(
            arrayOf("*/*"),
            systemPickerMimeTypes(FileFilter(extensions = setOf("png", "glslp")), types::get)
        )
    }

    @Test
    fun `no filter or an empty one offers any type, and declared types win`() {
        assertArrayEquals(arrayOf("*/*"), systemPickerMimeTypes(null, types::get))
        assertArrayEquals(arrayOf("*/*"), systemPickerMimeTypes(FileFilter(), types::get))
        assertArrayEquals(
            arrayOf("audio/*"),
            systemPickerMimeTypes(FileFilter(extensions = setOf("mp3"), mimeTypes = setOf("audio/*")), types::get)
        )
    }
}
