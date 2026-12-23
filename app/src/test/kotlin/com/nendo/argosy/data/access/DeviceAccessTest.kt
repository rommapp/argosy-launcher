package com.nendo.argosy.data.access

import com.nendo.argosy.data.model.AccessLevel
import com.nendo.argosy.util.AppDataShell
import com.nendo.argosy.util.PServerExecutor
import com.nendo.argosy.util.RootCommandRunner
import com.nendo.argosy.util.RootShell
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAccessTest {

    @After
    fun dropRoutes() = RootShell.adopt(null, null)

    @Test
    fun `root wins without looking at Android data`() {
        assertEquals(AccessLevel.ROOT, accessLevelOf(hasRoot = true) { error("checked Android/data") })
        assertEquals(AccessLevel.APP_DATA, accessLevelOf(hasRoot = false) { true })
        assertEquals(AccessLevel.STANDARD, accessLevelOf(hasRoot = false) { false })
    }

    @Test
    fun `the vendor service counts as root unless it says otherwise`() {
        assertFalse(PServerExecutor.provesNoRoot(Result.success("0")))
        assertFalse(PServerExecutor.provesNoRoot(Result.success("0\n")))
        assertFalse(PServerExecutor.provesNoRoot(Result.success(null)))
        assertFalse(PServerExecutor.provesNoRoot(Result.success("no output")))
        assertTrue(PServerExecutor.provesNoRoot(Result.success("2000")))
        assertTrue(PServerExecutor.provesNoRoot(Result.failure(IllegalStateException("rejected"))))
    }

    @Test
    fun `granting and losing a route is announced`() {
        RootShell.adopt(mockk<RootCommandRunner>(), null)
        assertEquals(RootShell.Routes(root = true, appData = false), RootShell.routes.value)

        RootShell.adopt(null, mockk<AppDataShell>())
        assertEquals(RootShell.Routes(root = false, appData = true), RootShell.routes.value)

        RootShell.adopt(null, null)
        assertEquals(RootShell.Routes(), RootShell.routes.value)
    }
}
