package com.nendo.argosy.debugtools

import com.nendo.argosy.libretro.linkplay.LinkPlayActivity
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertSame
import org.junit.Test

class DirectLinkPlaySessionTest {

    private fun sessionOf(isSyncing: Boolean): Any? {
        val screen: DirectLinkPlayActivity = mockk(relaxed = true) {
            every { this@mockk getProperty "isReal" } returns isSyncing
            every { this@mockk["session"]() } answers { callOriginal() }
        }
        return LinkPlayActivity::class.java.getDeclaredMethod("session").apply { isAccessible = true }.invoke(screen)
    }

    @Test
    fun `a test match starts no play session`() = assertSame(NoPlaySession, sessionOf(isSyncing = false))

    @Test
    fun `a test match that syncs saves like the app starts none either`() = assertSame(NoPlaySession, sessionOf(isSyncing = true))
}
