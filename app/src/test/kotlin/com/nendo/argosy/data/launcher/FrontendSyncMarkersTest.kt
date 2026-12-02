package com.nendo.argosy.data.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FrontendSyncMarkersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun dir(vararg files: Pair<String, String>): File {
        val root = tempFolder.newFolder()
        files.forEach { (name, content) -> File(root, name).writeText(content) }
        return root
    }

    private fun read(root: File) =
        FrontendSyncMarkers.read(root, GameNativeSyncFolder.DROIDDECK)!!.sortedBy { it.first }

    @Test
    fun `a droiddeck marker yields its steam app id and title`() {
        val root = dir("Portal 2.steam" to "620")

        assertEquals(listOf(620 to "Portal 2"), read(root))
    }

    @Test
    fun `surrounding whitespace in a marker is ignored`() {
        val root = dir("Half-Life.steam" to "  70\n")

        assertEquals(listOf(70 to "Half-Life"), read(root))
    }

    @Test
    fun `an added exe id past the 32-bit range is skipped`() {
        val root = dir(
            "My Emulator.steam" to "9223372036854775807",
            "Other Exe.steam" to "17293822569102704640",
            "Portal.steam" to "400"
        )

        assertEquals(listOf(400 to "Portal"), read(root))
    }

    @Test
    fun `a marker over 128 bytes is skipped even when its trimmed content is an id`() {
        val root = dir(
            "Padded.steam" to "620" + " ".repeat(200),
            "Portal.steam" to "400"
        )

        assertEquals(listOf(400 to "Portal"), read(root))
    }

    @Test
    fun `garbage content is skipped`() {
        val root = dir(
            "Empty.steam" to "",
            "Zero.steam" to "0",
            "Leading Zero.steam" to "0620",
            "Negative.steam" to "-620",
            "Signed.steam" to "+620",
            "Words.steam" to "app 620",
            "Two Lines.steam" to "620\n400",
            "Portal.steam" to "400"
        )

        assertEquals(listOf(400 to "Portal"), read(root))
    }

    @Test
    fun `the inventory json and the images folder are ignored`() {
        val root = dir(
            ".droiddeck-sync.json" to "{\"games\":[620]}",
            "Portal.steam" to "400"
        )
        val images = File(root, "images").apply { mkdirs() }
        File(images, "Portal.steam").writeText("400")
        File(images, "Portal.png").writeBytes(byteArrayOf(1, 2, 3))
        File(root, "Folder.steam").mkdirs()

        assertEquals(listOf(400 to "Portal"), read(root))
    }

    @Test
    fun `disambiguated titles each keep their own id`() {
        val root = dir(
            "Portal (400).steam" to "400",
            "Portal (620).steam" to "620"
        )

        assertEquals(listOf(400 to "Portal (400)", 620 to "Portal (620)"), read(root))
    }

    @Test
    fun `an unlistable folder reads as null`() {
        val missing = File(tempFolder.root, "missing")

        assertNull(FrontendSyncMarkers.read(missing, GameNativeSyncFolder.DROIDDECK))
    }

    @Test
    fun `parseId accepts the largest 32-bit id and rejects one past it`() {
        assertEquals(Int.MAX_VALUE, FrontendSyncMarkers.parseId(Int.MAX_VALUE.toString()))
        assertNull(FrontendSyncMarkers.parseId((Int.MAX_VALUE.toLong() + 1).toString()))
    }

    @Test
    fun `parseUnsignedId round-trips the full unsigned 64-bit range`() {
        for (raw in listOf("1", "620", "9223372036854775807", "9223372036854775808", "18446744073709551615")) {
            val stored = FrontendSyncMarkers.parseUnsignedId(raw)!!
            assertEquals(raw, stored.toULong().toString())
        }
        assertEquals(-1L, FrontendSyncMarkers.parseUnsignedId("18446744073709551615"))
    }

    @Test
    fun `parseUnsignedId rejects values past the unsigned 64-bit range and garbage`() {
        for (raw in listOf("18446744073709551616", "99999999999999999999", "0", "-1", "0620", "", "app 620")) {
            assertNull(raw, FrontendSyncMarkers.parseUnsignedId(raw))
        }
    }

    @Test
    fun `each store reads only its own extension with u64 ids`() {
        val root = dir(
            "Portal.steam" to "400",
            "Cyberpunk.gog" to "18446744073709551615",
            "Fortnite.epic" to "9223372036854775808",
            "Prime.amazon" to "12",
            "Halo.xbox" to "13",
            "Anno.ubisoft" to "14",
            "FIFA.ea" to "15",
            "GTA.rockstar" to "16",
            "Diablo.battlenet" to "17",
            "Celeste.itch" to "18",
            "FNaF.gamejolt" to "19",
            ".droiddeck-sync.json" to "{}"
        )
        val expected = mapOf(
            StorePlatform.GOG to ("Cyberpunk" to "18446744073709551615"),
            StorePlatform.EPIC to ("Fortnite" to "9223372036854775808"),
            StorePlatform.AMAZON to ("Prime" to "12"),
            StorePlatform.XBOX to ("Halo" to "13"),
            StorePlatform.UBISOFT to ("Anno" to "14"),
            StorePlatform.EA to ("FIFA" to "15"),
            StorePlatform.ROCKSTAR to ("GTA" to "16"),
            StorePlatform.BATTLENET to ("Diablo" to "17"),
            StorePlatform.ITCH to ("Celeste" to "18"),
            StorePlatform.GAMEJOLT to ("FNaF" to "19")
        )

        assertEquals(StorePlatform.entries.toSet(), expected.keys)
        for ((store, marker) in expected) {
            val read = FrontendSyncMarkers.readStore(root, store)!!
            assertEquals(store.name, listOf(marker.first), read.map { it.second })
            assertEquals(store.name, listOf(marker.second), read.map { it.first.toULong().toString() })
        }
        assertEquals(listOf(400 to "Portal"), read(root))
    }

    @Test
    fun `a store marker over 128 bytes is skipped`() {
        val root = dir("Padded.gog" to "1" + " ".repeat(200), "Kept.gog" to "2")

        assertEquals(listOf(2L to "Kept"), FrontendSyncMarkers.readStore(root, StorePlatform.GOG))
    }
}
