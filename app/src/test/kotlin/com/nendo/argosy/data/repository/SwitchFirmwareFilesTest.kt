package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.entity.FirmwareEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwitchFirmwareFilesTest {

    private fun row(id: Long, name: String, downloaded: Boolean = true) = FirmwareEntity(
        id = id,
        platformId = 20,
        platformSlug = "switch",
        rommId = id,
        fileName = name,
        filePath = "bios/switch/$name",
        fileSizeBytes = 1,
        md5Hash = null,
        sha1Hash = null,
        localPath = if (downloaded) "/bios/switch/$name" else null,
        downloadedAt = null,
        lastVerifiedAt = null
    )

    @Test
    fun `the newer firmware wins whichever order the rows arrive in`() {
        val old = row(61, "Firmware 20.1.1.zip")
        val new = row(85, "Firmware 23.5.0.zip")

        assertEquals(new, SwitchFirmwareFiles.newestFirmwareZip(listOf(old, new)))
        assertEquals(new, SwitchFirmwareFiles.newestFirmwareZip(listOf(new, old)))
    }

    @Test
    fun `versions compare by number, not by text`() {
        val nine = row(1, "Firmware 9.2.0.zip")
        val nineteen = row(2, "Firmware 19.0.1.zip")

        assertEquals(nineteen, SwitchFirmwareFiles.newestFirmwareZip(listOf(nineteen, nine)))
        assertEquals(nineteen, SwitchFirmwareFiles.newestFirmwareZip(listOf(nine, nineteen)))
    }

    @Test
    fun `equal versions fall back to the file name so the pick is stable`() {
        val a = row(1, "Firmware 20.1.1 (a).zip")
        val b = row(2, "Firmware 20.1.1 (b).zip")

        assertEquals(b, SwitchFirmwareFiles.newestFirmwareZip(listOf(a, b)))
        assertEquals(b, SwitchFirmwareFiles.newestFirmwareZip(listOf(b, a)))
    }

    @Test
    fun `a firmware zip that is not on the device is never picked`() {
        val local = row(61, "Firmware 20.1.1.zip")
        val pruned = row(85, "Firmware 23.5.0.zip", downloaded = false)

        assertEquals(local, SwitchFirmwareFiles.newestFirmwareZip(listOf(local, pruned)))
        assertNull(SwitchFirmwareFiles.newestFirmwareZip(listOf(pruned)))
    }

    @Test
    fun `prod keys are found only once downloaded`() {
        assertNull(SwitchFirmwareFiles.prodKeys(listOf(row(70, "prod.keys", downloaded = false))))
        assertEquals(70L, SwitchFirmwareFiles.prodKeys(listOf(row(69, "title.keys"), row(70, "prod.keys")))?.rommId)
    }

    @Test
    fun `a firmware zip is installed ahead of loose NCAs`() {
        val rows = listOf(row(1, "a.nca"), row(2, "Firmware 20.1.1.zip"), row(3, "b.nca"))

        assertEquals(
            SwitchFirmwareSource.Archive("/bios/switch/Firmware 20.1.1.zip"),
            SwitchFirmwareFiles.firmwareSource(rows)
        )
    }

    @Test
    fun `loose NCAs are the firmware when no zip is downloaded`() {
        val rows = listOf(row(1, "a.nca"), row(2, "prod.keys"), row(3, "b.cnmt.NCA"))

        assertEquals(
            SwitchFirmwareSource.LooseNcas(listOf("/bios/switch/a.nca", "/bios/switch/b.cnmt.NCA")),
            SwitchFirmwareFiles.firmwareSource(rows)
        )
    }

    @Test
    fun `loose NCAs are not firmware until every one is downloaded`() {
        val rows = listOf(row(1, "a.nca"), row(2, "b.nca", downloaded = false))

        assertNull(SwitchFirmwareFiles.firmwareSource(rows))
        assertNull(SwitchFirmwareFiles.firmwareSource(listOf(row(3, "prod.keys"))))
    }
}
