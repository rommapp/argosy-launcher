package com.nendo.argosy.libretro.shader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ShaderFileImporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `dependencies follow references, shaders, textures and includes from the start file`() {
        val files = mapOf(
            "crt/look.glslp" to "#reference \"../base/base.glslp\"\nMask = ../resources/mask.png",
            "base/base.glslp" to "shaders = 1\nshader0 = shaders/pass.glsl\ntextures = Mask\nMask = lut.png",
            "base/shaders/pass.glsl" to "#include \"common.inc\"\nvoid main() {}",
            "base/shaders/common.inc" to "float x;",
            "base/lut.png" to "png",
            "resources/mask.png" to "png"
        )

        val closure = ShaderDependencies.collect("crt/look.glslp") { files[it]?.toByteArray() }

        assertEquals(emptyList<String>(), closure.missing)
        assertEquals(
            listOf(
                "crt/look.glslp", "base/base.glslp", "resources/mask.png",
                "base/shaders/pass.glsl", "base/lut.png", "base/shaders/common.inc"
            ),
            closure.files.keys.toList()
        )
    }

    @Test
    fun `dependencies the read function lacks are reported, not thrown`() {
        val files = mapOf("a.glslp" to "shaders = 2\nshader0 = one.glsl\nshader1 = two.glsl", "one.glsl" to "x")

        val closure = ShaderDependencies.collect("a.glslp") { files[it]?.toByteArray() }

        assertEquals(listOf("two.glsl"), closure.missing)
        assertEquals(setOf("a.glslp", "one.glsl"), closure.files.keys)
    }

    @Test
    fun `slang dependencies follow includes and skip a missing optional include`() {
        val files = mapOf(
            "crt/royale.slangp" to "shaders = 1\nshader0 = shaders/pass.slang\ntextures = Mask\nMask = mask.png",
            "crt/shaders/pass.slang" to "#version 450\n#include \"../include/common.h\"\n#pragma include_optional \"user.inc\"",
            "crt/include/common.h" to "#include \"gamma.inc\"",
            "crt/include/gamma.inc" to "float gamma;",
            "crt/mask.png" to "png"
        )

        val closure = ShaderDependencies.collect("crt/royale.slangp") { files[it]?.toByteArray() }

        assertEquals(emptyList<String>(), closure.missing)
        assertEquals(
            setOf("crt/royale.slangp", "crt/shaders/pass.slang", "crt/mask.png", "crt/include/common.h", "crt/include/gamma.inc"),
            closure.files.keys
        )
    }

    @Test
    fun `a slangp imports with its slang files and a zip lists slangp presets`() {
        val library = tempFolder.newFolder("sdcard", "slang-shaders")
        write(library, "crt/look.slangp", "shaders = 1\nshader0 = shaders/pass.slang")
        write(library, "crt/shaders/pass.slang", "#version 450\nvoid main() {}")
        val customDir = tempFolder.newFolder("custom")

        val result = ShaderFileImporter.import(File(library, "crt/look.slangp"), customDir)

        assertEquals(ShaderFileImporter.Result.Imported(listOf("look/look.slangp")), result)
        assertTrue(File(customDir, "look/shaders/pass.slang").isFile)
    }

    @Test
    fun `a single slang file is copied as a top-level shader`() {
        val file = tempFolder.newFile("glow.slang").apply { writeText("#version 450\nvoid main() {}") }
        val customDir = tempFolder.newFolder("custom")

        assertEquals(ShaderFileImporter.Result.Imported(listOf("glow.slang")), ShaderFileImporter.import(file, customDir))
    }

    @Test
    fun `a preset imports with every file it needs, keeping their layout`() {
        val library = tempFolder.newFolder("sdcard", "glsl-shaders")
        write(library, "crt/look.glslp", "shaders = 1\nshader0 = ../shared/pass.glsl\ntextures = Mask\nMask = mask.png")
        write(library, "shared/pass.glsl", "#include \"inc/common.inc\"\nvoid main() {}")
        write(library, "shared/inc/common.inc", "float x;")
        write(library, "crt/mask.png", "png")
        val customDir = tempFolder.newFolder("custom")

        val result = ShaderFileImporter.import(File(library, "crt/look.glslp"), customDir)

        assertEquals(ShaderFileImporter.Result.Imported(listOf("look/crt/look.glslp")), result)
        for (path in listOf("look/crt/look.glslp", "look/shared/pass.glsl", "look/shared/inc/common.inc", "look/crt/mask.png")) {
            assertTrue(path, File(customDir, path).isFile)
        }
    }

    @Test
    fun `a preset with missing files imports nothing and names them`() {
        val folder = tempFolder.newFolder("presets")
        write(folder, "broken.glslp", "shaders = 2\nshader0 = here.glsl\nshader1 = gone.glsl\ntextures = L\nL = lut.png")
        write(folder, "here.glsl", "void main() {}")
        val customDir = tempFolder.newFolder("custom")

        val result = ShaderFileImporter.import(File(folder, "broken.glslp"), customDir)

        assertEquals(ShaderFileImporter.Result.MissingFiles(listOf("gone.glsl", "lut.png")), result)
        assertEquals(0, customDir.listFiles()!!.size)
    }

    @Test
    fun `a single shader is copied to the top of the custom folder under a free name`() {
        val folder = tempFolder.newFolder("pick")
        write(folder, "scan.glsl", "void main() {}")
        val customDir = tempFolder.newFolder("custom")
        write(customDir, "scan.glsl", "already here")

        val result = ShaderFileImporter.import(File(folder, "scan.glsl"), customDir)

        assertEquals(ShaderFileImporter.Result.Imported(listOf("scan-2.glsl")), result)
        assertEquals("already here", File(customDir, "scan.glsl").readText())
    }

    @Test
    fun `an archive unpacks into a folder named after it and lists its presets`() {
        val archive = File(tempFolder.root, "pack.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            for ((name, text) in listOf("pack/b.glslp" to "shaders = 0", "pack/a/a.glslp" to "shaders = 0", "pack/x.glsl" to "x")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        val customDir = tempFolder.newFolder("custom")

        val result = ShaderFileImporter.import(archive, customDir)

        assertEquals(ShaderFileImporter.Result.Imported(listOf("pack/pack/a/a.glslp", "pack/pack/b.glslp")), result)
    }

    @Test
    fun `an archive escaping its folder or holding no presets imports nothing usable`() {
        val customDir = tempFolder.newFolder("custom")
        val escaping = File(tempFolder.root, "evil.zip")
        ZipOutputStream(escaping.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("../outside.glslp"))
            zip.write("shaders = 0".toByteArray())
            zip.closeEntry()
        }
        assertTrue(runCatching { ShaderFileImporter.import(escaping, customDir) }.isFailure)
        assertFalse(File(tempFolder.root, "outside.glslp").exists())

        val empty = File(tempFolder.root, "textures.zip")
        ZipOutputStream(empty.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("lut.png"))
            zip.write("png".toByteArray())
            zip.closeEntry()
        }
        assertEquals(ShaderFileImporter.Result.NoPresets, ShaderFileImporter.import(empty, customDir))
    }

    @Test
    fun `other file types are refused`() {
        val file = tempFolder.newFile("readme.txt")

        assertEquals(ShaderFileImporter.Result.Unsupported, ShaderFileImporter.import(file, tempFolder.newFolder("custom")))
    }

    private fun write(root: File, path: String, text: String) {
        val file = File(root, path)
        file.parentFile?.mkdirs()
        file.writeText(text)
    }
}
