package com.nendo.argosy.data.steam.cloud

import `in`.dragonbra.javasteam.protobufs.steamclient.Enums.ECloudStoragePersistState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SteamCloudEntriesTest {

    @Test
    fun `entry name joins a subfolder prefix and the filename with one slash`() {
        assertEquals(
            "%WinAppDataLocal%Capcom/MHW/save.bin",
            SteamCloudEntries.entryName("%WinAppDataLocal%Capcom/MHW", "save.bin")
        )
    }

    @Test
    fun `entry name drops trailing slashes on the prefix`() {
        assertEquals(
            "%WinAppDataLocalLow%76561198035529760/save1/slot.dat",
            SteamCloudEntries.entryName("%WinAppDataLocalLow%76561198035529760/save1/", "slot.dat")
        )
    }

    @Test
    fun `entry name puts no separator after a bare root token prefix`() {
        assertEquals(
            "%WinAppDataLocal%Capcom/MHW/save.bin",
            SteamCloudEntries.entryName("%WinAppDataLocal%", "Capcom/MHW/save.bin")
        )
        assertEquals(
            "%WinAppDataLocal%Capcom/save.bin",
            SteamCloudEntries.entryName("%WinAppDataLocal%/", "/Capcom/save.bin")
        )
    }

    @Test
    fun `entry name keeps a root token embedded in a prefixless filename`() {
        assertEquals("%GameInstall%save0.dat", SteamCloudEntries.entryName("", "%GameInstall%save0.dat"))
        assertEquals("%GameInstall%saves/a.dat", SteamCloudEntries.entryName("", "%GameInstall%/saves/a.dat"))
    }

    @Test
    fun `entry name without prefix or token is the bare filename`() {
        assertEquals("save.dat", SteamCloudEntries.entryName("", "save.dat"))
    }

    @Test
    fun `rpc filename joins prefix and filename and passes an embedded token through`() {
        assertEquals("%WinAppDataLocal%Capcom/MHW/save.bin", SteamCloudEntries.rpcFilename("%WinAppDataLocal%Capcom/MHW/", "save.bin"))
        assertEquals("%GameInstall%save0.dat", SteamCloudEntries.rpcFilename("", "%GameInstall%save0.dat"))
    }

    @Test
    fun `prefix index outside the prefix list means no prefix`() {
        val prefixes = listOf("%A%x")
        assertEquals("%A%x", SteamCloudEntries.prefixAt(prefixes, 0))
        assertEquals("", SteamCloudEntries.prefixAt(prefixes, 1))
        assertEquals("", SteamCloudEntries.prefixAt(prefixes, -1))
    }

    @Test
    fun `only the persisted state is live`() {
        assertTrue(SteamCloudEntries.isLive(ECloudStoragePersistState.k_ECloudStoragePersistStatePersisted))
        ECloudStoragePersistState.values()
            .filter { it != ECloudStoragePersistState.k_ECloudStoragePersistStatePersisted }
            .forEach { assertFalse(it.name, SteamCloudEntries.isLive(it)) }
        assertFalse(SteamCloudEntries.isLive(null))
    }

    @Test
    fun `plan skips tombstones and names entries by cloud path`() {
        val listing = SteamCloudListing(
            changeNumber = 9,
            pathPrefixes = listOf("%WinMyDocuments%Game/"),
            files = listOf(
                SteamCloudFile("slot1.sav", 0, live = true, timestampMillis = 1_000),
                SteamCloudFile("slot2.sav", 0, live = false, timestampMillis = 2_000),
                SteamCloudFile("%GameInstall%cfg.ini", 5, live = true, timestampMillis = 3_000)
            )
        )

        val plan = SteamCloudEntries.plan(listing)

        assertEquals(
            listOf("%WinMyDocuments%Game/slot1.sav", "%GameInstall%cfg.ini"),
            plan.map { it.entryName }
        )
        assertEquals(listOf(1_000L, 3_000L), plan.map { it.timestampMillis })
    }

    @Test
    fun `plan of an empty listing is empty`() {
        assertTrue(SteamCloudEntries.plan(SteamCloudListing(3, emptyList(), emptyList())).isEmpty())
    }

    @Test
    fun `plain transfer copies bytes through`() {
        val payload = "plain save".toByteArray()
        val out = ByteArrayOutputStream()

        val copy = SteamCloudEntries.copyPayload(ByteArrayInputStream(payload), zippedTransfer = false, out = out)

        assertEquals(PayloadCopy.Copied(payload.size.toLong()), copy)
        assertArrayEquals(payload, out.toByteArray())
    }

    @Test
    fun `zipped transfer unwraps its single entry`() {
        val payload = ByteArray(4096) { (it % 7).toByte() }
        val out = ByteArrayOutputStream()

        val copy = SteamCloudEntries.copyPayload(
            ByteArrayInputStream(zipOf("z" to payload)),
            zippedTransfer = true,
            out = out
        )

        assertEquals(PayloadCopy.Copied(payload.size.toLong()), copy)
        assertArrayEquals(payload, out.toByteArray())
    }

    @Test
    fun `zipped transfer with no entry is an empty archive`() {
        val copy = SteamCloudEntries.copyPayload(ByteArrayInputStream(zipOf()), true, ByteArrayOutputStream())
        assertEquals(PayloadCopy.EmptyArchive, copy)
    }

    @Test
    fun `zipped transfer with a second entry is rejected`() {
        val copy = SteamCloudEntries.copyPayload(
            ByteArrayInputStream(zipOf("a" to byteArrayOf(1), "b" to byteArrayOf(2))),
            true,
            ByteArrayOutputStream()
        )
        assertEquals(PayloadCopy.ExtraEntries, copy)
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}
