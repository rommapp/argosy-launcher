package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.platform.InstalledAppResolver
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class CustomEmulatorRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var folder: File
    private lateinit var repository: CustomEmulatorRepository

    @Before
    fun setUp() {
        CustomEmulatorOverlays.clear()
        tempDir = createTempDirectory("custom_emulator_repo").toFile()
        folder = File(tempDir, CustomEmulatorRepository.RELATIVE_DIR)
        val store = CustomEmulatorFileStore(realFsFal()) { tempDir.absolutePath }
        val trustedStore = TrustedDefinitionStore({ BundledEmulatorDefinitions.text() }, File(tempDir, "private"), 1L)
        val resolver = mockk<InstalledAppResolver>(relaxed = true)
        every { resolver.resolveUniqueViewActivity(any(), any()) } returns null
        repository = CustomEmulatorRepository(store, trustedStore, resolver)
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
        tempDir.deleteRecursively()
    }

    private fun writeDefinition(fileName: String, id: String, packageName: String, platform: String = "gba") {
        folder.mkdirs()
        File(folder, fileName).writeText(
            """
            {
              "schemaVersion": 1,
              "id": "$id",
              "displayName": "Emu $id",
              "platforms": ["$platform"],
              "packageName": "$packageName"
            }
            """.trimIndent()
        )
    }

    @Test
    fun `the startup publish makes the bundled emulators readable and leaves the user files to reload`() {
        writeDefinition("mine.json", "custom-mine", "com.example.mine")

        repository.publishTrustedAtStartup()

        assertEquals("com.dsemu.drastic", EmulatorRegistry.getById("drastic")?.packageName)
        assertNull(EmulatorRegistry.getById("custom-mine"))
    }

    @Test
    fun `the startup publish never replaces definitions a reload already published`() = runTest {
        writeDefinition("mine.json", "custom-mine", "com.example.mine")
        repository.reload()

        repository.publishTrustedAtStartup()

        assertEquals("com.example.mine", EmulatorRegistry.getById("custom-mine")?.packageName)
    }

    @Test
    fun `replace swaps the definition only after the temp file is complete`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val updated = """{"id":"custom-gba"}""".toByteArray()

        assertTrue(replaceDefinitionFile(realFsFal(), path.absolutePath, updated))

        assertEquals(updated.toString(Charsets.UTF_8), path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }

    @Test
    fun `replace keeps the original when the temp write fails`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val fal = mockk<FileAccessLayer>(relaxed = true)
        every { fal.writeBytes(any(), any()) } answers {
            File(firstArg<String>()).writeBytes(byteArrayOf(1))
            false
        }
        every { fal.delete(any()) } answers { File(firstArg<String>()).delete() }

        assertFalse(replaceDefinitionFile(fal, path.absolutePath, "updated".toByteArray()))

        assertEquals("original", path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }

    @Test
    fun `replace keeps the original when the temp file is shorter than the payload`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val fal = mockk<FileAccessLayer>(relaxed = true)
        every { fal.writeBytes(any(), any()) } answers {
            File(firstArg<String>()).writeBytes(byteArrayOf(1))
            true
        }
        every { fal.length(any()) } answers { File(firstArg<String>()).length() }
        every { fal.delete(any()) } answers { File(firstArg<String>()).delete() }

        assertFalse(replaceDefinitionFile(fal, path.absolutePath, "updated profile".toByteArray()))

        assertEquals("original", path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }

    @Test
    fun `replace keeps the original when the move fails`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val fal = realFsFal()
        every { fal.move(any(), any()) } returns false

        assertFalse(replaceDefinitionFile(fal, path.absolutePath, "updated".toByteArray()))

        assertEquals("original", path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }

    @Test
    fun `a missing folder publishes only the trusted tier and reports nothing`() = runTest {
        repository.reload()

        assertTrue(CustomEmulatorOverlays.user?.isEmpty == true)
        assertEquals("Dolphin", EmulatorRegistry.getById("dolphin")?.displayName)
        assertTrue(repository.report.value.files.isEmpty())
        assertTrue(repository.report.value.errors.isEmpty())
    }

    @Test
    fun `the first load completes only once the trusted and user tiers are published`() = runTest {
        writeDefinition("a-good.jsonc", "custom-good", "com.example.good")
        val waiter = async { repository.awaitFirstLoad() }
        yield()
        assertFalse(waiter.isCompleted)
        assertNull(CustomEmulatorOverlays.current)

        repository.reload()
        waiter.await()

        assertEquals("Dolphin", EmulatorRegistry.getById("dolphin")?.displayName)
        assertEquals("custom-good", EmulatorRegistry.getByPackage("com.example.good")?.id)
    }

    @Test
    fun `a user file cannot take a package the trusted tier defines`() = runTest {
        writeDefinition("dolphin-shadow.json", "custom-dolphin-shadow", "org.dolphinemu.handheld", platform = "gc")

        repository.reload()

        val error = repository.report.value.errors.single()
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, error.code)
        assertEquals("Dolphin (Handheld)", error.detail)
        assertEquals("dolphin_handheld", EmulatorRegistry.getByPackage("org.dolphinemu.handheld")?.id)
    }

    @Test
    fun `a bad file next to a good one leaves the good one loaded`() = runTest {
        writeDefinition("a-good.json", "custom-good", "com.example.good")
        File(folder, "b-bad.json").writeText("{ not json")
        writeDefinition("c-reserved.json", "retroarch_psp", "com.example.reserved", platform = "psp")

        repository.reload()

        assertEquals("custom-good", EmulatorRegistry.getByPackage("com.example.good")?.id)
        assertNull(EmulatorRegistry.getByPackage("com.example.reserved"))
        val files = repository.report.value.files.associateBy { it.fileName }
        assertEquals(listOf("custom-good"), files["a-good.json"]?.loadedIds)
        assertEquals(DefinitionErrorCode.INVALID_JSON, files["b-bad.json"]?.errors?.single()?.code)
        assertEquals(DefinitionErrorCode.RESERVED_ID, files["c-reserved.json"]?.errors?.single()?.code)
    }

    @Test
    fun `an oversized file is refused before it is parsed`() = runTest {
        folder.mkdirs()
        File(folder, "huge.json").writeBytes(ByteArray((UserTierRules.MAX_FILE_BYTES + 1).toInt()) { ' '.code.toByte() })

        repository.reload()

        assertEquals(DefinitionErrorCode.FILE_TOO_LARGE, repository.report.value.errors.single().code)
    }

    @Test
    fun `a duplicate id across files reports both files`() = runTest {
        writeDefinition("a.json", "custom-dup", "com.example.first")
        writeDefinition("b.json", "custom-dup", "com.example.second")

        repository.reload()

        val error = repository.report.value.errors.single()
        assertEquals(DefinitionErrorCode.DUPLICATE_ID, error.code)
        assertEquals("b.json", error.fileName)
        assertEquals("a.json", error.otherFileName)
        assertEquals("custom-dup", EmulatorRegistry.getByPackage("com.example.first")?.id)
    }

    @Test
    fun `createTemplate writes the template through a temp file and loads it`() = runTest {
        val outcome = repository.createTemplate("gba", "org.example.target", "Target")

        val success = outcome as? CreateTemplateOutcome.Success ?: error("Expected success, got $outcome")
        assertFalse(success.alreadyExisted)
        assertTrue(success.relativePath.startsWith("${CustomEmulatorRepository.RELATIVE_DIR}/custom-gba-"))
        val written = File(tempDir, success.relativePath)
        assertTrue(written.exists())
        assertTrue(folder.listFiles().orEmpty().none { it.name.endsWith(".writing") })
        assertEquals(success.emulatorDef.id, EmulatorRegistry.getByPackage("org.example.target")?.id)
    }

    @Test
    fun `createTemplate refuses a built-in package with the emulator's name`() = runTest {
        val outcome = repository.createTemplate("gc", "org.dolphinemu.dolphinemu", "Dolphin")

        val failure = outcome as? CreateTemplateOutcome.Failure ?: error("Expected failure, got $outcome")
        assertEquals(CreateTemplateFailure.BUILTIN_PACKAGE_CONFLICT, failure.reason)
        assertEquals(EmulatorRegistry.getByPackage("org.dolphinemu.dolphinemu")?.displayName, failure.detail)
        assertFalse(folder.exists())
    }

    @Test
    fun `createTemplate removes a template that fails to load`() = runTest {
        val template = EmulatorTemplateGenerator.generate("gba", "org.example.target", "Target")
        writeDefinition("0-claims-the-id.json", template.id, "org.example.other")

        val outcome = repository.createTemplate("gba", "org.example.target", "Target")

        val failure = outcome as? CreateTemplateOutcome.Failure ?: error("Expected failure, got $outcome")
        assertEquals(CreateTemplateFailure.VALIDATION_FAILED, failure.reason)
        assertFalse(File(folder, template.fileName).exists())
        assertTrue(File(folder, "0-claims-the-id.json").exists())
        assertNull(EmulatorRegistry.getByPackage("org.example.target"))
        assertTrue(repository.report.value.errors.isEmpty())
    }

    @Test
    fun `createTemplate adds a platform to the profile that already names the package`() = runTest {
        writeDefinition("multi.json", "custom-multi", "org.example.multi")

        val outcome = repository.createTemplate("snes", "org.example.multi", "Multi")

        val success = outcome as? CreateTemplateOutcome.Success ?: error("Expected success, got $outcome")
        assertTrue(success.alreadyExisted)
        assertEquals("${CustomEmulatorRepository.RELATIVE_DIR}/multi.json", success.relativePath)
        assertEquals(setOf("gba", "snes"), EmulatorRegistry.getById("custom-multi")?.supportedPlatforms)
    }
}
