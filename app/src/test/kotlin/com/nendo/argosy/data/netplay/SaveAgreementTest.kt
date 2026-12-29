package com.nendo.argosy.data.netplay

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SaveAgreementTest {

    @get:Rule val temporary = TemporaryFolder()

    private class Killed : RuntimeException()

    /** Counts what one device does, and dies or goes silent at a chosen step. */
    private class Steps(private val dieAt: Int?) {
        var taken = 0
            private set
        var isDead = false
            private set

        fun take() {
            if (isDead) throw Killed()
            if (taken++ == dieAt) {
                isDead = true
                throw Killed()
            }
        }
    }

    private class Device(isHost: Boolean, folder: File, private val steps: Steps, private val send: (Device, LockstepPacket.Save) -> Unit) {
        val files = AgreedSaveFiles(folder)
        private val watched = object : AgreedSaves by files {
            override fun prepare(moment: SaveMoment) = around { files.prepare(moment) }
            override fun decide(moment: SaveMoment) = around { files.decide(moment) }
            override fun decidePrepared(frame: Long) = around { files.decidePrepared(frame) }
        }
        val agreement = SaveAgreement(isHost, watched) { packet ->
            steps.take()
            send(this, packet)
        }

        private fun around(action: () -> Unit) {
            steps.take()
            action()
            steps.take()
        }

        fun run(action: SaveAgreement.() -> Unit) {
            if (steps.isDead) return
            try {
                agreement.action()
            } catch (_: Killed) {
                Unit
            }
        }
    }

    private class Result(val host: AgreedSaveFiles, val guest: AgreedSaveFiles, val packets: Int, val hostSteps: Int, val guestSteps: Int)

    private var matches = 0

    /** Plays two moments, one prepared while the other is still being decided. */
    private fun play(cutAt: Int? = null, hostDiesAt: Int? = null, guestDiesAt: Int? = null, lose: (Int) -> Boolean = { false }): Result {
        val folder = temporary.newFolder("match${matches++}")
        val wire = ArrayDeque<Pair<Device, LockstepPacket.Save>>()
        var sent = 0
        val put = { from: Device, packet: LockstepPacket.Save ->
            val number = sent++
            if ((cutAt == null || number < cutAt) && !lose(number)) wire += from to packet
        }
        val hostSteps = Steps(hostDiesAt)
        val guestSteps = Steps(guestDiesAt)
        val host = Device(isHost = true, File(folder, "host"), hostSteps, put)
        val guest = Device(isHost = false, File(folder, "guest"), guestSteps, put)
        fun deliver(count: Int) = repeat(count) {
            val (from, packet) = wire.removeFirstOrNull() ?: return@repeat
            (if (from === host) guest else host).run { onPacket(packet) }
        }
        for ((frame, before) in listOf(100L to 1, 400L to 20)) {
            guest.run { onMoment(momentOf(frame, "guest")) }
            deliver(1)
            host.run { onMoment(momentOf(frame, "host")) }
            repeat(before) {
                guest.run { resend() }
                host.run { resend() }
                deliver(4)
            }
        }
        return Result(host.files, guest.files, sent, hostSteps.taken, guestSteps.taken)
    }

    private fun momentOf(frame: Long, owner: String) = SaveMoment(frame, checksum = frame * 7, save = "$owner$frame".toByteArray())

    private fun assertTogether(result: Result, case: String) {
        val decided = result.host.decidedFrame
        if (result.guest.preparedFrames.isEmpty()) {
            assertEquals(case, decided, result.guest.decidedFrame)
        } else {
            SaveAgreement.settle(result.guest, decided)
            assertEquals("$case, once settled", decided, result.guest.decidedFrame)
            assertTrue(case, result.guest.preparedFrames.isEmpty())
        }
        if (decided != null) {
            assertArrayEquals(case, "host$decided".toByteArray(), result.host.decidedSave())
            assertArrayEquals(case, "guest$decided".toByteArray(), result.guest.decidedSave())
        }
    }

    @Test
    fun `both devices end with the last saves and nothing in doubt`() {
        val result = play()
        assertEquals(400L, result.host.decidedFrame)
        assertEquals(400L, result.guest.decidedFrame)
        assertTrue(result.guest.preparedFrames.isEmpty())
        assertArrayEquals("guest400".toByteArray(), result.guest.decidedSave())
    }

    @Test
    fun `a connection cut after any packet never leaves one new and one old save`() {
        val packets = play().packets
        var doubts = 0
        for (cut in 0..packets) {
            val result = play(cutAt = cut)
            if (result.guest.preparedFrames.isNotEmpty()) doubts++
            assertTogether(result, "cut after $cut packets")
        }
        assertTrue("the guest is the one in doubt when the last word is lost", doubts > 0)
    }

    @Test
    fun `an app that dies at any step never leaves one new and one old save`() {
        val whole = play()
        for (step in 0..whole.hostSteps) assertTogether(play(hostDiesAt = step), "host died at step $step")
        for (step in 0..whole.guestSteps) assertTogether(play(guestDiesAt = step), "guest died at step $step")
    }

    @Test
    fun `a cut together with a death on either side never leaves one new and one old save`() {
        val whole = play()
        for (cut in 0..whole.packets) {
            for (step in 0..whole.hostSteps) assertTogether(play(cutAt = cut, hostDiesAt = step), "cut $cut, host died at $step")
            for (step in 0..whole.guestSteps) assertTogether(play(cutAt = cut, guestDiesAt = step), "cut $cut, guest died at $step")
        }
    }

    @Test
    fun `lost packets are sent again until both know`() {
        for (seed in 0 until 50) {
            val random = kotlin.random.Random(seed)
            val result = play(lose = { random.nextInt(3) == 0 })
            assertEquals(400L, result.host.decidedFrame)
            assertEquals(400L, result.guest.decidedFrame)
        }
    }

    @Test
    fun `the host never decides saves that differ from the guest's`() {
        val files = AgreedSaveFiles(temporary.newFolder())
        val sent = mutableListOf<LockstepPacket.Save>()
        val host = SaveAgreement(isHost = true, files) { sent += it }
        host.onMoment(momentOf(100, "host"))
        host.onPacket(LockstepPacket.SavePrepared(100, checksum = 1))
        assertNull(files.decidedFrame)
        assertTrue(sent.isEmpty())
        assertFalse(host.isSettled)
    }

    @Test
    fun `only the host knows that a save after the last agreed one counts for nobody`() {
        val host = SaveAgreement(isHost = true, AgreedSaveFiles(temporary.newFolder())) {}
        val guest = SaveAgreement(isHost = false, AgreedSaveFiles(temporary.newFolder())) {}
        assertFalse(host.hasUndecidedSave)
        listOf(host, guest).forEach { it.onMoment(momentOf(100, "either")) }
        assertEquals(listOf(true, false), listOf(host.hasUndecidedSave, guest.hasUndecidedSave))
        host.onPacket(LockstepPacket.SavePrepared(100, checksum = 700))
        assertFalse(host.hasUndecidedSave)
    }

    @Test
    fun `an unfinished file is not a save`() {
        val folder = temporary.newFolder()
        File(folder, "decided-9.sav.tmp").writeText("half")
        assertNull(AgreedSaveFiles(folder).decidedFrame)
    }
}
