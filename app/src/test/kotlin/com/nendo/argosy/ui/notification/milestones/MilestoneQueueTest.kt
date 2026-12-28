package com.nendo.argosy.ui.notification.milestones

import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneStep
import com.nendo.argosy.data.social.milestones.MilestoneStepKey
import com.nendo.argosy.data.social.milestones.ReachedMilestone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestoneQueueTest {

    private val queue = MilestoneQueue()

    private fun live(key: String, step: Int) = ReachedMilestone(key, key, step, step * 10, 3)

    private fun list(vararg unseen: Pair<String, List<Int>>) = MilestoneList(
        unseen.map { (key, steps) ->
            Milestone(key, key, "", "", 1, (1..3).map { MilestoneStep(it, it * 10, it <= steps.max(), isNew = it in steps) })
        }
    )

    private fun waiting(place: MilestonePlace = MilestonePlace.LAUNCHER) =
        queue.waitingFor(place).map { it.milestone.key to it.milestone.step }

    @Test
    fun `without root only built-in games and the launcher right after one get notices`() {
        val launcher = MilestoneStage(argosyVisible = true)
        assertNull(milestonePlace(launcher))
        assertEquals(MilestonePlace.LAUNCHER, milestonePlace(launcher.copy(afterBuiltInGame = true)))
        assertEquals(MilestonePlace.BUILT_IN_GAME, milestonePlace(MilestoneStage(builtInGameInFront = true)))
        assertNull(milestonePlace(MilestoneStage(otherGameRunning = true, canDrawOverApps = true)))
        assertNull(milestonePlace(launcher.copy(afterBuiltInGame = true, otherGameRunning = true)))
    }

    @Test
    fun `with root every game and every time in the launcher get them`() {
        val root = MilestoneStage(hasRoot = true, canDrawOverApps = true)
        assertEquals(MilestonePlace.LAUNCHER, milestonePlace(root.copy(argosyVisible = true)))
        assertEquals(MilestonePlace.OVER_GAME, milestonePlace(root.copy(otherGameRunning = true)))
        assertEquals(
            MilestonePlace.OVER_GAME,
            milestonePlace(root.copy(otherGameRunning = true, argosyVisible = true, gameOnOtherScreen = true))
        )
        assertEquals(MilestonePlace.LAUNCHER, milestonePlace(root.copy(otherGameRunning = true, argosyVisible = true)))
        assertNull(milestonePlace(root.copy(otherGameRunning = true, canDrawOverApps = false)))
        assertNull(milestonePlace(root))
    }

    @Test
    fun `without root a push counts only during a built-in game and shortly after one`() {
        assertTrue(MilestoneStage(hasRoot = true).takesPushes)
        assertTrue(MilestoneStage(builtInGameInFront = true).takesPushes)
        assertTrue(MilestoneStage(afterBuiltInGame = true).takesPushes)
        assertFalse(MilestoneStage(argosyVisible = true).takesPushes)
        assertFalse(MilestoneStage(otherGameRunning = true).takesPushes)
    }

    @Test
    fun `a push that never got its notice stays out of later ones until a higher step comes`() {
        queue.addReached(listOf(live("a", 1)))
        queue.leaveForCollection()

        queue.onList(list("a" to listOf(1)))
        assertTrue(waiting().isEmpty())
        queue.addReached(listOf(live("a", 2)))
        assertEquals(listOf("a" to 2), waiting())
    }

    @Test
    fun `the first notice counts what was reached before, not what is new`() {
        val steps = { reached: Int, new: Set<Int> -> (1..3).map { MilestoneStep(it, it * 10, it <= reached, isNew = it in new) } }
        val mixed = MilestoneList(
            listOf(
                Milestone("old", "old", "", "", 1, steps(2, emptySet())),
                Milestone("grown", "grown", "", "", 1, steps(2, setOf(2))),
                Milestone("new", "new", "", "", 1, steps(1, setOf(1))),
                Milestone("none", "none", "", "", 0, steps(0, emptySet()))
            )
        )

        assertEquals(listOf("old" to 2, "grown" to 1), mixed.alreadyReached().map { it.key to it.step })
        assertTrue(MilestoneList(emptyList()).alreadyReached().isEmpty())
    }

    @Test
    fun `a higher step takes the place of the one still waiting`() {
        queue.addReached(listOf(live("a", 1), live("b", 1)))
        queue.addReached(listOf(live("a", 2)))

        assertEquals(listOf("b" to 1, "a" to 2), waiting())
    }

    @Test
    fun `a missed milestone shows its highest step and marks them all`() {
        queue.onList(list("a" to listOf(1, 2)))

        val missed = queue.waitingFor(MilestonePlace.LAUNCHER).single()
        assertEquals(MilestoneMarking.BEFORE, missed.marking)
        assertEquals(2, missed.milestone.step)
        assertEquals(listOf(MilestoneStepKey("a", 1), MilestoneStepKey("a", 2)), missed.steps)
    }

    @Test
    fun `one seen on another device is no longer waiting`() {
        queue.onList(list("a" to listOf(1)))
        queue.onList(MilestoneList(emptyList()))

        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `a live milestone isn't doubled by the list and is marked only once shown`() {
        queue.addReached(listOf(live("a", 1)))
        assertTrue(queue.onList(list("a" to listOf(1))).isEmpty())
        assertEquals(listOf("a" to 1), waiting())

        queue.beginShowing(queue.waitingFor(MilestonePlace.LAUNCHER))
        assertTrue(queue.onList(list("a" to listOf(1))).isEmpty())
        queue.endShowing(named = 1, closed = false)

        assertEquals(listOf(MilestoneStepKey("a", 1)), queue.onList(list("a" to listOf(1))))
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `names left out in a game wait for the launcher and are not marked`() {
        queue.addReached(listOf(live("a", 1), live("b", 1)))
        queue.beginShowing(queue.waitingFor(MilestonePlace.BUILT_IN_GAME))
        queue.endShowing(named = 1, closed = false)

        assertTrue(waiting(MilestonePlace.BUILT_IN_GAME).isEmpty())
        assertEquals(listOf("b" to 1), waiting())
        assertEquals(listOf(MilestoneStepKey("a", 1)), queue.onList(list("a" to listOf(1), "b" to listOf(1))))
    }

    @Test
    fun `closing the notice lets the rest go without marking them`() {
        queue.addReached(listOf(live("a", 1), live("b", 1)))
        queue.beginShowing(queue.waitingFor(MilestonePlace.LAUNCHER))
        queue.endShowing(named = 1, closed = true)

        assertEquals(listOf(MilestoneStepKey("a", 1)), queue.onList(list("a" to listOf(1), "b" to listOf(1))))
        assertTrue(waiting().isEmpty())

        queue.onList(list("b" to listOf(1, 2)))
        assertEquals(listOf("b" to 2), waiting())
    }

    @Test
    fun `after a restart nothing that was shown or closed comes again, and the shown ones are marked`() {
        queue.addReached(listOf(live("a", 1), live("b", 1)))
        queue.beginShowing(queue.waitingFor(MilestonePlace.LAUNCHER))
        queue.endShowing(named = 1, closed = true)

        val restarted = MilestoneQueue().apply { restore(queue.record) }

        assertEquals(listOf(MilestoneStepKey("a", 1)), restarted.onList(list("a" to listOf(1), "b" to listOf(1))))
        assertTrue(restarted.waitingFor(MilestonePlace.LAUNCHER).isEmpty())
        restarted.onList(list("a" to listOf(1, 2)))
        assertEquals(listOf(2), restarted.waitingFor(MilestonePlace.LAUNCHER).map { it.milestone.step })
    }

    @Test
    fun `another account knows nothing of a notice that was still showing`() {
        queue.addReached(listOf(live("a", 1)))
        queue.beginShowing(queue.waitingFor(MilestonePlace.LAUNCHER))
        queue.clear()
        queue.endShowing(named = 1, closed = false)

        assertTrue(queue.record.shown.isEmpty())
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `a notice that was never seen puts everything back`() {
        queue.addReached(listOf(live("a", 1), live("b", 1)))
        queue.beginShowing(queue.waitingFor(MilestonePlace.LAUNCHER))
        queue.endShowing(named = 0, closed = false)

        assertEquals(listOf("a" to 1, "b" to 1), waiting())
        assertTrue(queue.onList(list("a" to listOf(1), "b" to listOf(1))).isEmpty())
    }

    @Test
    fun `only what this device marked is shown`() {
        queue.onList(list("a" to listOf(1), "b" to listOf(1, 2)))
        val claimed = queue.waitingFor(MilestonePlace.LAUNCHER)

        val kept = keepMarked(claimed, listOf(MilestoneStepKey("a", 1), MilestoneStepKey("b", 1)))

        assertEquals(listOf("a"), kept.map { it.milestone.key })
        assertEquals(MilestoneMarking.DONE, kept.single().marking)
    }
}
