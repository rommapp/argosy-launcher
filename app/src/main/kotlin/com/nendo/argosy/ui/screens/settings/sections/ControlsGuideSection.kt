package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.controls.ControlsGuideView
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens

internal sealed class ControlsGuideItem(val key: String) {
    sealed class Row(key: String, @StringRes override val labelRes: Int) : ControlsGuideItem(key), SearchableSetting

    data object View : Row("controlsGuideView", R.string.controls_guide_view_title)
    data object Guide : ControlsGuideItem("controlsGuide")
    data object ChangeButtons : Row("controlsGuideChange", R.string.controls_guide_change_title)

    companion object {
        val ALL: List<ControlsGuideItem>
            get() = listOf(View, Guide, ChangeButtons)
    }
}

internal val controlsGuideLayout = SettingsLayout<ControlsGuideItem, ControlsState>(
    allItems = ControlsGuideItem.ALL,
    isFocusable = { it is ControlsGuideItem.Row },
    visibleWhen = { _, _ -> true },
    sectionOf = { "controls" },
    sectionTitleRes = { null }
)

internal fun controlsGuideMaxFocusIndex(controls: ControlsState): Int = controlsGuideLayout.maxFocusIndex(controls)

internal fun controlsGuideItemAtFocusIndex(index: Int, controls: ControlsState): ControlsGuideItem? =
    controlsGuideLayout.itemAtFocusIndex(index, controls)

internal fun controlsGuideSections(controls: ControlsState) = controlsGuideLayout.buildSections(controls)

@StringRes
private fun viewLabelRes(view: GameButtonView): Int = when (view) {
    GameButtonView.HOME -> R.string.controls_guide_view_home
    GameButtonView.LIBRARY -> R.string.controls_guide_view_library
    GameButtonView.COLLECTIONS -> R.string.controls_guide_view_collections
}

@Composable
fun ControlsGuideSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val controls = uiState.controls
    val visibleItems = remember(controls) { controlsGuideLayout.visibleItems(controls) }
    val sections = remember(controls) { controlsGuideLayout.buildSections(controls) }
    val guide = remember(controls) {
        ControlsGuideState(
            buttons = controls.gameButtons,
            view = controls.controlsGuideView,
            quickNavigation = controls.quickNavigation,
            selectLCombo = controls.selectLCombo,
            selectRCombo = controls.selectRCombo
        )
    }

    fun isFocused(item: ControlsGuideItem): Boolean =
        uiState.focusedIndex == controlsGuideLayout.focusIndexOf(item, controls)

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { controlsGuideLayout.focusToListIndex(it, controls) },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { false },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) { item ->
        when (item) {
            ControlsGuideItem.View -> SegmentedPreference(
                title = stringResource(R.string.controls_guide_view_title),
                options = GameButtonView.entries.map { stringResource(viewLabelRes(it)) },
                selectedIndex = GameButtonView.entries.indexOf(controls.controlsGuideView),
                isFocused = isFocused(item),
                onSelect = { viewModel.setControlsGuideView(GameButtonView.entries[it]) }
            )

            ControlsGuideItem.Guide -> ControlsGuideView(
                state = guide,
                gamepadConnected = controls.detectedDeviceName != null
            )

            ControlsGuideItem.ChangeButtons -> NavigationPreference(
                icon = Icons.Outlined.Gamepad,
                title = stringResource(R.string.controls_guide_change_title),
                isFocused = isFocused(item),
                onClick = { viewModel.navigateToGameButtons() }
            )
        }
    }
}
