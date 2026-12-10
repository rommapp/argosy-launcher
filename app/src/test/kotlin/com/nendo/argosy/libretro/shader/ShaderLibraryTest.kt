package com.nendo.argosy.libretro.shader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ShaderLibraryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `a tree response yields its blob paths and the libretro presets among them`() {
        val library = ShaderLibrary.fromTreeJson(tree("abc123", TREE_PATHS), ref = "c0ffee", fetchedAt = 5L)

        assertEquals("abc123", library.sha)
        assertEquals("c0ffee", library.ref)
        assertEquals(5L, library.fetchedAt)
        assertEquals(TREE_PATHS.filterNot { it == "crt" }, library.files)
        assertEquals(
            listOf("crt/crt-geom.glslp", "crt/presets/crt-royale-fake.glslp", "handheld/gameboy.glslp"),
            library.presetsFor(ShaderSource.LIBRETRO)
        )
    }

    @Test
    fun `a user source lists root presets and only those inside its scope path`() {
        val library = ShaderLibrary.fromTreeJson(tree("t", TREE_PATHS), ref = "r", fetchedAt = 0L)

        assertEquals(
            listOf("crt/crt-geom.glslp", "crt/presets/crt-royale-fake.glslp", "handheld/gameboy.glslp", "nearest.glslp"),
            library.presetsFor(ShaderSource("someone", "shaders"))
        )
        assertEquals(
            listOf("crt/crt-geom.glslp", "crt/presets/crt-royale-fake.glslp"),
            library.presetsFor(ShaderSource("someone", "shaders", "main", "crt"))
        )
        assertEquals(emptyList<String>(), library.presetsFor(ShaderSource("someone", "shaders", "main", "crt/shaders")))
    }

    @Test
    fun `slangp presets are listed beside glslp presets for every source`() {
        val paths = listOf(
            "crt/crt-royale.slangp", "crt/shaders/crt-royale/pass1.slang", "crt/CRT-Geom.SLANGP",
            "handheld/lcd.glslp", "root.slangp"
        )
        val library = ShaderLibrary("t", "r", 0L, paths)

        assertEquals(
            listOf("crt/CRT-Geom.SLANGP", "crt/crt-royale.slangp", "handheld/lcd.glslp", "root.slangp"),
            library.presetsFor(ShaderSource("libretro", "slang-shaders"))
        )
        assertEquals(
            listOf("crt/CRT-Geom.SLANGP", "crt/crt-royale.slangp", "handheld/lcd.glslp"),
            library.presetsFor(ShaderSource.LIBRETRO)
        )
    }

    @Test
    fun `a truncated tree is refused`() {
        val json = tree("abc", listOf("crt/a.glslp")).replace("\"truncated\":false", "\"truncated\":true")

        assertThrows(IllegalStateException::class.java) { ShaderLibrary.fromTreeJson(json, "r", 0L) }
    }

    @Test
    fun `paths resolve exactly, then ignoring case, else not at all`() {
        val library = ShaderLibrary("sha", "ref", 0L, listOf("handheld/shaders/LCD-Grid.glsl"))

        assertEquals("handheld/shaders/LCD-Grid.glsl", library.resolve("handheld/shaders/LCD-Grid.glsl"))
        assertEquals("handheld/shaders/LCD-Grid.glsl", library.resolve("handheld/shaders/lcd-grid.glsl"))
        assertNull(library.resolve("handheld/shaders/missing.glsl"))
    }

    @Test
    fun `a fresh cache is served without a request`() {
        val cacheFile = File(tempFolder.root, "tree.json")
        var requests = 0
        val store = store(cacheFile, now = { 1_000L }) { requests++; tree("first", listOf("crt/a.glslp")) }

        assertEquals("first", store.load().sha)
        assertEquals("first", store(cacheFile, now = { 1_500L }) { requests++; tree("second", emptyList()) }.load().sha)
        assertEquals(1, requests)
    }

    @Test
    fun `the tree is fetched for the commit the ref request returns and pinned to it`() {
        val cacheFile = File(tempFolder.root, "tree.json")
        var treeRef: String? = null
        val library = ShaderLibraryStore(
            cacheFile = cacheFile,
            ttlMillis = TTL,
            now = { 0L },
            fetchRef = { "deadbeef\n" },
            fetchTree = { ref -> treeRef = ref; tree("t", listOf("crt/a.glslp")) }
        ).load()

        assertEquals("deadbeef", treeRef)
        assertEquals("deadbeef", library.ref)
        assertEquals("deadbeef", ShaderLibrary.fromJson(cacheFile.readText()).ref)
    }

    @Test
    fun `a stale cache is refreshed and the new tree is cached`() {
        val cacheFile = File(tempFolder.root, "tree.json")
        store(cacheFile, now = { 0L }) { tree("old", listOf("crt/a.glslp")) }.load()

        val refreshed = store(cacheFile, now = { TTL }) { tree("new", listOf("crt/b.glslp")) }.load()

        assertEquals("new", refreshed.sha)
        assertEquals(TTL, refreshed.fetchedAt)
        assertEquals("new", ShaderLibrary.fromJson(cacheFile.readText()).sha)
    }

    @Test
    fun `a failed refresh falls back to the cache whatever its age`() {
        val cacheFile = File(tempFolder.root, "tree.json")
        store(cacheFile, now = { 0L }) { tree("cached", listOf("crt/a.glslp")) }.load()

        val offline = store(cacheFile, now = { TTL * 10 }) { throw IOException("HTTP 403 rate limited") }.load()

        assertEquals("cached", offline.sha)
        assertEquals(listOf("crt/a.glslp"), offline.presetsFor(ShaderSource.LIBRETRO))
    }

    @Test
    fun `without a cache a failed request is reported`() {
        val cacheFile = File(tempFolder.root, "tree.json")

        assertThrows(IOException::class.java) {
            store(cacheFile, now = { 0L }) { throw IOException("offline") }.load()
        }
    }

    @Test
    fun `a corrupt cache, or one written before commits were pinned, is treated as missing`() {
        val corrupt = File(tempFolder.root, "tree.json").apply { writeText("{not json") }
        assertEquals("fresh", store(corrupt, now = { 0L }) { tree("fresh", emptyList()) }.load().sha)

        val unpinned = File(tempFolder.root, "old-tree.json").apply {
            writeText("""{"sha":"old","fetchedAt":0,"files":["crt/a.glslp"]}""")
        }
        assertEquals("fresh", store(unpinned, now = { 1L }) { tree("fresh", emptyList()) }.load().sha)
    }

    @Test
    fun `each source caches its tree in its own file`() {
        val owner = ShaderSource("Owner", "Repo")

        assertEquals("glsl-shaders-tree.json", ShaderSource.LIBRETRO.cacheFileName)
        assertEquals("sources/Owner/Repo-tree.json", owner.cacheFileName)
        assertEquals("glsl-shaders", ShaderSource.LIBRETRO.storageFolder)
        assertEquals("sources/Owner/Repo", owner.storageFolder)
    }

    private fun store(cacheFile: File, now: () -> Long, fetch: () -> String) =
        ShaderLibraryStore(
            cacheFile = cacheFile,
            ttlMillis = TTL,
            now = now,
            fetchRef = { "ref" },
            fetchTree = { fetch() }
        )

    private fun tree(sha: String, paths: List<String>): String {
        val entries = paths.joinToString(",") { path ->
            val type = if (path.contains('.')) "blob" else "tree"
            """{"path":"$path","mode":"100644","type":"$type","sha":"x"}"""
        }
        return """{"sha":"$sha","url":"u","tree":[$entries],"truncated":false}"""
    }

    private companion object {
        const val TTL = 7L * 24 * 60 * 60 * 1000
        val TREE_PATHS = listOf(
            "crt",
            "crt/crt-geom.glslp",
            "crt/shaders/crt-geom.glsl",
            "crt/presets/crt-royale-fake.glslp",
            "handheld/gameboy.glslp",
            "handheld/resources/palette.png",
            "nearest.glslp"
        )
    }
}
