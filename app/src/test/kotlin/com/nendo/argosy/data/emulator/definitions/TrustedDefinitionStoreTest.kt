package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.platform.InstalledAppResolver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class TrustedDefinitionStoreTest {

    private lateinit var tempDir: File
    private lateinit var dir: File
    private lateinit var store: TrustedDefinitionStore
    private lateinit var repository: CustomEmulatorRepository

    private fun bundle(displayName: String, schemaVersion: String = "1") = """
        {
          "schemaVersion": $schemaVersion,
          "emulators": [
            // ---- Game Boy Advance ----
            { "id": "trusted-emu", "displayName": "$displayName", "platforms": ["gba"], "packageName": "org.example.trusted" },
          ]
        }
    """.trimIndent()

    @Before
    fun setUp() {
        tempDir = createTempDirectory("trusted_definitions").toFile()
        dir = File(tempDir, "emulator-definitions")
        store = TrustedDefinitionStore({ bundle("Bundled") }, dir, APP_VERSION)
        val resolver = mockk<InstalledAppResolver>(relaxed = true)
        every { resolver.resolveUniqueViewActivity(any(), any()) } returns null
        repository = CustomEmulatorRepository(
            CustomEmulatorFileStore(realFsFal()) { tempDir.absolutePath },
            store,
            resolver
        )
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
        tempDir.deleteRecursively()
    }

    private fun displayName(): String? = store.load().definitions.singleOrNull()?.displayName

    private fun updater(vararg responses: TrustedDefinitionFetch): Pair<TrustedDefinitionUpdater, MutableList<String?>> {
        val etags = mutableListOf<String?>()
        val queue = ArrayDeque(responses.toList())
        return TrustedDefinitionUpdater(store, repository) { etag ->
            etags += etag
            queue.removeFirst()
        } to etags
    }

    @Test
    fun `the bundled copy loads when nothing was downloaded`() {
        assertEquals("Bundled", displayName())
        assertNull(store.etag())
    }

    @Test
    fun `a copy downloaded by another app version is dropped for the bundled one`() {
        assertTrue(store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))
        val updated = TrustedDefinitionStore({ bundle("Bundled") }, dir, APP_VERSION + 1)

        assertEquals("Bundled", updated.load().definitions.single().displayName)
        assertNull(updated.etag())
        assertFalse(File(dir, TrustedDefinitionStore.ASSET_NAME).exists())
    }

    @Test
    fun `a download older than the bundled asset is refused, and one already stored is dropped`() {
        assertTrue(store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))
        val newer = TrustedDefinitionStore({ bundle("Bundled", "\"3.7.1\"") }, dir, APP_VERSION)

        assertEquals("Bundled", newer.load().definitions.single().displayName)
        assertFalse(File(dir, TrustedDefinitionStore.ASSET_NAME).exists())
        assertFalse(newer.replaceDownloaded(bundle("Older").toByteArray(), "\"v3\""))
        assertTrue(newer.replaceDownloaded(bundle("Same", "\"3.7.1\"").toByteArray(), "\"v4\""))
        assertEquals("Same", newer.load().definitions.single().displayName)
    }

    @Test
    fun `a valid download replaces the bundled copy whole and keeps its etag`() {
        assertTrue(store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))

        assertEquals("Downloaded", displayName())
        assertEquals("\"v2\"", store.etag())
        assertFalse(File(dir, "${TrustedDefinitionStore.ASSET_NAME}.writing").exists())
    }

    @Test
    fun `an invalid download is refused and the previous copy stays`() {
        assertTrue(store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))

        assertFalse(store.replaceDownloaded("{ \"schemaVersion\": 1, \"emulators\": [ { \"id\": \"Bad\" } ] }".toByteArray(), "\"v3\""))
        assertFalse(store.replaceDownloaded("{ broken".toByteArray(), "\"v4\""))

        assertEquals("Downloaded", displayName())
        assertEquals("\"v2\"", store.etag())
    }

    @Test
    fun `a stored copy that no longer loads is discarded for the bundled one`() {
        dir.mkdirs()
        File(dir, TrustedDefinitionStore.ASSET_NAME).writeText("{ broken")
        File(dir, "emulators.etag").writeText("\"old\"")

        assertEquals("Bundled", displayName())
        assertFalse(File(dir, TrustedDefinitionStore.ASSET_NAME).exists())
        assertNull(store.etag())
    }

    @Test
    fun `the downloaded copy is replaced through a temp file and never left half written`() {
        val target = File(dir, TrustedDefinitionStore.ASSET_NAME)
        assertTrue(store.replaceDownloaded(bundle("First").toByteArray(), null))
        val second = bundle("Second").toByteArray()

        assertTrue(store.replaceDownloaded(second, null))
        assertArrayEquals(second, target.readBytes())
        assertFalse(store.replaceDownloaded("{ broken".toByteArray(), null))

        assertArrayEquals(second, target.readBytes())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".writing") })
        assertNull(store.etag())
    }

    @Test
    fun `a new download republishes every tier once`() = runTest {
        repository.reload()
        assertEquals("Bundled", EmulatorRegistry.getById("trusted-emu")?.displayName)
        val (updater, etags) = updater(TrustedDefinitionFetch.Fetched(bundle("Downloaded").toByteArray(), "\"v2\""))

        assertEquals(TrustedDefinitionRefresh.UPDATED, updater.refresh())

        assertEquals(listOf<String?>(null), etags)
        assertEquals("Downloaded", EmulatorRegistry.getById("trusted-emu")?.displayName)
    }

    @Test
    fun `a 304 leaves the copy and the registries as they were`() = runTest {
        assertTrue(store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))
        repository.reload()
        val published = CustomEmulatorOverlays.current
        val (updater, etags) = updater(TrustedDefinitionFetch.NotModified)

        assertEquals(TrustedDefinitionRefresh.UNCHANGED, updater.refresh())

        assertEquals(listOf<String?>("\"v2\""), etags)
        assertTrue(published === CustomEmulatorOverlays.current)
        assertEquals("Downloaded", displayName())
    }

    @Test
    fun `a refused or failed fetch leaves the published tier`() = runTest {
        repository.reload()
        val published = CustomEmulatorOverlays.current
        val (updater, _) = updater(
            TrustedDefinitionFetch.Fetched("{ broken".toByteArray(), "\"bad\""),
            TrustedDefinitionFetch.Failed("HTTP 500")
        )

        assertEquals(TrustedDefinitionRefresh.REFUSED, updater.refresh())
        assertEquals(TrustedDefinitionRefresh.FAILED, updater.refresh())

        assertTrue(published === CustomEmulatorOverlays.current)
        assertEquals("Bundled", displayName())
        assertNull(store.etag())
    }

    private companion object {
        const val APP_VERSION = 404L
    }
}
