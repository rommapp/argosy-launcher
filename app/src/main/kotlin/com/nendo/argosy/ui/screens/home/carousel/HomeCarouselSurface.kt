package com.nendo.argosy.ui.screens.home.carousel

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.domain.model.CarouselDataLevel
import com.nendo.argosy.ui.common.LocalLauncherChrome
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.homeRowFallback
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionSpec

private val Tokens = ComponentDefaults.HomeCarousel

/**
 * Everything the carousel draws, mapped from the Home state. [coversActive] is true while the cover
 * row holds focus, and [showsData] false is the dual-screen control screen. [isPage] is a section
 * whose placeholder fills the room under the section list.
 */
data class CarouselSurfaceState(
    val sectionLabels: List<String>,
    val sectionIndex: Int,
    val sectionsFocused: Boolean,
    val row: CarouselRowSnapshot,
    val coversActive: Boolean,
    val info: CarouselInfo?,
    val focusedTitle: String?,
    val showsData: Boolean,
    val isPage: Boolean = false
)

/**
 * The name the section list shows for [row]: a pinned collection or media library by its own
 * name, anything else as the breadcrumb names it. Blank for a row worded by a string resource.
 */
fun HomeUiState.carouselSectionLabel(row: HomeRow): String = when (row) {
    is HomeRow.PinnedRegular -> row.name
    is HomeRow.PinnedVirtual -> row.name
    is HomeRow.MediaLibrary -> mediaLibraries.getOrNull(row.index)?.name ?: shortLabelFor(row)
    else -> shortLabelFor(row)
}

@Composable
internal fun rememberCarouselSurfaceState(uiState: HomeUiState, showsData: Boolean): CarouselSurfaceState {
    val rows = uiState.availableRows
    val labels = rows.map { row ->
        row.shortLabelRes?.let { stringResource(it) } ?: uiState.carouselSectionLabel(row)
    }
    val items = if (uiState.isOverview || homeRowFallback(uiState) != null) emptyList() else uiState.currentItems
    val level = uiState.carouselConfig.dataLevel
    return remember(
        labels, rows, uiState.currentRow, items, uiState.focusedGameIndex, uiState.carouselRow,
        uiState.appBarFocused, level, showsData
    ) {
        carouselSurfaceState(
            labels = labels,
            sectionIndex = rows.indexOf(uiState.currentRow).coerceAtLeast(0),
            rowKey = uiState.currentRow.toString(),
            items = items,
            focusedIndex = uiState.focusedGameIndex,
            focusRow = uiState.carouselRow,
            dockFocused = uiState.appBarFocused,
            level = level,
            showsData = showsData
        ).copy(isPage = uiState.isOverview)
    }
}

/**
 * The carousel's drawn state for one section's [items] with [focusedIndex] under the cursor.
 * Neither focus row is active while [dockFocused].
 */
fun carouselSurfaceState(
    labels: List<String>,
    sectionIndex: Int,
    rowKey: String,
    items: List<HomeRowItem>,
    focusedIndex: Int,
    focusRow: CarouselFocusRow,
    dockFocused: Boolean,
    level: CarouselDataLevel,
    showsData: Boolean
): CarouselSurfaceState {
    val focusedItem = items.getOrNull(focusedIndex)
    val info = carouselInfoFor(focusedItem, level)
    return CarouselSurfaceState(
        sectionLabels = labels,
        sectionIndex = sectionIndex,
        sectionsFocused = focusRow == CarouselFocusRow.SECTIONS && !dockFocused,
        row = CarouselRowSnapshot(rowKey, items, focusedIndex),
        coversActive = focusRow == CarouselFocusRow.COVERS && !dockFocused,
        info = info.takeIf { showsData },
        focusedTitle = info?.title,
        showsData = showsData
    )
}

private class TravelTracker {
    private var last: CarouselPosition? = null
    private var travel = CarouselTravel()

    fun moveTo(position: CarouselPosition): CarouselTravel {
        if (position != last) {
            travel = carouselTravel(last, position)
            last = position
        }
        return travel
    }
}

@Composable
internal fun rememberCarouselTravel(uiState: HomeUiState): CarouselTravel {
    val tracker = remember { TravelTracker() }
    val rows = uiState.availableRows
    return tracker.moveTo(
        CarouselPosition(
            rowIndex = rows.indexOf(uiState.currentRow).coerceAtLeast(0),
            rowCount = rows.size,
            itemIndex = uiState.focusedGameIndex
        )
    )
}

@Composable
internal fun HomeCarouselSurface(
    state: CarouselSurfaceState,
    travel: CarouselTravel,
    style: CarouselCoverStyle,
    bottomInset: Dp,
    leaving: () -> Float,
    downloadIndicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    actions: CarouselCoverActions,
    onSelectSection: (Int) -> Unit,
    placeholder: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val barInset by animateDpAsState(
        targetValue = LocalNavBarOverlayInset.current,
        animationSpec = motionSpec(tween<Dp>(Tokens.coverMoveMs, easing = Motion.argosyEase)),
        label = "carousel-bar-inset"
    )
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
    ) {
        val geometry = carouselGeometry(
            width = maxWidth.value,
            height = maxHeight.value,
            bottomInset = bottomInset.value,
            showsData = state.showsData,
            coverAspect = LocalBoxArtStyle.current.aspectRatio,
            overlayInset = barInset.value
        )
        val reserve = Tokens.coverGlowReserveDp.dp
        val sectionTravel = Tokens.launchSectionTravelDp.dp
        val dataTravel = Tokens.launchDataTravelDp.dp
        val rowTravel = Tokens.launchRowTravelDp.dp
        val sectionLeft = (geometry.edge - Tokens.sectionLabelPadHDp).coerceAtLeast(0f)
        val sectionWidth = sectionWidthBeforeStatusPill(
            fullWidth = geometry.sectionWidth,
            left = sectionLeft,
            top = geometry.sectionTop,
            height = geometry.sectionHeight,
            origin = origin
        )

        CarouselSectionList(
            labels = state.sectionLabels,
            currentIndex = state.sectionIndex,
            focused = state.sectionsFocused,
            onSelect = onSelectSection,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = sectionLeft.dp, y = geometry.sectionTop.dp)
                .size(sectionWidth.dp, geometry.sectionHeight.dp)
                .graphicsLayer {
                    val gone = leaving()
                    translationY = -gone * sectionTravel.toPx()
                    alpha = 1f - gone
                }
        )

        if (state.isPage) {
            Box(modifier = Modifier.padding(top = (geometry.sectionTop + geometry.sectionHeight).dp)) { placeholder() }
            return@BoxWithConstraints
        }

        if (state.showsData) {
            val dataRoom = geometry.coverFloor - geometry.restingCoverHeight - geometry.dataTop - Tokens.blockGapDp
            CarouselInfoColumn(
                info = state.info,
                travel = travel,
                titleRoom = dataRoom.coerceAtLeast(0f).dp.takeIf { homeTitleComesFirst(maxWidth.value, maxHeight.value) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = geometry.dataLeft.dp, y = geometry.dataTop.dp)
                    .width(geometry.dataWidth.dp)
                    .heightIn(max = dataRoom.coerceAtLeast(0f).dp)
                    .graphicsLayer {
                        val gone = leaving()
                        translationX = -gone * dataTravel.toPx()
                        alpha = 1f - gone
                    }
            )
        }

        CarouselCoverRow(
            row = state.row,
            travelY = travel.y,
            geometry = geometry,
            active = state.coversActive,
            style = style,
            downloadIndicatorFor = downloadIndicatorFor,
            actions = actions,
            placeholder = placeholder,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(y = geometry.coverRowTop.dp - reserve)
                .graphicsLayer {
                    val gone = leaving()
                    translationY = gone * rowTravel.toPx()
                    alpha = 1f - gone
                }
        )

        if (!state.showsData && state.focusedTitle != null) {
            NameLine(
                title = state.focusedTitle,
                position = state.row.focusedIndex + 1,
                count = state.row.items.size,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = geometry.edge.dp,
                        end = geometry.edge.dp,
                        bottom = geometry.nameLineBottom.dp
                    )
                    .graphicsLayer { alpha = 1f - leaving() }
            )
        }
    }
}

@Composable
internal fun sectionWidthBeforeStatusPill(
    fullWidth: Float,
    left: Float,
    top: Float,
    height: Float,
    origin: Offset
): Float {
    val chrome = LocalLauncherChrome.current ?: return fullWidth
    val unit = LocalDensity.current.density
    val windowTop = origin.y + top * unit
    val pillLeft = chrome.leftInWindowPx(NoticeCorner.TOP_END, windowTop, windowTop + height * unit)
    return carouselSectionWidth(
        sectionWidth = fullWidth,
        sectionLeft = left,
        obstacleLeft = pillLeft?.let { (it - origin.x) / unit },
        gap = Tokens.sectionGapDp.toFloat()
    )
}

@Composable
private fun NameLine(title: String, position: Int, count: Int, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Tokens.controlNameGapDp.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = title,
            style = type.sectionTitle,
            fontWeight = FontWeight.Bold,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Text(
            text = stringResource(R.string.home_carousel_position, position, count),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}
