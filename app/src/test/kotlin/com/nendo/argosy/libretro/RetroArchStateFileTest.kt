package com.nendo.argosy.libretro

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RetroArchStateFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val snes = "#!s9xsnp:0014".toByteArray() + ByteArray(823_407 - 13) { it.toByte() }

    private fun block(name: String, data: ByteArray, size: Int = data.size): ByteArray =
        name.toByteArray() + ByteArray(4) { (size shr (8 * it)).toByte() } + data + ByteArray((8 - data.size % 8) % 8)

    private fun wrapped(vararg blocks: ByteArray): ByteArray =
        blocks.fold("RASTATE".toByteArray() + 1) { file, block -> file + block } + block("END ", ByteArray(0))

    @Test
    fun `the state from the report comes out as the core wrote it`() {
        val file = wrapped(block("MEM ", snes))

        assertEquals("the size the reporter's log shows", 823_432, file.size)
        assertArrayEquals(snes, RetroArchStateFile.coreStateIn(file))
    }

    @Test
    fun `blocks before and after the core's state are passed over`() {
        val file = wrapped(block("ACHV", ByteArray(5) { 9 }), block("MEM ", snes), block("RPLY", ByteArray(3)))

        assertArrayEquals(snes, RetroArchStateFile.coreStateIn(file))
    }

    @Test
    fun `a plain state is returned untouched`() {
        assertSame(snes, RetroArchStateFile.coreStateIn(snes))
        val empty = ByteArray(0)
        assertSame(empty, RetroArchStateFile.coreStateIn(empty))
    }

    @Test
    fun `a damaged file is returned untouched`() {
        val cutShort = wrapped(block("MEM ", snes)).copyOf(5_000)
        val hugeSize = wrapped(block("MEM ", ByteArray(8), size = -1))
        val noCoreState = wrapped(block("ACHV", ByteArray(8)))
        val emptyCoreState = wrapped(block("MEM ", ByteArray(0)))
        val headerOnly = "RASTATE".toByteArray() + 1

        listOf(cutShort, hugeSize, noCoreState, emptyCoreState, headerOnly).forEach {
            assertSame(it, RetroArchStateFile.coreStateIn(it))
        }
    }

    @Test
    fun `another NES core's state is still refused inside a RetroArch file`() {
        val file = temp.newFile("game.state").apply { writeBytes(wrapped(block("MEM ", "FCSX".toByteArray() + ByteArray(20)))) }

        assertEquals("fceumm", LibretroStateFormat.writerOf(LibretroStateFormat.headerOf(file)))
        assertTrue(LibretroStateFormat.readableBy("fceumm", file))
        assertFalse(LibretroStateFormat.readableBy("nestopia", file))
    }

    @Test
    fun `the header of a plain or tiny file is its first bytes`() {
        val plain = temp.newFile("plain.state").apply { writeBytes(snes) }
        val tiny = temp.newFile("tiny.state").apply { writeBytes(byteArrayOf(1, 2)) }

        assertArrayEquals("#!s9".toByteArray(), LibretroStateFormat.headerOf(plain))
        assertArrayEquals(byteArrayOf(1, 2), LibretroStateFormat.headerOf(tiny))
    }
}
