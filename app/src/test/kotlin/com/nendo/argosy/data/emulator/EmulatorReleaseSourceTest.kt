package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class EmulatorReleaseSourceTest {

    private val githubReleasesUrl = Regex("""^https://github\.com/([^/]+/[^/]+)/releases""")

    private val storeBuildsLinkedToAnotherPackage = setOf("armsx2")

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `every emulator linking to GitHub releases downloads them in app`() {
        val linkOnly = EmulatorRegistry.getAll()
            .filter { it.id !in storeBuildsLinkedToAnotherPackage }
            .filter { def ->
                val repo = def.downloadUrl?.let { githubReleasesUrl.find(it) }?.groupValues?.get(1)
                repo != null && def.releaseSource != ReleaseSource.GitHub(repo)
            }
            .map { it.id }
        assertEquals(emptyList<String>(), linkOnly)
    }
}
