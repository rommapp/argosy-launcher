package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.libretro.InstalledCores
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BuiltinCoreResolverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val platformId = 14L
    private val emulatorConfigDao = mockk<EmulatorConfigDao>()
    private val preferences = mockk<BuiltinEmulatorPreferencesRepository>()
    private val firmwareDao = mockk<FirmwareDao>()
    private val installedCores = mockk<InstalledCores>()

    private fun resolver(
        vararg biosFiles: String,
        gameCore: String? = null,
        picks: Map<String, String> = emptyMap(),
        library: List<FirmwareEntity> = emptyList(),
        installed: Set<String>? = null,
        damaged: Set<String> = emptySet()
    ): BuiltinCoreResolver {
        val systemDir = tempFolder.newFolder()
        biosFiles.forEach { name ->
            java.io.File(systemDir, name).apply { parentFile?.mkdirs() }.writeBytes(byteArrayOf(0))
        }
        coEvery { emulatorConfigDao.getByGameId(any()) } returns gameCore?.let {
            EmulatorConfigEntity(platformId = null, gameId = 1L, packageName = null, displayName = null, coreName = it)
        }
        coEvery { emulatorConfigDao.getDefaultForPlatform(platformId) } returns null
        coEvery { firmwareDao.getDownloaded() } returns library
        every { preferences.getBuiltinCoreSelections() } returns flowOf(picks)
        coEvery { installedCores.has(any()) } answers { installed == null || firstArg() in installed }
        coEvery { installedCores.usableIds() } returns installed.orEmpty() - damaged
        return BuiltinCoreResolver(emulatorConfigDao, preferences, BuiltinBiosFiles(firmwareDao, systemDir), installedCores)
    }

    @Test
    fun `a platform whose default isn't downloaded uses the core that is`() = runTest {
        assertEquals("vbam", resolver(installed = setOf("vbam")).resolveCoreId(1L, platformId, "gba"))
    }

    @Test
    fun `a core that is never a default comes last`() = runTest {
        assertEquals("armgba", resolver(installed = setOf("gba_ds", "armgba")).resolveCoreId(1L, platformId, "gba"))
        assertEquals("gba_ds", resolver(installed = setOf("gba_ds")).resolveCoreId(1L, platformId, "gba"))
    }

    @Test
    fun `the default wins over other downloaded cores`() = runTest {
        assertEquals("mgba", resolver(installed = setOf("vbam", "mgba")).resolveCoreId(1L, platformId, "gba"))
    }

    @Test
    fun `nothing downloaded keeps the default`() = runTest {
        assertEquals("mgba", resolver(installed = emptySet()).resolveCoreId(1L, platformId, "gba"))
    }

    @Test
    fun `a damaged core isn't used in place of the default`() = runTest {
        val resolver = resolver(installed = setOf("vbam"), damaged = setOf("vbam"))
        assertEquals("mgba", resolver.resolveCoreId(1L, platformId, "gba"))
    }

    @Test
    fun `a downloaded core missing the BIOS it can't start without isn't used`() = runTest {
        assertEquals("handy", resolver(installed = setOf("mednafen_lynx")).resolveCoreId(1L, platformId, "lynx"))
        assertEquals(
            "mednafen_lynx",
            resolver("lynxboot.img", installed = setOf("mednafen_lynx")).resolveCoreId(1L, platformId, "lynx")
        )
    }

    @Test
    fun `a picked core stays picked when it isn't downloaded`() = runTest {
        val resolver = resolver(picks = mapOf("gba" to "gpsp"), installed = setOf("mgba"))
        assertEquals(BuiltinCoreResolver.Resolution("gpsp", isPicked = true), resolver.resolve(null, platformId, "gba"))
    }

    @Test
    fun `a game's own core wins when it isn't downloaded`() = runTest {
        val resolver = resolver(gameCore = "gpsp", installed = setOf("mgba", "vbam"))
        assertEquals("gpsp", resolver.resolveCoreId(1L, platformId, "gba"))
    }

    private fun libraryFirmware(
        fileName: String,
        md5: String?,
        downloaded: Boolean = true,
        platformSlug: String = "psx"
    ): FirmwareEntity {
        val localFile = java.io.File(tempFolder.newFolder(), fileName).apply {
            if (downloaded) writeBytes(byteArrayOf(0))
        }
        return FirmwareEntity(
            platformId = platformId,
            platformSlug = platformSlug,
            rommId = 1L,
            fileName = fileName,
            filePath = "bios/psx/$fileName",
            fileSizeBytes = 1L,
            md5Hash = md5,
            sha1Hash = null,
            localPath = localFile.absolutePath
        )
    }

    @Test
    fun `a downloaded library BIOS not yet copied to the system dir picks Beetle PSX HW`() = runTest {
        val library = listOf(libraryFirmware("scph5501.bin", md5 = null))
        assertEquals("mednafen_psx_hw", resolver(library = library).resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `a library BIOS under another name counts when its hash names a required file`() = runTest {
        val library = listOf(libraryFirmware("SCPH-5501 (USA).BIN", md5 = "490f666e1afb15b7362b406ed1cea246"))
        assertEquals("mednafen_psx_hw", resolver(library = library).resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `a library BIOS held under a sibling RomM slug of the platform counts`() = runTest {
        val library = listOf(libraryFirmware("scph5501.bin", md5 = null, platformSlug = "playstation"))
        assertEquals("mednafen_psx_hw", resolver(library = library).resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `a library BIOS held under an unrelated platform does not count`() = runTest {
        val library = listOf(libraryFirmware("ps2-bios.bin", md5 = null, platformSlug = "ps2"))
        assertEquals("pcsx_rearmed", resolver(library = library).resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `a file named as one of the platform's BIOS counts wherever RomM keeps it`() = runTest {
        val library = listOf(libraryFirmware("scph5501.bin", md5 = null, platformSlug = "ps2"))
        assertEquals("mednafen_psx_hw", resolver(library = library).resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `a library BIOS row whose file is missing on disk does not count`() = runTest {
        val library = listOf(libraryFirmware("scph5501.bin", md5 = null, downloaded = false))
        assertEquals("pcsx_rearmed", resolver(library = library).resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `the psx default is Beetle PSX HW when a PlayStation BIOS is present`() = runTest {
        assertEquals("mednafen_psx_hw", resolver("scph5501.bin").resolveCoreId(1L, platformId, "psx"))
        assertEquals("mednafen_psx_hw", resolver("scph5502.bin").resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `the psx default falls back to PCSX ReARMed when no PlayStation BIOS is present`() = runTest {
        assertEquals("pcsx_rearmed", resolver().resolveCoreId(1L, platformId, "psx"))
        assertEquals("pcsx_rearmed", resolver("unrelated.bin").resolveCoreId(1L, platformId, "psx"))
    }

    @Test
    fun `an explicit Beetle choice is kept even without a BIOS`() = runTest {
        assertEquals(
            "mednafen_psx_hw",
            resolver(gameCore = "mednafen_psx_hw").resolveCoreId(1L, platformId, "psx")
        )
    }

    @Test
    fun `Neo Geo CD runs on NeoCD once its BIOS is in the neocd folder`() = runTest {
        assertEquals("neocd", resolver("neocd/neocd_z.rom").resolveCoreId(1L, platformId, "neogeocd"))
        assertEquals("neocd", resolver("neocd/uni-bioscd.rom").resolveCoreId(1L, platformId, "neogeocd"))
    }

    @Test
    fun `Neo Geo CD falls back to FBNeo without a NeoCD BIOS where NeoCD reads it`() = runTest {
        assertEquals("fbneo", resolver().resolveCoreId(1L, platformId, "neogeocd"))
        assertEquals("fbneo", resolver("neocd_z.rom").resolveCoreId(1L, platformId, "neogeocd"))
    }

    @Test
    fun `a downloaded NeoCD BIOS not yet copied picks NeoCD`() = runTest {
        val library = listOf(libraryFirmware("uni-bioscd.rom", md5 = null, platformSlug = "neogeocd"))
        assertEquals("neocd", resolver(library = library).resolveCoreId(1L, platformId, "neogeocd"))
    }

    @Test
    fun `platforms without a BIOS fallback keep their default`() = runTest {
        assertEquals("ppsspp", resolver().resolveCoreId(1L, platformId, "psp"))
    }
}
