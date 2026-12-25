package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerPictureTest {

    @Test
    fun `the drawing wins over the RomM picture, connected to social or not`() {
        for (isInSocial in listOf(true, false)) {
            assertEquals(DrawerPicture.DRAWING, drawerPictureOf("drawing", "https://romm/avatar", isInSocial))
            assertEquals(DrawerPicture.DRAWING, drawerPictureOf("drawing", null, isInSocial))
        }
    }

    @Test
    fun `without a drawing the RomM picture shows, connected to social or not`() {
        for (isInSocial in listOf(true, false)) {
            assertEquals(DrawerPicture.ROMM, drawerPictureOf(null, "https://romm/avatar", isInSocial))
            assertEquals(DrawerPicture.ROMM, drawerPictureOf("", "https://romm/avatar", isInSocial))
        }
    }

    @Test
    fun `without either, the initial comes from social when connected and from RomM otherwise`() {
        assertEquals(DrawerPicture.SOCIAL_INITIAL, drawerPictureOf(null, null, isInSocial = true))
        assertEquals(DrawerPicture.ROMM, drawerPictureOf(null, null, isInSocial = false))
    }
}
