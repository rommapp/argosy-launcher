package com.nendo.argosy.data.emulator.cover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LaunchCoverTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameNative = LaunchCoverProfiles.forPackage("app.gamenative")!!

    @Test
    fun `the cover holds for the game only with a profile, root, one display and the default panel`() {
        val flags = listOf(true, false)
        for (profile in flags) for (rooted in flags) for (single in flags) for (default in flags) {
            assertEquals(
                "profile=$profile rooted=$rooted single=$single default=$default",
                profile && rooted && single && default,
                holdsUntilGameDraws(profile, rooted, single, default)
            )
        }
    }

    @Test
    fun `GameNative's game start line names the executable, spaces and apostrophes included`() {
        assertEquals(
            "MonsterHunterWorld.exe",
            gameNative.gameExecutable("I/XServerScreen(31637): I: Initiated CPU pinning for: MonsterHunterWorld.exe")
        )
        assertEquals(
            "TANUKI Pon's Summer.exe",
            gameNative.gameExecutable("1796698645.493 I/XServerScreen: I: Initiated CPU pinning for: TANUKI Pon's Summer.exe")
        )
    }

    @Test
    fun `other GameNative lines name no executable`() {
        assertNull(gameNative.gameExecutable("I/app.gamenative(31637): I: onDestinationChanged to xserver"))
        assertNull(gameNative.gameExecutable("I/PowerManager(31637): I: Container CPU list owns the game affinity"))
    }

    @Test
    fun `only listed emulators have a profile`() {
        assertNull(LaunchCoverProfiles.forPackage("org.citra.emu"))
        assertNull(LaunchCoverProfiles.forPackage(null))
    }

    @Test
    fun `the sample grid is centred and evenly spaced`() {
        val grid = coverSampleGrid(1920, 1080, 48)

        assertEquals(40 * 22, grid.size)
        assertEquals(SamplePoint(24, 36), grid.first())
        assertEquals(SamplePoint(1896, 1044), grid.last())
    }

    @Test
    fun `a surface smaller than the spacing has no grid`() {
        assertTrue(coverSampleGrid(40, 1080, 48).isEmpty())
        assertTrue(coverSampleGrid(0, 0, 48).isEmpty())
    }

    @Test
    fun `lit points are counted from a raw capture with the newer four word header`() {
        val capture = rawCapture(width = 4, height = 2, headerWords = 4, lit = setOf(1 to 0, 3 to 1, 0 to 1))

        RawScreenCapture.open(capture)!!.use { raw ->
            assertEquals(4, raw.width)
            assertEquals(2, raw.height)
            assertEquals(2, raw.countLit(listOf(SamplePoint(1, 0), SamplePoint(3, 1), SamplePoint(2, 0)), threshold = 40))
            assertEquals(0, raw.countLit(listOf(SamplePoint(9, 9)), threshold = 40))
        }
    }

    @Test
    fun `the older three word header reads the same pixels`() {
        val capture = rawCapture(width = 2, height = 2, headerWords = 3, lit = setOf(1 to 1))

        RawScreenCapture.open(capture)!!.use { raw ->
            assertEquals(1, raw.countLit(listOf(SamplePoint(0, 0), SamplePoint(1, 1)), threshold = 40))
        }
    }

    @Test
    fun `a dim pixel at the threshold is not lit`() {
        val capture = rawCapture(width = 1, height = 1, headerWords = 4, lit = setOf(0 to 0), litValue = 40)

        RawScreenCapture.open(capture)!!.use { raw ->
            assertEquals(0, raw.countLit(listOf(SamplePoint(0, 0)), threshold = 40))
        }
    }

    @Test
    fun `a truncated or missing capture is not read`() {
        val truncated = temp.newFile("short.raw").apply { writeBytes(header(4, 2, 4) + ByteArray(5)) }

        assertNull(RawScreenCapture.open(truncated))
        assertNull(RawScreenCapture.open(File(temp.root, "missing.raw")))
    }

    @Test
    fun `the hold drops for the first reason that applies`() {
        fun drop(
            inFront: Boolean = true,
            lit: Int = 0,
            darkSeen: Boolean = true,
            seen: Boolean = true,
            running: Boolean? = true,
            inputAge: Long? = null,
            heldFor: Long = 5_000L
        ) = coverDrop(
            inFront, lit, minLitPoints = 2, darkSeen = darkSeen, executableSeen = seen,
            executableRunning = running, newestInputAgeMs = inputAge, heldForMs = heldFor, capMs = 120_000L
        )

        assertNull(drop())
        assertNull(drop(lit = 1))
        assertEquals(CoverDrop.PICTURE, drop(lit = 2))
        assertNull(drop(lit = 40, darkSeen = false))
        assertEquals(CoverDrop.LEFT, drop(inFront = false, lit = 5))
        assertEquals(CoverDrop.EXITED, drop(running = false))
        assertNull(drop(seen = false, running = false))
        assertNull(drop(running = null))
        assertEquals(CoverDrop.INPUT, drop(inputAge = 4_999L))
        assertNull(drop(inputAge = 5_000L))
        assertEquals(CoverDrop.CAP, drop(heldFor = 120_000L))
        assertNull(drop(heldFor = 119_999L))
    }

    @Test
    fun `a tick reading collects log lines, the process count and the newest input`() {
        val reading = CoverTick.read(
            listOf(
                "LOG:1796698645.493 I: Initiated CPU pinning for: Megabonk.exe",
                "EXE:1",
                "AGE:481507",
                "AGE:2200",
                "AGE:not-a-number",
                "noise"
            )
        )

        assertEquals(listOf("1796698645.493 I: Initiated CPU pinning for: Megabonk.exe"), reading.logLines)
        assertEquals(1, reading.executableCount)
        assertEquals(2200L, reading.newestInputAgeMs)
    }

    @Test
    fun `an empty tick reads as unknown, not as an exited game`() {
        val reading = CoverTick.read(emptyList())

        assertNull(reading.executableCount)
        assertNull(reading.newestInputAgeMs)
        assertTrue(reading.logLines.isEmpty())
    }

    private fun rawCapture(
        width: Int,
        height: Int,
        headerWords: Int,
        lit: Set<Pair<Int, Int>>,
        litValue: Int = 200
    ): File {
        val pixels = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = (y * width + x) * 4
                val value = if ((x to y) in lit) litValue else 8
                pixels[offset] = value.toByte()
                pixels[offset + 1] = 8
                pixels[offset + 2] = 8
                pixels[offset + 3] = 0xFF.toByte()
            }
        }
        return temp.newFile().apply { writeBytes(header(width, height, headerWords) + pixels) }
    }

    private fun header(width: Int, height: Int, words: Int): ByteArray {
        val values = listOf(width, height, 1, 2).take(words)
        return values.flatMap { value -> (0 until 4).map { shift -> (value shr (shift * 8)).toByte() } }.toByteArray()
    }
}
