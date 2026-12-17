package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.ReleaseSource
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class EmulatorDownloadSourceTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private fun def(downloadUrl: String?, releaseSource: ReleaseSource?) = EmulatorDef(
        id = "test",
        packageName = "test.pkg",
        displayName = "Test",
        supportedPlatforms = setOf("switch2"),
        downloadUrl = downloadUrl,
        releaseSource = releaseSource
    )

    @Test
    fun `a Gitea release names its host, not GitHub`() {
        assertEquals(
            EmulatorDownloadSource.Site("git.lemon-emu.org"),
            EmulatorRegistry.getById("lemon")!!.downloadSource()
        )
        assertEquals(
            EmulatorDownloadSource.Site("git.eden-emu.dev"),
            EmulatorRegistry.getById("eden")!!.downloadSource()
        )
    }

    @Test
    fun `GitHub and the Play Store keep their names`() {
        assertEquals(EmulatorDownloadSource.GitHub, def(null, ReleaseSource.GitHub("o/r")).downloadSource())
        assertEquals(EmulatorDownloadSource.GitHub, def("https://github.com/o/r/releases", null).downloadSource())
        assertEquals(
            EmulatorDownloadSource.PlayStore,
            def("https://play.google.com/store/apps/details?id=x", null).downloadSource()
        )
    }

    @Test
    fun `a website download names the site without www`() {
        assertEquals(
            EmulatorDownloadSource.Site("duckstation.org"),
            def("https://www.duckstation.org/android/", null).downloadSource()
        )
        assertEquals(
            EmulatorDownloadSource.Site("gitlab.com"),
            def(null, ReleaseSource.GitLab("https://gitlab.com", "o/r")).downloadSource()
        )
    }

    @Test
    fun `a release feed on the project's own site names that site`() {
        assertEquals(
            EmulatorDownloadSource.Site("pokedaisy.com"),
            EmulatorRegistry.getById("pokedaisy")!!.downloadSource()
        )
    }

    @Test
    fun `no url names no source`() {
        assertNull(def(null, null).downloadSource())
    }
}
