package com.nendo.argosy.data.platform

import com.nendo.argosy.data.local.entity.PlatformEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformSystemsTest {

    private val server = 7L
    private val local = -1001L

    private fun candidate(id: Long, emulatorDefault: Boolean = false, settings: Boolean = false) =
        PlatformSettingsCandidate(id, hasEmulatorDefault = emulatorDefault, hasSettings = settings)

    private fun settingsRow(vararg candidates: PlatformSettingsCandidate, asked: Long = server) =
        PlatformSystems.settingsPlatformId(asked, candidates.toList())

    @Test
    fun `with nothing configured the local row holds the settings`() {
        assertEquals(local, settingsRow(candidate(server), candidate(local)))
        assertEquals(local, settingsRow(candidate(local), candidate(server)))
    }

    @Test
    fun `a system with no local row keeps its RomM row`() {
        assertEquals(server, settingsRow(candidate(server)))
    }

    @Test
    fun `the row holding the emulator default wins whichever row is asked`() {
        assertEquals(server, settingsRow(candidate(server, emulatorDefault = true), candidate(local), asked = local))
        assertEquals(local, settingsRow(candidate(server), candidate(local, emulatorDefault = true), asked = server))
    }

    @Test
    fun `an emulator default outranks other settings on the other row`() {
        assertEquals(
            server,
            settingsRow(candidate(server, emulatorDefault = true), candidate(local, settings = true))
        )
        assertEquals(
            local,
            settingsRow(candidate(server, settings = true), candidate(local, emulatorDefault = true))
        )
    }

    @Test
    fun `a row holding any setting outranks an unconfigured local row`() {
        assertEquals(server, settingsRow(candidate(server, settings = true), candidate(local)))
    }

    @Test
    fun `equally configured rows fall back to the local row`() {
        assertEquals(
            local,
            settingsRow(candidate(server, emulatorDefault = true), candidate(local, emulatorDefault = true))
        )
        assertEquals(local, settingsRow(candidate(server, settings = true), candidate(local, settings = true)))
    }

    @Test
    fun `with no candidates the asked row stands`() {
        assertEquals(42L, PlatformSystems.settingsPlatformId(42L, emptyList()))
    }

    @Test
    fun `a leaving row holding the settings in force hands them over and wins`() {
        val rehome = PlatformSystems.settingsRehome(
            server,
            listOf(candidate(server, emulatorDefault = true), candidate(local, settings = true)),
            leaving = setOf(server)
        )

        assertEquals(SettingsRehome(server, local, fromWins = true), rehome)
    }

    @Test
    fun `a leaving row with shadowed settings hands them over without overriding`() {
        val rehome = PlatformSystems.settingsRehome(
            local,
            listOf(candidate(server, emulatorDefault = true), candidate(local, settings = true)),
            leaving = setOf(local)
        )

        assertEquals(SettingsRehome(local, server, fromWins = false), rehome)
    }

    @Test
    fun `nothing moves from an unconfigured row or when the whole system leaves`() {
        assertEquals(
            null,
            PlatformSystems.settingsRehome(server, listOf(candidate(server), candidate(local)), setOf(server))
        )
        assertEquals(
            null,
            PlatformSystems.settingsRehome(
                server,
                listOf(candidate(server, emulatorDefault = true), candidate(local)),
                setOf(server, local)
            )
        )
    }

    @Test
    fun `every row of a system maps to the same settings row`() {
        val rows = listOf(
            SystemSettingsCandidate(server, server, hasEmulatorDefault = true, hasSettings = true),
            SystemSettingsCandidate(server, local, hasEmulatorDefault = false, hasSettings = false),
            SystemSettingsCandidate(local, server, hasEmulatorDefault = true, hasSettings = true),
            SystemSettingsCandidate(local, local, hasEmulatorDefault = false, hasSettings = false)
        )

        assertEquals(mapOf(server to server, local to server), PlatformSystems.settingsPlatformIds(rows))
    }

    private fun platform(id: Long, slug: String, gameCount: Int) = PlatformEntity(
        id = id,
        slug = slug,
        name = slug,
        shortName = slug,
        romExtensions = "",
        gameCount = gameCount
    )

    @Test
    fun `rows of one system fold into the RomM row with the summed count`() {
        val rows = listOf(platform(local, "snes", 3), platform(server, "snes", 10))
        val systems = PlatformSystems.group(
            rows,
            listOf(PlatformSystemId(local, local), PlatformSystemId(server, local))
        )

        assertEquals(1, systems.size)
        assertEquals(server, systems.single().platform.id)
        assertEquals(13, systems.single().platform.gameCount)
        assertEquals(setOf(server, local), systems.single().memberIds.toSet())
    }

    @Test
    fun `a system lacking a RomM row is led by its local row`() {
        val systems = PlatformSystems.group(
            listOf(platform(local, "snes", 3)),
            listOf(PlatformSystemId(local, local))
        )

        assertEquals(local, systems.single().platform.id)
        assertEquals(listOf(local), systems.single().memberIds)
    }

    @Test
    fun `separate systems keep their own entries in the standing rows' order`() {
        val gba = platform(-1002L, "gba", 4)
        val rows = listOf(platform(local, "snes", 3), gba, platform(server, "snes", 10))
        val systems = PlatformSystems.group(
            rows,
            listOf(
                PlatformSystemId(local, local),
                PlatformSystemId(server, local),
                PlatformSystemId(gba.id, gba.id)
            )
        )

        assertEquals(listOf(gba.id, server), systems.map { it.platform.id })
    }

    @Test
    fun `a row with no system id stands alone`() {
        val systems = PlatformSystems.group(
            listOf(platform(local, "snes", 3), platform(server, "snes", 10)),
            emptyList()
        )

        assertEquals(2, systems.size)
    }
}
