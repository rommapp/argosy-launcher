package com.nendo.argosy.data.steam.cloud

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

class SteamCloudArchiverTest {

    private lateinit var dir: File
    private lateinit var target: File

    @Before
    fun setUp() {
        dir = createTempDirectory("steam_cloud").toFile()
        target = File(dir, "backup.zip")
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private class FakeSource(
        private val listing: SteamCloudListing?,
        private val downloads: Map<String, SteamCloudDownload> = emptyMap()
    ) : SteamCloudSource {
        val requested = mutableListOf<String>()

        override suspend fun listFiles(appId: Int, sinceChangeNumber: Long): SteamCloudListing =
            listing ?: throw SteamCloudRpcException("list", IllegalStateException("offline"))

        override suspend fun downloadInfo(appId: Int, filename: String): SteamCloudDownload {
            requested += filename
            return downloads[filename] ?: throw SteamCloudRpcException("download", IllegalStateException(filename))
        }
    }

    private fun archiver(source: SteamCloudSource) = SteamCloudArchiver(source, OkHttpClient())

    private fun download(host: String, path: String, fileSize: Int, rawFileSize: Int, encrypted: Boolean = false) =
        SteamCloudDownload(
            urlHost = host,
            urlPath = path,
            useHttps = false,
            headers = listOf("x-steam-token" to "t1"),
            fileSize = fileSize,
            rawFileSize = rawFileSize,
            encrypted = encrypted
        )

    @Test
    fun `empty file list is nothing to back up and writes no file`() = runTest {
        val result = archiver(FakeSource(SteamCloudListing(42, emptyList(), emptyList()))).archive(10, target)

        assertEquals(SteamCloudArchiveResult.NothingToBackUp(42), result)
        assertFalse(target.exists())
    }

    @Test
    fun `tombstones alone are nothing to back up and are never downloaded`() = runTest {
        val source = FakeSource(
            SteamCloudListing(7, listOf("%A%x"), listOf(SteamCloudFile("gone.sav", 0, live = false, timestampMillis = 0)))
        )

        val result = archiver(source).archive(10, target)

        assertEquals(SteamCloudArchiveResult.NothingToBackUp(7), result)
        assertTrue(source.requested.isEmpty())
        assertFalse(target.exists())
    }

    @Test
    fun `listing failure is an rpc failure`() = runTest {
        assertEquals(SteamCloudFailure.RpcFailed("list"), archiver(FakeSource(null)).archive(10, target))
        assertEquals(SteamCloudFailure.RpcFailed("list"), archiver(FakeSource(null)).changeNumber(10))
    }

    @Test
    fun `change number comes from the listing`() = runTest {
        val result = archiver(FakeSource(SteamCloudListing(99, emptyList(), emptyList()))).changeNumber(10)
        assertEquals(SteamCloudChangeNumberResult.Current(99), result)
    }

    @Test
    fun `encrypted file fails typed and leaves no target or partial file`() = runTest {
        val source = FakeSource(
            SteamCloudListing(5, listOf("%A%dir"), listOf(SteamCloudFile("s.sav", 0, live = true, timestampMillis = 0))),
            mapOf("%A%dir/s.sav" to download("host", "/s", 3, 3, encrypted = true))
        )

        val result = archiver(source).archive(10, target)

        assertEquals(SteamCloudFailure.EncryptedFile("%A%dir/s.sav"), result)
        assertFalse(target.exists())
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `empty url host fails typed`() = runTest {
        val source = FakeSource(
            SteamCloudListing(5, listOf("%A%"), listOf(SteamCloudFile("s.sav", 0, live = true, timestampMillis = 0))),
            mapOf("%A%/s.sav" to download("", "/s", 3, 3))
        )

        val result = archiver(source).archive(10, target)

        assertEquals(SteamCloudFailure.DownloadFailed("%A%s.sav", SteamCloudDownloadError.NO_URL), result)
        assertFalse(target.exists())
    }

    @Test
    fun `archives plain and zipped transfers under their cloud paths`() = runTest {
        MockWebServer().use { server ->
            val plain = "plain-bytes".toByteArray()
            val zippedPayload = ByteArray(2048) { (it % 13).toByte() }
            val zippedBody = zipOf("payload" to zippedPayload)
            server.enqueue(MockResponse().setBody(Buffer().write(plain)))
            server.enqueue(MockResponse().setBody(Buffer().write(zippedBody)))
            val host = "${server.hostName}:${server.port}"
            val source = FakeSource(
                SteamCloudListing(
                    changeNumber = 12,
                    pathPrefixes = listOf("%WinAppDataLocal%Capcom/MHW/"),
                    files = listOf(
                        SteamCloudFile("a.bin", 0, live = true, timestampMillis = 1_600_000_000_000),
                        SteamCloudFile("dead.bin", 0, live = false, timestampMillis = 0),
                        SteamCloudFile("%GameInstall%b.bin", -1, live = true, timestampMillis = 1_600_000_000_000)
                    )
                ),
                mapOf(
                    "%WinAppDataLocal%Capcom/MHW/a.bin" to download(host, "/a", plain.size, plain.size),
                    "%GameInstall%b.bin" to download(host, "/b", zippedBody.size, zippedPayload.size)
                )
            )

            val result = archiver(source).archive(10, target)

            assertEquals(
                SteamCloudArchiveResult.Archived(12, 2, (plain.size + zippedPayload.size).toLong()),
                result
            )
            assertEquals("t1", server.takeRequest().getHeader("x-steam-token"))
            ZipFile(target).use { zip ->
                assertEquals(
                    listOf("%WinAppDataLocal%Capcom/MHW/a.bin", "%GameInstall%b.bin"),
                    zip.entries().toList().map { it.name }
                )
                assertArrayEquals(plain, zip.getInputStream(zip.getEntry("%WinAppDataLocal%Capcom/MHW/a.bin")).readBytes())
                assertArrayEquals(zippedPayload, zip.getInputStream(zip.getEntry("%GameInstall%b.bin")).readBytes())
            }
            assertFalse(File(dir, "backup.zip.part").exists())
        }
    }

    @Test
    fun `byte count short of raw size fails and keeps the previous backup`() = runTest {
        target.writeText("previous")
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("short"))
            val source = FakeSource(
                SteamCloudListing(3, emptyList(), listOf(SteamCloudFile("s.sav", 0, live = true, timestampMillis = 0))),
                mapOf("s.sav" to download("${server.hostName}:${server.port}", "/s", 50, 50))
            )

            val result = archiver(source).archive(10, target)

            assertEquals(SteamCloudFailure.DownloadFailed("s.sav", SteamCloudDownloadError.SIZE_MISMATCH), result)
            assertEquals("previous", target.readText())
            assertFalse(File(dir, "backup.zip.part").exists())
        }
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
