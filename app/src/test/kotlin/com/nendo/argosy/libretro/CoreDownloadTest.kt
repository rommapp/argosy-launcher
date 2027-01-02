package com.nendo.argosy.libretro

import android.content.Context
import android.content.pm.ApplicationInfo
import com.nendo.argosy.data.emulator.CoreSystemDataManager
import com.nendo.argosy.data.local.entity.CoreVersionHistoryEntity
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class CoreDownloadTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val server = MockWebServer()
    private val gpsp = requireNotNull(LibretroCoreRegistry.getCoreById("gpsp"))
    private val installed by lazy { File(temp.newFolder("libretro", "cores"), gpsp.fileName) }
    private val old = core(seed = 1)
    private val new = core(seed = 2)

    private fun core(seed: Int) = Random(seed).nextBytes(400_000).also { byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()).copyInto(it) }

    private val info = "gpsp_libretro.info" to "display_name = \"gpSP\"".toByteArray()

    private fun zipped(core: ByteArray): Buffer = zipped(gpsp.archiveEntryName to core)

    private fun zipped(vararg files: Pair<String, ByteArray>): Buffer {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
            }
        }
        return Buffer().write(bytes.toByteArray())
    }

    private val manager by lazy {
        val context = mockk<Context>(relaxed = true) {
            every { filesDir } returns temp.root
            every { applicationInfo } returns ApplicationInfo().apply { nativeLibraryDir = temp.root.path }
        }
        val systemData = mockk<CoreSystemDataManager> { every { needsSystemData(any(), any()) } returns false }
        LibretroCoreManager(
            context, mockk(relaxed = true), mockk(relaxed = true), systemData, mockk(relaxed = true), mockk(relaxed = true), mockk()
        )
    }

    @Before
    fun setUp() {
        installed.writeBytes(old)
        server.start()
        mockkObject(LibretroBuildbot)
        every { LibretroBuildbot.deviceAbi } returns "arm64-v8a"
        every { LibretroBuildbot.baseUrlFor(any()) } answers { server.url("/cores").toString() }
    }

    @After
    fun tearDown() {
        unmockkObject(LibretroBuildbot)
        server.shutdown()
    }

    private fun assertOnlyCoreIs(expected: ByteArray) {
        assertArrayEquals(expected, installed.readBytes())
        assertEquals(listOf(installed.name), installed.parentFile?.list()?.filterNot { it.startsWith(".") })
    }

    @Test
    fun `a connection lost halfway leaves the installed core as it was`() = runBlocking {
        server.enqueue(MockResponse().setBody(zipped(new)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertTrue(manager.downloadCore(gpsp).isFailure)
        assertOnlyCoreIs(old)
        assertEquals(installed.path, manager.getCorePathForCoreId("gpsp"))
    }

    @Test
    fun `a finished download replaces the core`() = runBlocking {
        server.enqueue(MockResponse().setBody(zipped(new)))
        assertTrue(manager.downloadCore(gpsp).isSuccess)
        assertOnlyCoreIs(new)
    }

    @Test
    fun `a core is found behind other files, in a folder or under a new name`() = runBlocking {
        val other = "helper.so" to core(seed = 3)
        val layouts = listOf(
            zipped(info, gpsp.archiveEntryName to new),
            zipped(info, "arm64-v8a/${gpsp.archiveEntryName}" to new),
            zipped(info, "gpsp_renamed.so" to new),
            zipped(other, gpsp.archiveEntryName to new)
        )
        layouts.forEachIndexed { index, zip ->
            installed.writeBytes(old)
            server.enqueue(MockResponse().setBody(zip))
            assertTrue("layout $index", manager.downloadCore(gpsp).isSuccess)
            assertOnlyCoreIs(new)
        }
    }

    @Test
    fun `a zip with no core in it leaves the installed core as it was`() = runBlocking {
        server.enqueue(MockResponse().setBody(zipped(info)))
        val failure = manager.downloadCore(gpsp).exceptionOrNull()
        assertEquals(CoreDownloadFailure.Corrupted, classifyCoreDownloadFailure(failure))
        assertOnlyCoreIs(old)
    }

    @Test
    fun `a game that waited for a running download uses it instead of fetching again`() = runBlocking {
        installed.delete()
        server.enqueue(MockResponse().setBody(zipped(new)).throttleBody(100_000, 100, TimeUnit.MILLISECONDS))
        val both = listOf(
            async { manager.downloadCore(gpsp) },
            async { manager.downloadCoreForPlatform("gba", "gpsp") }
        ).awaitAll()
        assertTrue(both.toString(), both.all { it.isSuccess })
        assertEquals(1, server.requestCount)
        assertOnlyCoreIs(new)
    }

    @Test
    fun `deleting a core takes its older builds along`() = runBlocking {
        val older = File(temp.root, "libretro/core_history/gpsp/old.so").apply {
            parentFile?.mkdirs()
            writeBytes(old)
        }
        assertTrue(manager.deleteCore("gpsp"))
        assertFalse(installed.exists())
        assertFalse(older.exists())
    }

    @Test
    fun `going back puts the older build in place, and a missing one changes nothing`() = runBlocking {
        val build = CoreVersionHistoryEntity(
            coreId = "gpsp", version = "monday", hash = "h", size = 1L, fileName = "old.so", archivedAt = Instant.EPOCH
        )
        assertFalse(manager.rollbackToHistory("gpsp", build))
        assertOnlyCoreIs(old)

        File(temp.root, "libretro/core_history/gpsp/old.so").apply {
            parentFile?.mkdirs()
            writeBytes(new)
        }
        assertTrue(manager.rollbackToHistory("gpsp", build))
        assertOnlyCoreIs(new)
    }

    @Test
    fun `two downloads of the same core don't get into each other's way`() = runBlocking {
        val slow = MockResponse().setBody(zipped(new)).throttleBody(100_000, 100, TimeUnit.MILLISECONDS)
        repeat(2) { server.enqueue(slow) }
        val both = List(2) { async { manager.downloadCore(gpsp) } }.awaitAll()
        assertTrue(both.toString(), both.all { it.isSuccess })
        assertOnlyCoreIs(new)
    }
}
