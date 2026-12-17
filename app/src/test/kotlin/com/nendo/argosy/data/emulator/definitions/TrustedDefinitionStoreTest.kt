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

    private var rescans = 0

    private fun updater(vararg responses: TrustedDefinitionFetch): Pair<TrustedDefinitionUpdater, MutableList<String?>> {
        val etags = mutableListOf<String?>()
        val queue = ArrayDeque(responses.toList())
        return TrustedDefinitionUpdater(store, repository, rescanInstalled = { rescans++ }) { etag ->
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
        assertEquals(REPLACED, store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))
        val updated = TrustedDefinitionStore({ bundle("Bundled") }, dir, APP_VERSION + 1)

        assertEquals("Bundled", updated.load().definitions.single().displayName)
        assertNull(updated.etag())
        assertFalse(File(dir, TrustedDefinitionStore.ASSET_NAME).exists())
    }

    @Test
    fun `a download older than the bundled asset is refused, and one already stored is dropped`() {
        assertEquals(REPLACED, store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))
        val newer = TrustedDefinitionStore({ bundle("Bundled", "\"3.7.1\"") }, dir, APP_VERSION)

        assertEquals("Bundled", newer.load().definitions.single().displayName)
        assertFalse(File(dir, TrustedDefinitionStore.ASSET_NAME).exists())
        assertEquals(
            DownloadedReplacement.OLDER_THAN_BUNDLED,
            newer.replaceDownloaded(bundle("Older").toByteArray(), "\"v3\"")
        )
        assertEquals(REPLACED, newer.replaceDownloaded(bundle("Same", "\"3.7.1\"").toByteArray(), "\"v4\""))
        assertEquals("Same", newer.load().definitions.single().displayName)
    }

    @Test
    fun `a valid download replaces the bundled copy whole and keeps its etag`() {
        assertEquals(REPLACED, store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))

        assertEquals("Downloaded", displayName())
        assertEquals("\"v2\"", store.etag())
        assertFalse(File(dir, "${TrustedDefinitionStore.ASSET_NAME}.writing").exists())
    }

    @Test
    fun `an invalid download is refused and the previous copy stays`() {
        assertEquals(REPLACED, store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))

        val bad = "{ \"schemaVersion\": 1, \"emulators\": [ { \"id\": \"Bad\" } ] }"
        assertEquals(DownloadedReplacement.INVALID, store.replaceDownloaded(bad.toByteArray(), "\"v3\""))
        assertEquals(DownloadedReplacement.INVALID, store.replaceDownloaded("{ broken".toByteArray(), "\"v4\""))

        assertEquals("Downloaded", displayName())
        assertEquals("\"v2\"", store.etag())
    }

    @Test
    fun `a download made for a newer app is refused as needing one`() {
        val tooNew = bundle("Future", "\"99.0.0\"").toByteArray()

        assertEquals(DownloadedReplacement.NEEDS_NEWER_APP, store.replaceDownloaded(tooNew, "\"v9\""))
        assertEquals("Bundled", displayName())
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
        assertEquals(REPLACED, store.replaceDownloaded(bundle("First").toByteArray(), null))
        val second = bundle("Second").toByteArray()

        assertEquals(REPLACED, store.replaceDownloaded(second, null))
        assertArrayEquals(second, target.readBytes())
        assertEquals(DownloadedReplacement.INVALID, store.replaceDownloaded("{ broken".toByteArray(), null))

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
        assertEquals(1, rescans)
    }

    @Test
    fun `a 304 leaves the copy and the registries as they were`() = runTest {
        assertEquals(REPLACED, store.replaceDownloaded(bundle("Downloaded").toByteArray(), "\"v2\""))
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
            TrustedDefinitionFetch.Failed("HTTP 500"),
            TrustedDefinitionFetch.Fetched(bundle("Future", "\"99.0.0\"").toByteArray(), "\"v9\"")
        )

        assertEquals(TrustedDefinitionRefresh.FAILED, updater.refresh())
        assertEquals(TrustedDefinitionRefresh.FAILED, updater.refresh())
        assertEquals(TrustedDefinitionRefresh.NEEDS_NEWER_APP, updater.refresh())

        assertTrue(published === CustomEmulatorOverlays.current)
        assertEquals("Bundled", displayName())
        assertNull(store.etag())
        assertEquals(0, rescans)
    }

    @Test
    fun `a published list older than the bundled one reads as up to date`() = runTest {
        val newer = TrustedDefinitionStore({ bundle("Bundled", "\"3.7.1\"") }, dir, APP_VERSION)
        val fresh = TrustedDefinitionUpdater(newer, repository, rescanInstalled = { rescans++ }) {
            TrustedDefinitionFetch.Fetched(bundle("Older").toByteArray(), "\"v1\"")
        }

        assertEquals(TrustedDefinitionRefresh.UNCHANGED, fresh.refresh())
        assertEquals(0, rescans)
    }

    private companion object {
        const val APP_VERSION = 404L
        val REPLACED = DownloadedReplacement.REPLACED
    }
}
