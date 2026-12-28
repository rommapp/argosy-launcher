package com.nendo.argosy.ui.inputtour

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nendo.argosy.R
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.dualscreen.selectSwapModeState
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.segmentedInlineWidth
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay

/**
 * The version the tour arrived with, shown in its heading on every later version too.
 */
const val INPUT_TOUR_RELEASE = "3.6"

private const val SETTINGS_PATH_SEPARATOR = " > "

/**
 * The input tour over Home, a large centred modal. Its input goes through [InputTourInputHandler],
 * which the host pushes while it is open; every control here also takes a tap.
 */
@Composable
fun InputTourModal(
    tour: InputTourController,
    onFinish: () -> Unit,
    onOpenControls: () -> Unit,
) {
    val state by tour.state.collectAsState()
    val selectSwap = selectSwapModeState()
    val padPulse = rememberPulse(state.pulse, ComponentDefaults.InputTour.pulsePadMs)
    val labelPulse = rememberPulse(state.pulse, ComponentDefaults.InputTour.pulseLabelMs)
    val padLit = padPulse?.let { setOf(it.button) } ?: emptySet()
    DemoLoop(tour = tour, card = state.card, touched = state.touched)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tour.refreshAccessibilityService() }

    val ratio = LocalUiScale.current.aspectRatioClass
    val wide = ratio == AspectRatioClass.WIDE || ratio == AspectRatioClass.ULTRA_WIDE
    val short = isShortScreen()
    val widthRatio = when {
        short -> ComponentDefaults.InputTour.fillRatioShort
        wide -> ComponentDefaults.InputTour.widthRatioWide
        else -> ComponentDefaults.InputTour.widthRatioNarrow
    }
    val heightRatio = when {
        short -> ComponentDefaults.InputTour.fillRatioShort
        wide -> ComponentDefaults.InputTour.heightRatioWide
        else -> ComponentDefaults.InputTour.heightRatioNarrow
    }
    val runFooter: (TourFocus) -> Unit = { target ->
        tour.focus(target)
        when (tour.confirm()) {
            TourExit.DONE -> onFinish()
            TourExit.CONTROLS -> onOpenControls()
            null -> Unit
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val width = maxWidth * widthRatio
        val height = maxHeight * heightRatio
        Overlay(onDismiss = null, maxWidth = width) {
            Column(
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .then(
                        if (short) {
                            Modifier.padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingMd)
                        } else {
                            Modifier
                                .padding(horizontal = Dimens.spacingXl)
                                .padding(top = Dimens.spacingXl, bottom = Dimens.spacingLg)
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(if (short) Dimens.spacingSm else Dimens.spacingLg),
            ) {
                when {
                    state.card == TourCard.INTRO -> Unit
                    short -> ShortTourHeader(state.card)
                    else -> TourHeader(state.card)
                }
                CardBody(
                    state = state,
                    selectSwap = selectSwap,
                    padLit = padLit,
                    labelPulse = labelPulse,
                    tour = tour,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                TourFooter(state = state, onDot = tour::showCard, onAction = runFooter)
            }
        }
    }
}

@Composable
private fun rememberPulse(pulse: TourPulse?, durationMs: Int): TourPulse? {
    var shown by remember { mutableStateOf<TourPulse?>(null) }
    LaunchedEffect(pulse?.serial) {
        shown = pulse
        if (pulse != null) {
            delay(durationMs.toLong())
            shown = null
        }
    }
    return shown
}

@Composable
private fun DemoLoop(tour: InputTourController, card: TourCard, touched: Boolean) {
    val reduced = reducedMotion()
    LaunchedEffect(card, touched, reduced) {
        val stepMs = demoStepMs(
            card,
            ComponentDefaults.InputTour.demoStepMs.toLong(),
            ComponentDefaults.InputTour.demoSingleStepMs.toLong(),
        ) ?: return@LaunchedEffect
        if (touched || reduced) return@LaunchedEffect
        while (true) {
            delay(stepMs)
            tour.autoStep()
        }
    }
}

@Composable
private fun TourHeader(card: TourCard) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        ) {
            Text(
                text = stringResource(R.string.input_tour_eyebrow, INPUT_TOUR_RELEASE).uppercase(),
                style = type.groupHeader,
                color = theme.accentInk,
                maxLines = 1,
            )
            card.pageNumber?.let { page ->
                Text(
                    text = stringResource(R.string.input_tour_counter, page, TOUR_PAGES.size),
                    style = type.fact,
                    color = theme.textFaint,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = stringResource(card.titleRes),
            style = type.screenTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val subtitle = card.subtitle()
        if (subtitle != null || !isShortScreen()) {
            Text(
                text = subtitle.orEmpty(),
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TourCard.subtitle(): String? = when (this) {
    TourCard.FACE_BUTTONS -> listOf(
        stringResource(R.string.settings_shell_header_main),
        stringResource(R.string.settings_main_navigation_title),
        stringResource(R.string.settings_navigation_game_buttons_title),
    ).joinToString(SETTINGS_PATH_SEPARATOR)
    TourCard.INTRO, TourCard.SHOULDERS, TourCard.TRIGGERS, TourCard.QUICK_MENU, TourCard.QUICK_PANEL -> null
}

@Composable
private fun CardBody(
    state: InputTourState,
    selectSwap: SelectSwapMode?,
    padLit: Set<InputButton>,
    labelPulse: TourPulse?,
    tour: InputTourController,
    modifier: Modifier,
) {
    val reduced = reducedMotion()
    val onPress: (InputButton) -> Unit = { tour.tapPad(it) }
    AnimatedContent(
        targetState = state.card,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val direction = state.cardDirection
                (fadeIn(tween(Motion.durationSlide)) +
                    slideInHorizontally(tween(Motion.durationSlide, easing = Motion.argosyEase)) { it * direction / CARD_SLIDE_DIVISOR })
                    .togetherWith(fadeOut(tween(Motion.durationMicro)))
            }
        },
        modifier = modifier,
        label = "tour-card",
    ) { card ->
        val content = remember(card, state.guide, selectSwap) { tourCardContent(card, state.guide, selectSwap) }
        when (card) {
            TourCard.INTRO -> IntroCard(state, content, padLit, onPress)
            TourCard.FACE_BUTTONS -> FaceCard(state, content, padLit, labelPulse, onPress, tour)
            TourCard.SHOULDERS, TourCard.TRIGGERS, TourCard.QUICK_MENU ->
                SplitCard(card, state, content, padLit, labelPulse, onPress, tour)
            TourCard.QUICK_PANEL -> Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                Box(modifier = Modifier.weight(1f)) {
                    SplitCard(card, state, content, padLit, labelPulse, onPress, tour)
                }
                if (isNarrowTour()) PanelOverEmulatorsRow(state = state, tour = tour, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun isNarrowTour(): Boolean =
    isShortScreen() || LocalConfiguration.current.screenWidthDp < ComponentDefaults.InputTour.narrowScreenWidthDp

private const val CARD_SLIDE_DIVISOR = 50

@Composable
private fun IntroCard(
    state: InputTourState,
    content: TourCardContent,
    padLit: Set<InputButton>,
    onPress: (InputButton) -> Unit,
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val short = isShortScreen()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val large = !short && maxWidth >= ComponentDefaults.InputTour.introLargeTextMinWidthDp.dp
        val showsPad = !short && maxWidth >= ComponentDefaults.InputTour.introPadMinWidthDp.dp
        val bodyStyle = if (large) {
            type.body.copy(fontSize = type.sectionTitle.fontSize, lineHeight = type.sectionTitle.lineHeight)
        } else {
            type.body
        }
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(
                    when {
                        large -> Dimens.spacingLg
                        short -> Dimens.spacingSm
                        else -> Dimens.spacingMd
                    }
                ),
            ) {
                TourHeader(TourCard.INTRO)
                GlyphParagraph(
                    text = introActionsRes(state.guide.quickNavigation),
                    glyphs = INTRO_ACTION_GLYPHS,
                    style = bodyStyle,
                    color = theme.textPrimary,
                )
                GlyphParagraph(
                    text = R.string.input_tour_intro_buttons,
                    glyphs = emptyList(),
                    style = bodyStyle,
                    color = theme.textSecondary,
                )
            }
            if (showsPad) {
                TourPadFigure(
                    window = PAD_WINDOW,
                    taught = content.taught,
                    lit = padLit,
                    onPress = onPress,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

private const val GLYPH_MARK_PREFIX = "{{glyph"
private const val GLYPH_MARK_SUFFIX = "}}"
private val GLYPH_MARK = Regex("""\{\{glyph(\d+)\}\}""")
private const val INLINE_GLYPH_ID = "tour-glyph-"
private const val INLINE_GLYPH_EM = 1.3f

/**
 * [text] with each %n$s placeholder drawn as the glyph of the n-th of [glyphs], inline with the
 * words, through the glyph layer so swaps and the icon style apply.
 */
@Composable
private fun GlyphParagraph(@StringRes text: Int, glyphs: List<InputButton>, style: TextStyle, color: Color) {
    val marks = glyphs.indices.map { "$GLYPH_MARK_PREFIX$it$GLYPH_MARK_SUFFIX" }
    val raw = stringResource(text, *marks.toTypedArray())
    val annotated = remember(raw) {
        buildAnnotatedString {
            val end = GLYPH_MARK.findAll(raw).fold(0) { from, match ->
                append(raw.substring(from, match.range.first))
                appendInlineContent(INLINE_GLYPH_ID + match.groupValues[1], match.value)
                match.range.last + 1
            }
            append(raw.substring(end))
        }
    }
    val inline = glyphs.mapIndexed { index, button ->
        INLINE_GLYPH_ID + index to InlineTextContent(
            Placeholder(INLINE_GLYPH_EM.em, INLINE_GLYPH_EM.em, PlaceholderVerticalAlign.TextCenter)
        ) {
            InputGlyph(button = button, modifier = Modifier.fillMaxSize(), size = Dimens.iconMd, tint = color)
        }
    }.toMap()
    Text(text = annotated, inlineContent = inline, style = style, color = color)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FaceCard(
    state: InputTourState,
    content: TourCardContent,
    padLit: Set<InputButton>,
    labelPulse: TourPulse?,
    onPress: (InputButton) -> Unit,
    tour: InputTourController,
) {
    val icons = ControlsSettingsDelegate.ICON_OPTIONS
    val iconLabels = icons.map { stringResource(iconStyleLabel(it)) }
    val viewLabels = TOUR_VIEWS.map { stringResource(viewLabel(it)) }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (isShortScreen()) Dimens.spacingSm else Dimens.spacingMd),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        ) {
            SegmentedControl(
                options = iconLabels,
                selectedIndex = icons.indexOf(state.buttonIcons).coerceAtLeast(0),
                onSelect = { tour.chooseIcons(icons[it]) },
                focused = state.focus == TourFocus.ICONS,
                modifier = Modifier.width(segmentedInlineWidth(iconLabels)),
            )
            SegmentedControl(
                options = viewLabels,
                selectedIndex = TOUR_VIEWS.indexOf(state.guide.view).coerceAtLeast(0),
                onSelect = { tour.chooseView(it) },
                focused = state.focus == TourFocus.VIEW,
                modifier = Modifier.width(segmentedInlineWidth(viewLabels)),
            )
        }
        val figure = Modifier.weight(1f).fillMaxWidth()
        when {
            isShortScreen() -> FaceButtonsPairs(content = content, labelPulse = labelPulse, onPress = onPress, modifier = figure)
            isNarrowTour() ->
                FaceButtonsList(content = content, padLit = padLit, labelPulse = labelPulse, onPress = onPress, modifier = figure)
            else ->
                FaceButtonsFigure(content = content, padLit = padLit, labelPulse = labelPulse, onPress = onPress, modifier = figure)
        }
    }
}

@Composable
private fun FaceButtonsList(
    content: TourCardContent,
    padLit: Set<InputButton>,
    labelPulse: TourPulse?,
    onPress: (InputButton) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TourPadFigure(
            window = PAD_WINDOW,
            taught = content.taught,
            lit = padLit,
            onPress = onPress,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            content.keys.forEach { key ->
                TourKeyLabel(key = key.copy(alternates = emptyList()), pulse = labelPulse, onPress = onPress)
            }
        }
    }
}

@StringRes
private fun iconStyleLabel(icons: String): Int = when (icons) {
    ControllerProfile.ICONS_LETTERS -> R.string.input_tour_icons_letters
    ControllerProfile.ICONS_SHAPES -> R.string.input_tour_icons_shapes
    else -> R.string.input_tour_icons_positions
}

@StringRes
private fun viewLabel(view: GameButtonView?): Int = when (view) {
    null, GameButtonView.MEDIA -> R.string.input_tour_view_everywhere
    GameButtonView.HOME -> R.string.input_tour_view_home
    GameButtonView.LIBRARY -> R.string.input_tour_view_library
    GameButtonView.COLLECTIONS -> R.string.input_tour_view_collections
}

@Composable
private fun SplitCard(
    card: TourCard,
    state: InputTourState,
    content: TourCardContent,
    padLit: Set<InputButton>,
    labelPulse: TourPulse?,
    onPress: (InputButton) -> Unit,
    tour: InputTourController,
) {
    val quickNavigation = state.guide.quickNavigation
    val library = state.library
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.CenterVertically),
        ) {
            if (!isShortScreen()) {
                TourPadFigure(
                    window = PAD_WINDOW,
                    taught = content.taught,
                    lit = padLit,
                    onPress = onPress,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                content.keys.forEach { key ->
                    TourKeyLabel(key = key, pulse = labelPulse, onPress = onPress, large = !isNarrowTour())
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        ) {
            DemoScreen(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickableNoFocus { tour.press(card.demoTapButton) },
            ) {
                when (card) {
                    TourCard.SHOULDERS -> if (quickNavigation) {
                        LetterListDemo(library.games, library.rail, state.listRow)
                    } else {
                        SectionStripDemo(library.sections, state.section, state.sectionDirection)
                    }
                    TourCard.TRIGGERS -> if (quickNavigation) {
                        SectionStripDemo(library.sections, state.section, state.sectionDirection)
                    } else {
                        LetterListDemo(library.games, library.rail, state.listRow)
                    }
                    TourCard.QUICK_MENU -> QuickMenuPreview(state.tab, state.previewSerial, library)
                    TourCard.QUICK_PANEL -> QuickPanelPreview(state.previewSerial, library)
                    TourCard.INTRO, TourCard.FACE_BUTTONS -> Unit
                }
            }
            if (card == TourCard.QUICK_PANEL && !isNarrowTour()) {
                PanelOverEmulatorsRow(state = state, tour = tour, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PanelOverEmulatorsRow(state: InputTourState, tour: InputTourController, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val labelStyle = LocalArgosyType.current.row
    val focused = state.focus == TourFocus.PANEL_TOGGLE
    val serviceOff = state.panelServiceOff
    ArgosyRow(focused = focused, modifier = modifier, onClick = { tour.togglePanelInEmulators() }) {
        RowText(
            label = stringResource(R.string.input_tour_panel_over_emulators),
            supporting = if (serviceOff) stringResource(R.string.input_tour_panel_service_off) else null,
            supportingColor = if (serviceOff) theme.statusWarning else null,
            focused = focused,
            labelStyle = labelStyle,
            labelMaxLines = 1,
            supportingMaxLines = 2,
            labelTrailing = {
                Text(
                    text = stringResource(R.string.input_tour_hold),
                    style = labelStyle,
                    color = theme.textSecondary,
                    maxLines = 1,
                )
                InputGlyph(button = InputButton.SYSTEM_BACK, size = Dimens.iconSm, tint = theme.textSecondary)
            },
            modifier = Modifier.weight(1f),
        )
        ArgosyToggle(
            checked = state.quickPanelInEmulators,
            onToggle = { tour.togglePanelInEmulators() },
            focused = focused,
        )
    }
}

private val TourCard.demoTapButton: InputButton
    get() = when (this) {
        TourCard.SHOULDERS -> InputButton.RB
        TourCard.TRIGGERS -> InputButton.RT
        TourCard.QUICK_MENU -> InputButton.LEFT_STICK_CLICK
        TourCard.QUICK_PANEL -> InputButton.RIGHT_STICK_CLICK
        TourCard.INTRO, TourCard.FACE_BUTTONS -> InputButton.A
    }

@Composable
private fun TourFooter(
    state: InputTourState,
    onDot: (Int) -> Unit,
    onAction: (TourFocus) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val showsDots = !(state.isLastCard || isShortScreen()) || maxWidth >= ComponentDefaults.InputTour.footerDotsMinWidthDp.dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            if (showsDots) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TourCard.entries.forEach { card ->
                        PageDot(card = card, current = card == state.card, onClick = { onDot(card.ordinal) })
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                state.footer.forEach { target ->
                    val label = target.footerLabelRes(state.isLastCard) ?: return@forEach
                    ActionButton(
                        label = stringResource(label),
                        onClick = { onAction(target) },
                        focused = state.focus == target,
                        icon = target.footerIcon(state.isLastCard),
                    )
                }
            }
        }
    }
}

@Composable
private fun PageDot(card: TourCard, current: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val defaults = ComponentDefaults.InputTour
    val dotWidth by animateDpAsState(
        targetValue = (if (current) defaults.pageDotActiveWidthDp else defaults.pageDotDp).dp,
        animationSpec = if (reduced) snap() else tween(Motion.durationSlide, easing = Motion.argosyEase),
        label = "tour-dot",
    )
    val description = card.pageNumber?.let { stringResource(R.string.input_tour_page_desc, it, TOUR_PAGES.size) }
        ?: stringResource(card.titleRes)
    Box(
        modifier = Modifier
            .size(width = dotWidth + Dimens.spacingMd, height = Dimens.buttonHeight)
            .clickableNoFocus(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = dotWidth, height = defaults.pageDotDp.dp)
                .clip(RoundedCornerShape(Dimens.radiusPill))
                .background(if (current) theme.accent else theme.hairlineHigh),
        )
    }
}

@get:StringRes
internal val TourCard.titleRes: Int
    get() = when (this) {
        TourCard.INTRO -> R.string.input_tour_intro_title
        TourCard.FACE_BUTTONS -> R.string.input_tour_face_title
        TourCard.SHOULDERS -> R.string.input_tour_shoulders_title
        TourCard.TRIGGERS -> R.string.input_tour_triggers_title
        TourCard.QUICK_MENU -> R.string.input_tour_menu_title
        TourCard.QUICK_PANEL -> R.string.input_tour_panel_title
    }

@StringRes
private fun TourFocus.footerLabelRes(lastCard: Boolean): Int? = when (this) {
    TourFocus.BACK -> R.string.input_tour_back
    TourFocus.CONTROLS -> R.string.input_tour_controls
    TourFocus.NEXT -> if (lastCard) R.string.input_tour_done else R.string.input_tour_next
    TourFocus.ICONS, TourFocus.VIEW, TourFocus.PANEL_TOGGLE -> null
}

private fun TourFocus.footerIcon(lastCard: Boolean) = when (this) {
    TourFocus.BACK -> Icons.AutoMirrored.Filled.KeyboardArrowLeft
    TourFocus.CONTROLS -> Icons.Default.SportsEsports
    TourFocus.NEXT -> if (lastCard) Icons.Default.Check else Icons.AutoMirrored.Filled.KeyboardArrowRight
    TourFocus.ICONS, TourFocus.VIEW, TourFocus.PANEL_TOGGLE -> null
}
