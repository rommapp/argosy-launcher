package com.nendo.argosy.ui.screens.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.ui.components.HomeLayoutPreview
import com.nendo.argosy.ui.components.HomeLayoutSelectorRow
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.setup.components.LibraryLookPreview
import com.nendo.argosy.ui.screens.setup.components.LocalSetupStepFrame
import com.nendo.argosy.ui.screens.setup.components.scrolledToWhen
import com.nendo.argosy.ui.screens.setup.components.setupLabelStyle
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.CircleShape
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.ThemeState
import com.nendo.argosy.ui.theme.argosyThemeTokens
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.rememberArgosyPalette
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
internal fun ThemePage(state: SetupUiState, viewModel: SetupViewModel) {
    val focus = focusedTarget(state)
    val look = state.look
    SetupPageBody(state = state, viewModel = viewModel) {
        LookPreview {
            ThemedLookPreview(themeMode = look.themeMode, primaryColor = look.primaryColor) {
                HomeLayoutPreview(settings = look.homeLayout, animate = false)
            }
        }
        LookOptions {
            val styles = look.homeLayout.offeredStyles
            if (styles.size > 1) {
                LookOption(label = R.string.setup_look_style_label, focused = focus == SetupTarget.Style) {
                    SegmentedControl(
                        options = rememberLabels(styles, ::styleLabelRes),
                        selectedIndex = styles.indexOf(look.homeLayout.style),
                        onSelect = { viewModel.setStyle(styles[it]) },
                        focused = focus == SetupTarget.Style,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            LookOption(label = R.string.setup_look_theme_mode_label, focused = focus == SetupTarget.ThemeMode) {
                SegmentedControl(
                    options = rememberLabels(ThemeMode.entries, ::themeModeLabelRes),
                    selectedIndex = ThemeMode.entries.indexOf(look.themeMode),
                    onSelect = { viewModel.setThemeMode(ThemeMode.entries[it]) },
                    focused = focus == SetupTarget.ThemeMode,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LookOption(label = R.string.setup_look_accent_label, focused = focus == SetupTarget.Accent) {
                AccentSwatches(
                    selected = look.primaryColor,
                    focused = focus == SetupTarget.Accent,
                    onSelect = viewModel::setAccent,
                )
            }
            if (!look.homeLayout.showsClassic) {
                LookOption(label = R.string.setup_look_backdrop_label, focused = focus == SetupTarget.Backdrop) {
                    SegmentedControl(
                        options = rememberLabels(SETUP_BACKDROPS, ::backdropLabelRes),
                        selectedIndex = SETUP_BACKDROPS.indexOf(look.backdropChoice),
                        onSelect = { viewModel.setBackdrop(SETUP_BACKDROPS[it]) },
                        focused = focus == SetupTarget.Backdrop,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeLayoutPage(state: SetupUiState, viewModel: SetupViewModel) {
    val look = state.look
    SetupPageBody(state = state, viewModel = viewModel) {
        LookPreview { HomeLayoutPreview(settings = look.homeLayout) }
        HomeLayoutSelectorRow(
            settings = look.homeLayout,
            isFocused = focusedTarget(state) == SetupTarget.HomeLayout,
            onSelect = viewModel::setHomeLayout,
        )
    }
}

@Composable
internal fun LibraryLookPage(state: SetupUiState, viewModel: SetupViewModel) {
    val focus = focusedTarget(state)
    val look = state.look
    SetupPageBody(state = state, viewModel = viewModel) {
        LookPreview { LibraryLookPreview(layout = look.libraryLayout, shape = look.boxArtShape, modifier = Modifier.fillMaxWidth()) }
        LookOptions {
            LookOption(label = R.string.setup_look_library_layout_label, focused = focus == SetupTarget.LibraryLayout) {
                SegmentedControl(
                    options = rememberLabels(LibraryLayout.entries, ::libraryLayoutLabelRes),
                    selectedIndex = LibraryLayout.entries.indexOf(look.libraryLayout),
                    onSelect = { viewModel.setLibraryLayout(LibraryLayout.entries[it]) },
                    focused = focus == SetupTarget.LibraryLayout,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LookOption(label = R.string.setup_look_shape_label, focused = focus == SetupTarget.BoxArtShape) {
                SegmentedControl(
                    options = rememberLabels(SETUP_BOX_ART_SHAPES, ::boxArtShapeLabelRes),
                    selectedIndex = SETUP_BOX_ART_SHAPES.indexOf(look.boxArtShape).coerceAtLeast(0),
                    onSelect = { viewModel.setBoxArtShape(SETUP_BOX_ART_SHAPES[it]) },
                    focused = focus == SetupTarget.BoxArtShape,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LookNote(R.string.setup_look_more_in_settings)
        }
    }
}

@Composable
private fun ColumnScope.LookPreview(content: @Composable () -> Unit) {
    if (setupShownOnCompanion()) return
    val maxHeight = DimensionTokens.Layout.setupPreviewMaxHeight.dp
    BoxWithConstraints(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .padding(bottom = Dimens.spacingMd)
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        if (this.maxHeight >= DimensionTokens.Layout.setupPreviewMinHeight.dp) content()
    }
}

@Composable
private fun ThemedLookPreview(themeMode: ThemeMode, primaryColor: Int?, content: @Composable () -> Unit) {
    val previewState = remember(themeMode, primaryColor) {
        ThemeState(themeMode = themeMode, primaryColor = primaryColor)
    }
    val palette = rememberArgosyPalette(previewState)
    CompositionLocalProvider(LocalArgosyTheme provides argosyThemeTokens(palette), content = content)
}

@Composable
private fun LookOptions(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
}

@Composable
internal fun LookOption(@StringRes label: Int, focused: Boolean, control: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().scrolledToWhen(focused)) {
        Text(
            text = stringResource(label),
            style = setupLabelStyle(),
            color = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.padding(top = Dimens.spacingSm, bottom = Dimens.spacingXs),
        )
        control()
    }
}

@Composable
private fun LookNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(top = Dimens.spacingSm),
    )
}

@Composable
private fun AccentSwatches(selected: Int?, focused: Boolean, onSelect: (Int?) -> Unit) {
    val theme = LocalArgosyTheme.current
    val rowShape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = rowShape)
            .padding(Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(
            if (LocalSetupStepFrame.current.compact) Dimens.spacingSm else Dimens.spacingMd
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentHue.SWATCHES.forEach { color ->
            val active = color == selected
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = Dimens.iconLg)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(if (color == null) theme.surfaceOverlay else Color(color))
                    .border(
                        width = if (active) Dimens.borderMedium else Dimens.borderThin,
                        color = if (active) theme.textPrimary else theme.hairlineHigh,
                        shape = CircleShape,
                    )
                    .clickableNoFocus { onSelect(color) },
                contentAlignment = Alignment.Center,
            ) {
                if (color == null) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = stringResource(R.string.setup_look_accent_default_desc),
                        tint = theme.textSecondary,
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                }
            }
        }
    }
}

private fun backdropLabelRes(choice: BackdropPreset?): Int = when (choice) {
    null -> R.string.setup_look_backdrop_off
    BackdropPreset.DOTS -> R.string.setup_look_backdrop_dots
    BackdropPreset.HEX -> R.string.setup_look_backdrop_hex
    else -> R.string.setup_look_backdrop_cover_glow
}

private fun styleLabelRes(style: AppStyle): Int = when (style) {
    AppStyle.MODERN -> R.string.setup_look_style_modern
    AppStyle.CLASSIC -> R.string.setup_look_style_classic
}

private fun themeModeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.LIGHT -> R.string.setup_look_theme_light
    ThemeMode.DARK -> R.string.setup_look_theme_dark
    ThemeMode.SYSTEM -> R.string.setup_look_theme_system
}

private fun libraryLayoutLabelRes(layout: LibraryLayout): Int = when (layout) {
    LibraryLayout.GRID -> R.string.setup_look_library_grid
    LibraryLayout.LIST -> R.string.setup_look_library_list
}

private fun boxArtShapeLabelRes(shape: BoxArtShape): Int = when (shape) {
    BoxArtShape.TALL -> R.string.setup_look_shape_tall
    BoxArtShape.SQUARE -> R.string.setup_look_shape_square
    else -> R.string.setup_look_shape_standard
}

@Composable
internal fun <T> rememberLabels(options: List<T>, labelRes: (T) -> Int): List<String> {
    val context = LocalContext.current
    return remember(options, context) { options.map { context.getString(labelRes(it)) } }
}
