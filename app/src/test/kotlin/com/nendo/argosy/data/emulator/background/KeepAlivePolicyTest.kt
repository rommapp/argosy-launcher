package com.nendo.argosy.data.emulator.background

import android.app.Application
import android.content.Intent
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.preferences.AppPreferences
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.permissions.PermissionRecord
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.RootShell
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KeepAlivePolicyTest {

    private val application = mockk<Application> {
        every { packageName } returns OWN_PACKAGE
    }
    private val emulatorResolver = mockk<EmulatorResolver> {
        every { resolveEmulatorId(DUCKSTATION) } returns "duckstation"
        every { resolveEmulatorId(VITA3K) } returns "vita3k"
        every { resolveEmulatorId(RETROARCH) } returns "retroarch"
        every { resolveEmulatorId(OWN_PACKAGE) } returns null
        every { resolveEmulatorId(EmulatorRegistry.BUILTIN_PACKAGE) } returns null
    }
    private val permissionHelper = mockk<PermissionHelper> {
        every { hasUsageStatsPermission(any()) } returns true
    }

    private var turnedOff = false
    private var acknowledged: Set<ArgosyPermission>? = null

    @Test
    fun `root leaves usage access off once the player has turned it off`() = runTest {
        every { permissionHelper.hasUsageStatsPermission(any()) } returns false
        every { RootShell.execute(any()) } returns Result.success("")
        val policy = policy(closeOnReturn = false, root = true)

        acknowledged = setOf(ArgosyPermission.USAGE_ACCESS)
        policy.grantUsageAccessOnRootUnlessDeclined()
        acknowledged = emptySet()
        turnedOff = true
        policy.grantUsageAccessOnRootUnlessDeclined()
        verify(exactly = 0) { RootShell.execute(any()) }

        turnedOff = false
        policy.grantUsageAccessOnRootUnlessDeclined()
        verify(exactly = 1) { RootShell.execute(any()) }
    }

    @Before
    fun stubRoot() {
        mockkObject(RootShell)
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        unmockkObject(RootShell)
        CustomEmulatorOverlays.clear()
    }

    private fun policy(closeOnReturn: Boolean, root: Boolean, usageDeclined: Boolean = false): KeepAlivePolicy {
        every { RootShell.isAvailable } returns root
        val appPreferences = mockk<AppPreferencesRepository> {
            every { this@mockk.preferences } returns flowOf(
                AppPreferences(closeEmulatorOnSessionEnd = closeOnReturn, usageAccessDeclined = usageDeclined)
            )
            coEvery { wasUsageAccessTurnedOff() } answers { turnedOff }
            coEvery { permissionRecord() } answers { PermissionRecord(acknowledged = acknowledged) }
        }
        return KeepAlivePolicy(application, emulatorResolver, permissionHelper, appPreferences)
    }

    @Test
    fun `startup grants usage access on root only when setup did not decline it`() = runTest {
        every { permissionHelper.hasUsageStatsPermission(any()) } returns false
        every { RootShell.execute(any()) } returns Result.success("")

        policy(closeOnReturn = false, root = true, usageDeclined = true).grantUsageAccessOnRootUnlessDeclined()
        verify(exactly = 0) { RootShell.execute(any()) }

        policy(closeOnReturn = false, root = true).grantUsageAccessOnRootUnlessDeclined()
        verify(exactly = 1) { RootShell.execute("appops set $OWN_PACKAGE GET_USAGE_STATS allow") }
    }

    @Test
    fun `built-in games stay open with or without root unless the player closes them`() = runTest {
        assertTrue(policy(closeOnReturn = false, root = false).keepsAlive(EmulatorRegistry.BUILTIN_PACKAGE))
        assertTrue(policy(closeOnReturn = false, root = true).keepsAlive(EmulatorRegistry.BUILTIN_PACKAGE))
        assertFalse(policy(closeOnReturn = true, root = true).keepsAlive(EmulatorRegistry.BUILTIN_PACKAGE))
    }

    @Test
    fun `an external emulator stays open only on root`() = runTest {
        assertTrue(policy(closeOnReturn = false, root = true).keepsAlive(DUCKSTATION))
        assertFalse(policy(closeOnReturn = false, root = false).keepsAlive(DUCKSTATION))
        assertFalse(policy(closeOnReturn = true, root = true).keepsAlive(DUCKSTATION))
    }

    @Test
    fun `usage access alone does not keep an external emulator open`() = runTest {
        every { permissionHelper.hasUsageStatsPermission(any()) } returns true

        assertFalse(policy(closeOnReturn = false, root = false).keepsAlive(DUCKSTATION))
    }

    @Test
    fun `an emulator stopped before every launch never stays open`() = runTest {
        assertFalse(policy(closeOnReturn = false, root = true).keepsAlive(VITA3K))
    }

    @Test
    fun `retroarch never stays open and always launches without history`() = runTest {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY
        val kept = policy(closeOnReturn = false, root = true)

        assertFalse(kept.keepsAlive(RETROARCH))
        assertEquals(flags, kept.launchFlags(RETROARCH, flags))
    }

    @Test
    fun `argosy itself never counts as a kept game`() = runTest {
        assertFalse(policy(closeOnReturn = false, root = true).keepsAlive(OWN_PACKAGE))
    }

    @Test
    fun `a kept emulator launches without no-history and a closed one keeps it`() = runTest {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY

        assertEquals(
            Intent.FLAG_ACTIVITY_NEW_TASK,
            policy(closeOnReturn = false, root = true).launchFlags(DUCKSTATION, flags)
        )
        assertEquals(flags, policy(closeOnReturn = false, root = false).launchFlags(DUCKSTATION, flags))
    }

    private companion object {
        const val OWN_PACKAGE = "com.nendo.argosy.debug"
        const val DUCKSTATION = "com.github.stenzek.duckstation"
        const val VITA3K = "org.vita3k.emulator"
        const val RETROARCH = "com.retroarch"
    }
}
