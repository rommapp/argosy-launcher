package com.nendo.argosy.data.netplay

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class LinkIntroductionTest {

    private class Pipe(private val accepts: () -> Boolean) {
        val toHost = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 64)
        val toGuest = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 64)

        fun link(mine: MutableSharedFlow<NetplayPacket>, theirs: MutableSharedFlow<NetplayPacket>) = object : RoomLink {
            override val userId = "partner"
            override val incoming = mine
            override suspend fun send(packet: NetplayPacket) {
                if (accepts()) theirs.emit(NetplayPacket.deserialize(packet.serialize())!!)
            }
            override fun close() = Unit
        }
    }

    private fun meet(
        accepts: () -> Boolean = { true },
        hostAnswer: LinkAnswer = LinkAnswer.READY,
        guestAnswer: LinkAnswer = LinkAnswer.READY,
        guestClock: PlayerClock = NEW_YORK,
        check: (LinkIntroduction.Result, LinkIntroduction.Result) -> Unit
    ) = runTest(UnconfinedTestDispatcher()) {
        val pipe = Pipe(accepts)
        val host = async { LinkIntroduction(pipe.link(pipe.toHost, pipe.toGuest), RED, lowestNumber = 1, TOKYO).run { hostAnswer } }
        val guest = async { LinkIntroduction(pipe.link(pipe.toGuest, pipe.toHost), BLUE, lowestNumber = 3, guestClock).run { guestAnswer } }
        check(host.await(), guest.await())
    }

    @Test
    fun `both learn the other's game and give the match the same new number`() = meet { host, guest ->
        assertEquals(BLUE, (host as LinkIntroduction.Result.Ready).partner)
        assertEquals(RED, (guest as LinkIntroduction.Result.Ready).partner)
        assertEquals(listOf(3, 3), listOf(host.number, guest.number))
        assertEquals("each learns the other's own time, days apart or not", listOf(NEW_YORK, TOKYO), listOf(host.partnerClock, guest.partnerClock))
    }

    @Test
    fun `an impossible time ends it on both sides`() {
        for (clock in listOf(PlayerClock(0, 0), PlayerClock(NEW_YORK.seconds, 15 * 3600))) {
            meet(guestClock = clock) { host, guest ->
                val refusals = listOf(host, guest).map { it as LinkIntroduction.Result.Refused }
                assertEquals(listOf(LinkAnswer.IMPOSSIBLE_TIME, LinkAnswer.IMPOSSIBLE_TIME), refusals.map { it.answer })
                assertEquals(listOf(true, false), refusals.map { it.isOwnAnswer })
            }
        }
    }

    @Test
    fun `a bad connection only makes it slower`() {
        for (seed in 0 until 40) {
            val random = Random(seed)
            meet(accepts = { random.nextInt(3) != 0 }) { host, guest ->
                assertTrue("seed $seed", host is LinkIntroduction.Result.Ready && guest is LinkIntroduction.Result.Ready)
            }
        }
    }

    @Test
    fun `both hear who lacks the other's game`() = meet(guestAnswer = LinkAnswer.NO_GAME) { host, guest ->
        assertFalse((host as LinkIntroduction.Result.Refused).isOwnAnswer)
        assertTrue((guest as LinkIntroduction.Result.Refused).isOwnAnswer)
        assertEquals(listOf(LinkAnswer.NO_GAME, LinkAnswer.NO_GAME), listOf(host.answer, guest.answer))
    }

    @Test
    fun `a partner who never answers ends it`() = meet(accepts = { false }) { host, guest ->
        assertEquals(listOf(LinkIntroduction.Result.NoAnswer, LinkIntroduction.Result.NoAnswer), listOf(host, guest))
    }

    private companion object {
        val RED = LinkGameCard("Red", 1, "gb", "aa", 1_048_576, "core")
        val BLUE = LinkGameCard("Blue", null, "gb", "bb", 1_048_576, "core")
        val TOKYO = PlayerClock(1_798_459_200, 9 * 3600)
        val NEW_YORK = PlayerClock(1_798_459_200 - 3 * 86_400, -5 * 3600)
    }
}
