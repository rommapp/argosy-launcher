package com.nendo.argosy.data.emulator.definitions

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsoncTest {

    @Test
    fun `comment markers inside strings are kept`() {
        val json = Jsonc.toJson(
            """{ "url": "https://example.com/a//b", "block": "/* not a comment */", "quote": "say \"//hi\"" }"""
        )

        val root = JSONObject(json)
        assertEquals("https://example.com/a//b", root.getString("url"))
        assertEquals("/* not a comment */", root.getString("block"))
        assertEquals("say \"//hi\"", root.getString("quote"))
    }

    @Test
    fun `line and block comments are removed and line breaks kept`() {
        val text = """
            {
              // a line comment
              "a": 1, /* a block
              comment over lines */ "b": 2
            }
        """.trimIndent()

        val json = Jsonc.toJson(text)

        assertEquals(text.count { it == '\n' }, json.count { it == '\n' })
        assertEquals(text.length, json.length)
        val root = JSONObject(json)
        assertEquals(1, root.getInt("a"))
        assertEquals(2, root.getInt("b"))
    }

    @Test
    fun `trailing commas in objects and arrays are accepted`() {
        val root = JSONObject(Jsonc.toJson("""{ "list": [1, 2, ], "nested": { "x": "y", /* c */ }, }"""))

        assertEquals(2, root.getJSONArray("list").length())
        assertEquals("y", root.getJSONObject("nested").getString("x"))
        assertEquals(2, root.length())
    }

    @Test
    fun `a comma inside a string is not a trailing comma`() {
        val root = JSONObject(Jsonc.toJson("""{ "a": ",", "b": [","] }"""))

        assertEquals(",", root.getString("a"))
        assertEquals(",", root.getJSONArray("b").getString(0))
    }

    @Test
    fun `a syntax error reports the line and column of the original text`() {
        val text = "{\n  // comment\n  \"a\": 1,\n  \"b\" 2\n}"

        val error = EmulatorDefinitionLoader.parseFile("broken.jsonc", text, DefinitionTier.Trusted).errors.single()

        assertEquals(DefinitionErrorCode.INVALID_JSON, error.code)
        val (line, column) = error.detail.orEmpty().split(':').map { it.toInt() }
        assertEquals(4, line)
        assertTrue("column $column", column in 3..9)
    }

    @Test
    fun `the bundled asset keeps its length and line breaks and parses`() {
        val text = BundledEmulatorDefinitions.text()

        val json = Jsonc.toJson(text)

        assertEquals(text.length, json.length)
        assertEquals(text.count { it == '\n' }, json.count { it == '\n' })
        assertTrue(json.lines().none { it.trimStart().startsWith("//") })
        assertTrue(JSONObject(json).getJSONArray("emulators").length() > 0)
    }

    @Test
    fun `a trailing comma followed by a line comment is dropped`() {
        val root = JSONObject(Jsonc.toJson("{\n  \"a\": [1, // one\n  ],\n  \"b\": 2, // two\n}"))

        assertEquals(1, root.getJSONArray("a").length())
        assertEquals(2, root.getInt("b"))
    }

    @Test
    fun `position counts lines and columns from one`() {
        assertEquals("1:1", Jsonc.position("abc", 0))
        assertEquals("2:3", Jsonc.position("ab\ncde", 5))
    }

    @Test
    fun `a jsonc user file loads like a json one`() {
        val text = """
            {
              // Fractal for Wii U
              "schemaVersion": 1,
              "id": "custom-wiiu-fractal",
              "displayName": "Fractal",
              "platforms": ["wiiu",],
              "packageName": "dev.dfd.fractal", /* the store build */
              "downloadUrl": "https://example.com/fractal//releases",
            }
        """.trimIndent()

        val parsed = EmulatorDefinitionLoader.parseFile("fractal.jsonc", text, DefinitionTier.User(null))

        assertTrue("Unexpected errors: ${parsed.errors}", parsed.errors.isEmpty())
        assertEquals("https://example.com/fractal//releases", parsed.emulators.single().downloadUrl)
    }
}
