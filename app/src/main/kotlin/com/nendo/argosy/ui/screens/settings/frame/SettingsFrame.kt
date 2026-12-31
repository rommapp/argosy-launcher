package com.nendo.argosy.ui.screens.settings.frame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.navigation.depthEntryMotion
import com.nendo.argosy.ui.primitives.LocalFocusedEnumPickerToken
import com.nendo.argosy.ui.primitives.LocalValueEdit
import com.nendo.argosy.ui.primitives.rememberTitleWidth
import com.nendo.argosy.ui.screens.settings.BUILTIN_PLATFORM_CONTEXT_SECTIONS
import com.nendo.argosy.ui.screens.settings.FOCUSED_ROW_ENUM_PICKER_KEY
import com.nendo.argosy.ui.screens.settings.FULL_SCREEN_SECTIONS
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.SettingsRowsSkeleton
import com.nendo.argosy.ui.screens.settings.components.SettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.railAhead
import com.nendo.argosy.ui.screens.settings.settingsSectionTitle
import com.nendo.argosy.ui.screens.settings.withRailFocusHidingRowFocus
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.retro.pixelPane
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortHeight
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.observeTouchDown
import kotlinx.coroutines.delay

internal data class SettingsFrameLayout(
    val railVisible: Boolean,
    val columnVisible: Boolean,
    val narrow: Boolean,
    val crumbVisible: Boolean,
    val short: Boolean,
    val titleNamesSection: Boolean
)

internal fun settingsFrameLayout(
    aspect: AspectRatioClass,
    width: Dp,
    height: Dp,
    section: SettingsSection,
    railFocused: Boolean,
    hasParent: Boolean
): SettingsFrameLayout {
    val wide = aspect == AspectRatioClass.ULTRA_WIDE || aspect == AspectRatioClass.WIDE
    val onePane = aspect == AspectRatioClass.TALL || aspect == AspectRatioClass.ULTRA_TALL ||
        width < ComponentDefaults.SettingsFrame.twoPaneMinWidthDp.dp ||
        width / height < ComponentDefaults.SettingsFrame.twoPaneMinAspect
    val railVisible = when {
        onePane -> railFocused
        !wide && (section == SettingsSection.BOX_ART || section == SettingsSection.GAME_OVERLAY) -> false
        else -> true
    }
    val short = isShortHeight(height.value.toInt())
    val titleNamesSection = short && !railVisible
    return SettingsFrameLayout(
        railVisible = railVisible,
        columnVisible = !onePane || !railFocused,
        narrow = !wide,
        crumbVisible = !titleNamesSection && (hasParent || !railVisible),
        short = short,
        titleNamesSection = titleNamesSection
    )
}

@Composable
internal fun SettingsFrame(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (SettingsUiState) -> Unit
) {
    val onRowTap = remember(viewModel) {
        { index: Int ->
            viewModel.focusRows()
            viewModel.touchFocusRow(index)
        }
    }
    val onExitTouchMode = remember(viewModel) { { viewModel.exitTouchMode() } }
    val rowState = uiState.withRailFocusHidingRowFocus()
    LaunchedEffect(uiState.railEntry, uiState.railAhead) {
        if (!uiState.railAhead) return@LaunchedEffect
        delay(ComponentDefaults.SettingsFrame.railSettleMs.toLong())
        viewModel.settleRail()
    }
    CompositionLocalProvider(
        LocalSettingsTouchFocus provides SettingsTouchFocus(
            isTouchMode = uiState.isTouchMode,
            onRowTap = onRowTap,
            onExitTouchMode = onExitTouchMode
        ),
        LocalFocusedEnumPickerToken provides
            if (uiState.enumPickerKey == FOCUSED_ROW_ENUM_PICKER_KEY) uiState.enumPickerToken else 0,
        LocalValueEdit provides viewModel.valueEdit
    ) {
        val section = uiState.currentSection
        if (section in FULL_SCREEN_SECTIONS) {
            SectionSlot(uiState, viewModel, modifier) { content(rowState) }
            return@CompositionLocalProvider
        }
        val frame = ComponentDefaults.SettingsFrame
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val layout = settingsFrameLayout(
                aspect = LocalUiScale.current.aspectRatioClass,
                width = maxWidth,
                height = maxHeight,
                section = section,
                railFocused = uiState.railFocused,
                hasParent = uiState.backStack.isNotEmpty()
            )
            Column(modifier = Modifier.fillMaxSize()) {
                if (layout.titleNamesSection) {
                    FrameTitle(title = settingsSectionTitle(uiState), short = layout.short, onBack = onBack)
                } else {
                    FrameTitle(
                        title = stringResource(R.string.settings_shell_header_main),
                        short = layout.short,
                        onBack = {
                            viewModel.focusRail()
                            onBack()
                        }
                    )
                }
                val framedBottom = if (PixelLook.isOn) Dimens.spacingSm else 0.dp
                Row(modifier = Modifier.weight(1f).padding(bottom = framedBottom)) {
                    Spacer(modifier = Modifier.width(frame.railStartDp.dp))
                    if (layout.railVisible) {
                        val railWidth = if (layout.narrow) frame.railWidthNarrowDp.dp else frame.railWidthDp.dp
                        SettingsRailPane(
                            uiState = uiState,
                            onSelect = viewModel::selectRailEntry,
                            modifier = (if (layout.columnVisible) Modifier.width(railWidth) else Modifier.weight(1f))
                                .fillMaxHeight()
                                .pixelPane()
                                .padding(top = Dimens.spacingMd)
                        )
                        Spacer(modifier = Modifier.width(columnInset(frame.columnGapDp.dp)))
                    }
                    if (layout.columnVisible) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pixelPane()
                        ) {
                            if (uiState.railAhead) {
                                SettingsRowsSkeleton(Modifier.padding(Dimens.spacingMd))
                            } else {
                                if (layout.crumbVisible || contextSwitcherVisible(uiState)) {
                                    ColumnHeader(uiState, viewModel, crumbVisible = layout.crumbVisible, onBack = onBack)
                                }
                                SectionSlot(uiState, viewModel, Modifier.weight(1f)) { content(rowState) }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(columnInset(frame.columnEndDp.dp)))
                }
            }
        }
    }
}

private fun columnInset(gap: Dp): Dp = (gap - Dimens.spacingMd).coerceAtLeast(0.dp)

@Composable
private fun SectionSlot(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .depthEntryMotion(
                key = uiState.currentSection,
                depth = uiState.backStack.size,
                reduced = reducedMotion()
            )
            .observeTouchDown {
                viewModel.enterTouchMode()
                viewModel.focusRows()
            }
    ) {
        content()
    }
}

@Composable
private fun FrameTitle(title: String, short: Boolean, onBack: () -> Unit) {
    val frame = ComponentDefaults.SettingsFrame
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val contentTop = if (short) frame.contentTopShortDp.dp else frame.contentTopDp.dp
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(contentTop - Dimens.spacingMd)
    ) {
        val room = maxWidth - frame.titleStartDp.dp - Dimens.iconMd - Dimens.spacingSm - Dimens.spacingMd
        val fits = rememberTitleWidth(title) <= room
        Row(
            modifier = Modifier.padding(
                start = frame.titleStartDp.dp,
                top = if (short) frame.titleTopShortDp.dp else frame.titleTopDp.dp,
                end = Dimens.spacingMd
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.settings_shell_header_back_desc),
                tint = theme.textSecondary,
                modifier = Modifier
                    .clickableNoFocus(onClick = onBack)
                    .size(Dimens.iconMd)
            )
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            Text(
                text = title,
                style = if (fits) type.screenTitle else type.sectionTitle.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun contextSwitcherVisible(uiState: SettingsUiState): Boolean = when (uiState.currentSection) {
    in BUILTIN_PLATFORM_CONTEXT_SECTIONS -> uiState.builtinVideo.availablePlatforms.isNotEmpty()
    SettingsSection.CORE_OPTIONS -> uiState.coreOptions.availablePlatforms.isNotEmpty()
    else -> false
}

@Composable
private fun ColumnHeader(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    crumbVisible: Boolean,
    onBack: () -> Unit
) {
    val frame = ComponentDefaults.SettingsFrame
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingMd)
            .padding(top = Dimens.spacingMd, bottom = (frame.crumbBottomDp.dp - Dimens.spacingMd).coerceAtLeast(0.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (crumbVisible) {
            Breadcrumb(uiState, onBack, Modifier.weight(1f))
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        if (contextSwitcherVisible(uiState)) ContextSwitcher(uiState, viewModel)
    }
}

@Composable
private fun Breadcrumb(uiState: SettingsUiState, onBack: () -> Unit, modifier: Modifier) {
    val frame = ComponentDefaults.SettingsFrame
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val parent = uiState.backStack.lastOrNull()?.section
    Row(
        modifier = modifier.clickableNoFocus(onClick = onBack),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.settings_shell_header_back_desc),
            tint = theme.textSecondary,
            modifier = Modifier.size(frame.crumbIconDp.dp)
        )
        Spacer(modifier = Modifier.width(frame.crumbGapDp.dp))
        if (parent != null) {
            Text(
                text = stringResource(R.string.settings_frame_breadcrumb_parent, settingsSectionTitle(uiState, parent)),
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(frame.crumbGapDp.dp))
        }
        Text(
            text = settingsSectionTitle(uiState),
            style = type.body.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContextSwitcher(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val theme = LocalArgosyTheme.current
    val coreOptions = uiState.currentSection == SettingsSection.CORE_OPTIONS
    val global = stringResource(R.string.settings_shell_header_context_global)
    val name = if (coreOptions) {
        uiState.coreOptions.currentPlatformContext?.platformName ?: global
    } else {
        uiState.builtinVideo.currentPlatformContext?.platformName ?: global
    }
    val step: (Int) -> Unit = { direction ->
        if (coreOptions) viewModel.cycleCoreOptionsPlatformContext(direction) else viewModel.cyclePlatformContext(direction)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.settings_shell_context_previous_desc),
            tint = theme.textSecondary,
            modifier = Modifier
                .clickableNoFocus(onClick = { step(-1) })
                .padding(Dimens.spacingXs)
                .size(Dimens.iconSm)
        )
        Text(
            text = name,
            style = LocalArgosyType.current.body,
            color = theme.accentInk,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.settings_shell_context_next_desc),
            tint = theme.textSecondary,
            modifier = Modifier
                .clickableNoFocus(onClick = { step(1) })
                .padding(Dimens.spacingXs)
                .size(Dimens.iconSm)
        )
    }
}
