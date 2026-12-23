package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PRESENTATION_SCRIM_MAX
import com.nendo.argosy.domain.model.PRESENTATION_SCRIM_MIN
import com.nendo.argosy.domain.model.PRESENTATION_SCRIM_STEP
import com.nendo.argosy.domain.model.PresentationArt
import com.nendo.argosy.domain.model.PresentationLayout
import com.nendo.argosy.domain.model.PresentationScrim
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.PresentationStyle
import com.nendo.argosy.ui.dualscreen.CompanionDetail
import com.nendo.argosy.ui.dualscreen.PresentOnCompanion
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.screens.settings.routeAdjustPresentationBackgroundBlur

private val PRESENTATION_MENU_STATS: List<PresentationStat> = listOf(
    PresentationStat.DEVELOPER,
    PresentationStat.RELEASE_YEAR,
    PresentationStat.PLAYERS,
    PresentationStat.GENRE,
    PresentationStat.COMMUNITY_RATING,
    PresentationStat.USER_RATING,
    PresentationStat.DIFFICULTY,
    PresentationStat.PLAY_TIME,
    PresentationStat.TIME_TO_BEAT,
    PresentationStat.ACHIEVEMENTS,
    PresentationStat.FRIENDS
)

internal val presentationSettings = SettingsSectionList(
    focusesOnTouch = true,
    groups = listOf(
        SettingsGroup(
            key = "layout",
            titleRes = null,
            items = listOf(
                SettingsRow.Choice(
                    key = "presentationLayout",
                    labelRes = R.string.settings_presentation_layout_title,
                    options = PresentationLayout.entries,
                    optionLabelRes = ::presentationLayoutLabelRes,
                    current = { it.style.layout },
                    change = { vm, layout -> vm.updateStyle { it.copy(layout = layout) } }
                )
            )
        ),
        SettingsGroup(
            key = "background",
            titleRes = R.string.settings_presentation_section_background,
            items = listOf(
                SettingsRow.Choice(
                    key = "presentationScrim",
                    labelRes = R.string.settings_presentation_scrim_title,
                    options = PresentationScrim.entries,
                    optionLabelRes = ::presentationScrimLabelRes,
                    current = { it.style.scrim },
                    change = { vm, scrim -> vm.updateStyle { it.copy(scrim = scrim) } }
                ),
                SettingsRow.Slider(
                    key = "presentationScrimStrength",
                    labelRes = R.string.settings_presentation_scrim_strength_title,
                    value = { it.style.scrimStrength },
                    range = PRESENTATION_SCRIM_MIN..PRESENTATION_SCRIM_MAX,
                    stepSize = PRESENTATION_SCRIM_STEP,
                    change = { vm, delta ->
                        vm.updateStyle {
                            it.copy(
                                scrimStrength = (it.scrimStrength + delta)
                                    .coerceIn(PRESENTATION_SCRIM_MIN, PRESENTATION_SCRIM_MAX)
                            )
                        }
                    },
                    suffix = "%",
                    confirmResult = InputResult.HANDLED,
                    boundarySound = true,
                    visibleWhen = { it.style.scrim != PresentationScrim.NONE }
                ),
                SettingsRow.Slider(
                    key = "presentationBackgroundBlur",
                    labelRes = R.string.settings_presentation_background_blur_title,
                    value = { it.display.presentationBackgroundBlur },
                    range = 0..100,
                    stepSize = SettingsInputHandler.SLIDER_STEP,
                    change = ::routeAdjustPresentationBackgroundBlur,
                    suffix = "%",
                    visibleWhen = { it.style.scrim == PresentationScrim.GRADIENT }
                )
            )
        ),
        SettingsGroup(
            key = "artwork",
            titleRes = R.string.settings_presentation_section_artwork,
            items = listOf(
                SettingsRow.Choice(
                    key = "presentationArt",
                    labelRes = R.string.settings_presentation_art_title,
                    options = PresentationArt.entries,
                    optionLabelRes = ::presentationArtLabelRes,
                    current = { it.style.art },
                    change = { vm, art -> vm.updateStyle { it.copy(art = art) } },
                    visibleWhen = { it.style.layout == PresentationLayout.CINEMATIC }
                )
            )
        ),
        SettingsGroup(
            key = "stats",
            titleRes = R.string.settings_presentation_section_stats,
            items = listOf(
                SettingsRow.CheckList<PresentationStat>(
                    key = "presentationStats",
                    labelRes = R.string.settings_presentation_stats_title,
                    options = { PRESENTATION_MENU_STATS },
                    optionLabel = resourceLabel(::presentationStatLabelRes),
                    isOn = { state, stat -> state.style.shows(stat) },
                    toggle = { vm, stat -> vm.updateStyle { it.withStat(stat, shown = !it.shows(stat)) } },
                    optionNamesRes = PRESENTATION_MENU_STATS.map(::presentationStatLabelRes),
                    visibleWhen = { it.style.layout != PresentationLayout.LOGO }
                )
            )
        )
    )
)

@Composable
fun PresentationSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val companionActive = DualScreenManagerHolder.instance
        ?.isCompanionActive?.collectAsState()?.value == true
    var sample by remember { mutableStateOf<CompanionDetail?>(null) }
    LaunchedEffect(Unit) { sample = viewModel.presentationSample() }
    val shown = sample
    if (companionActive && shown != null) {
        PresentOnCompanion(
            owner = SlotOwner("settings.presentation"),
            slot = PresentationSlot.Detail(shown)
        )
    }

    SettingsSectionPane(presentationSettings, uiState, viewModel)
}

private val SettingsUiState.style: PresentationStyle get() = display.presentationStyle

private fun SettingsViewModel.updateStyle(transform: (PresentationStyle) -> PresentationStyle) =
    displayDelegate.setPresentationStyle(viewModelScope, transform(uiState.value.style))

@StringRes
private fun presentationLayoutLabelRes(layout: PresentationLayout): Int = when (layout) {
    PresentationLayout.CINEMATIC -> R.string.settings_presentation_layout_cinematic
    PresentationLayout.LOGO -> R.string.settings_presentation_layout_logo
}

@StringRes
private fun presentationScrimLabelRes(scrim: PresentationScrim): Int = when (scrim) {
    PresentationScrim.GRADIENT -> R.string.settings_presentation_scrim_gradient
    PresentationScrim.SOLID -> R.string.settings_presentation_scrim_solid
    PresentationScrim.BLUR -> R.string.settings_presentation_scrim_blur
    PresentationScrim.NONE -> R.string.settings_presentation_scrim_none
}

@StringRes
private fun presentationArtLabelRes(art: PresentationArt): Int = when (art) {
    PresentationArt.COVER -> R.string.settings_presentation_art_cover
    PresentationArt.BOX_3D -> R.string.settings_presentation_art_box_3d
    PresentationArt.TITLE -> R.string.settings_presentation_art_title_only
}

@StringRes
private fun presentationStatLabelRes(stat: PresentationStat): Int = when (stat) {
    PresentationStat.DEVELOPER -> R.string.settings_presentation_stat_developer
    PresentationStat.RELEASE_YEAR -> R.string.settings_presentation_stat_release_year
    PresentationStat.PLAYERS -> R.string.settings_presentation_stat_players
    PresentationStat.GENRE -> R.string.settings_presentation_stat_genre
    PresentationStat.COMMUNITY_RATING -> R.string.settings_presentation_stat_community_rating
    PresentationStat.USER_RATING -> R.string.settings_presentation_stat_user_rating
    PresentationStat.DIFFICULTY -> R.string.settings_presentation_stat_difficulty
    PresentationStat.PLAY_TIME -> R.string.settings_presentation_stat_play_time
    PresentationStat.TIME_TO_BEAT -> R.string.settings_presentation_stat_time_to_beat
    PresentationStat.ACHIEVEMENTS -> R.string.settings_presentation_stat_achievements
    PresentationStat.FRIENDS -> R.string.settings_presentation_stat_friends
}
