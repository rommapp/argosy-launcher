package com.nendo.argosy.ui.screens.setup

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.ui.components.HomeLayoutPreview
import com.nendo.argosy.ui.components.HomeLayoutSelectorRow
import com.nendo.argosy.ui.controls.ControlsGuideView
import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.ControllerPosition
import com.nendo.argosy.ui.input.FaceIcons
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.intentButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.settings.ScreenAssignment
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.sections.ScreenCard
import com.nendo.argosy.ui.screens.settings.sections.ScreenSetupIdentity
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckExit
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckFocus
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckKeyCapture
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckPanel
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckRows
import com.nendo.argosy.ui.screens.setup.components.ControllerDiagram
import com.nendo.argosy.ui.screens.setup.components.LocalSetupStepFrame
import com.nendo.argosy.ui.screens.setup.components.ControllerDiagramSize
import com.nendo.argosy.ui.screens.setup.components.LibraryLookPreview
import com.nendo.argosy.ui.screens.setup.components.PadReading
import com.nendo.argosy.ui.screens.setup.components.SetupAction
import com.nendo.argosy.ui.screens.setup.components.SetupChoiceRow
import com.nendo.argosy.ui.screens.setup.components.SetupCompanionBody
import com.nendo.argosy.ui.screens.setup.components.SetupCompanionState
import com.nendo.argosy.ui.screens.setup.components.SetupScreenBlock
import com.nendo.argosy.ui.screens.setup.components.SetupStepBody
import com.nendo.argosy.ui.screens.setup.components.screenRoleDetailRes
import com.nendo.argosy.ui.screens.setup.components.scrolledToWhen
import com.nendo.argosy.ui.screens.setup.components.setupLabelStyle
import com.nendo.argosy.ui.screens.setup.components.setupRowTitleStyle
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.ThemeState
import com.nendo.argosy.ui.theme.argosyThemeTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.rememberArgosyPalette
import com.nendo.argosy.ui.util.clickableNoFocus

private val XBOX_GLYPHS = ButtonGlyphs(icons = FaceIcons.LETTERS)
private val NINTENDO_GLYPHS = ButtonGlyphs(
    swaps = ButtonGlyphSwaps(ab = true, xy = true, startSelect = false),
    icons = FaceIcons.LETTERS,
    nintendo = true
)

private val PREVIEW_POSITIONS = listOf(
    ControllerPosition.TOP, ControllerPosition.LEFT, ControllerPosition.RIGHT, ControllerPosition.BOTTOM
)

fun companionFor(state: SetupUiState, glyphs: ButtonGlyphs): SetupCompanionState {
    val focus = focusedTarget(state)
    val lead = leadFor(state)
    val body = when (state.page) {
        SetupPage.LIBRARY -> if (state.signIn.view == LibraryView.CHOICE && state.libraryChoice == LibraryChoice.ROMM) {
            SetupCompanionBody.LibraryContext
        } else {
            SetupCompanionBody.Brand
        }
        SetupPage.METADATA_PROVIDERS -> SetupCompanionBody.ProvidersContext
        SetupPage.PERMISSIONS -> {
            val permission = when (focus) {
                is SetupTarget.Permission -> focus.permission
                is SetupTarget.AccessibilityStep -> ArgosyPermission.USAGE_ACCESS
                else -> SETUP_REQUIRED_PERMISSIONS.first()
            }
            SetupCompanionBody.Permission(permission, state.access.availabilityOf(permission))
        }
        SetupPage.ACCESSIBILITY -> SetupCompanionBody.Accessibility(lead.purpose, state.access)
        SetupPage.FOLDERS -> {
            val kind = (focus as? SetupTarget.RomFolder)?.kind ?: state.folders.selectedRom
            val path = state.folders.pathOf(kind)
            if (path == null) {
                SetupCompanionBody.Brand
            } else {
                val space = state.folders.space[path]
                SetupCompanionBody.Folder(path, space?.freeBytes, space?.totalBytes, space?.exists ?: true)
            }
        }
        SetupPage.SAVE_SYNC -> SetupCompanionBody.SyncDiagram(state.signIn.serverName)
        SetupPage.PLATFORMS -> SetupCompanionBody.Platforms(
            selected = state.platforms.all.count { it.syncEnabled },
            total = state.platforms.all.size
        )
        SetupPage.SCREENS -> SetupCompanionBody.Screens(
            setupScreens(state).sortedBy { it.number }.map { SetupScreenBlock(it.number, it.role) }
        )
        SetupPage.CONTROLLER, SetupPage.CONTROLS -> SetupCompanionBody.Controller(
            reading = PadReading(),
            glyphs = glyphs,
            swapped = emptySet(),
            showsLastPress = false,
            testing = false
        )
        SetupPage.BUTTON_CHECK -> SetupCompanionBody.Controller(
            reading = state.buttonCheck.reading,
            glyphs = glyphs,
            swapped = state.buttonCheck.swappedButtons,
            showsLastPress = true,
            testing = state.buttonCheck.testing
        )
        SetupPage.THEME, SetupPage.HOME_LAYOUT -> SetupCompanionBody.HomePreview(state.look.homeLayout)
        SetupPage.LIBRARY_LOOK -> SetupCompanionBody.LibraryPreview(state.look.libraryLayout, state.look.boxArtShape)
        SetupPage.DONE -> SetupCompanionBody.Done(
            serverName = state.signIn.serverName,
            gameCount = state.signIn.gameCount,
            romPath = state.folders.selectedRomPath,
            saveSyncOn = state.saveSyncOn,
            cores = state.cores,
            localLibrary = state.offers.localLibrary,
            scan = state.metadataScan
        )
        SetupPage.WELCOME, SetupPage.DEFAULT_HOME -> SetupCompanionBody.Brand
    }
    val title = if (state.page == SetupPage.SCREENS && screensUseSwapRow(state)) {
        R.string.setup_screens_companion_title
    } else {
        lead.title
    }
    return SetupCompanionState(title = title, body = body)
}

@Composable
internal fun DefaultHomePage(state: SetupUiState, viewModel: SetupViewModel) {
    val theme = LocalArgosyTheme.current
    SetupPageBody(state = state, viewModel = viewModel, scrolls = true) {
        Text(
            text = stringResource(if (state.facts.defaultHome) R.string.setup_home_body_set else R.string.setup_home_body),
            style = LocalArgosyType.current.body,
            color = theme.textPrimary,
        )
        if (!state.facts.defaultHome) {
            Text(
                text = stringResource(R.string.setup_home_decline_note),
                style = LocalArgosyType.current.caption,
                color = theme.textSecondary,
                modifier = Modifier.padding(top = Dimens.spacingMd),
            )
        }
    }
}

@Composable
internal fun ScreensPage(state: SetupUiState, viewModel: SetupViewModel) {
    val screens = setupScreens(state)
    val focus = focusedTarget(state)
    val context = LocalContext.current
    val hereDisplayId = remember(context) { ContextCompat.getDisplayOrDefault(context).displayId }
    val swapRow = screensUseSwapRow(state)
    val companionShowsNumbers = swapRow && setupShownOnCompanion()
    DisposableEffect(hereDisplayId, companionShowsNumbers) {
        val manager = DualScreenManagerHolder.instance.takeUnless { companionShowsNumbers }
        manager?.showScreenNumbers(inContentDisplayId = hereDisplayId)
        onDispose { manager?.hideScreenNumbers() }
    }
    val hereNumber = state.screens.find { it.displayId == hereDisplayId }?.number
    SetupPageBody(
        state = state,
        viewModel = viewModel,
        leadTrailing = hereNumber?.let { { ScreenSetupIdentity(number = it) } },
    ) {
        if (swapRow) {
            SetupChoiceRow(
                icon = Icons.Default.SwapHoriz,
                title = stringResource(R.string.setup_screens_swap_row),
                subtitle = null,
                selected = false,
                focused = focus == SetupTarget.SwapScreens,
                onClick = { viewModel.tap(SetupTarget.SwapScreens) },
            )
        } else {
            ScreenSketch(screens = screens, focus = focus, viewModel = viewModel)
        }
    }
}

@Composable
private fun ColumnScope.ScreenSketch(screens: List<ScreenAssignment>, focus: SetupTarget?, viewModel: SetupViewModel) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentAlignment = Alignment.Center,
    ) {
        val widestPx = screens.maxOfOrNull { it.widthPx }?.coerceAtLeast(1) ?: 1
        val stackedPx = screens.sumOf { it.heightPx }.coerceAtLeast(1)
        val gaps = Dimens.spacingSm * (screens.size - 1).coerceAtLeast(0)
        val perPixel = minOf(maxWidth / widestPx.toFloat(), (maxHeight - gaps) / stackedPx.toFloat())
        Column(
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            screens.forEach { screen ->
                ScreenCard(
                    screen = screen,
                    perPixel = perPixel,
                    isFocused = focus == SetupTarget.Screen(screen.key),
                    onClick = { viewModel.tap(SetupTarget.Screen(screen.key)) },
                    detailRes = screenRoleDetailRes(screen.role),
                )
            }
        }
    }
    Text(
        text = stringResource(R.string.setup_screens_line),
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(top = Dimens.spacingSm),
    )
}

@Composable
internal fun ControllerPage(state: SetupUiState, viewModel: SetupViewModel) {
    val focus = focusedTarget(state)
    val reduced = reducedMotion()
    SetupPageBody(state = state, viewModel = viewModel, scrolls = true) {
        Crossfade(
            targetState = state.gamepadConnected,
            animationSpec = if (reduced) snap() else tween(Motion.durationContent),
            label = "setup-controller-view",
        ) { connected ->
            if (connected) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                    ) {
                        listOf(false, true).forEach { nintendo ->
                            LayoutChoiceCard(
                                nintendo = nintendo,
                                selected = state.controllerNintendo == nintendo,
                                focused = focus == SetupTarget.ControllerLayoutChoice(nintendo),
                                onClick = { viewModel.tap(SetupTarget.ControllerLayoutChoice(nintendo)) },
                                modifier = Modifier.weight(1f)
                                    .scrolledToWhen(focus == SetupTarget.ControllerLayoutChoice(nintendo)),
                            )
                        }
                    }
                    Column(modifier = Modifier.scrolledToWhen(focus == SetupTarget.ButtonIcons)) {
                        ButtonIconsChoice(
                            selected = state.buttonIcons,
                            focused = focus == SetupTarget.ButtonIcons,
                            onSelect = viewModel::setButtonIcons,
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint = LocalArgosyTheme.current.textSecondary,
                        modifier = Modifier.size(Dimens.iconXl),
                    )
                }
            }
        }
    }
}

@Composable
private fun ButtonIconsChoice(selected: String, focused: Boolean, onSelect: (String) -> Unit) {
    val options = ControlsSettingsDelegate.ICON_OPTIONS
    val swaps = LocalButtonGlyphs.current.swaps
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingMd, bottom = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.setup_controller_icons_label),
            style = setupLabelStyle(),
            color = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.weight(1f),
        )
        PREVIEW_POSITIONS.forEach { position ->
            InputGlyph(
                button = position.intentButton(swaps),
                size = Dimens.iconMd,
                tint = LocalArgosyTheme.current.textPrimary,
            )
        }
    }
    SegmentedControl(
        options = options.map { stringResource(buttonIconsLabelRes(it)) },
        selectedIndex = options.indexOf(selected),
        onSelect = { onSelect(options[it]) },
        focused = focused,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LayoutChoiceCard(
    nintendo: Boolean,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Column(
        modifier = modifier
            .clip(shape)
            .background(theme.surfaceRaised)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingMd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        ControllerDiagram(
            glyphs = if (nintendo) NINTENDO_GLYPHS else XBOX_GLYPHS,
            variant = ControllerDiagramSize.MINI,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        ) {
            Text(
                text = stringResource(if (nintendo) R.string.setup_controller_nintendo else R.string.setup_controller_xbox),
                style = setupRowTitleStyle(),
                color = if (focused || selected) theme.accentInk else theme.textPrimary,
            )
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = if (selected) theme.accentInk else Color.Transparent,
                modifier = Modifier.size(Dimens.iconSm),
            )
        }
        Text(
            text = stringResource(
                if (nintendo) R.string.setup_controller_nintendo_detail else R.string.setup_controller_xbox_detail
            ),
            style = LocalArgosyType.current.caption,
            color = theme.textSecondary,
        )
    }
}

@Composable
internal fun ButtonCheckPage(state: SetupUiState, viewModel: SetupViewModel) {
    val check = state.buttonCheck
    if (!setupShownOnCompanion()) {
        val stackLead = LocalConfiguration.current.screenWidthDp < ComponentDefaults.Setup.checkSideLeadMinWidthDp
        SetupPageBody(state = state, viewModel = viewModel, stackLead = stackLead) {
            ButtonCheckPanel(
                state = check,
                controller = viewModel.buttonCheck,
                continueLabel = R.string.setup_check_button_continue,
                backLabel = R.string.setup_check_button_back,
                onExit = viewModel::exitButtonCheck,
            )
        }
        return
    }
    ButtonCheckKeyCapture(state = check, controller = viewModel.buttonCheck)
    val lead = leadFor(state)
    SetupStepBody(
        lead = if (check.testing) lead.copy(purpose = R.string.setup_check_purpose_testing) else lead,
        actions = check.actions.map { exit ->
            SetupAction(
                label = if (exit == ButtonCheckFocus.BACK) R.string.setup_check_button_back else R.string.setup_check_button_continue,
                icon = if (exit == ButtonCheckFocus.BACK) {
                    Icons.AutoMirrored.Filled.ArrowBack
                } else {
                    Icons.AutoMirrored.Filled.ArrowForward
                },
                primary = exit == ButtonCheckFocus.CONTINUE,
                focused = check.focus == exit,
            )
        },
        onAction = { index ->
            val exit = if (check.actions.getOrNull(index) == ButtonCheckFocus.BACK) ButtonCheckExit.BACK else ButtonCheckExit.CONTINUE
            viewModel.exitButtonCheck(exit)
        },
        scroll = rememberScrollState(),
    ) {
        ButtonCheckRows(state = check, controller = viewModel.buttonCheck)
    }
}

@Composable
internal fun ControlsPage(state: SetupUiState, viewModel: SetupViewModel) {
    SetupPageBody(state = state, viewModel = viewModel, stackLead = true, scrolls = true) {
        ControlsGuideView(
            state = state.controls,
            gamepadConnected = state.gamepadConnected,
            showArt = !setupShownOnCompanion(),
        )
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
private fun LookOption(@StringRes label: Int, focused: Boolean, control: @Composable () -> Unit) {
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

private fun buttonIconsLabelRes(icons: String): Int = when (icons) {
    ControllerProfile.ICONS_LETTERS -> R.string.setup_controller_icons_letters
    ControllerProfile.ICONS_SHAPES -> R.string.setup_controller_icons_shapes
    else -> R.string.setup_controller_icons_position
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
private fun <T> rememberLabels(options: List<T>, labelRes: (T) -> Int): List<String> {
    val context = LocalContext.current
    return remember(options, context) { options.map { context.getString(labelRes(it)) } }
}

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
            LookOption(label = R.string.setup_look_theme_mode_label,focused = focus == SetupTarget.ThemeMode) {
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
            if (look.homeLayout.style == AppStyle.MODERN) {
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
            Text(
                text = stringResource(R.string.setup_look_more_in_settings),
                style = LocalArgosyType.current.caption,
                color = LocalArgosyTheme.current.textSecondary,
                modifier = Modifier.padding(top = Dimens.spacingMd),
            )
        }
    }
}
