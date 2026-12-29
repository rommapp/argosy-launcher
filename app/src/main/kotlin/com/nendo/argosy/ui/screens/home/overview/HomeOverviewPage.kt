package com.nendo.argosy.ui.screens.home.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.cardart.UnnamedCardLine
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.components.GridFocusedScroll
import com.nendo.argosy.ui.components.SectionCard
import com.nendo.argosy.ui.components.SectionCardUi
import com.nendo.argosy.ui.components.sectionCardColumns
import com.nendo.argosy.ui.components.withArt
import com.nendo.argosy.ui.home.sections.homeSectionName
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.HomeViewModel
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
internal fun HomeOverviewPage(
    uiState: HomeUiState,
    arts: Map<HomeSectionKey, CardArt>,
    viewModel: HomeViewModel,
    sidePadding: Dp,
    bottomInset: Dp,
    onConfirm: () -> Unit,
    onHold: () -> Unit
) {
    val tokens = ComponentDefaults.LibraryLanding
    val gridState = rememberLazyGridState()
    val cards = remember(uiState.availableRows) { uiState.overviewCards() }
    val onCards = if (uiState.layoutKind == HomeLayoutKind.AUTO_GRID) {
        uiState.gamesFocus.onGames
    } else {
        uiState.carouselRow == CarouselFocusRow.COVERS
    }
    val hasFocus = onCards && !uiState.appBarFocused
    val focusForTap = { index: Int ->
        viewModel.gamesLayout.navigator.focusGames()
        viewModel.focusForTap(index)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = sectionCardColumns((maxWidth - sidePadding * 2).value)
        LaunchedEffect(columns) { viewModel.overview.setColumns(columns) }
        GridFocusedScroll(gridState = gridState, focusedIndex = uiState.focusedGameIndex)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(
                start = sidePadding,
                end = sidePadding,
                top = tokens.contentPaddingDp.dp,
                bottom = bottomInset + ComponentDefaults.GamesView.contentBottomDp.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(tokens.cellGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.cellGapDp.dp),
            modifier = Modifier.fillMaxSize().scrollEdgeFade(gridState)
        ) {
            itemsIndexed(items = cards, key = { _, card -> card.section.key.value }) { index, card ->
                SectionCard(
                    card = uiState.sectionCard(card.section, arts),
                    isFocused = hasFocus && index == uiState.focusedGameIndex,
                    isHeld = false,
                    onClick = { if (focusForTap(index)) onConfirm() },
                    onLongClick = {
                        focusForTap(index)
                        onHold()
                    },
                    modifier = Modifier.animateItem()
                )
            }
        }
        if (hasFocus && uiState.layoutKind != HomeLayoutKind.AUTO_GRID) {
            UnnamedCardLine(
                card = cards.getOrNull(uiState.focusedGameIndex)?.let { uiState.sectionCard(it.section, arts) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = sidePadding, bottom = bottomInset + Dimens.spacingMd)
            )
        }
    }
}

@Composable
internal fun HomeUiState.sectionCard(section: HomeSection, arts: Map<HomeSectionKey, CardArt>): SectionCardUi {
    val set = remember(section.key, this) { sectionSetOf(section.key) }
    return SectionCardUi(
        name = homeSectionName(section, layoutKind),
        countText = set?.let {
            val label = if (it.hasMedia) R.plurals.home_sections_card_title_count else R.plurals.home_sections_card_game_count
            groupedPluralResource(label, it.count, it.count)
        },
        glyph = section.key.icon.takeIf { section.platformSlug == null },
        platformSlug = section.platformSlug.orEmpty(),
        logoPath = platforms.firstOrNull { it.sectionKey == section.key }?.logoPath,
        covers = set?.covers.orEmpty()
    ).withArt(arts[section.key])
}
