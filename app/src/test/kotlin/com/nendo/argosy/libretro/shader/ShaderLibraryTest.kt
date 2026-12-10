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
    fun `a tree response yields its blob paths and the presets among them`() {
        val library = ShaderLibrary.fromTreeJson(tree("abc123", TREE_PATHS), fetchedAt = 5L)

        assertEquals("abc123", library.sha)
        assertEquals(5L, library.fetchedAt)
        assertEquals(TREE_PATHS.filterNot { it == "crt" }, library.files)
        assertEquals(
            listOf("crt/crt-geom.glslp", "crt/presets/crt-royale-fake.glslp", "handheld/gameboy.glslp"),
            library.presets
        )
    }

    @Test
    fun `a truncated tree is refused`() {
        val json = tree("abc", listOf("crt/a.glslp")).replace("\"truncated\":false", "\"truncated\":true")

        assertThrows(IllegalStateException::class.java) { ShaderLibrary.fromTreeJson(json, 0L) }
    }

    @Test
    fun `paths resolve exactly, then ignoring case, else not at all`() {
        val library = ShaderLibrary("sha", 0L, listOf("handheld/shaders/LCD-Grid.glsl"))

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
        assertEquals(listOf("crt/a.glslp"), offline.presets)
    }

    @Test
    fun `without a cache a failed request is reported`() {
        val cacheFile = File(tempFolder.root, "tree.json")

        assertThrows(IOException::class.java) {
            store(cacheFile, now = { 0L }) { throw IOException("offline") }.load()
        }
    }

    @Test
    fun `a corrupt cache is treated as missing`() {
        val cacheFile = File(tempFolder.root, "tree.json").apply { writeText("{not json") }

        assertEquals("fresh", store(cacheFile, now = { 0L }) { tree("fresh", emptyList()) }.load().sha)
    }

    private fun store(cacheFile: File, now: () -> Long, fetch: () -> String) =
        ShaderLibraryStore(cacheFile = cacheFile, ttlMillis = TTL, now = now, fetchTree = fetch)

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
