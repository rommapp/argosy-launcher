package com.nendo.argosy.libretro.shader

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderSourceTest {

    @Test
    fun `repository urls are accepted with or without scheme, www, git suffix and trailing slash`() {
        val expected = ShaderSource("Owner-1", "repo.name_2")
        for (url in listOf(
            "https://github.com/Owner-1/repo.name_2",
            "github.com/Owner-1/repo.name_2",
            "https://www.github.com/Owner-1/repo.name_2/",
            "  GitHub.com/Owner-1/repo.name_2.git  ",
            "https://github.com/Owner-1/repo.name_2.git/"
        )) {
            assertEquals(url, expected, ShaderSource.parseUrl(url))
        }
    }

    @Test
    fun `tree urls scope the source to a branch and a path`() {
        assertEquals(
            ShaderSource("owner", "repo", "main", ""),
            ShaderSource.parseUrl("https://github.com/owner/repo/tree/main")
        )
        assertEquals(
            ShaderSource("owner", "repo", "dev", "shaders/glsl"),
            ShaderSource.parseUrl("github.com/owner/repo/tree/dev/shaders/glsl/")
        )
    }

    @Test
    fun `anything else is rejected`() {
        for (input in listOf(
            "",
            "owner/repo",
            "http://github.com/owner/repo",
            "https://gitlab.com/owner/repo",
            "https://github.com/owner",
            "https://github.com/owner/",
            "https://github.com//repo",
            "https://github.com/owner/repo/blob/main/a.glslp",
            "https://github.com/owner/repo/tree",
            "https://github.com/owner/repo/tree/main/../secret",
            "https://github.com/owner/repo?tab=readme",
            "https://github.com/owner/repo#readme",
            "https://github.com/-owner/repo",
            "https://github.com/owner/re po",
            "https://evil.com/github.com/owner/repo",
            "https://github.com.evil.com/owner/repo"
        )) {
            assertNull(input, ShaderSource.parseUrl(input))
        }
    }

    @Test
    fun `the key ignores case, branch and path and recognises the built-in source`() {
        val a = ShaderSource("Owner", "Repo", "main", "x")
        val b = ShaderSource("owner", "repo")

        assertEquals(a.key, b.key)
        assertEquals("Owner/Repo", a.label)
        assertTrue(ShaderSource.parseUrl("https://github.com/LibRetro/GLSL-Shaders")!!.isLibretro)
        assertFalse(b.isLibretro)
    }

    @Test
    fun `libretro slang-shaders is a user source, only glsl-shaders is built in`() {
        val slang = ShaderSource.parseUrl("https://github.com/libretro/slang-shaders")

        assertEquals(ShaderSource("libretro", "slang-shaders"), slang)
        assertEquals(false, slang?.isLibretro)
        assertEquals("sources/libretro/slang-shaders", slang?.storageFolder)
        assertEquals(true, ShaderSource.parseUrl("github.com/libretro/glsl-shaders")?.isLibretro)
    }

    @Test
    fun `sources survive a persistence round trip`() {
        var stored = ""
        val store = ShaderSourceStore(read = { stored }, write = { stored = it })
        val sources = listOf(
            ShaderSource("alpha", "one"),
            ShaderSource("beta", "two", "dev", "glsl/handheld"),
            ShaderSource("Alpha", "One", "other"),
            ShaderSource.LIBRETRO
        )

        runBlocking { store.save(sources) }
        val loaded = runBlocking { store.load() }

        assertEquals(listOf(ShaderSource("alpha", "one"), ShaderSource("beta", "two", "dev", "glsl/handheld")), loaded)
    }

    @Test
    fun `unreadable or empty persisted sources read as none`() {
        assertEquals(emptyList<ShaderSource>(), ShaderSource.listFromJson(""))
        assertEquals(emptyList<ShaderSource>(), ShaderSource.listFromJson("{oops"))
        assertEquals(
            listOf(ShaderSource("a", "b")),
            ShaderSource.listFromJson("""[{"owner":"a","repo":"b"},{"owner":"","repo":"c"}]""")
        )
    }
}
