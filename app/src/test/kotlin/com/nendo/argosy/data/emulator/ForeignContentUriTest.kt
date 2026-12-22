package com.nendo.argosy.data.emulator

import android.content.Context
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForeignContentUriTest {

    private val context = mockk<Context> { every { packageName } returns "com.nendo.argosy.debug" }

    private fun uri(scheme: String, authority: String?) = mockk<Uri> {
        every { this@mockk.scheme } returns scheme
        every { this@mockk.authority } returns authority
    }

    @Test
    fun `an external storage document belongs to another app`() {
        assertTrue(uri("content", "com.android.externalstorage.documents").isForeignContentUri(context))
    }

    @Test
    fun `Argosy's own file provider is not foreign`() {
        assertFalse(uri("content", "com.nendo.argosy.debug.fileprovider").isForeignContentUri(context))
    }

    @Test
    fun `a rom's document tree is rooted at the rom's own folder when no granted folder holds it`() {
        assertEquals(
            "primary:Games/snes" to "primary:Games/snes/Super Mario World (USA).sfc",
            romFolderTreeDocumentIds("primary", "Games/snes/Super Mario World (USA).sfc", emptyList())
        )
        assertEquals("1A2B-3C4D:" to "1A2B-3C4D:game.sfc", romFolderTreeDocumentIds("1A2B-3C4D", "game.sfc", emptyList()))
    }

    @Test
    fun `a rom's document tree is rooted at the deepest granted folder holding it`() {
        val grants = listOf(
            GrantedTree("primary:Games", "primary", "Games"),
            GrantedTree("primary:Games/snes", "primary", "Games/snes"),
            GrantedTree("1A2B-3C4D:Games/snes/Super Mario World", "1A2B-3C4D", "Games/snes/Super Mario World")
        )

        assertEquals(
            "primary:Games/snes" to "primary:Games/snes/Super Mario World/Super Mario World (USA).sfc",
            romFolderTreeDocumentIds("primary", "Games/snes/Super Mario World/Super Mario World (USA).sfc", grants)
        )
    }

    @Test
    fun `a granted folder elsewhere leaves the tree at the rom's own folder`() {
        val grants = listOf(
            GrantedTree("primary:Games/nes", "primary", "Games/nes"),
            GrantedTree("primary:Games/sn", "primary", "Games/sn")
        )

        assertEquals(
            "primary:Games/snes/Zelda" to "primary:Games/snes/Zelda/Zelda (USA).sfc",
            romFolderTreeDocumentIds("primary", "Games/snes/Zelda/Zelda (USA).sfc", grants)
        )
    }

    private val newTask = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
    private val grantRead = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION

    @Test
    fun `a launch whose data is another app's document never carries the read grant`() {
        assertEquals(newTask, launchIntentFlags(newTask or grantRead, hasContentUri = true, dataUriForeign = true))
        assertEquals(newTask, launchIntentFlags(newTask, hasContentUri = true, dataUriForeign = true))
    }

    @Test
    fun `a launch through Argosy's own file provider carries the read grant`() {
        assertEquals(newTask or grantRead, launchIntentFlags(newTask, hasContentUri = true, dataUriForeign = false))
    }

    @Test
    fun `a launch naming no content uri keeps its own flags`() {
        assertEquals(newTask, launchIntentFlags(newTask, hasContentUri = false, dataUriForeign = false))
        assertEquals(newTask or grantRead, launchIntentFlags(newTask or grantRead, hasContentUri = false, dataUriForeign = false))
    }

    @Test
    fun `a path or no uri is not foreign`() {
        assertFalse(uri("file", null).isForeignContentUri(context))
        assertFalse(null.isForeignContentUri(context))
    }
}
