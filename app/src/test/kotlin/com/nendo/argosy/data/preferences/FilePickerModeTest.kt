package com.nendo.argosy.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilePickerModeTest {

    @Test
    fun `with no choice a TV uses Argosy's browser and anything else the system picker`() {
        assertEquals(FilePickerMode.BUILT_IN, FilePickerMode.resolve(null, isTelevision = true))
        assertEquals(FilePickerMode.SYSTEM, FilePickerMode.resolve(null, isTelevision = false))
    }

    @Test
    fun `a choice holds on every device`() {
        assertEquals(FilePickerMode.SYSTEM, FilePickerMode.resolve(FilePickerMode.SYSTEM, isTelevision = true))
        assertEquals(FilePickerMode.BUILT_IN, FilePickerMode.resolve(FilePickerMode.BUILT_IN, isTelevision = false))
    }

    @Test
    fun `a stored token reads back and anything else reads as no choice`() {
        assertEquals(FilePickerMode.SYSTEM, FilePickerMode.fromString("SYSTEM"))
        assertEquals(FilePickerMode.BUILT_IN, FilePickerMode.fromString("BUILT_IN"))
        assertNull(FilePickerMode.fromString(null))
        assertNull(FilePickerMode.fromString("system"))
    }
}
