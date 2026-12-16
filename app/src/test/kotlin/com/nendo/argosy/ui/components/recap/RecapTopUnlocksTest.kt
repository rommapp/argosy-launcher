package com.nendo.argosy.ui.components.recap

import com.nendo.argosy.domain.model.SessionUnlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RecapTopUnlocksTest {

    private fun unlock(id: String, points: Int?, game: String, day: Long) = SessionUnlock(
        badgeId = id,
        title = id,
        points = points,
        badgePath = "",
        isHardcore = false,
        unlockedAt = Instant.EPOCH.plusSeconds(day * 86_400L),
        description = null,
        type = null,
        gameTitle = game
    )

    private fun ids(unlocks: List<SessionUnlock>) = unlocks.map { it.badgeId }

    @Test
    fun `the three with the most points lead, most points first`() {
        val picked = RecapTopUnlocks.pick(
            listOf(
                unlock("five", 5, "A", 1),
                unlock("fifty", 50, "A", 2),
                unlock("ten", 10, "A", 3),
                unlock("twentyfive", 25, "A", 4)
            )
        )

        assertEquals(listOf("fifty", "twentyfive", "ten"), ids(picked))
    }

    @Test
    fun `a tie that overfills the slots favours a game not yet picked`() {
        val picked = RecapTopUnlocks.pick(
            listOf(
                unlock("top", 50, "A", 1),
                unlock("a-new", 10, "A", 9),
                unlock("a-newer", 10, "A", 10),
                unlock("b", 10, "B", 2),
                unlock("c", 10, "C", 3)
            )
        )

        assertEquals(listOf("top", "c", "b"), ids(picked))
    }

    @Test
    fun `the mirror arrangement picks the same games whatever the list order`() {
        val unlocks = listOf(
            unlock("c", 10, "C", 3),
            unlock("b", 10, "B", 2),
            unlock("a-newer", 10, "A", 10),
            unlock("a-new", 10, "A", 9),
            unlock("top", 50, "A", 1)
        )

        assertEquals(listOf("top", "c", "b"), ids(RecapTopUnlocks.pick(unlocks)))
    }

    @Test
    fun `a tie game diversity does not settle goes to the most recent`() {
        val picked = RecapTopUnlocks.pick(
            listOf(
                unlock("old", 10, "A", 1),
                unlock("mid", 10, "A", 2),
                unlock("new", 10, "A", 3),
                unlock("newest", 10, "A", 4)
            )
        )

        assertEquals(listOf("newest", "new", "mid"), ids(picked))
    }

    @Test
    fun `a tie that fits is not reordered for diversity`() {
        val picked = RecapTopUnlocks.pick(
            listOf(
                unlock("a1", 10, "A", 5),
                unlock("a2", 10, "A", 4),
                unlock("b", 10, "B", 1)
            )
        )

        assertEquals(listOf("a1", "a2", "b"), ids(picked))
    }

    @Test
    fun `more points never loses a slot to diversity`() {
        val picked = RecapTopUnlocks.pick(
            listOf(
                unlock("a25", 25, "A", 1),
                unlock("a20", 20, "A", 2),
                unlock("a15", 15, "A", 3),
                unlock("b10", 10, "B", 9)
            )
        )

        assertEquals(listOf("a25", "a20", "a15"), ids(picked))
    }

    @Test
    fun `unlocks without points rank last and a short month shows what it has`() {
        val picked = RecapTopUnlocks.pick(listOf(unlock("none", null, "A", 2), unlock("one", 1, "B", 1)))

        assertEquals(listOf("one", "none"), ids(picked))
        assertTrue(RecapTopUnlocks.pick(emptyList()).isEmpty())
    }
}
