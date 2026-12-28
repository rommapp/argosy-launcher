package com.nendo.argosy.ui.screens.setup

import com.nendo.argosy.data.permissions.PermissionRegistry
import com.nendo.argosy.data.setup.SetupStateRepository
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionSnapshot
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SetupRootGrantTest {

    private val registry: PermissionRegistry = mockk(relaxed = true) {
        every { hasRootRoute() } returns true
        every { snapshot(any()) } returns PermissionSnapshot()
    }
    private val setupState: SetupStateRepository = mockk(relaxed = true)

    private fun TestScope.openPermissionsPage(offByChoice: Boolean) {
        coEvery { setupState.isUsageAccessOffByChoice() } returns offByChoice
        val delegate = SetupAccessDelegate(mockk(relaxed = true), registry, setupState)
        delegate.ioDispatcher = StandardTestDispatcher(testScheduler)
        delegate.bind(this)
        delegate.enterPermissions()
        advanceUntilIdle()
    }

    @Test
    fun `root grants every required permission on the page`() = runTest {
        openPermissionsPage(offByChoice = false)

        SETUP_REQUIRED_PERMISSIONS.forEach { permission -> verify(exactly = 1) { registry.grantOnRoot(permission) } }
    }

    @Test
    fun `root leaves usage access to the player who turned it off`() = runTest {
        openPermissionsPage(offByChoice = true)

        verify(exactly = 0) { registry.grantOnRoot(ArgosyPermission.USAGE_ACCESS) }
        verify(exactly = 1) { registry.grantOnRoot(ArgosyPermission.ALL_FILES_ACCESS) }
    }
}
