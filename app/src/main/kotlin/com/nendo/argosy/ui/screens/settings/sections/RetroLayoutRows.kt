package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.RetroAccentFrom
import com.nendo.argosy.domain.model.RetroBackdropKind
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.domain.model.RetroCoverColors
import com.nendo.argosy.domain.model.RetroShell
import com.nendo.argosy.ui.components.homeLayoutLabel
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.isInPixels
import kotlinx.coroutines.flow.update

internal fun retroLayoutRows(): List<SettingsRow> = listOf(
    SettingsRow.Choice(
        key = "retroAccentFrom",
        labelRes = R.string.settings_retro_accent_from_title,
        options = RetroAccentFrom.entries,
        optionLabelRes = ::accentFromLabelRes,
        current = { it.retro.accentFrom },
        change = { vm, from -> vm.changeRetro { copy(accentFrom = from) } },
        subtitle = { stringResource(R.string.settings_retro_accent_from_subtitle) },
        visibleWhen = ::isInPixels
    ),
    SettingsRow.Slider(
        key = "retroAccentStrength",
        labelRes = R.string.settings_retro_accent_strength_title,
        value = { it.retro.accentStrength },
        range = RetroConfig.PERCENT,
        stepSize = SettingsInputHandler.SLIDER_STEP,
        change = { vm, delta ->
            vm.changeRetro { copy(accentStrength = (accentStrength + delta).coerceIn(RetroConfig.PERCENT)) }
        },
        suffix = "%",
        subtitle = { stringResource(R.string.settings_retro_accent_strength_subtitle) },
        visibleWhen = ::isInPixels
    ),
    SettingsRow.Slider(
        key = "retroWindowShade",
        labelRes = R.string.settings_retro_window_shade_title,
        value = { it.retro.windowShade },
        range = RetroConfig.PERCENT,
        stepSize = SettingsInputHandler.SLIDER_STEP,
        change = { vm, delta ->
            vm.changeRetro { copy(windowShade = (windowShade + delta).coerceIn(RetroConfig.PERCENT)) }
        },
        suffix = "%",
        subtitle = { stringResource(R.string.settings_retro_window_shade_subtitle) },
        visibleWhen = ::isInPixels
    ),
    SettingsRow.Choice(
        key = "retroCoverColors",
        labelRes = R.string.settings_retro_cover_colors_title,
        options = RetroCoverColors.entries,
        optionLabelRes = ::coverColorsLabelRes,
        current = { it.retro.coverColors },
        change = { vm, colors -> vm.changeRetro { copy(coverColors = colors) } },
        subtitle = { stringResource(R.string.settings_retro_cover_colors_subtitle) },
        visibleWhen = ::isInPixels
    ),
    SettingsRow.Choice(
        key = "retroShell",
        labelRes = R.string.settings_retro_shell_title,
        options = RetroShell.entries,
        optionLabelRes = ::shellLabelRes,
        current = { it.retro.shell },
        change = { vm, shell -> vm.changeRetro { copy(shell = shell) } },
        subtitle = { stringResource(R.string.settings_retro_shell_subtitle) },
        visibleWhen = ::isInPixels
    ),
    SettingsRow.Choice(
        key = "retroBackdrop",
        labelRes = R.string.settings_retro_backdrop_title,
        options = RetroBackdropKind.entries,
        optionLabelRes = ::backdropLabelRes,
        current = { it.retro.backdrop },
        change = { vm, backdrop -> vm.changeRetro { copy(backdrop = backdrop) } },
        subtitle = { stringResource(R.string.settings_retro_backdrop_subtitle) },
        visibleWhen = ::isInPixels
    ),
    SettingsRow.Toggle(
        key = "retroScanlines",
        labelRes = R.string.settings_retro_scanlines_title,
        isOn = { it.retro.scanlines },
        change = { vm, on -> vm.changeRetro { copy(scanlines = on) } },
        subtitle = { stringResource(R.string.settings_retro_scanlines_subtitle) },
        visibleWhen = ::isInPixels
    )
)

internal fun chooseHomeLayout(vm: SettingsViewModel, kind: HomeLayoutKind) {
    val layout = vm.uiState.value.display.homeLayout
    if (layout.selected == HomeLayoutKind.RETRO && kind != HomeLayoutKind.RETRO) {
        vm._uiState.update { it.copy(layoutAfterPixels = kind) }
    } else {
        vm.setHomeLayout(layout.choosing(kind))
    }
}

@Composable
internal fun LeavePixelsPrompt(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val next = uiState.layoutAfterPixels
    val close = { viewModel._uiState.update { it.copy(layoutAfterPixels = null) } }
    ArgosyConfirmModalHost(
        visible = next != null,
        title = stringResource(R.string.settings_retro_leave_title),
        message = stringResource(R.string.settings_retro_leave_message),
        confirmLabel = stringResource(R.string.settings_retro_leave_confirm, next?.let { homeLayoutLabel(it) }.orEmpty()),
        cancelLabel = stringResource(R.string.settings_retro_leave_cancel),
        onConfirm = {
            close()
            if (next != null) viewModel.setHomeLayout(uiState.display.homeLayout.choosing(next))
        },
        onDismiss = close
    )
}

private val SettingsUiState.retro: RetroConfig get() = display.homeLayout.retro

private fun isInPixels(uiState: SettingsUiState): Boolean = uiState.isInPixels

private fun SettingsViewModel.changeRetro(change: RetroConfig.() -> RetroConfig) {
    val layout = uiState.value.display.homeLayout
    setHomeLayout(layout.copy(retro = layout.retro.change()))
}

@StringRes
private fun accentFromLabelRes(from: RetroAccentFrom): Int = when (from) {
    RetroAccentFrom.MINE -> R.string.settings_retro_accent_from_mine
    RetroAccentFrom.CONSOLE -> R.string.settings_retro_accent_from_console
    RetroAccentFrom.COVER -> R.string.settings_retro_accent_from_cover
}

@StringRes
private fun coverColorsLabelRes(colors: RetroCoverColors): Int = when (colors) {
    RetroCoverColors.SIXTEEN -> R.string.settings_retro_cover_colors_sixteen
    RetroCoverColors.FORTY_EIGHT -> R.string.settings_retro_cover_colors_forty_eight
    RetroCoverColors.ALL -> R.string.settings_retro_cover_colors_all
}

@StringRes
private fun backdropLabelRes(backdrop: RetroBackdropKind): Int = when (backdrop) {
    RetroBackdropKind.PATTERN -> R.string.settings_retro_backdrop_pattern
    RetroBackdropKind.GAME_ART -> R.string.settings_retro_backdrop_game_art
    RetroBackdropKind.THEME -> R.string.settings_retro_backdrop_theme
}

@StringRes
private fun shellLabelRes(shell: RetroShell): Int = when (shell) {
    RetroShell.MATCH_GAME -> R.string.settings_retro_shell_match_game
    RetroShell.MATCH_MODE -> R.string.settings_retro_shell_match_mode
    RetroShell.SNES -> R.string.settings_retro_shell_snes
    RetroShell.GENESIS -> R.string.settings_retro_shell_genesis
}
