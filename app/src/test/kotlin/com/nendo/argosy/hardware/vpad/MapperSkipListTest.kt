package com.nendo.argosy.hardware.vpad

import android.view.InputDevice
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MapperSkipListTest {

    private class FakeMapper(override var build: String? = "mapper 1") : MapperNames {
        val names = mutableListOf<String>()
        var calls = 0
        var keeps = true
        var answers = true

        override fun list(): List<String>? = names.toList().takeIf { answers }.also { calls++ }

        override fun add(name: String): Boolean {
            calls++
            if (keeps) names += name
            return true
        }

        override fun remove(name: String): Boolean {
            calls++
            names -= name
            return true
        }
    }

    private val dir = createTempDirectory("mapper_skip").toFile()
    private val mapper = FakeMapper()
    private fun skipList() = MapperSkipList(mapper, File(dir, "skip.json"))

    private val joyCons = MapperSkipList.JOY_CONS
    private val virtualPads = MapperSkipList.VIRTUAL_PADS

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `the Joy-Cons are listed always and the virtual pads only while they exist`() {
        skipList().sync(withVirtualPads = false)
        assertEquals(joyCons, mapper.names.toSet())

        skipList().sync(withVirtualPads = true)
        assertEquals(joyCons + virtualPads, mapper.names.toSet())

        skipList().sync(withVirtualPads = false)
        assertEquals(joyCons.sorted(), mapper.names.sorted())
    }

    @Test
    fun `an unknown build is asked nothing`() {
        mapper.build = null

        skipList().sync(withVirtualPads = true)

        assertEquals(0, mapper.calls)
    }

    @Test
    fun `names that were there before are neither added again nor removed`() {
        repeat(4) { mapper.names += "Argosy P1" }
        mapper.names += "Someone's Pad"

        skipList().sync(withVirtualPads = true)
        assertEquals(4, mapper.names.count { it == "Argosy P1" })
        skipList().sync(withVirtualPads = false)

        assertEquals(4, mapper.names.count { it == "Argosy P1" })
        assertTrue("Someone's Pad" in mapper.names)
        assertFalse("Argosy P2" in mapper.names)
    }

    @Test
    fun `a build that keeps no name isn't asked again until it changes`() {
        mapper.keeps = false
        skipList().sync(withVirtualPads = true)
        val asked = mapper.calls

        skipList().sync(withVirtualPads = true)
        assertEquals(asked, mapper.calls)

        mapper.build = "mapper 2"
        mapper.keeps = true
        skipList().sync(withVirtualPads = false)
        assertEquals(joyCons, mapper.names.toSet())
    }

    @Test
    fun `a mapper that doesn't answer is tried again`() {
        mapper.answers = false
        skipList().sync(withVirtualPads = false)
        assertTrue(mapper.names.isEmpty())

        mapper.answers = true
        skipList().sync(withVirtualPads = false)
        assertEquals(joyCons, mapper.names.toSet())
    }

    @Test
    fun `a held Joy-Con has to reconnect once its name is on the list, and stays held on an unknown build`() {
        val held = device(0x2020, 0x0111, "Nintendo Switch Right Joy-Con")
        assertEquals(HeldJoyCon.UNKNOWN, skipList().heldJoyCon(listOf(held)))

        skipList().sync(withVirtualPads = false)
        assertEquals(HeldJoyCon.RECONNECT, skipList().heldJoyCon(listOf(held)))

        mapper.build = null
        assertEquals(HeldJoyCon.UNKNOWN, skipList().heldJoyCon(listOf(held)))
    }

    @Test
    fun `a real Joy-Con or another held pad needs no word`() {
        val real = device(0x057e, 0x2007, "Nintendo Switch Right Joy-Con")
        val drum = device(0x2022, 0x3001, "Taiko Controller")

        assertNull(skipList().heldJoyCon(listOf(real, drum)))
    }

    private fun device(vendor: Int, product: Int, label: String): InputDevice = mockk {
        every { vendorId } returns vendor
        every { productId } returns product
        every { name } returns label
    }
}
