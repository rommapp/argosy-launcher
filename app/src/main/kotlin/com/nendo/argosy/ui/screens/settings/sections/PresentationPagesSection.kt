package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.isInPixels

internal val presentationHomeScreenRow = SettingsRow.Link(
    key = "homeScreen",
    labelRes = R.string.settings_interface_home_screen_title,
    icon = Icons.Outlined.Home,
    open = { it.navigateToHomeScreen() },
    subtitle = { stringResource(R.string.settings_interface_home_screen_subtitle) },
    keywordsRes = R.string.settings_search_keywords_presentation
)

internal val presentationLibraryRow = SettingsRow.Link(
    key = "libraryView",
    labelRes = R.string.settings_interface_library_view_title,
    icon = Icons.Outlined.GridView,
    open = { it.navigateToLibraryView() },
    subtitle = { stringResource(R.string.settings_interface_library_view_subtitle) },
    keywordsRes = R.string.settings_search_keywords_presentation
)

internal val presentationBoxArtRow = SettingsRow.Link(
    key = "boxArt",
    labelRes = R.string.settings_interface_box_art_title,
    icon = Icons.Outlined.Image,
    open = { it.navigateToBoxArt() },
    subtitle = { stringResource(R.string.settings_interface_box_art_subtitle) },
    keywordsRes = R.string.settings_search_keywords_presentation
)

internal val presentationPatternsRow = SettingsRow.Link(
    key = "backdropPatterns",
    labelRes = R.string.pattern_settings_title,
    icon = Icons.Outlined.Texture,
    open = { it.navigateToBackdropPatterns() },
    subtitle = { stringResource(R.string.pattern_settings_subtitle) },
    visibleWhen = { it.isInPixels },
    keywordsRes = R.string.settings_search_keywords_presentation
)

internal val presentationScreensaverRow = SettingsRow.Link(
    key = "screensaver",
    labelRes = R.string.screensaver_settings_title,
    icon = Icons.Outlined.Wallpaper,
    open = { it.navigateToScreensaver() },
    subtitle = { stringResource(R.string.screensaver_settings_subtitle) },
    keywordsRes = R.string.settings_search_keywords_presentation
)

internal val presentationPagesSettings =SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "presentationPages",
            titleRes = null,
            items = listOf(
                presentationHomeScreenRow,
                presentationLibraryRow,
                presentationBoxArtRow,
                presentationPatternsRow,
                presentationScreensaverRow
            )
        )
    )
)

@Composable
fun PresentationPagesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(presentationPagesSettings, uiState, viewModel)
}
