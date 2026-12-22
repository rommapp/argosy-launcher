package com.nendo.argosy.data.emulator.config.binding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RetroArchCfgTest {

    @Test
    fun `parse reads unquoted values, skips comments and keeps the last line of a key`() {
        val text = """
            # comment = "ignored"
            input_player1_joypad_index = "0"
            video_driver = gl
            input_player1_joypad_index = "2"
        """.trimIndent()

        val values = RetroArchCfg.parse(text)

        assertEquals("2", values["input_player1_joypad_index"])
        assertEquals("gl", values["video_driver"])
        assertFalse(values.containsKey("# comment"))
    }

    @Test
    fun `set replaces a key in place and leaves every other line alone`() {
        val text = "a = \"1\"\r\ninput_player1_joypad_index = \"0\"\r\nb = \"2\"\r\n"

        val after = RetroArchCfg.set(text, mapOf("input_player1_joypad_index" to "3"))

        assertEquals("a = \"1\"\r\ninput_player1_joypad_index = \"3\"\r\nb = \"2\"\r\n", after)
    }

    @Test
    fun `set appends a missing key with the file's line ending`() {
        val text = "a = \"1\"\r\n"

        val after = RetroArchCfg.set(text, mapOf("android_input_disconnect_workaround" to "true"))

        assertEquals("a = \"1\"\r\nandroid_input_disconnect_workaround = \"true\"\r\n", after)
    }

    @Test
    fun `set with a null value removes every line of the key`() {
        val text = "input_plays_as_device_1 = \"2\"\na = \"1\"\ninput_plays_as_device_1 = \"3\"\n"

        val after = RetroArchCfg.set(text, mapOf("input_plays_as_device_1" to null))

        assertEquals("a = \"1\"\n", after)
    }

    @Test
    fun `a written value reads back as written`() {
        val values = mapOf("input_device" to "Argosy P1", "input_vendor_id" to "57796")

        val parsed = RetroArchCfg.parse(RetroArchCfg.render(values))

        assertEquals(values, parsed)
    }
}
