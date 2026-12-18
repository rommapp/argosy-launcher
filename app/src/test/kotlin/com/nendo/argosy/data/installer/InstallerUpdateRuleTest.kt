package com.nendo.argosy.data.installer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallerUpdateRuleTest {

    @Test
    fun `a newer tag than the one argosy installed is an update`() {
        assertTrue(InstallerUpdateRule.isUpdateAvailable("v1.4.3", "v1.4.2", null))
    }

    @Test
    fun `an older tag than the one argosy installed is not an update`() {
        assertFalse(InstallerUpdateRule.isUpdateAvailable("v1.4.1", "v1.4.2", null))
    }

    @Test
    fun `the installed tag itself is not an update`() {
        assertFalse(InstallerUpdateRule.isUpdateAvailable("v1.4.2", "v1.4.2", null))
    }

    @Test
    fun `the final release is an update over its prerelease`() {
        assertTrue(InstallerUpdateRule.isUpdateAvailable("v1.4.2", "v1.4.2-prerelease", null))
    }

    @Test
    fun `the prerelease is not an update over its final release`() {
        assertFalse(InstallerUpdateRule.isUpdateAvailable("v1.4.2-prerelease", "v1.4.2", null))
    }

    @Test
    fun `an app installed outside argosy compares its version name`() {
        assertTrue(InstallerUpdateRule.isUpdateAvailable("0.8.0085", null, "0.8.0"))
        assertFalse(InstallerUpdateRule.isUpdateAvailable("0.8.0", null, "0.8.0085"))
    }

    @Test
    fun `an unparseable version name outside argosy is never an update`() {
        assertFalse(InstallerUpdateRule.isUpdateAvailable("nightly-2026", null, "build 42"))
    }

    @Test
    fun `unparseable tags argosy installed differ as an update`() {
        assertTrue(InstallerUpdateRule.isUpdateAvailable("nightly-b", "nightly-a", null))
    }

    @Test
    fun `no latest tag is never an update`() {
        assertFalse(InstallerUpdateRule.isUpdateAvailable(null, "v1.0.0", "1.0.0"))
    }
}
