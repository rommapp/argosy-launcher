package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmulatorRegistryNaomiCannonballTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private val retroArchIds = listOf("retroarch", "retroarch_64", "retroarch_32")

    @Test
    fun `NAOMI, NAOMI 2 and Atomiswave run on RetroArch's Flycast core`() {
        listOf("naomi", "naomi2", "atomiswave").forEach { slug ->
            assertEquals(slug, "flycast", EmulatorRegistry.getPreferredCore(slug))
            val ids = EmulatorRegistry.getForPlatform(slug).map { it.id }
            retroArchIds.forEach { id -> assertTrue("$slug on $id", id in ids) }
            assertTrue("$slug on standalone Flycast", "flycast" in ids)
        }
        assertEquals(listOf("flycast"), EmulatorRegistry.getRetroArchCorePatterns()["naomi"])
        assertEquals(listOf("flycast"), EmulatorRegistry.getRetroArchCorePatterns()["atomiswave"])
    }

    @Test
    fun `a RetroArch fork runs NAOMI and Cannonball as RetroArch does`() {
        listOf("naomi", "atomiswave", "cannonball").forEach { slug ->
            val forkIds = EmulatorRegistry.getForPlatform(slug).map { it.id }
            assertTrue(slug, retroArchIds.all { it in forkIds })
        }
    }

    @Test
    fun `Cannonball is a platform of its own, run by RetroArch's Cannonball core`() {
        val platform = PlatformDefinitions.getBySlug("cannonball")
        assertEquals("Cannonball", platform?.name)
        assertTrue("game" in platform!!.extensions)
        assertEquals("cannonball", EmulatorRegistry.getPreferredCore("cannonball"))
        assertEquals(listOf("cannonball"), EmulatorRegistry.getRetroArchCorePatterns()["cannonball"])
        assertEquals("Cannonball", EmulatorRegistry.getRetroArchSaveDirName("cannonball"))
    }

    @Test
    fun `Flycast's arcade BIOS sets go in RetroArch's dc folder by name`() {
        listOf("naomi.zip", "naomi2.zip", "naomigd.zip", "awbios.zip", "hod2bios.zip", "f355dlx.zip", "f355bios.zip", "airlbios.zip")
            .forEach { name ->
                assertEquals(name, "dc/$name", BiosPathRegistry.exactSystemFileName(name, null) { null })
            }
    }
}
