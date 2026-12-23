package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathRegistry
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

    private fun rules(folder: String, schemaVersion: String = "\"3.7.0\"", handler: String = "sram_file") = """
        {
          "schemaVersion": $schemaVersion,
          "emulators": {
            "trusted-emu": { "saves": { "handler": "$handler", "defaultPaths": ["{extStorage}/$folder"] } },
            "no-definition": { "saves": { "handler": "sram_file", "defaultPaths": ["{extStorage}/$folder/{core}"] } },
          },
          "layouts": { "yuzu": { "folders": ["$folder"] } },
          "cores": { "mgba": { "folder": "$folder" } },
          "platforms": { "gba": { "cores": ["mgba"] } },
        }
    """.trimIndent()

    private fun storeOf(
        emulators: String = bundle("Bundled"),
        saveRules: String = rules("Bundled"),
        appVersion: Long = APP_VERSION
    ) = TrustedDefinitionStore(
        { file -> if (file == EMULATORS) emulators else saveRules },
        dir,
        appVersion
    )

    @Before
    fun setUp() {
        tempDir = createTempDirectory("trusted_definitions").toFile()
        dir = File(tempDir, "emulator-definitions")
        store = storeOf()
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

    private fun displayName(from: TrustedDefinitionStore = store): String? =
        from.load().definitions.singleOrNull()?.displayName

    private fun savePath(from: TrustedDefinitionStore = store): String? =
        from.load().definitions.singleOrNull()?.saves?.defaultPaths?.singleOrNull()

    private fun replace(text: String, etag: String? = null, file: TrustedFile = EMULATORS) =
        store.replaceDownloaded(file, text.toByteArray(), etag)

    private var rescans = 0

    private fun updater(
        vararg responses: TrustedDefinitionFetch,
        saveRules: TrustedDefinitionFetch = TrustedDefinitionFetch.NotModified
    ): Pair<TrustedDefinitionUpdater, MutableList<String?>> {
        val etags = mutableListOf<String?>()
        val queue = ArrayDeque(responses.toList())
        return TrustedDefinitionUpdater(store, repository, rescanInstalled = { rescans++ }) { file, etag ->
            if (file == SAVE_RULES) return@TrustedDefinitionUpdater saveRules
            etags += etag
            queue.removeFirst()
        } to etags
    }

    private fun fetched(text: String, etag: String) = TrustedDefinitionFetch.Fetched(text.toByteArray(), etag)

    @Test
    fun `the bundled copy loads when nothing was downloaded`() {
        assertEquals("Bundled", displayName())
        assertEquals("{extStorage}/Bundled", savePath())
        TrustedFile.entries.forEach { assertNull(store.etag(it)) }
    }

    @Test
    fun `a copy downloaded by another app version is dropped for the bundled one`() {
        assertEquals(REPLACED, replace(bundle("Downloaded"), "\"v2\""))
        assertEquals(REPLACED, replace(rules("Downloaded"), "\"r2\"", SAVE_RULES))
        val updated = storeOf(appVersion = APP_VERSION + 1)

        assertEquals("Bundled", displayName(updated))
        assertEquals("{extStorage}/Bundled", savePath(updated))
        TrustedFile.entries.forEach {
            assertNull(updated.etag(it))
            assertFalse(File(dir, it.assetName).exists())
        }
    }

    @Test
    fun `a download older than the bundled asset is refused, and one already stored is dropped`() {
        assertEquals(REPLACED, replace(bundle("Downloaded"), "\"v2\""))
        store = storeOf(emulators = bundle("Bundled", "\"3.7.1\""))

        assertEquals("Bundled", displayName())
        assertFalse(File(dir, EMULATORS.assetName).exists())
        assertEquals(DownloadedReplacement.OLDER_THAN_BUNDLED, replace(bundle("Older"), "\"v3\""))
        assertEquals(REPLACED, replace(bundle("Same", "\"3.7.1\""), "\"v4\""))
        assertEquals("Same", displayName())
    }

    @Test
    fun `save rules older than the bundled ones are dropped while the emulator list stays`() {
        assertEquals(REPLACED, replace(bundle("Downloaded")))
        assertEquals(REPLACED, replace(rules("Downloaded"), file = SAVE_RULES))
        store = storeOf(saveRules = rules("Bundled", "\"3.7.1\""))

        assertEquals("{extStorage}/Bundled", savePath())
        assertEquals("Downloaded", displayName())
        assertFalse(File(dir, SAVE_RULES.assetName).exists())
        assertEquals(DownloadedReplacement.OLDER_THAN_BUNDLED, replace(rules("Older"), file = SAVE_RULES))
    }

    @Test
    fun `a valid download replaces the bundled copy whole and keeps its etag`() {
        assertEquals(REPLACED, replace(bundle("Downloaded"), "\"v2\""))

        assertEquals("Downloaded", displayName())
        assertEquals("\"v2\"", store.etag(EMULATORS))
        assertNull(store.etag(SAVE_RULES))
        assertFalse(File(dir, "${EMULATORS.assetName}.writing").exists())
    }

    @Test
    fun `downloaded save rules apply to the emulators of the other file`() {
        assertEquals(REPLACED, replace(rules("Downloaded"), "\"r2\"", SAVE_RULES))

        assertEquals("Bundled", displayName())
        assertEquals("{extStorage}/Downloaded", savePath())
        assertEquals("\"r2\"", store.etag(SAVE_RULES))
        assertNull(store.etag(EMULATORS))
    }

    @Test
    fun `an entry without a definition becomes a save config with its core folder`() {
        val loaded = store.load().saveRules

        assertEquals(setOf("no-definition"), loaded.saveConfigs.keys)
        assertTrue(loaded.saveConfigs.getValue("no-definition").usesCore)
        assertEquals(listOf("Bundled"), loaded.rules.layouts["yuzu"]?.folders)
    }

    @Test
    fun `an invalid download is refused and the previous copy stays`() {
        assertEquals(REPLACED, replace(bundle("Downloaded"), "\"v2\""))

        val bad = "{ \"schemaVersion\": 1, \"emulators\": [ { \"id\": \"Bad\" } ] }"
        assertEquals(DownloadedReplacement.INVALID, replace(bad, "\"v3\""))
        assertEquals(DownloadedReplacement.INVALID, replace("{ broken", "\"v4\""))

        assertEquals("Downloaded", displayName())
        assertEquals("\"v2\"", store.etag(EMULATORS))
    }

    @Test
    fun `save rules naming an unknown handler or missing a section are refused`() {
        val refused = listOf(
            rules("Downloaded", handler = "not_a_handler"),
            "{ \"schemaVersion\": \"3.7.0\", \"emulators\": {} }",
            "{ broken"
        )

        refused.forEach { assertEquals(it, DownloadedReplacement.INVALID, replace(it, file = SAVE_RULES)) }

        assertEquals("{extStorage}/Bundled", savePath())
    }

    @Test
    fun `a download made for a newer app is refused as needing one`() {
        assertEquals(DownloadedReplacement.NEEDS_NEWER_APP, replace(bundle("Future", "\"99.0.0\""), "\"v9\""))
        assertEquals(
            DownloadedReplacement.NEEDS_NEWER_APP,
            replace(rules("Future", "\"99.0.0\""), "\"r9\"", SAVE_RULES)
        )
        assertEquals("Bundled", displayName())
        assertEquals("{extStorage}/Bundled", savePath())
    }

    @Test
    fun `a bundled file made for a newer app still loads`() {
        store = storeOf(bundle("Bundled", "\"99.0.0\""), rules("Bundled", "\"99.0.0\""))

        assertEquals("Bundled", displayName())
        assertTrue(store.load().errors.isEmpty())
    }

    @Test
    fun `a stored copy that no longer loads is discarded for the bundled one`() {
        TrustedFile.entries.forEach { file ->
            dir.mkdirs()
            File(dir, file.assetName).writeText("{ broken")
            File(dir, file.versionName).writeText("$APP_VERSION")
            File(dir, file.etagName).writeText("\"old\"")

            assertEquals("Bundled", displayName())
            assertEquals("{extStorage}/Bundled", savePath())
            assertFalse(File(dir, file.assetName).exists())
            assertNull(store.etag(file))
        }
    }

    @Test
    fun `the downloaded copy is replaced through a temp file and never left half written`() {
        val target = File(dir, EMULATORS.assetName)
        assertEquals(REPLACED, replace(bundle("First")))
        val second = bundle("Second")

        assertEquals(REPLACED, replace(second))
        assertArrayEquals(second.toByteArray(), target.readBytes())
        assertEquals(DownloadedReplacement.INVALID, replace("{ broken"))

        assertArrayEquals(second.toByteArray(), target.readBytes())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".writing") })
        assertNull(store.etag(EMULATORS))
    }

    @Test
    fun `a new download republishes every tier once`() = runTest {
        repository.reload()
        assertEquals("Bundled", EmulatorRegistry.getById("trusted-emu")?.displayName)
        val (updater, etags) = updater(
            fetched(bundle("Downloaded"), "\"v2\""),
            saveRules = fetched(rules("Downloaded"), "\"r2\"")
        )

        assertEquals(TrustedDefinitionRefresh.UPDATED, updater.refresh())

        assertEquals(listOf<String?>(null), etags)
        assertEquals("Downloaded", EmulatorRegistry.getById("trusted-emu")?.displayName)
        assertEquals(
            listOf("{extStorage}/Downloaded"),
            SavePathRegistry.getConfigIncludingUnsupported("trusted-emu")?.defaultPaths
        )
        assertEquals("Downloaded", EmulatorRegistry.getRetroArchSaveDirName("mgba"))
        assertEquals(1, rescans)
    }

    @Test
    fun `one file updating is kept when the other fails`() = runTest {
        repository.reload()
        val (updater, _) = updater(
            TrustedDefinitionFetch.Failed("HTTP 500"),
            saveRules = fetched(rules("Downloaded"), "\"r2\"")
        )

        assertEquals(TrustedDefinitionRefresh.UPDATED, updater.refresh())

        assertEquals("Bundled", EmulatorRegistry.getById("trusted-emu")?.displayName)
        assertEquals("Downloaded", EmulatorRegistry.getRetroArchSaveDirName("mgba"))
        assertEquals(1, rescans)
    }

    @Test
    fun `a 304 leaves the copy and the registries as they were`() = runTest {
        assertEquals(REPLACED, replace(bundle("Downloaded"), "\"v2\""))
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
            fetched("{ broken", "\"bad\""),
            TrustedDefinitionFetch.Failed("HTTP 500"),
            fetched(bundle("Future", "\"99.0.0\""), "\"v9\"")
        )

        assertEquals(TrustedDefinitionRefresh.FAILED, updater.refresh())
        assertEquals(TrustedDefinitionRefresh.FAILED, updater.refresh())
        assertEquals(TrustedDefinitionRefresh.NEEDS_NEWER_APP, updater.refresh())

        assertTrue(published === CustomEmulatorOverlays.current)
        assertEquals("Bundled", displayName())
        assertNull(store.etag(EMULATORS))
        assertEquals(0, rescans)
    }

    @Test
    fun `a published list older than the bundled one reads as up to date`() = runTest {
        store = storeOf(emulators = bundle("Bundled", "\"3.7.1\""))
        val (updater, _) = updater(fetched(bundle("Older"), "\"v1\""))

        assertEquals(TrustedDefinitionRefresh.UNCHANGED, updater.refresh())
        assertEquals(0, rescans)
    }

    private companion object {
        const val APP_VERSION = 404L
        val REPLACED = DownloadedReplacement.REPLACED
        val EMULATORS = TrustedFile.EMULATORS
        val SAVE_RULES = TrustedFile.SAVE_RULES
    }
}
