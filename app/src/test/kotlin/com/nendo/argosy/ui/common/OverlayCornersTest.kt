package com.nendo.argosy.ui.common

import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.NoticeCorner.BOTTOM_END
import com.nendo.argosy.data.preferences.NoticeCorner.BOTTOM_START
import com.nendo.argosy.data.preferences.NoticeCorner.TOP_END
import com.nendo.argosy.data.preferences.NoticeCorner.TOP_START
import com.nendo.argosy.ui.common.OverlayKind.LAUNCH_STATUS
import com.nendo.argosy.ui.common.OverlayKind.NOTICES
import com.nendo.argosy.ui.common.OverlayKind.PLAYER_LIST
import com.nendo.argosy.ui.common.OverlayKind.SAVE_WRITTEN
import com.nendo.argosy.ui.common.OverlayKind.SCREEN_SET_PROMPT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayCornersTest {

    private val corners = NoticeCorner.entries

    private val launcherKinds = listOf(SCREEN_SET_PROMPT, NOTICES, LAUNCH_STATUS)
    private val inGameKinds = listOf(NOTICES, LAUNCH_STATUS, SAVE_WRITTEN)
    private val roomKinds = listOf(PLAYER_LIST) + inGameKinds
    private val surfaces = listOf(launcherKinds, inGameKinds, roomKinds)

    private fun arrangements(kinds: List<OverlayKind>): List<List<OverlayRequest>> =
        kinds.fold(listOf(emptyList<OverlayRequest>())) { prefixes, kind ->
            prefixes.flatMap { prefix -> corners.map { corner -> prefix + OverlayRequest(kind, corner) } }
        }

    private fun everyArrangement(): List<List<OverlayRequest>> = surfaces.flatMap(::arrangements)

    private fun List<OverlayRequest>.preferred(kind: OverlayKind): NoticeCorner = first { it.kind == kind }.preferred

    @Test
    fun `the arrangement space covers every preference combination on every surface`() {
        assertEquals(64, arrangements(launcherKinds).toSet().size)
        assertEquals(64, arrangements(inGameKinds).toSet().size)
        assertEquals(256, arrangements(roomKinds).toSet().size)
    }

    @Test
    fun `the kinds rank prompt, player list, notices, launch status, save mark`() {
        assertEquals(
            listOf(SCREEN_SET_PROMPT, PLAYER_LIST, NOTICES, LAUNCH_STATUS, SAVE_WRITTEN),
            OverlayKind.entries.toList()
        )
    }

    @Test
    fun `the player list keeps its corner and whatever wants it moves away, below the game overlay`() {
        corners.forEach { corner ->
            val reserve = ChromeReserve(gameOverlayDp = mapOf(corner to 48f))
            val placed = placeOverlays(roomKinds.map { OverlayRequest(it, corner) }, reserve)
            assertEquals(OverlayPlacement(corner, clearanceDp = 48f), placed[PLAYER_LIST])
            assertEquals(corner.acrossEdge(), placed[NOTICES]?.corner)
            assertEquals(roomKinds.toSet(), placed.keys)
        }
    }

    @Test
    fun `no two overlays ever share a corner and every overlay is placed`() {
        everyArrangement().forEach { requests ->
            val allocated = allocateOverlayCorners(requests)
            assertEquals("every overlay is placed for $requests", requests.size, allocated.size)
            assertEquals("corners are distinct for $requests", requests.size, allocated.values.toSet().size)
        }
    }

    @Test
    fun `the highest kind requested always gets the corner it asks for`() {
        everyArrangement().forEach { requests ->
            val top = requests.minBy { it.kind.ordinal }
            assertEquals("$requests", top.preferred, allocateOverlayCorners(requests)[top.kind])
        }
    }

    @Test
    fun `each overlay takes the first corner in its move order that no higher kind holds`() {
        everyArrangement().forEach { requests ->
            val allocated = allocateOverlayCorners(requests)
            requests.forEach { request ->
                val heldAbove = requests
                    .filter { it.kind.ordinal < request.kind.ordinal }
                    .mapNotNull { allocated[it.kind] }
                    .toSet()
                val expected = request.preferred.fallbackOrder().first { it !in heldAbove }
                assertEquals("${request.kind} in $requests", expected, allocated[request.kind])
            }
        }
    }

    @Test
    fun `a lower overlay never displaces a higher one`() {
        everyArrangement().forEach { requests ->
            val allocated = allocateOverlayCorners(requests)
            requests.indices.forEach { count ->
                val higher = requests.sortedBy { it.kind.ordinal }.take(count)
                val alone = allocateOverlayCorners(higher)
                alone.forEach { (kind, corner) -> assertEquals("$kind in $requests", corner, allocated[kind]) }
            }
        }
    }

    @Test
    fun `the order requests arrive in never changes the result`() {
        everyArrangement().forEach { requests ->
            val forward = allocateOverlayCorners(requests)
            assertEquals("$requests", forward, allocateOverlayCorners(requests.reversed()))
            assertEquals("$requests", forward, allocateOverlayCorners(requests.drop(1) + requests.take(1)))
        }
    }

    @Test
    fun `the screen set prompt moves notices off its corner, never the other way`() {
        corners.forEach { corner ->
            val allocated = allocateOverlayCorners(
                listOf(OverlayRequest(NOTICES, corner), OverlayRequest(SCREEN_SET_PROMPT, corner))
            )
            assertEquals(corner, allocated[SCREEN_SET_PROMPT])
            assertEquals(corner.acrossEdge(), allocated[NOTICES])
        }
    }

    @Test
    fun `the save mark gives way to the launch status line`() {
        corners.forEach { corner ->
            val withStatus = allocateOverlayCorners(
                listOf(OverlayRequest(SAVE_WRITTEN, corner), OverlayRequest(LAUNCH_STATUS, corner))
            )
            assertEquals(corner, withStatus[LAUNCH_STATUS])
            assertEquals(corner.acrossEdge(), withStatus[SAVE_WRITTEN])
        }
    }

    @Test
    fun `in game the launch status line moves only for notices, and then across the same edge`() {
        arrangements(inGameKinds).forEach { requests ->
            val notices = requests.preferred(NOTICES)
            val status = requests.preferred(LAUNCH_STATUS)
            val expected = if (status == notices) status.acrossEdge() else status
            assertEquals("$requests", expected, allocateOverlayCorners(requests)[LAUNCH_STATUS])
        }
    }

    @Test
    fun `in the launcher notices move only for the screen set prompt`() {
        arrangements(launcherKinds).forEach { requests ->
            val prompt = requests.preferred(SCREEN_SET_PROMPT)
            val notices = requests.preferred(NOTICES)
            val expected = if (notices == prompt) notices.acrossEdge() else notices
            assertEquals("$requests", expected, allocateOverlayCorners(requests)[NOTICES])
        }
    }

    @Test
    fun `every kind asking for one corner fills all four`() {
        corners.forEach { corner ->
            val allocated = allocateOverlayCorners(roomKinds.map { OverlayRequest(it, corner) })
            assertEquals(corners.toSet(), allocated.values.toSet())
            assertEquals(roomKinds.toSet(), allocated.keys)
        }
    }

    @Test
    fun `a held corner moves across the same edge first`() {
        val cases = mapOf(
            BOTTOM_START to BOTTOM_END,
            BOTTOM_END to BOTTOM_START,
            TOP_START to TOP_END,
            TOP_END to TOP_START
        )
        cases.forEach { (wanted, across) ->
            val allocated = allocateOverlayCorners(
                listOf(OverlayRequest(NOTICES, wanted), OverlayRequest(LAUNCH_STATUS, wanted))
            )
            assertEquals(across, allocated[LAUNCH_STATUS])
        }
    }

    @Test
    fun `with both sides of its edge held an overlay keeps its side on the opposite edge`() {
        val allocated = allocateOverlayCorners(
            listOf(
                OverlayRequest(NOTICES, BOTTOM_START),
                OverlayRequest(LAUNCH_STATUS, BOTTOM_START),
                OverlayRequest(SAVE_WRITTEN, BOTTOM_START)
            )
        )
        assertEquals(BOTTOM_START, allocated[NOTICES])
        assertEquals(BOTTOM_END, allocated[LAUNCH_STATUS])
        assertEquals(TOP_START, allocated[SAVE_WRITTEN])
    }

    @Test
    fun `the opposite edge comes before the remaining corner`() {
        val allocated = allocateOverlayCorners(
            listOf(
                OverlayRequest(NOTICES, BOTTOM_START),
                OverlayRequest(LAUNCH_STATUS, BOTTOM_END),
                OverlayRequest(SAVE_WRITTEN, BOTTOM_START)
            )
        )
        assertEquals(TOP_START, allocated[SAVE_WRITTEN])
    }

    @Test
    fun `every in-game overlay asking for one corner takes corners in rank order`() {
        val allocated = allocateOverlayCorners(inGameKinds.map { OverlayRequest(it, BOTTOM_START) })
        assertEquals(BOTTOM_START, allocated[NOTICES])
        assertEquals(BOTTOM_END, allocated[LAUNCH_STATUS])
        assertEquals(TOP_START, allocated[SAVE_WRITTEN])
    }

    @Test
    fun `the move order ends at the remaining corner`() {
        assertEquals(listOf(BOTTOM_START, BOTTOM_END, TOP_START, TOP_END), BOTTOM_START.fallbackOrder())
        assertEquals(listOf(BOTTOM_END, BOTTOM_START, TOP_END, TOP_START), BOTTOM_END.fallbackOrder())
        assertEquals(listOf(TOP_START, TOP_END, BOTTOM_START, BOTTOM_END), TOP_START.fallbackOrder())
        assertEquals(listOf(TOP_END, TOP_START, BOTTOM_END, BOTTOM_START), TOP_END.fallbackOrder())
    }

    @Test
    fun `an overlay alone always gets its own corner`() {
        OverlayKind.entries.forEach { kind ->
            corners.forEach { corner ->
                assertEquals(corner, allocateOverlayCorners(listOf(OverlayRequest(kind, corner)))[kind])
            }
        }
    }

    @Test
    fun `an absent overlay holds no corner`() {
        val allocated = allocateOverlayCorners(
            listOf(OverlayRequest(NOTICES, BOTTOM_END), OverlayRequest(SAVE_WRITTEN, BOTTOM_START))
        )
        assertEquals(setOf(NOTICES, SAVE_WRITTEN), allocated.keys)
        assertEquals(BOTTOM_START, allocated[SAVE_WRITTEN])
    }

    @Test
    fun `a kind requested twice keeps its first request`() {
        val allocated = allocateOverlayCorners(
            listOf(OverlayRequest(NOTICES, TOP_START), OverlayRequest(NOTICES, BOTTOM_END))
        )
        assertEquals(mapOf(NOTICES to TOP_START), allocated)
    }

    @Test
    fun `the default notice corner leaves the launch status line and the save mark where they ask to be`() {
        val allocated = allocateOverlayCorners(
            listOf(
                OverlayRequest(NOTICES, NoticeCorner.DEFAULT),
                OverlayRequest(LAUNCH_STATUS, BOTTOM_START)
            )
        )
        assertEquals(BOTTOM_END, allocated[NOTICES])
        assertEquals(BOTTOM_START, allocated[LAUNCH_STATUS])
        val saving = allocateOverlayCorners(
            listOf(
                OverlayRequest(NOTICES, NoticeCorner.DEFAULT),
                OverlayRequest(SAVE_WRITTEN, BOTTOM_START)
            )
        )
        assertEquals(BOTTOM_START, saving[SAVE_WRITTEN])
    }

    @Test
    fun `a corner's clearance is the larger of its chrome and the game overlay held there`() {
        val reserve = ChromeReserve(
            topStartDp = 30f,
            bottomDp = 48f,
            gameOverlayDp = mapOf(TOP_START to 20f, TOP_END to 64f, BOTTOM_START to 90f)
        )
        assertEquals(30f, reserve.clearanceDp(TOP_START), 0f)
        assertEquals(64f, reserve.clearanceDp(TOP_END), 0f)
        assertEquals(90f, reserve.clearanceDp(BOTTOM_START), 0f)
        assertEquals(48f, reserve.clearanceDp(BOTTOM_END), 0f)
    }

    @Test
    fun `notices shift below the game overlay in whichever corner they land`() {
        val reserve = ChromeReserve(gameOverlayDp = corners.associateWith { 40f + it.ordinal })
        everyArrangement().forEach { requests ->
            placeOverlays(requests, reserve).values.forEach { placement ->
                assertEquals(40f + placement.corner.ordinal, placement.clearanceDp, 0f)
            }
        }
    }

    @Test
    fun `a top end overlay in the launcher always clears the status capsule`() {
        val capsuleReserve = ChromeReserve(topEndDp = 72f, bottomDp = 48f)
        everyArrangement().forEach { requests ->
            placeOverlays(requests, capsuleReserve).forEach { (kind, placement) ->
                if (placement.corner == TOP_END) {
                    assertTrue(
                        "$kind at top end for $requests sits below the capsule",
                        placement.clearanceDp >= capsuleReserve.topEndDp
                    )
                }
            }
        }
    }

    @Test
    fun `a top start overlay on home always clears the breadcrumb`() {
        val breadcrumbReserve = ChromeReserve(topStartDp = 64f, topEndDp = 72f, bottomDp = 48f)
        everyArrangement().forEach { requests ->
            placeOverlays(requests, breadcrumbReserve).forEach { (kind, placement) ->
                if (placement.corner == TOP_START) {
                    assertTrue(
                        "$kind at top start for $requests sits below the breadcrumb",
                        placement.clearanceDp >= breadcrumbReserve.topStartDp
                    )
                }
            }
        }
    }

    @Test
    fun `every placement takes its clearance from its own corner's edge`() {
        val reserve = ChromeReserve(topStartDp = 30f, topEndDp = 72f, bottomDp = 48f)
        everyArrangement().forEach { requests ->
            val placed = placeOverlays(requests, reserve)
            assertEquals(allocateOverlayCorners(requests), placed.mapValues { it.value.corner })
            placed.values.forEach { placement ->
                val expected = when (placement.corner) {
                    TOP_START -> 30f
                    TOP_END -> 72f
                    BOTTOM_START, BOTTOM_END -> 48f
                }
                assertEquals(expected, placement.clearanceDp, 0f)
            }
        }
    }

    @Test
    fun `without chrome every placement sits on its edge`() {
        everyArrangement().forEach { requests ->
            placeOverlays(requests).values.forEach { assertEquals(0f, it.clearanceDp, 0f) }
        }
    }
}
