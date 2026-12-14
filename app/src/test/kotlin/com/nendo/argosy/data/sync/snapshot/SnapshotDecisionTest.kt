package com.nendo.argosy.data.sync.snapshot

import org.junit.Assert.assertEquals
import org.junit.Test

class SnapshotDecisionTest {

    private val a = SaveHashes("content-a", "identity-a")
    private val b = SaveHashes("content-b", "identity-b")
    private val aClockTicked = SaveHashes("content-a2", "identity-a")

    private fun point(id: Long, save: SaveHashes?) = SnapshotPoint(id, save)

    private fun chosen(id: Long, save: SaveHashes?) = SnapshotPoint(id, save, byChoice = true)

    @Test
    fun `the same bytes under another device's identity hash are clean, not a push`() {
        val aOtherIdentity = SaveHashes("content-a", "identity-a-other-device")
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(point(17, a), point(17, a), aOtherIdentity))
    }

    @Test
    fun `an untouched save behind a newer current downloads it instead of conflicting`() {
        val aOtherIdentity = SaveHashes("content-a", "identity-a-other-device")
        assertEquals(SnapshotAction.Download(17), SnapshotDecision.decide(point(16, a), point(17, b), aOtherIdentity))
    }

    @Test
    fun `a save changed on both sides still conflicts when neither hash matches held`() {
        val c = SaveHashes("content-c", "identity-c")
        assertEquals(SnapshotAction.Conflict(17), SnapshotDecision.decide(point(16, a), point(17, b), c))
    }

    @Test
    fun `a first sync adopts current when only the content hashes match`() {
        val bOtherIdentity = SaveHashes("content-b", "identity-b-other-device")
        assertEquals(SnapshotAction.Adopt(17), SnapshotDecision.decide(null, point(17, b), bOtherIdentity))
    }

    @Test
    fun `a restored older snapshot with clean files is kept, not replaced by current`() {
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(chosen(39, a), point(42, b), a))
    }

    @Test
    fun `a restored older snapshot played on pushes over current with it as parent`() {
        val c = SaveHashes("content-c", "identity-c")
        assertEquals(
            SnapshotAction.Push(expectedCurrentId = 42, parentSnapshotId = 39),
            SnapshotDecision.decide(chosen(39, a), point(42, b), c)
        )
    }

    @Test
    fun `a restored snapshot newer than a stale current listing still pushes onto current with it as parent`() {
        val c = SaveHashes("content-c", "identity-c")
        assertEquals(
            SnapshotAction.Push(expectedCurrentId = 39, parentSnapshotId = 42),
            SnapshotDecision.decide(chosen(42, b), point(39, a), c)
        )
    }

    @Test
    fun `an older snapshot held without a choice still downloads current`() {
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decide(point(39, a), point(42, b), a))
    }

    @Test
    fun `holding current with clean files does nothing`() {
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(point(41, a), point(41, a), a))
    }

    @Test
    fun `a clock-only change is not dirty`() {
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(point(41, a), point(41, a), aClockTicked))
    }

    @Test
    fun `holding current with dirty files pushes expecting current with it as parent`() {
        assertEquals(SnapshotAction.Push(41, parentSnapshotId = 41), SnapshotDecision.decide(point(41, a), point(41, a), b))
    }

    @Test
    fun `holding an older snapshot with clean files downloads current`() {
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decide(point(41, a), point(42, b), a))
    }

    @Test
    fun `holding an older snapshot with dirty files is a conflict`() {
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decide(point(41, a), point(42, b), aClockTicked.copy(identityHash = "identity-c")))
    }

    @Test
    fun `a push whose answer was lost adopts the current it created instead of conflicting`() {
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decide(point(41, a), point(42, b), b))
    }

    @Test
    fun `a dirty save matching current by content alone adopts it`() {
        val bOtherIdentity = SaveHashes("content-b", "identity-b-other-device")
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decide(point(41, a), point(42, b), bOtherIdentity))
    }

    @Test
    fun `a dirty save matching current by identity alone adopts it`() {
        val bClockTicked = SaveHashes("content-b2", "identity-b")
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decide(point(41, a), point(42, b), bClockTicked))
    }

    @Test
    fun `a dirty save against a current that has no save still conflicts`() {
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decide(point(41, a), point(42, null), b))
    }

    @Test
    fun `holding nothing with no files downloads current`() {
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decide(null, point(42, b), null))
    }

    @Test
    fun `holding nothing with files equal to current adopts it`() {
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decide(null, point(42, b), b))
    }

    @Test
    fun `holding nothing with files different from current is a conflict`() {
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decide(null, point(42, b), a))
    }

    @Test
    fun `holding nothing with files against a current that has no save is a conflict`() {
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decide(null, point(42, null), a))
    }

    @Test
    fun `a channel with no current and files on disk pushes expecting null`() {
        assertEquals(SnapshotAction.Push(null), SnapshotDecision.decide(null, null, a))
    }

    @Test
    fun `no current and no files does nothing`() {
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(null, null, null))
    }

    @Test
    fun `a save missing locally is refilled from current, never pushed`() {
        assertEquals(SnapshotAction.Download(41), SnapshotDecision.decide(point(41, a), point(41, a), null))
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decide(point(41, a), point(42, b), null))
    }

    @Test
    fun `a save missing locally while holding a chosen restore refills that restore`() {
        assertEquals(SnapshotAction.Download(39), SnapshotDecision.decide(chosen(39, a), point(42, b), null))
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decide(chosen(42, b), point(42, b), null))
    }

    @Test
    fun `a missing local save against a snapshot that carries none does nothing`() {
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(point(41, null), point(41, null), null))
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decide(chosen(39, null), point(42, b), null))
    }

    @Test
    fun `a first save on top of a snapshot without one is dirty`() {
        assertEquals(SnapshotAction.Push(41, parentSnapshotId = 41), SnapshotDecision.decide(point(41, null), point(41, null), a))
    }

    private val one = mapOf("1" to "s1")
    private val oneEdited = mapOf("1" to "s1b")
    private val two = mapOf("1" to "s1", "2" to "s2")

    private fun states(id: Long, slots: Map<String, String>?, hasSave: Boolean = false, byChoice: Boolean = false) =
        StatesPoint(id, slots, hasSave, byChoice)

    @Test
    fun `states alone start a channel`() {
        assertEquals(SnapshotAction.Push(null), SnapshotDecision.decideStates(null, null, one))
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decideStates(null, null, emptyMap()))
    }

    @Test
    fun `nothing held and a current this device has not seen`() {
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decideStates(null, states(42, one), emptyMap()))
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decideStates(null, states(42, one), one))
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decideStates(null, states(42, two), one))
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decideStates(null, states(42, one), two))
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decideStates(null, states(42, one), oneEdited))
    }

    @Test
    fun `states join a current that holds neither a save nor states for this core`() {
        assertEquals(SnapshotAction.Push(42, parentSnapshotId = 42), SnapshotDecision.decideStates(null, states(42, emptyMap()), one))
    }

    @Test
    fun `states are never replaced by a current that has a save but not them`() {
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decideStates(null, states(42, emptyMap(), hasSave = true), one))
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decideStates(null, states(42, two, hasSave = true), one))
    }

    @Test
    fun `holding current pushes changed states and leaves equal ones alone`() {
        assertEquals(SnapshotAction.Push(41, parentSnapshotId = 41), SnapshotDecision.decideStates(states(41, one), states(41, one), two))
        assertEquals(SnapshotAction.Push(41, parentSnapshotId = 41), SnapshotDecision.decideStates(states(41, two), states(41, two), one))
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decideStates(states(41, one), states(41, one), one))
        assertEquals(SnapshotAction.Download(41), SnapshotDecision.decideStates(states(41, one), states(41, one), emptyMap()))
    }

    @Test
    fun `a newer current replaces unchanged states and conflicts with changed ones`() {
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decideStates(states(41, one), states(42, two), one))
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decideStates(states(41, one), states(42, two), oneEdited))
        assertEquals(SnapshotAction.Download(42), SnapshotDecision.decideStates(states(41, one), states(42, two), emptyMap()))
    }

    @Test
    fun `states pushed when the answer was lost adopt the current they created`() {
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decideStates(states(41, one), states(42, two), two))
        assertEquals(SnapshotAction.Adopt(42), SnapshotDecision.decideStates(states(41, null), states(42, two), two))
    }

    @Test
    fun `held states that cannot be read count as changed`() {
        assertEquals(SnapshotAction.Conflict(42), SnapshotDecision.decideStates(states(41, null), states(42, two), one))
    }

    @Test
    fun `restored states stay until played on, then push over current`() {
        val restored = states(39, one, byChoice = true)
        assertEquals(SnapshotAction.Nothing, SnapshotDecision.decideStates(restored, states(42, two), one))
        assertEquals(SnapshotAction.Push(42, parentSnapshotId = 39), SnapshotDecision.decideStates(restored, states(42, two), oneEdited))
        assertEquals(SnapshotAction.Download(39), SnapshotDecision.decideStates(restored, states(42, two), emptyMap()))
    }
}
