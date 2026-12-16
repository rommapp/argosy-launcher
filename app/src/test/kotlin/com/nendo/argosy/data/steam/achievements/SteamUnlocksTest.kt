package com.nendo.argosy.data.steam.achievements

import `in`.dragonbra.javasteam.types.KeyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SteamUnlocksTest {

    private fun node(name: String, vararg children: KeyValue) =
        KeyValue(name).apply { this.children.addAll(children) }

    private fun bit(index: Int, apiName: String, vararg descriptions: KeyValue) = node(
        index.toString(),
        KeyValue("name", apiName),
        node("display", node("desc", *descriptions))
    )

    private fun schema(vararg bits: KeyValue) = node("480", node("stats", node("7", node("bits", *bits))))

    private fun read(
        value: Int?,
        times: List<Int>?,
        vararg bits: KeyValue,
        language: String = "german"
    ) = unlocksOf(
        schema = schema(*bits),
        valueByStat = value?.let { mapOf(7 to it) }.orEmpty(),
        unlockTimesByStat = times?.let { mapOf(7 to it) }.orEmpty(),
        language = language
    )

    @Test
    fun `each bit of the stat is one achievement with its own date`() {
        val unlocks = read(0b101, listOf(1_600_000_000, 0, 1_700_000_000), bit(0, "A"), bit(1, "B"), bit(2, "C"))

        assertEquals(1_600_000_000L, unlocks.getValue("A").unlockedAtSeconds)
        assertFalse(unlocks.getValue("B").isUnlocked)
        assertEquals(1_700_000_000L, unlocks.getValue("C").unlockedAtSeconds)
    }

    @Test
    fun `an unlock without a date is earned with the date unknown`() {
        val unlock = read(0b1, listOf(0), bit(0, "A")).getValue("A")

        assertTrue(unlock.isUnlocked)
        assertNull(unlock.unlockedAtSeconds)
    }

    @Test
    fun `an achievement taken back keeps no date`() {
        val unlock = read(0, listOf(1_600_000_000), bit(0, "A")).getValue("A")

        assertFalse(unlock.isUnlocked)
        assertNull(unlock.unlockedAtSeconds)
    }

    @Test
    fun `a stat Steam sends no value for goes by its dates`() {
        val unlocks = read(null, listOf(1_600_000_000, 0), bit(0, "A"), bit(1, "B"))

        assertTrue(unlocks.getValue("A").isUnlocked)
        assertFalse(unlocks.getValue("B").isUnlocked)
    }

    @Test
    fun `the last bit of a stat is read like any other`() {
        val unlocks = read(Int.MIN_VALUE, List(32) { if (it == 31) 1_600_000_000 else 0 }, bit(30, "A"), bit(31, "B"))

        assertFalse(unlocks.getValue("A").isUnlocked)
        assertEquals(1_600_000_000L, unlocks.getValue("B").unlockedAtSeconds)
    }

    @Test
    fun `a description comes in the asked language and falls back to English`() {
        val german = KeyValue("german", "Hallo")
        val english = KeyValue("english", "Hello")

        assertEquals("Hallo", read(0, null, bit(0, "A", german, english)).getValue("A").description)
        assertEquals("Hello", read(0, null, bit(0, "A", english)).getValue("A").description)
        assertNull(read(0, null, bit(0, "A")).getValue("A").description)
    }

    @Test
    fun `every app language maps to a Steam language`() {
        val expected = mapOf(
            "en" to "english", "fr" to "french", "es" to "spanish", "es-MX" to "latam", "de" to "german",
            "zh-Hans" to "schinese", "zh-Hant" to "tchinese", "zh-TW" to "tchinese", "zh-CN" to "schinese",
            "ru" to "russian", "hi" to "english", "pt-BR" to "brazilian", "pt-PT" to "portuguese"
        )

        assertEquals(expected, expected.keys.associateWith { steamLanguageOf(Locale.forLanguageTag(it)) })
    }

    @Test
    fun `an icon address needs a file name`() {
        assertNull(steamIconUrl(400, ""))
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steamcommunity/public/images/apps/400/abc.jpg",
            steamIconUrl(400, "abc.jpg")
        )
    }
}
