package com.nendo.argosy.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceFactsTest {

    private fun label(manufacturer: String, model: String) = makerLabel(manufacturer) to modelLabel(manufacturer, model)

    @Test
    fun `real devices read as maker and model`() {
        assertEquals("AYN" to "Odin 3", label("ayn", "Odin3"))
        assertEquals("AYN" to "Thor", label("AYN", "AYN Thor"))
        assertEquals("Moorechip" to "Retroid Pocket 6", label("Moorechip", "Retroid Pocket 6"))
        assertEquals("AYN" to "Odin 3 Portal", label("ayn", "Odin3 Portal"))
    }

    @Test
    fun `a longer lowercase maker gets a capital`() {
        assertEquals("Samsung", makerLabel("samsung"))
    }

    @Test
    fun `model codes stay as written`() {
        assertEquals("SM-S916B", modelLabel("samsung", "SM-S916B"))
        assertEquals("RG556", modelLabel("Anbernic", "RG556"))
    }
}
