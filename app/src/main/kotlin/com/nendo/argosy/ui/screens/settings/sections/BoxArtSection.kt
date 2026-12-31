package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.components.GameCard
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.BoxArtStyleConfig
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.withoutEffects
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
fun BoxArtSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val frame = ComponentDefaults.SettingsFrame
    val narrow = LocalUiScale.current.aspectRatioClass.let {
        it != AspectRatioClass.ULTRA_WIDE && it != AspectRatioClass.WIDE
    }
    val columnWidth = if (narrow) frame.boxArtColumnWidthNarrowDp.dp else frame.boxArtColumnWidthDp.dp
    val coverWidth = if (narrow) frame.boxArtCoverWidthNarrowDp.dp else frame.boxArtCoverWidthDp.dp

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd)) {
        if (maxWidth < frame.sampleBesideMinWidthDp.dp) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                SampleCover(
                    display = uiState.display,
                    game = sampleGame(uiState, stringResource(R.string.settings_box_art_preview_game_title)),
                    size = { aspect -> height(frame.sampleAboveHeightDp.dp).aspectRatio(aspect) }
                )
                SettingsSectionPane(
                    section = boxArtSettings,
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
            return@BoxWithConstraints
        }
        Row(horizontalArrangement = Arrangement.spacedBy(frame.boxArtSampleGapDp.dp)) {
            SettingsSectionPane(
                section = boxArtSettings,
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier
                    .widthIn(max = columnWidth)
                    .weight(1.5f, fill = false)
                    .fillMaxHeight()
            )
            BoxArtPreview(
                uiState = uiState,
                coverWidth = coverWidth,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun SampleCover(display: DisplayState, game: HomeGameUi, size: Modifier.(aspectRatio: Float) -> Modifier) {
    val aspect = if (display.boxArtShape.isNative) {
        rememberCoverAspectRatio(game.coverPath, display.boxArtShape.aspectRatio)
    } else {
        display.boxArtShape.aspectRatio
    }
    CompositionLocalProvider(LocalBoxArtStyle provides previewStyle(display)) {
        GameCard(game = game, isFocused = true, modifier = Modifier.size(aspect), showRunningMark = false)
    }
}

@Composable
private fun BoxArtPreview(uiState: SettingsUiState, coverWidth: Dp, modifier: Modifier) {
    val previewGame = sampleGame(uiState, stringResource(R.string.settings_box_art_preview_game_title))

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        SampleCover(
            display = uiState.display,
            game = previewGame,
            size = { aspect -> width(coverWidth).aspectRatio(aspect) }
        )

        uiState.previewGame?.let { game ->
            Text(
                text = game.title,
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = ComponentDefaults.SettingsFrame.boxArtNameTopDp.dp)
            )
            Text(
                text = previewGame.platformDisplayName,
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }

        GradientDiagnostics(uiState)
    }
}

@Composable
private fun GradientDiagnostics(uiState: SettingsUiState) {
    val display = uiState.display
    val extraction = uiState.gradientExtractionResult ?: return
    if (display.boxArtBorderStyle != BoxArtBorderStyle.GRADIENT || !display.gradientAdvancedMode) return
    Text(
        text = stringResource(
            R.string.settings_box_art_gradient_diagnostics,
            extraction.extractionTimeMs,
            extraction.sampleCount,
            extraction.colorFamiliesUsed
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Dimens.spacingMd)
    )
}

@Composable
private fun previewStyle(display: DisplayState): BoxArtStyleConfig = BoxArtStyleConfig(
    aspectRatio = display.boxArtShape.aspectRatio,
    nativeAspectRatio = display.boxArtShape.isNative,
    cornerRadiusDp = display.boxArtCornerRadius.dp.dp,
    borderThicknessDp = display.boxArtBorderThickness.dp.dp,
    borderStyle = display.boxArtBorderStyle,
    glassBorderTintAlpha = display.glassBorderTint.alpha,
    glowAlpha = display.boxArtGlowStrength.alpha,
    isShadow = display.boxArtGlowStrength.isShadow,
    outerEffect = display.boxArtOuterEffect,
    outerEffectThicknessPx = display.boxArtOuterEffectThickness.px,
    glowColorMode = display.glowColorMode,
    accentColor = LocalBoxArtStyle.current.accentColor,
    innerEffect = display.boxArtInnerEffect,
    innerEffectThicknessPx = display.boxArtInnerEffectThickness.px,
    systemIconPosition = display.systemIconPosition,
    systemIconPaddingDp = display.systemIconPadding.dp.dp,
    platformIndicatorStyle = display.platformIndicatorStyle,
    platformIndicatorContent = display.platformIndicatorContent
).let { if (PixelLook.isOn) it.withoutEffects() else it }

private fun sampleGame(uiState: SettingsUiState, placeholderTitle: String): HomeGameUi = uiState.previewGame?.let { game ->
    HomeGameUi(
        id = game.id,
        title = game.title,
        platformId = game.platformId,
        platformSlug = game.platformSlug,
        platformDisplayName = game.platformSlug.uppercase(),
        platformShortName = game.platformSlug.uppercase(),
        coverPath = game.coverPath,
        gradientColors = uiState.gradientExtractionResult?.let { Pair(it.primary, it.secondary) },
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = game.genre,
        isFavorite = game.isFavorite,
        isDownloaded = game.isDownloaded
    )
} ?: HomeGameUi(
    id = 0,
    title = placeholderTitle,
    platformId = 0L,
    platformSlug = "snes",
    platformDisplayName = "SNES",
    platformShortName = "SNES",
    coverPath = null,
    backgroundPath = null,
    developer = null,
    releaseYear = null,
    genre = null,
    isFavorite = false,
    isDownloaded = false
)
