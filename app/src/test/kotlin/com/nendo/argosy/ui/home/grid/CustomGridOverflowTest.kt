package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.TileEditMode
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test

private const val RESIDENT_ID = 1L
private const val NEIGHBOUR_ID = 2L
private const val HELD_ID = 3L
private const val NEXT_LEFT_ID = 4L
private const val NEXT_RIGHT_ID = 5L

/**
 * A held tile dropped onto a full page keeps its spot, and the resident it covers moves to the next
 * page with room.
 */
class CustomGridOverflowTest {

    private val repository = mockk<HomeTileRepository>(relaxed = true)

    private fun tile(
        id: Long,
        page: Int,
        column: Int,
        row: Int,
        kind: HomeGridKind = HomeGridKind.PAGED
    ) = HomeTile(
        id = id,
        pageIndex = page,
        rect = TileRect(column, row),
        target = HomeTileTargetRef.Game(id),
        kind = kind
    )

    private var state = CustomGridState(columns = 2, rows = 1, storedPages = 2)

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = repository,
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private fun dropHeldOnto(page: Int, rect: TileRect) {
        state = state.copy(
            page = page,
            cell = GridCell(rect.columnIndex, rect.rowIndex),
            editMode = TileEditMode.MOVE,
            editingTileId = HELD_ID,
            editingRect = rect,
            editingPage = page
        )
        coordinator.commitEdit()
    }

    @Test
    fun `the held tile wins its spot and the covered resident moves to the next page`() {
        state = state.copy(
            tiles = listOf(tile(RESIDENT_ID, 0, 0, 0), tile(NEIGHBOUR_ID, 0, 1, 0), tile(HELD_ID, 1, 0, 0))
        )

        dropHeldOnto(page = 0, rect = TileRect(0, 0))

        coVerify(exactly = 1) { repository.move(match { it.id == HELD_ID }, TileRect(0, 0), 0) }
        coVerify(exactly = 1) { repository.move(match { it.id == RESIDENT_ID }, TileRect(0, 0), 1) }
        coVerify(exactly = 0) { repository.move(match { it.id == NEIGHBOUR_ID }, any(), any()) }
    }

    @Test
    fun `a full next page sends the covered resident to a new page`() {
        state = state.copy(
            storedPages = 3,
            tiles = listOf(
                tile(RESIDENT_ID, 0, 0, 0),
                tile(NEIGHBOUR_ID, 0, 1, 0),
                tile(NEXT_LEFT_ID, 1, 0, 0),
                tile(NEXT_RIGHT_ID, 1, 1, 0),
                tile(HELD_ID, 2, 0, 0)
            )
        )

        dropHeldOnto(page = 0, rect = TileRect(0, 0))

        coVerify(exactly = 1) { repository.move(match { it.id == HELD_ID }, TileRect(0, 0), 0) }
        coVerify(exactly = 1) { repository.move(match { it.id == RESIDENT_ID }, TileRect(0, 0), 2) }
        coVerify(exactly = 0) { repository.move(match { it.id == NEXT_LEFT_ID }, any(), any()) }
        coVerify(exactly = 0) { repository.move(match { it.id == NEXT_RIGHT_ID }, any(), any()) }
    }

    @Test
    fun `a resident with room on its own page moves within it and nothing leaves the page`() {
        state = state.copy(
            rows = 2,
            tiles = listOf(tile(RESIDENT_ID, 0, 0, 0), tile(HELD_ID, 1, 0, 0))
        )

        dropHeldOnto(page = 0, rect = TileRect(0, 0))

        coVerify(exactly = 2) { repository.move(any(), any(), any()) }
        coVerify(exactly = 1) { repository.move(match { it.id == HELD_ID }, TileRect(0, 0), 0) }
        coVerify(exactly = 1) { repository.move(match { it.id == RESIDENT_ID }, TileRect(1, 0), 0) }
    }

    @Test
    fun `a scrolling grid never moves a tile off page zero`() {
        state = CustomGridState(
            columns = 2,
            rows = 2,
            scrollAxis = HomeScrollAxis.VERTICAL,
            tiles = listOf(
                tile(RESIDENT_ID, 0, 0, 0, HomeGridKind.SCROLL),
                tile(HELD_ID, 0, 0, 1, HomeGridKind.SCROLL)
            )
        )

        dropHeldOnto(page = 0, rect = TileRect(0, 0))

        coVerify(exactly = 1) { repository.move(match { it.id == HELD_ID }, TileRect(0, 0), 0) }
        coVerify(exactly = 0) { repository.move(any(), any(), match { it != 0 }) }
    }
}
