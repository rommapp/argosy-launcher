package com.nendo.argosy.data.remote.ssl

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UserCertTrustManagerTest {

    private fun networkSecurityConfig(): String {
        val roots = listOf(File("src/main/res/xml"), File("app/src/main/res/xml"))
        return roots.map { File(it, "network_security_config.xml") }.first { it.isFile }.readText()
    }

    @Test
    fun `the network security config has no domain-specific config`() {
        assertFalse(networkSecurityConfig().contains("<domain-config"))
    }

    @Test
    fun `a self-hosted server accepts an imported certificate`() {
        assertTrue(UserCertTrustManager.acceptsImportedCertFor("romm.home.lan"))
        assertTrue(UserCertTrustManager.acceptsImportedCertFor("192.168.1.20"))
    }

    @Test
    fun `pinned hosts and their subdomains refuse an imported certificate`() {
        assertFalse(UserCertTrustManager.acceptsImportedCertFor("buildbot.libretro.com"))
        assertFalse(UserCertTrustManager.acceptsImportedCertFor("objects.githubusercontent.com"))
        assertFalse(UserCertTrustManager.acceptsImportedCertFor("API.GitHub.com"))
        assertFalse(UserCertTrustManager.acceptsImportedCertFor("retroachievements.org"))
    }

    @Test
    fun `pinned hosts take system trust only and self-hosted servers do not`() {
        assertTrue(PinnedHostTrust.isSystemTrustOnly("store.steampowered.com"))
        assertTrue(PinnedHostTrust.isSystemTrustOnly("argosy.dev"))
        assertFalse(PinnedHostTrust.isSystemTrustOnly("romm.home.lan"))
        assertFalse(PinnedHostTrust.isSystemTrustOnly("cmp1-tyo3.steamserver.net"))
        assertFalse(PinnedHostTrust.isSystemTrustOnly(null))
    }

    @Test
    fun `a host that only ends with a pinned name is not pinned`() {
        assertTrue(UserCertTrustManager.acceptsImportedCertFor("notgithub.com"))
        assertFalse(PinnedHostTrust.isSystemTrustOnly("notgithub.com"))
    }

    @Test
    fun `an unknown host refuses an imported certificate`() {
        assertFalse(UserCertTrustManager.acceptsImportedCertFor(null))
        assertFalse(UserCertTrustManager.acceptsImportedCertFor(""))
    }
}
