package com.nendo.argosy.ui.screens.media.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.gamesview.coverWidthDp
import com.nendo.argosy.ui.gamesview.gamesViewColumns
import com.nendo.argosy.ui.screens.media.MediaGridLook
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

class MediaGridActions(
    val onColumnsChanged: (Int) -> Unit,
    val onItemClick: (Int) -> Unit,
    val onItemLongClick: (Int) -> Unit,
    val onPosterLoaded: (String, Bitmap) -> Unit
)

/**
 * Posters laid out like the games view's grid. The column count is reported back, since the cursor
 * moves by rows. [focusedIndex] is negative while focus is elsewhere.
 */
@Composable
fun MediaPosterGrid(
    items: List<MediaItemUi>,
    focusedIndex: Int,
    gridState: LazyGridState,
    look: MediaGridLook,
    actions: MediaGridActions,
    modifier: Modifier = Modifier
) {
    val frame = ComponentDefaults.GamesView
    val padding = frame.contentPaddingDp.dp
    val gap = frame.gridGapDp.dp
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = gamesViewColumns(
            contentWidthDp = (maxWidth - padding * 2).value,
            coverWidthDp = look.density.coverWidthDp(),
            gapDp = frame.gridGapDp,
            minColumns = frame.minColumns
        )
        LaunchedEffect(columns) { actions.onColumnsChanged(columns) }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().scrollEdgeFade(gridState),
            contentPadding = PaddingValues(
                start = padding,
                end = padding,
                top = padding,
                bottom = withNavBarClearance(frame.contentBottomDp.dp)
            ),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            itemsIndexed(items, key = { _, item -> item.itemId }) { index, item ->
                val isFocused = index == focusedIndex
                MediaPosterCard(
                    item = item,
                    isFocused = isFocused,
                    look = look,
                    onClick = { actions.onItemClick(index) },
                    onLongClick = { actions.onItemLongClick(index) },
                    onPosterLoaded = actions.onPosterLoaded,
                    modifier = Modifier.zIndex(if (isFocused) 1f else 0f)
                )
            }
        }
    }
}
