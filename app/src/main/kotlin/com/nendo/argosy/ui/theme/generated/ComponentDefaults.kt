// AUTO-GENERATED. DO NOT EDIT.
// Source: design-system-docs/tokens.json
// Run: node scripts/gen-tokens.mjs

@file:Suppress("unused")

package com.nendo.argosy.ui.theme.generated

import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtCornerRadius
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.DefaultView
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.data.preferences.DualScreenInputFocus
import com.nendo.argosy.data.preferences.GlassBorderTint
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.data.preferences.SystemIconPosition
import com.nendo.argosy.data.preferences.ThemeMode

object ComponentDefaults {
    object Canvas {
        const val referenceHeightUnits = 720
        const val captionUnits = 12
        const val floorMm = 1.2f
        const val compactScale = 0.9f
        const val defaultScale = 1f
        const val largeScale = 1.4f
        const val extraLargeScale = 1.6f
        const val ydpiPlausibleRatio = 2f
        const val shortHeightUnits = 480
        const val minShorterSideUnits = 360
        const val minLongerSideUnits = 420
    }

    object Presentation {
        const val edgeAlpha = 0.4f
        const val edgeClearRatio = 0.5f
        const val titleCenterAlpha = 0.74f
        const val titleMidAlpha = 0.56f
        const val titleMidRatio = 0.6f
        const val titleOverscanRatio = 0.2f
    }

    object GameShowcase {
        const val backdropCrossfadeMs = 380
        const val enterMs = 320
        const val coverDelayMs = 60
        const val textDelayMs = 120
        const val exitMs = 120
        const val coverDriftDp = 8
        const val textRiseDp = 12
        const val floatTravelDp = 6
        const val floatSlideMs = 2400
        const val floatHoldMs = 1600
        const val videoLogoHeightDp = 72
        const val videoLogoRiseDp = 24
        const val compactCoverHeightDp = 230
        const val wideCoverHeightDp = 440
        const val gutterDp = 48
        const val logoMaxWidthDp = 768
        const val logoMaxHeightDp = 360
    }

    object BoxArt {
        val shape = BoxArtShape.STANDARD
        val cornerRadius = BoxArtCornerRadius.MEDIUM
        val borderThickness = BoxArtBorderThickness.MEDIUM
        val borderStyle = BoxArtBorderStyle.SOLID
        val glassBorderTint = GlassBorderTint.OFF
        val glowStrength = BoxArtGlowStrength.MEDIUM
        val outerEffect = BoxArtOuterEffect.GLOW
        val outerEffectThickness = BoxArtOuterEffectThickness.THIN
        val innerEffect = BoxArtInnerEffect.SHADOW
        val innerEffectThickness = BoxArtInnerEffectThickness.MEDIUM
        val glowColorMode = GlowColorMode.AUTO
        val systemIconPosition = SystemIconPosition.TOP_LEFT
        val systemIconPadding = SystemIconPadding.MEDIUM
    }

    object Launcher {
        const val overlayDarkAlpha = 0.7f
        const val focusGlowAlpha = 0.4f
        const val accentInkContrastRatio = 4.5f
        const val accentInkDarkenStep = 0.05f
        const val accentLightnessDark = 0.65f
        const val accentLightnessLight = 0.35f
        const val accentLightnessMaxDark = 0.9f
        const val accentLightnessMinLight = 0.15f
        const val accentLightnessStep = 0.01f
        const val accentFocusFillAlpha = 0.24f
        const val focusLabelLightenRatio = 0.45f
        val themeMode = ThemeMode.SYSTEM
        val defaultView = DefaultView.HOME
        val gridDensity = GridDensity.NORMAL
        const val installedOnlyHome = false
    }

    object Focus {
        const val scaleFocused = 1.1f
        const val scaleDefault = 1f
        const val alphaFocused = 1f
        const val alphaUnfocused = 0.85f
        const val fillAlpha = 0.24f
        const val fillAlphaOnArt = 0.34f
        const val liftDp = 6
    }

    object ActionButton {
        const val restFillAlpha = 0.82f
        const val disabledFillAlpha = 0.6f
        const val iconSize = 20
        const val iconGap = 10
        const val iconOnlySize = 44
    }

    object HintCluster {
        const val pillHeight = 32
        const val pillPaddingH = 12
        const val glyphSize = 18
        const val glyphGap = 6
        const val hintGap = 8
        const val joinedGap = 16
        const val edgeMargin = 16
        const val maxHints = 3
        const val pillFillAlpha = 0.92f
        const val disabledContentAlpha = 0.4f
    }

    object Toggle {
        const val trackWidth = 44
        const val trackHeight = 24
        const val trackRadius = 7
        const val knobWidth = 12
        const val knobHeight = 20
        const val knobRadius = 5
    }

    object TrackSlider {
        const val trackHeight = 6
        const val trackRadius = 2
        const val thumbSize = 10
        const val gradientShiftRatio = 0.1f
    }

    object ProgressBar {
        const val height = 6
        const val stripeWidth = 7
        const val stripeGap = 5
        const val gradientShiftRatio = 0.1f
        const val sweepMs = 1400
        const val sweepWidthRatio = 0.35f
    }

    object DownloadItem {
        const val rowHeight = 92
        const val thumbSize = 64
        const val cancelRestAlpha = 0.55f
    }

    object DownloadMark {
        const val ringStrokeRatio = 0.12f
        const val stilledAlpha = 0.5f
        const val badgeFillAlpha = 0.85f
        const val labelMinSizeDp = 28
    }

    object RaNotice {
        const val widthDp = 320
        const val badgeSizeDp = 36
        const val badgeFrameDp = 2
        const val countdownDp = 2
    }

    object GameListRow {
        const val rowHeight = 84
        const val compactRowMinHeight = 32
        const val compactArtworkAspectRatio = 0.75f
        const val compactArtworkMaxWidthRatio = 0.45f
        const val footerHeight = 22
        const val footerSecondTabAlpha = 0.55f
        const val footerThirdTabAlpha = 0.3f
        const val focusBorderWidth = 3
        const val completionBarWidth = 64
        const val completionBarHeight = 4
        const val friendAvatarSize = 20
        const val maxFriendAvatars = 3
        const val friendOverlapRatio = 0.35f
        const val estimateFillAlphaDark = 0.35f
        const val estimateFillAlphaLight = 0.45f
    }

    object CollectionCell {
        const val rowHeight = 132
        const val mosaicCoverGap = 2
        const val mosaicScrollDpPerSecond = 90
        const val mosaicScrollRampMs = 700
    }

    object VolumeMeter {
        const val height = 12
        const val radius = 2
        const val segmentGap = 2
        const val otherFillAlpha = 0.35f
    }

    object StorageLegend {
        const val swatchSize = 10
        const val gap = 12
    }

    object StorageScale {
        const val minFillRatio = 0.04f
        const val listPaneRatio = 0.43f
        const val listCoverWidth = 38
        const val listCoverHeight = 52
        const val splitMinWidth = 720
    }

    object CategoryTile {
        const val minHeight = 68
        const val chipSize = 40
        const val swatchSize = 14
    }

    object PlayTimeChart {
        const val seriesSlots = 6
        const val surfaceGap = 2
        const val waveRowHeight = 24
        const val waveRowGap = 2
        const val waveLabelWidth = 36
        const val waveSamplesPerHour = 6
        const val waveMinAmplitude = 1
        const val waveRestAlpha = 0.55f
        const val waveEdgeAlpha = 0.6f
        const val calendarCell = 18
        const val calendarCellMax = 37
        const val calendarLabelWidth = 30
        const val calendarLevels = 4
        const val calendarEmptyAlpha = 0.35f
        const val calendarRampFloor = 0.35f
        const val calendarShadeLow = 0.4f
        const val calendarShadeHigh = 0.7f
        const val calendarDetailRows = 6
        const val calendarDetailCover = 28
        const val calendarWeeks = 26
        const val calendarPanelWidth = 300
        const val mosaicHeight = 220
        const val mosaicMinShareRatio = 0.04f
        const val mosaicMaxTiles = 12
        const val mosaicFallbackAlpha = 0.25f
        const val mosaicCollageAlpha = 0.7f
        const val mosaicCollageCell = 40
        const val mosaicGap = 6
        const val mosaicTileRadius = 8
        const val mosaicFactsWidth = 170
        const val mosaicCaptionTop = 48
        const val mosaicCaptionPadding = 10
        const val mosaicCaptionFloorAlpha = 0.92f
        const val listCoverWidth = 38
        const val listCoverHeight = 52
        const val listRowHeight = 88
        const val listBarHeight = 6
        const val listBarInset = 6
        const val listBarMinFillRatio = 0.02f
        const val listFootHeight = 44
        const val legendSwatch = 10
        const val legendRowsPerColumn = 3
        const val legendGap = 22
        const val factsColumns = 3
        const val factsTrimRatio = 0.1f
        const val factGap = 48
        const val legendShareWidth = 48
        const val figureFoot = 44
        const val figureMinHeight = 300
        const val figurePaddingHorizontal = 20
        const val figurePaddingVertical = 18
        const val figurePaddingNarrow = 16
        const val figureGap = 18
        const val figureEngagedFillAlpha = 0.06f
        const val waveRowHeightMax = 40
        const val waveLabelWidthWide = 44
        const val calendarGap = 4
        const val calendarLabelWidthWide = 36
        const val calendarLabelWidthNarrow = 32
        const val shareBandHeight = 16
        const val shareBandGap = 2
        const val shareRowHeight = 38
        const val shareRowGap = 12
        const val shareValueWidth = 96
    }

    object HoldButton {
        const val height = 44
        const val fillAlpha = 0.3f
        const val holdDurationMs = 5000f
        const val tickMs = 50
        const val repeatStallMs = 300
        const val repeatGraceMs = 600
    }

    object Modal {
        const val blurRadius = 8
    }

    object Drawer {
        const val blurRadius = 24
    }

    object Background {
        const val blur = 40
        const val homeArtBlur = 0
        const val saturation = 100f
        const val opacity = 100
        const val useGameBackground = true
        val gradientPreset = GradientPreset.BALANCED
        const val gradientAdvanced = false
        const val videoWallpaperEnabled = false
        const val videoWallpaperDelaySeconds = 3
        const val videoWallpaperMuted = true
    }

    object ScreenDimmer {
        const val enabled = true
        const val timeoutMin = 2
        const val level = 50
    }

    object DualScreen {
        val displayRoleOverride = DisplayRoleOverride.AUTO
        val dualScreenInputFocus = DualScreenInputFocus.AUTO
    }

    object Carousel {
        const val compactWidthDp = 600
        const val headerEdgePaddingDp = 12
        const val edgeTouchHeightDp = 80
        const val badgeHeadroomDp = 24
        const val newBadgeOverflowDp = 25
        const val newBadgeWidthDp = 56
        const val newBadgeHeightDp = 38
        const val newBadgeTextHeightRatio = 0.34f
        const val newBadgeRotationDegrees = 15
        const val newBadgeCornerShiftDp = 8
        const val newBadgeCornerDropDp = 3
        const val companionCardWidth = 140
        const val companionCardWidthFocused = 200
        const val companionCardGap = 16
        const val focusSnapOffsetPx = -25
        const val viewAllIconSize = 28
        const val dotSize = 6
        const val dotSizeActive = 10
        const val dotGap = 6
        const val dotInactiveAlpha = 0.3f
    }

    object HomeCarousel {
        const val edgeDp = 40
        const val statusTopDp = 19
        const val sectionTopDp = 19
        const val sectionHeightDp = 46
        const val sectionWidthRatio = 0.6f
        const val sectionFadeRatio = 0.14f
        const val sectionLabelPadHDp = 12
        const val sectionLabelPadVDp = 7
        const val sectionGapDp = 5
        const val sectionMaxReach = 4
        const val sectionSlideMs = 280
        const val coverFocusedHeightDp = 256
        const val coverRestingHeightDp = 159
        const val coverGapDp = 14
        const val coverFloorDp = 49
        const val coverNavBarClearDp = 8
        const val coverGlowReserveDp = 28
        const val coverHeaderClearDp = 16
        const val coverRestingAlpha = 0.55f
        const val coverMoveMs = 260
        const val coverEndFadeRatio = 0.12f
        const val coverMaxAnimatedSteps = 6
        const val rowSwapOutMs = 160
        const val rowSwapInMs = 240
        const val rowSwapTravelDp = 31
        const val titleFirstRestingHeightDp = 120
        const val titleFirstCoverMaxWidthRatio = 0.42f
        const val titleFirstDataGapDp = 24
        const val titleFirstDataMaxWidthDp = 360
        const val dataWidthRatio = 0.4f
        const val dataTopDp = 120
        const val titleSeriesScale = 0.53f
        const val titleTopGapDp = 9
        const val blockGapDp = 13
        const val statRowGapDp = 9
        const val statItemGapDp = 23
        const val statIconGapDp = 8
        const val statIconDp = 18
        const val achievementBarWidthDp = 77
        const val achievementBarHeightDp = 5
        const val achievementTrackAlpha = 0.18f
        const val summaryMaxLines = 2
        const val textSwapMs = 280
        const val textSwapStaggerMs = 60
        const val textSwapOutMs = 100
        const val textSwapTravelXDp = 23
        const val textSwapTravelYDp = 12
        const val artOverscanRatio = 0.06f
        const val artFadeMs = 500
        const val artSlideMs = 600
        const val artTravelXDp = 38
        const val artTravelYDp = 26
        const val artDriftMs = 40000
        const val artDriftScaleFrom = 1.02f
        const val artDriftScaleTo = 1.09f
        const val artDriftXDp = 15
        const val artDriftYDp = 8
        const val launchDataTravelDp = 90
        const val launchSectionTravelDp = 64
        const val launchRowTravelDp = 333
        const val controlCoverHeightRatio = 0.62f
        const val controlFloorRatio = 0.13f
        const val controlNameBottomDp = 20
        const val controlNameGapDp = 20
        const val controlScrimTopAlpha = 0.84f
        const val controlScrimBottomAlpha = 0.9f
        val scrimTopStops = listOf(0f, 0.06f, 0.12f, 0.19f, 0.25f, 0.3f)
        val scrimTopAlphas = listOf(0.8f, 0.52f, 0.27f, 0.1f, 0.02f, 0f)
        val scrimSideStops = listOf(0f, 0.16f, 0.34f, 0.5f, 0.63f, 0.73f, 0.82f)
        val scrimSideAlphas = listOf(0.86f, 0.7f, 0.47f, 0.24f, 0.09f, 0.02f, 0f)
        val scrimBottomStops = listOf(0f, 0.1f, 0.2f, 0.32f, 0.44f, 0.55f, 0.64f, 0.72f)
        val scrimBottomAlphas = listOf(1f, 1f, 0.88f, 0.64f, 0.38f, 0.16f, 0.04f, 0f)
        val scrimVignetteStops = listOf(0.22f, 0.38f, 0.55f, 0.76f, 1f)
        val scrimVignetteAlphas = listOf(0f, 0.05f, 0.18f, 0.42f, 0.8f)
        const val scrimVignetteCenterXRatio = 0.32f
        const val scrimVignetteCenterYRatio = 0.34f
        const val scrimVignetteWidthRatio = 0.8f
        const val scrimVignetteHeightRatio = 0.75f
    }

    object SurfaceBackdrop {
        const val contentMaxAlpha = 0.25f
        const val wallpaperMaxAlpha = 0.5f
        const val driftCellsPerSecondRatio = 0.08f
        const val swayAmplitudeCellRatio = 0.35f
        const val swayPeriodSeconds = 24
        const val directionRingDiameter = 168
        const val cellSizeMinDp = 16
        const val cellSizeMaxDp = 120
        const val cellSizeStepDp = 8
        const val cellSizeDefaultDp = 104
        const val scatterMaxCellRatio = 0.35f
        const val jitterMaxScaleDropRatio = 0.5f
        const val jitterMaxRotationDegrees = 60
        const val stampCellRatio = 0.6f
    }

    object OverlayLegibility {
        const val scrimPaddingHorizDp = 12
        const val scrimPaddingVertDp = 6
    }

    object BatteryIndicator {
        const val terminalWidthDp = 3
    }

    object BlurredFill {
        const val brightness = 0.8f
    }

    object SeatScreen {
        const val overGameDimAlpha = 0.85f
        const val seatCardAlpha = 0.8f
        const val popFromScale = 0.8f
        const val frameWaitMs = 500
        const val slotStaggerMs = 60
    }

    object PadIcon {
        const val lengthFraction = 1.15f
        const val strokeFraction = 0.09f
        const val gapFraction = 0.06f
    }

    object MediaBackdrop {
        const val blurScale = 0.5f
        const val scrimTopAlphaDark = 0.5f
        const val scrimBottomAlphaDark = 0.9f
        const val scrimTopAlphaLight = 0.3f
        const val scrimBottomAlphaLight = 0.7f
        const val surfaceAlpha = 0.6f
        const val requestWidth = 640
        const val requestHeight = 360
        const val crossfadeMs = 380
    }

    object MediaCover {
        const val crossfadeMs = 160
    }

    object MediaDetail {
        const val posterWidthDp = 184
        const val posterHeightDp = 276
        const val posterMinWidthDp = 104
        const val infoMinWidthDp = 240
        const val posterGapDp = 32
        const val miniPosterWidthDp = 26
        const val miniPosterHeightDp = 39
        const val overviewMaxWidthDp = 680
        const val statusGapDp = 12
        const val castColumns = 6
        const val castColumnsNarrow = 4
        const val similarColumns = 6
        const val similarColumnsNarrow = 4
        const val seasonTabHeightDp = 40
        const val seasonTabPadHDp = 18
        const val episodeRowHeightDp = 104
        const val episodeThumbWidthDp = 156
        const val episodeThumbHeightDp = 88
        const val episodeStatusWidthDp = 96
    }

    object MediaLibrary {
        const val edgeDp = 40
        const val searchFieldWidthDp = 360
        const val compactMaxHeightDp = 660
        const val shelfCardWidthDp = 276
        const val shelfCardHeightDp = 155
        const val shelfCardWidthCompactDp = 213
        const val shelfCardHeightCompactDp = 120
        const val shelfPosterWidthDp = 144
        const val shelfPosterWidthCompactDp = 112
        const val shelfGapDp = 14
        const val shelfHeaderHeightDp = 26
    }

    object Audiobooks {
        const val tallCoverRatio = 0.6667f
        const val listeningCardWidthDp = 300
        const val listeningCoverHeightDp = 108
        const val stackStepDp = 6
        const val stackScale = 0.94f
        const val showcaseCoverHeightRatio = 0.86f
        const val showcaseCoverWidthRatio = 0.34f
    }

    object PageTabs {
        const val topDp = 16
        const val heightDp = 38
        const val paddingDp = 14
        const val gapDp = 4
        const val countGapDp = 8
    }

    object BoxArtBorder {
        const val glassBlurDp = 8
        val glassRingBlursDp = listOf(24f, 12f, 6f, 3f, 1.5f, 0.8f, 0.4f, 0.1f)
    }

    object DownloadCover {
        const val waveAmplitudeDp = 5
    }

    object CustomGrid {
        const val swipePageThresholdDp = 48
        const val folderColumns = 4
        const val folderColumnsSmall = 6
        const val folderColumnsLarge = 3
        const val folderMosaicCount = 4
        const val folderPanelWidthDp = 690
        const val folderMemberGapDp = 14
        const val stickerOutlineThinRatio = 0.015f
        const val stickerOutlineMediumRatio = 0.03f
        const val stickerOutlineThickRatio = 0.05f
        const val sectionMusicPickupMs = 3000
    }

    object GridEditor {
        const val cardWidthDp = 148
        const val cardHeightDp = 84
        const val soloCardWidthDp = 320
        const val idleStripAlpha = 0.6f
        const val fadedCardAlpha = 0.15f
        const val holdRingStrokeDp = 3
        const val removeHoldMs = 1000
        const val lookSliderStep = 5
        const val pageThumbWidthDp = 72
        const val pageThumbHeightDp = 44
        const val scrollThumbLengthDp = 104
        const val pageThumbTileAlpha = 0.55f
        const val dropPreviewScale = 0.6f
        const val dropPreviewAlpha = 0.75f
        const val configSettleMs = 450
        const val pillGridGapDp = 24
    }

    object LibraryStack {
        const val sliverDp = 15
        const val pileSlivers = 3
        const val fanSlivers = 5
        const val fanMaxCoverRatio = 2.2f
        const val exitSlideRatio = 0.5f
        const val gapTextReserveDp = 384
        const val gapNamesMinDp = 64
        const val gapFactsMinDp = 154
        const val gapPaddingDp = 8
        const val gapFactsPaddingDp = 23
        const val liftDp = 6
        const val liftEngagedDp = 10
        const val engagedScale = 1.04f
        const val pileDimAlpha = 0.5f
        const val frontDimAlpha = 0.18f
        const val pileDimAlphaFocused = 0.3f
        const val pileDimAlphaEngaged = 0.1f
        const val moveMs = 260
        const val dimMs = 200
        const val preloadMargin = 6
        const val swipeStepDp = 40
        const val jumpSpan = 10
        const val jumpStepMs = 24
    }

    object RaTile {
        const val smallBadgeDp = 40
        const val wideAccountBadgeDp = 64
        const val wideGameBadgeDp = 50
        const val tallBadgeDp = 44
        const val largeBadgeDp = 56
        const val coverThumbWidthDp = 44
        const val coverThumbHeightDp = 60
        const val coverWashAlpha = 0.78f
        const val panelAlpha = 0.45f
        const val railHeightDp = 6
        const val railGapDp = 1
        const val railMaxSegments = 120
        const val accountShelfWide = 2
        const val accountShelfTall = 6
        const val gameShelfSmall = 2
        const val gameShelfWide = 3
        const val gameShelfTall = 4
    }

    object CollectionShowcase {
        const val coverScrollMsPerCover = 1400
        const val coverScrollDwellMs = 2200
        const val coversAcross = 6
    }

    object HomeLayout {
        const val titleFirstMaxSideDp = 520
    }

    object HomeLayoutPreview {
        const val shortScreenHeightRatio = 0.4f
        const val headerBarWidthRatio = 0.3f
        const val titleBarWidthRatio = 0.42f
        const val subtitleBarWidthRatio = 0.24f
        const val footerBarWidthRatio = 0.55f
        const val sectionHeadingWidthRatio = 0.22f
        const val coverTitleBarWidthRatio = 0.7f
        const val focusedTitleBarWidthRatio = 0.34f
        const val badgeWidthRatio = 0.45f
        const val restingBlockAlpha = 0.45f
        const val maxHeightDp = 260
        const val stepDwellMs = 900
        const val scrollCycleMs = 9000
        const val pageDwellMs = 1800
    }

    object HomeColumns {
        const val slotsUltraWide = 7
        const val slotsWide = 5
        const val slotsCompact = 3
        const val slotsPhone = 1
        const val focusedWidthScale = 2f
        const val wideAspectMin = 1.6f
        const val ultraWideAspectMin = 2
        const val sliverWidthRatio = 0.03f
        const val stripWeightRatio = 0.76f
        const val bandWeightRatio = 0.24f
        const val unfocusedDimAlpha = 0.45f
        const val sliverDimAlpha = 0.6f
        const val topScrimHeightRatio = 0.3f
        const val topScrimAlpha = 0.75f
        const val bottomScrimHeightRatio = 0.36f
        const val bottomScrimAlpha = 0.9f
        const val secondaryTextAlpha = 0.7f
        const val kickerTrackingRatio = 0.14f
        const val dotSizeActiveDp = 6
        const val heroCrossfadeMs = 250
        const val heroMaxZoom = 1.15f
        const val heroAnalysisSizePx = 128
        const val activityStripHeightDp = 33
        const val activityStripMaxWidthDp = 252
        const val activityStripMinWidthDp = 112
        const val activityBarWidthRatio = 0.62f
        const val activityBarGapDp = 2
        const val activityTrackAlpha = 0.1f
        const val progressLoadDebounceMs = 300
        const val takeoverBeatMs = 600
        const val takeoverInfoDelayMs = 400
        const val takeoverLogoWidthRatio = 0.28f
        const val takeoverCoverWidthRatio = 0.12f
        const val takeoverScrimHeightRatio = 0.5f
        const val waterAmplitudeRatio = 0.025f
        const val progressLabelMinPanelWidthDp = 240
        const val columnWidthDp = 115
        const val focusedWidthDp = 692
        const val columnShrinkFromDp = 461
        const val columnGapDp = 10
        const val focusedMaxWidthRatio = 0.6f
        const val edgeDp = 40
        const val moveMs = 250
        const val textLagMs = 100
        const val playLagMs = 240
        const val textSwapOutMs = 100
        const val textSwapTravelDp = 12
        val artFadeStops = listOf(0f, 0.06f, 0.12f, 0.18f, 0.7f, 0.8f, 0.9f, 0.98f)
        val artFadeAlphas = listOf(0f, 0.3f, 0.72f, 1f, 1f, 0.68f, 0.26f, 0f)
        const val restingShadeAlpha = 0.42f
        const val restingColumnAlpha = 1f
        const val focusShadowWidthDp = 28
        const val focusShadowAlpha = 0.45f
        const val heroRequestMaxPx = 720
        const val kickerTopRatio = 0.215f
        const val kickerPadHDp = 17
        const val kickerGapDp = 2
        const val sectionStripHeightDp = 64
        const val captionBandGapDp = 32
        const val kickerShadowBlurDp = 6
        const val kickerShadowAlpha = 0.9f
        const val captionBottomRatio = 0.307f
        const val captionPadHDp = 12
        const val captionGapDp = 2
        const val captionScrimHeightDp = 120
        val captionScrimStops = listOf(0f, 0.3f, 0.55f, 0.8f, 1f)
        val captionScrimAlphas = listOf(0f, 0.4f, 0.78f, 0.4f, 0f)
        const val pipsCenterRatio = 0.453f
        const val pipsEndDp = 12
        const val pipSizeDp = 6
        const val pipActiveHeightDp = 22
        const val pipGapDp = 6
        const val pipRestingAlpha = 0.5f
        const val pipMaxCount = 10
        const val bandBottomDp = 10
        const val bandHeightDp = 142
        const val bandStackedHeightDp = 260
        const val bandPadHDp = 15
        const val bandPadTopDp = 13
        const val bandGapDp = 26
        const val bandCoverWidthDp = 116
        const val bandStackedCoverWidthDp = 82
        const val bandCoverRiseDp = 33
        const val bandCoverTravelDp = 47
        const val bandCoverMoveMs = 170
        const val bandLineGapDp = 7
        const val titleSeriesScale = 0.5f
        const val playWidthRatio = 0.33f
        const val titleFirstMinWidthDp = 240
        const val playRowGapDp = 7
        const val playLabelWidthDp = 84
        const val playLabelGapDp = 13
        const val nameLineBottomDp = 26
        const val launchBandTravelDp = 205
        const val backdropShadeAlpha = 0.6f
        const val lastPlayedHintRoomDp = 155
        const val sideCoverAspect = 0.75f
        const val sideCoverFadeRate = 2
        const val emblemWidthRatio = 0.55f
        const val emblemLogoHeightRatio = 0.22f
        const val emblemCoverHeightRatio = 0.42f
        const val emblemBiasY = -0.2f
        val scrimVignetteStops = listOf(0.38f, 0.5f, 0.62f, 0.75f, 0.88f, 1f)
        val scrimVignetteAlphas = listOf(0f, 0.03f, 0.1f, 0.22f, 0.4f, 0.6f)
        const val scrimVignetteCenterXRatio = 0.5f
        const val scrimVignetteCenterYRatio = 0.34f
        const val scrimVignetteWidthRatio = 0.85f
        const val scrimVignetteHeightRatio = 0.8f
        val scrimBottomStops = listOf(0f, 0.05f, 0.11f, 0.21f, 0.31f, 0.38f)
        val scrimBottomAlphas = listOf(0.6f, 0.54f, 0.39f, 0.22f, 0.08f, 0f)
        val scrimLabelStops = listOf(0f, 0.35f, 0.6f, 0.82f, 1f)
        val scrimLabelAlphas = listOf(0.85f, 0.72f, 0.42f, 0.14f, 0f)
        val scrimPlayAlphas = listOf(0.72f, 0.66f, 0.42f, 0.14f, 0f)
        const val scrimPlayRadiusXRatio = 0.95f
        const val scrimPlayRadiusYDp = 150
        const val scrimLabelCenterXDp = 90
        const val scrimLabelRadiusXDp = 300
        const val scrimLabelRadiusYDp = 120
    }

    object TitleCard {
        const val minArtWidthPx = 1000
        const val minArtAspect = 1.6f
        const val widthPx = 1280
        const val heightPx = 720
        const val baseShade = 0.45f
        const val edgeShade = 0.7f
        const val lightCenterYRatio = 0.4f
        const val lightRadiusRatio = 0.55f
    }

    object LetterJumpOverlay {
        const val letterFontSizeSp = 120
        const val letterAlpha = 0.7f
    }

    object MusicColumns {
        const val heroBlurDp = 24
        const val heroSaturation = 0.35f
        const val sleeveSizeRatio = 0.62f
        const val sleeveStackOffsetRatio = 0.09f
        const val sleeveBackDimAlpha = 0.35f
        const val sleeveCenterBiasRatio = -0.4f
        const val recordSlideRatio = 0.32f
        const val recordLabelRatio = 0.5f
        const val recordHoleRatio = 0.035f
        const val recordGrooveCount = 5
        const val recordGrooveAlpha = 0.07f
        const val recordSheenAlpha = 0.12f
        const val recordSlideMs = 450
        const val recordSlideDelayMs = 150
        const val trackNumberWidthDp = 32
        const val flipDragDp = 48
        const val flipMs = 320
        const val contentsCoverWeightRatio = 0.42f
        const val contentsSleeveRatio = 0.66f
        const val contentsSleeveBiasRatio = -0.3f
        const val skeletonColumns = 5
        const val detailsTitleMaxLines = 1
        const val neighbourMinWidthDp = 48
        const val contentsReadingWidthRatio = 0.58f
        const val showcaseStackWeightRatio = 0.45f
        const val showcaseTitleMaxLines = 2
        const val searchTileWidthDp = 152
        const val searchFieldWidthDp = 360
    }

    object MusicStats {
        const val trackTileDp = 112
        const val albumTileDp = 128
        const val artistTileWidthDp = 152
        const val gameCoverWidthDp = 84
        const val gameCoverHeightDp = 112
        const val recapCoverDp = 56
        const val tileTitleMaxLines = 1
    }

    object BuildingLibrary {
        const val wallColumns = 6
        const val wallColumnsMax = 10
        const val infoMinWidthDp = 220
        const val wallColumnsPresentation = 8
        const val wallWidthRatio = 0.75f
        const val infoWidthRatio = 0.32f
        const val splitTopRatio = 0.44f
        const val splitBottomRatio = 0.34f
        const val splitFalloffRatio = 0.1f
        const val hexSizeDp = 12
        const val hexGapDp = 2
        const val hexBaseAlpha = 0.02f
        const val hexPulseMinAlpha = 0.1f
        const val hexPulseMaxAlpha = 0.2f
        const val hexFadeMs = 200
        const val waveSpeedDpPerSecond = 120
        const val waveSpeedVariation = 0.1f
        const val waveAmplitudeDp = 24
        const val waveLengthMinRatio = 0.4f
        const val waveLengthMaxRatio = 0.8f
        const val waveSpawnMinMs = 1500
        const val waveSpawnMaxMs = 4000
        const val waveMaxActive = 2
        const val waveHitChance = 0.75f
        const val waveHitMinAlpha = 0.1f
        const val waveHitMaxAlpha = 0.15f
        const val hexSpawnMs = 140
        const val wallCoverLimit = 150
        const val wallBatchMs = 250
        const val wallSpawnStepMs = 120
        const val wallRevealBacklog = 24
        const val wallFollowPerSecond = 3
        const val coverAspectRatio = 0.75f
        const val wallFadeHeightRatio = 0.16f
        const val finishHoldMs = 1500
        const val startTimeoutMs = 8000
    }

    object FullScreenPicker {
        const val listMaxWidthDp = 720
        const val rowHeightDp = 64
        const val thumbWidthDp = 40
        const val previewWidthDp = 280
        const val drawerPreviewWidthDp = 120
        const val drawerWidthRatio = 0.4f
        const val drawerMinWidthDp = 240
    }

    object CoverGlow {
        const val orbCount = 5
        val orbRadiusRatios = listOf(0.9f, 0.78f, 0.66f, 0.58f, 0.5f, 0.72f)
        const val orbReferenceAspectRatio = 1.7778f
        const val orbAlphaDark = 0.6f
        const val orbAlphaLight = 0.65f
        const val orbSoftCount = 3
        val orbSoftAnchorYRatios = listOf(0.2f, 0.75f, 0.45f)
        val orbSoftRadiusRatios = listOf(0.62f, 0.78f, 0.62f)
        val orbSoftPeriodsSeconds = listOf(38f, 47f, 56f)
        const val orbSoftOrbitXRatio = 0.14f
        const val orbSoftOrbitYRatio = 0.12f
        const val orbSoftMuteRatio = 0.55f
        const val orbSoftAlpha = 0.8f
        val orbSoftStops = listOf(0f, 0.55f, 1f)
        val orbSoftAlphas = listOf(1f, 0.45f, 0f)
        const val orbSoftKickRatio = 0.4f
        const val orbDustCount = 30
        const val orbDustPixieEvery = 5
        const val orbDustRadiusMinRatio = 0.025f
        const val orbDustRadiusSpanRatio = 0.04f
        const val orbDustAlphaMin = 0.18f
        const val orbDustAlphaSpan = 0.4f
        const val orbPixieRadiusMinRatio = 0.1f
        const val orbPixieRadiusSpanRatio = 0.07f
        const val orbPixieAlphaMin = 0.7f
        const val orbPixieAlphaSpan = 0.25f
        const val orbDustOrbitMinRatio = 0.03f
        const val orbDustOrbitXSpanRatio = 0.08f
        const val orbDustOrbitYSpanRatio = 0.09f
        const val orbDustPeriodMinSeconds = 11
        const val orbDustPeriodSpanSeconds = 22
        const val orbDustLightenRatio = 0.35f
        val orbDustStops = listOf(0f, 0.04f, 0.09f, 0.16f, 0.28f, 0.5f, 0.75f, 1f)
        val orbDustAlphas = listOf(1f, 0.78f, 0.42f, 0.2f, 0.1f, 0.045f, 0.015f, 0f)
        const val orbDustKickRatio = 3.5f
        const val orbKickEnergy = 0.55f
        const val orbKickDecaySeconds = 0.9f
        const val orbSaturationMaxRatio = 1f
        const val orbLightnessMinDark = 0.3f
        const val orbLightnessMaxDark = 0.7f
        const val orbLightnessMinLight = 0.55f
        const val orbLightnessMaxLight = 0.84f
        const val orbLightnessKeepRatio = 0.75f
        val hueShiftsDegrees = listOf(0f, 4f, -4f, 6f, -6f, 3f)
        val lightnessSteps = listOf(0f, 0.05f, -0.05f, 0.08f, -0.03f, 0.04f)
        const val dominantOrbShareRatio = 0.6f
        val seedRankWeights = listOf(1f, 0.85f, 0.75f, 0.6f)
        const val warmHueBonusRatio = 0.25f
        const val warmHueMaxDegrees = 70
        const val warmHueWrapDegrees = 330
        const val baseLightnessDark = 0.08f
        const val baseLightnessLight = 0.94f
        const val baseSaturationRatio = 0.5f
        const val strengthFloorRatio = 0.15f
        const val contentIntensityRatio = 0.9f
        const val wallpaperIntensityRatio = 1f
        const val colorFadeMs = 2500
        const val changeDebounceMs = 350
    }

    object LaunchOverlay {
        const val scrimAlphaDark = 0.8f
        const val scrimAlphaLight = 0.55f
        const val heroScrimAlphaDark = 0.5f
        const val heroScrimAlphaLight = 0.35f
        const val fadeMs = 300
        const val veilMs = 700
        const val arrivalMs = 400
        const val audioRiseMs = 1000
        const val reflowMs = 900
        const val statusFadeMs = 700
        const val statusFadeDelayMs = 500
        const val artHeightDp = 240
        const val artHeightRatio = 0.4f
        const val titleMaxLines = 2
        const val breathPeakAlpha = 0.18f
        const val breathFloorAlpha = 0f
        const val breathSpreadDp = 28
        const val breathBlurDp = 24
        const val makeRoomCardWidthDp = 240
        const val makeRoomClosedHoldMs = 600
        const val makeRoomDeepScrimAlpha = 0.6f
        const val makeRoomClosedScale = 0.85f
        const val makeRoomClosedAlpha = 0.55f
        const val makeRoomClosedSaturation = 0f
    }

    object RunningLine {
        const val heightDp = 3
        const val edgeGapDp = 1
        const val minEndInsetDp = 8
        const val glowHeightDp = 16
        const val glowSpreadRatio = 0.12f
        const val lineTroughAlpha = 0.7f
        const val linePeakAlpha = 1f
        const val glowTroughAlpha = 0.45f
        const val glowPeakAlpha = 0.85f
        const val badgeGapDp = 4
        const val savingDashDp = 4
        const val savingGapDp = 3
        const val savingGlowAlpha = 0.35f
    }

    object ResumeOverlay {
        const val backdropDownscale = 8f
    }

    object RunningStrip {
        const val unitWidthDp = 7
        const val unitHeightDp = 11
        const val unitGapDp = 2
        const val unitRadiusDp = 2
        const val externalGapDp = 4
        const val loadedAlpha = 0.7f
        const val externalAlpha = 0.45f
        const val closingStripeDp = 2
        const val glyphTroughAlpha = 0.45f
    }

    object StatusPill {
        const val nowPlayingMaxWidthDp = 280
        const val nowPlayingMarqueeDelayMs = 3000
        const val nowPlayingMarqueeDpPerSecond = 24
        const val equaliserBarCount = 3
        const val equaliserCycleMs = 900
        const val equaliserMinHeightRatio = 0.3f
        const val equaliserBarWidthRatio = 0.2f
    }

    object RunningFrame {
        const val panelMaxWidthDp = 320
        const val statsScrimAlpha = 0.7f
    }

    object ChoiceChip {
        const val paddingHorizontalDp = 15
        const val paddingVerticalDp = 6
        const val selectedFillAlpha = 0.12f
    }

    object GameDetail {
        const val railStartDp = 20
        const val railTopDp = 77
        const val railWidthDp = 197
        const val railIconWidthDp = 48
        const val railLabelMinWidthDp = 640
        const val railRowHeightDp = 45
        const val railRowGapDp = 3
        const val contentGapDp = 33
        const val contentEndDp = 40
        const val contentTopDp = 64
        const val contentTopShortDp = 48
        const val railTopShortDp = 56
        const val miniHeaderHeightDp = 64
        const val miniHeaderGapDp = 18
        const val miniCoverWidthDp = 44
        const val miniCoverHeightDp = 58
        const val coverWidthDp = 192
        const val coverHeightDp = 256
        const val coverGapDp = 28
        const val coverMinWidthDp = 120
        const val infoMinWidthDp = 300
        const val factGapDp = 23
        const val stateGapDp = 6
        const val buttonGapDp = 8
        const val buttonRowTopDp = 18
        const val bodyTopDp = 26
        const val bodyGapDp = 38
        const val stackedEndDp = 72
        const val descriptionMinWidthDp = 220
        const val descriptionModalWidthDp = 680
        const val descriptionLines = 12
        const val descriptionLinesNarrow = 10
        const val descriptionLinesHeroElsewhere = 20
        const val playFigureWidthDp = 430
        const val playFigureWidthNarrowDp = 330
        const val playBarsHeightDp = 112
        const val playBarMinHeightDp = 5
        const val playBarRestHeightDp = 2
        const val playBarWidthRatio = 0.72f
        const val playBarPeakMedians = 4
        const val playTrackAlpha = 0.3f
        const val finishRowGapDp = 11
        const val finishBarHeightDp = 12
        const val finishBarMinWidthDp = 2
        const val maxRankedFriends = 8
        const val rankedNameWidthDp = 110
        const val rankedValueWidthDp = 76
        const val playDayPanelWidthDp = 210
        const val playDaySessions = 6
        const val playCalendarCellMaxDp = 26
        const val friendAvatarDp = 26
        const val maxFriendAvatars = 5
        const val progressHeightDp = 4
        const val downloadBarWidthDp = 192
        const val gridGapDp = 14
        const val screenshotColumns = 3
        const val screenshotColumnsNarrow = 2
        const val relatedColumns = 6
        const val relatedColumnsNarrow = 4
        const val achievementBadgeDp = 46
        const val pointsMinWidthDp = 41
        const val achievementDateInlineMinWidthDp = 480
        const val chipGapDp = 6
        const val narrowMaxAspectRatio = 1.5f
        const val backdropBlurDp = 13
        const val scrimStartAlpha = 0.9f
        const val scrimEndAlpha = 0.5f
        const val scrimEndAlphaDense = 0.85f
        const val scrimBottomAlpha = 0.7f
        const val lockedContentAlpha = 0.7f
    }

    object UnlockRecap {
        const val cardMaxWidthDp = 520
        const val monthlyCardMaxWidthDp = 1224
        const val monthlyCardMarginDp = 28
        const val monthlyCardPaddingVerticalDp = 28
        const val monthlyStackWidthDp = 560
        const val monthlyNumbersTopDp = 46
        const val monthlyCalendarColumnDp = 304
        const val monthlyCalendarColumnNarrowDp = 248
        const val monthlyTopGamesNarrowShareRatio = 0.46f
        const val monthlyPartGapDp = 22
        const val largeTileSizeDp = 96
        const val largeRowHeightDp = 120
        const val rowPaddingDp = 14
        const val rowPaddingNarrowDp = 12
        const val rowGapDp = 6
        const val rowBadgeRadiusDp = 8
        const val shortHeightDp = 400
        const val rowHeightDp = 104
        const val shortRowHeightDp = 88
        const val tileSizeDp = 80
        const val shortTileSizeDp = 64
        const val tileBorderDp = 4
        const val tileBadgeInsetDp = 8
        const val tileGlowRadiusDp = 14
        const val fadeWidthDp = 32
        const val bodyFadeHeightDp = 24
        const val scrollStepDp = 120
        const val presenceRuleDp = 3
        const val trackAlpha = 0.22f
        const val glowAlpha = 0.65f
        const val popScale = 1.1f
        const val dimmedAlpha = 0.6f
        const val scrollLeadMs = 250
        const val borderDrawMs = 450
        const val popMs = 120
        const val settleMs = 180
        const val perTileMs = 2500
        const val revealVisibleFraction = 0.6f
        const val favoriteCoverWidthDp = 64
        const val favoriteCoverHeightDp = 88
        const val rowCoverWidthDp = 34
        const val rowCoverHeightDp = 48
        const val rowBadgeSizeDp = 40
        const val rowMinHeightDp = 60
        const val calendarCellMinDp = 20
        const val calendarCellMaxDp = 24
        const val calendarGapDp = 4
        const val calendarRingInsetDp = 4
        const val calendarEmptyFillAlpha = 0.1f
        const val calendarOutsideFillAlpha = 0.035f
    }

    object InlineTilePlayer {
        const val positionPollMs = 500
        const val overlayScrimAlpha = 0.55f
        const val posterIconAlpha = 0.45f
        const val audioFadeMs = 450
    }

    object AutoGrid {
        const val entryStartScale = 0.6f
        const val entryMs = 200
        const val entryStepMs = 20
    }

    object ArtPicker {
        const val stateHeightDp = 160
        const val checkerCellDp = 8
    }

    object AlphabetRail {
        const val widthDp = 40
        const val backgroundAlpha = 0.8f
    }

    object CheckIn {
        const val columns = 3
        const val cardHeightDp = 176
        const val coverWidthDp = 78
    }

    object AppsGrid {
        const val iconSizeDp = 64
        const val tileHeightDp = 124
    }

    object ResumePlayer {
        const val cardMaxWidthDp = 520
        const val cardHeightDp = 72
        const val cardPaddingDp = 12
        const val cardGapDp = 12
        const val waveMinTextDp = 120
        const val artistMinTextDp = 80
        const val panelIdleCollapseMs = 5000
    }

    object MusicPlayer {
        const val coverSizeDp = 64
        const val transportButtonDp = 40
        const val playButtonDp = 48
        const val rowCoverDp = 40
        const val positionPollMs = 500
        const val addTracksColumns = 3
    }

    object NowPlaying {
        const val waveHeightDp = 28
        const val waveHeightCompactDp = 16
        const val waveAmplitudeDp = 5
        const val waveAmplitudeCompactDp = 3
        const val waveWavelengthDp = 5
        const val pinchRadiusDp = 56
        const val pinchRadiusCompactDp = 28
        const val playedStrokeDp = 4
        const val playedStrokeCompactDp = 3
        const val restStrokeDp = 2
        const val thumbWidthDp = 4
        const val thumbHeightDp = 20
        const val thumbHeightCompactDp = 12
        const val wavePhaseCycleMs = 2200
        const val waveRelaxMs = 420
        const val restAlpha = 0.45f
        const val discSizeDp = 280
        const val simpleArtDp = 88
        const val stageDiscDp = 144
        const val recordRpm = 33.3f
        const val cdRpm = 60f
        const val spinStopMs = 900
        const val uprightMinMs = 300
        const val uprightMaxMs = 600
        const val grooveCount = 6
        const val grooveInnerRatio = 0.5f
        const val grooveOuterRatio = 0.95f
        const val recordLabelRatio = 0.5f
        const val recordHoleRatio = 0.035f
        const val cdHubRatio = 0.3f
        const val cdHoleRatio = 0.12f
        const val cdRainbowAlpha = 0.16f
        const val queueWidthRatio = 0.55f
        const val transportButtonDp = 48
        const val playButtonDp = 64
        const val waveBarWidthDp = 2
        const val waveBarPitchDp = 4
        const val waveFadeInMs = 600
        const val waveBarAlpha = 0.22f
        const val waveLoudnessFloorRatio = 0.35f
        const val waveLoudnessSettleMs = 180
        const val visualizerHeightRatio = 0.5f
        const val visualizerBarGapDp = 8
        const val visualizerBarAlpha = 0.14f
        const val visualizerGlowAlpha = 0.2f
        const val visualizerGlowDp = 28
        const val visualizerFallRatioPerSecond = 1.6f
    }

    object Segmented {
        const val heightDp = 32
        const val gapDp = 2
        const val trackPaddingDp = 2
        const val minSegmentWidthDp = 56
        const val budgetCharsWide = 40
        const val budgetCharsNarrow = 33
        const val optionPaddingChars = 3
        const val optionMinChars = 7
    }

    object RowFrame {
        const val restFillAlpha = 0.022f
        const val disabledContentAlpha = 0.4f
        const val gapDp = 10
        const val paddingHorizontalDp = 12
        const val paddingVerticalDp = 7
        const val sideActionsMinWidthDp = 400
        const val pillMaxRowShareRatio = 0.5f
        const val valueMaxWidthDp = 240
    }

    object Stepper {
        const val gapDp = 12
        const val valueMinWidthDp = 30
    }

    object HueSlider {
        const val barHeightDp = 12
        const val thumbWidthDp = 6
        const val thumbHeightDp = 18
        const val swatchSizeDp = 16
        const val steps = 36
    }

    object SwitchedSlider {
        const val chipSizeDp = 32
        const val chipRadiusDp = 6
        const val offTrackAlpha = 0.4f
    }

    object OverlayPage {
        const val chipHeightDp = 34
        const val chipOffAlpha = 0.4f
        const val editorColumnWidthDp = 540
        const val editorColumnWidthNarrowDp = 474
        const val editorPaneGapDp = 24
        const val mapWidthDp = 384
        const val mapWidthNarrowDp = 360
        const val mapWallBandRatio = 0.15f
    }

    object QuickPanel {
        const val offlineAvatarAlpha = 0.6f
        const val disabledContentAlpha = 0.38f
        const val sectionLabelTrackingSp = 1.5f
        const val statsSparklineHeightDp = 20
        const val statsSparklineStrokeDp = 1.5f
        const val statsSparklineAlpha = 0.55f
        const val statsTileFillAlpha = 0.5f
        const val statsTempWarmC = 70
        const val statsTempHotC = 85
        const val maxWidthRatio = 0.65f
        const val minWidthDp = 360
        const val railTopPaddingDp = 18
        const val railItemDp = 36
        const val railGapDp = 14
        const val railIconDp = 19
        const val railCurrentFillAlpha = 0.09f
    }

    object GameOverlay {
        const val fillAlpha = 0.72f
        const val chipsWrapWidthRatio = 0.4f
        const val performanceWidthDp = 300
        const val pacingGraphHeightDp = 36
        const val wallMeterBarDp = 3
        const val pacingBarGapDp = 1
        const val pacingTargetDashDp = 3
        const val pacingTargetStrokeDp = 1
        const val pacingRangeTargets = 2
        const val snapDistanceDp = 32
        const val edgeMarginDp = 8
        const val dragOutlineDp = 1
        const val maxNoticeShiftRatio = 0.5f
        const val newReadoutHighlightMs = 4000
    }

    object Connections {
        const val forgetHoldMs = 3000
        const val pulseRingScale = 1.5f
        const val pulseRingAlpha = 0.45f
        const val pairArcDegrees = 90
        const val reducedRingAlpha = 0.5f
        const val foundRiseDp = 12
        const val successTintAlpha = 0.15f
        const val successHoldMs = 600
    }

    object QuickMenuRandom {
        const val coverWidthMaxRatio = 0.4f
        const val portraitCoverWidthRatio = 0.5f
        const val coverAspectRatio = 0.75f
        const val backdropBlurDp = 32
        const val backdropScrimStartAlpha = 0.55f
        const val backdropScrimEndAlpha = 0.85f
        const val descriptionMaxLines = 3
    }

    object QuickMenu {
        const val sheetHeightRatio = 0.82f
        const val headerPillWidthDp = 320
        const val sheetScrimAlpha = 0.6f
        const val listPaneRatio = 0.52f
        const val dimmedTileAlpha = 0.35f
        const val previewCoverWidthRatio = 0.26f
        const val playStripHeightDp = 110
        const val playStripRestAlpha = 0.45f
        const val playStripStubDp = 3
        const val chipTintAlpha = 0.22f
        const val historyTileAlpha = 0.5f
        const val gridColumnsDualScreen = 5
        const val gridColumnsLandscape = 8
        const val gridColumnsPortrait = 3
        const val swipeCommitRatio = 0.3f
        const val dismissDragRatio = 0.25f
        const val flingVelocityDp = 1200
        const val dragHandleWidthDp = 36
        const val dragHandleHeightDp = 4
        const val groupLabelHeightDp = 24
        const val miniMaxWidthDp = 720
    }

    object LauncherDock {
        const val appIconSizeDp = 36
        const val appGapDp = 16
        const val surfaceAlpha = 0.55f
    }

    object FrostedSurface {
        const val fillAlpha = 0.8f
        const val chromeHeightDp = 52
        const val compactHeaderViewportHeightDp = 480
        const val compactChromeVerticalPaddingDp = 6
        const val minimumTouchTargetDp = 48
        const val chromeFontSizeSp = 20
        const val navigationTriggerViewportToPaintedHeightRatio = 1.5f
        const val navigationInactiveFontSizeSp = 18
        const val navigationMaxWidthDp = 480
        const val statusClockFontSizeSp = 17
        const val statusBatteryFontSizeRatio = 0.75f
        const val statusFullMinWidthDp = 480
        const val statusPaddingHorizontalDp = 24
    }

    object SurfaceMaterial {
        const val strengthDefault = 50
        const val strengthMin = 10
        const val strengthMax = 100
        const val strengthStep = 10
        const val rowSolidAlpha = 0.1f
        const val focusSolidAlpha = 0.15f
        const val raisedPanelSolidAlpha = 0.92f
        const val panelMinAlpha = 0.45f
        const val panelMaxAlpha = 0.92f
        const val rowMinAlpha = 0.04f
        const val rowMaxAlpha = 0.16f
        const val focusMinAlpha = 0.18f
        const val focusMaxAlpha = 0.34f
        const val headerMinAlpha = 0.35f
        const val headerMaxAlpha = 0.85f
        const val chromeMinAlpha = 0.4f
        const val chromeMaxAlpha = 0.85f
        const val glassFillRatio = 0.65f
        const val lightGroundFloorAlpha = 0.85f
        const val glassMinSdk = 31
        const val glassSampleDownscale = 4f
        const val glassMaxBlurHz = 30
        const val translucentScrimRatio = 0.7f
        const val headerFadeDp = 24
    }

    object Overlay {
        const val panelFillAlpha = 0.72f
        const val panelGlassMinAlpha = 0.52f
        const val panelGlassMaxAlpha = 0.97f
        const val panelTranslucentMinAlpha = 0.55f
        const val panelTranslucentMaxAlpha = 0.97f
        const val panelUnblurredFillAlpha = 0.94f
        const val panelBlurDp = 33
        const val panelSaturation = 1.2f
        const val dimAlpha = 0.5f
        const val dimStackedAlpha = 0.35f
        const val shadowBlurDp = 36
        const val shadowOffsetYDp = 12
        const val shadowDarkAlpha = 0.6f
        const val shadowDarkStackedAlpha = 0.75f
        const val shadowLightAlpha = 0.2f
        const val shadowLightStackedAlpha = 0.3f
        const val liveDimAlpha = 0.25f
        const val focusFillAlpha = 0.24f
        const val dangerFocusFillAlpha = 0.2f
        const val drawerMaxWidthRatio = 0.4f
        const val modalMaxWidthRatio = 0.9f
        const val modalMaxHeightRatio = 0.85f
        const val modalWidthDp = 460
        const val modalPaddingTopDp = 22
        const val modalPaddingDp = 15
        const val modalTitleInsetDp = 10
        const val modalActionsGapDp = 18
        const val fadeMs = 200
        const val slideMs = 280
        const val modalEnterOffsetDp = 15
        const val drawerEnterOffsetDp = 38
        const val dimBlurDp = 2
    }

    object NavDrawer {
        const val badgeSizeDp = 22
        const val badgeFillAlpha = 0.16f
        const val edgeSwipeWidthDp = 24
        const val swipeCommitDp = 24
        const val maxWidthRatio = 0.36f
        const val minWidthDp = 220
    }

    object Notification {
        const val surfaceAlpha = 0.92f
        const val tintAlpha = 0.15f
        const val badgeHeightDp = 18
        const val badgeMinWidthDp = 22
        const val badgeFillAlpha = 0.3f
        const val bodyGlyphSizeRatio = 1.1f
    }

    object NoticeBand {
        const val textHeightDp = 32
        const val imageSizeDp = 38
        const val imageGapDp = 8
        const val trailingPaddingDp = 20
        const val edgeInsetDp = 20
        const val maxWidthRatio = 0.4f
        const val pillPaddingDp = 8
        const val pillArtPaddingDp = 4
        const val pillEdgeMarginDp = 12
        const val glassAlpha = 0.92f
        const val textShadowBlurDp = 4
        const val ringWidthDp = 1
        const val ringGapDp = 1.5f
        const val glyphSizeRatio = 0.58f
        const val coverHeightRatio = 1.4f
        const val coverReferenceWidthDp = 120
        const val stackLayerOffsetDp = 10
        const val stackShiftDp = 4
        const val stackRotationDeg = -14
        const val stackScaleStep = 0.04f
        const val stackDarkenAlpha = 0.18f
        const val stackHeadroomDp = 4
        const val fanSpreadScale = 2f
        const val fanOutMs = 220
        const val fanSettleMs = 280
        const val arriveOffsetDp = 12
        const val enterOffsetDp = 10
        const val exitOffsetDp = 6
        const val exitMs = 200
        const val textSwapMs = 180
        const val textSwapDelayMs = 40
        const val barHeightDp = 1.5f
        const val barGapDp = 3
        const val barTrackAlpha = 0.25f
        const val indeterminateMs = 1200
        const val indeterminateSegmentRatio = 0.3f
    }

    object Milestone {
        const val stepToComeAlpha = 0.18f
        const val lockedAlpha = 0.55f
        const val heldFillAlpha = 0.34f
        const val ringMinDp = 40
        const val noticeMedalDp = 46
        const val noticeMedalGapDp = 2.5f
        const val noticePitchDp = 40
        const val noticePitchNarrowDp = 22
        const val noticePilePitchDp = 6
        const val noticeMinWidthDp = 256
        const val noticeNarrowCanvasDp = 600
        const val noticeTallyGapDp = 14
        const val noticePulseDp = 2
        const val noticeArriveDp = 14
        const val belowAchievementDp = 80
        const val rowMedalDp = 64
        const val rowMedalSmallDp = 52
        const val rowCellDp = 104
        const val rowSmallMax = 6
        const val rowMin = 5
        const val gridMedalDp = 64
        const val gridCellDp = 108
        const val gridGapDp = 4
        const val paneWidthDp = 320
        const val paneNarrowWidthDp = 272
        const val paneBottomDp = 56
        const val detailMedalDp = 104
        const val detailMedalSmallDp = 88
        const val detailMedalLargeDp = 176
        const val detailLargeWidthDp = 620
        const val factRowHeightDp = 28
        const val progressHeightDp = 4
        const val pinMarkDp = 20
        const val pinIconDp = 13
        const val newDotDp = 12
        const val markGapDp = 2
        const val heldArrowDp = 7
        const val postMedalDp = 72
        const val postMedalsDp = 48
        const val coverBadgeSmallDp = 24
        const val coverBadgeMinCoverDp = 80
        const val coverPlateDp = 3
    }

    object LaunchStatus {
        const val enterOffsetDp = 8
        const val fadeMs = 220
        const val textSwapMs = 180
    }

    object ControllerKeyboard {
        const val sheetTargetHeightPercent = 45f
        const val sheetMaxHeightPercent = 50f
        const val halfScreenHeightPercent = 50f
        const val halfScreenKeyHeightMaxDp = 64
        const val fullScreenKeyHeightMaxDp = 120
        const val keyHeightMinDp = 32
        const val compactMaxWindowHeightDp = 480
        const val sizingRowCount = 5
        const val echoFullExtraLineDp = 30
        const val echoFullMaxLines = 3
        const val counterNearLimitPercent = 10f
    }

    object TextField {
        const val minHeightDp = 40
        const val paddingHorizontalDp = 13
        const val paddingVerticalDp = 9
        const val iconGapDp = 10
    }

    object ScrollEdgeFade {
        const val lengthDp = 48
    }

    object GamesView {
        const val headerInsetStartDp = 40
        const val headerInsetTopDp = 20
        const val headerIconDp = 31
        const val searchTermMaxWidthDp = 140
        const val filterLabelsMinWidthDp = 760
        const val contentTopDp = 97
        const val contentPaddingDp = 13
        const val contentBottomDp = 38
        const val edgeInsetDp = 27
        const val jumpListInsetStartDp = 12
        const val jumpListInsetBottomDp = 26
        const val jumpListLetterWidthDp = 23
        const val jumpListWordWidthDp = 46
        const val jumpListWordMaxWidthDp = 96
        const val jumpListGapDp = 8
        const val jumpListLetterGapDp = 3
        const val neutralFocusAlpha = 0.45f
        const val jumpListFocusFillAlpha = 0.34f
        const val gridGapDp = 14
        const val coverWidthLargeDp = 169
        const val coverWidthMediumDp = 131
        const val coverWidthSmallDp = 105
        const val minColumns = 2
        const val maxColumns = 12
        const val tileTitleHeightDp = 22
        const val tileTitlePaddingTopDp = 6
        const val listRowHeightDp = 90
        const val listRowGapDp = 3
        const val listCoverWidthDp = 56
        const val listCoverHeightDp = 74
        const val listCoverGapDp = 18
        const val listPlayedWidthDp = 109
        const val listRatingWidthDp = 46
        const val listTitleMinWidthDp = 140
        const val listTitleMaxLinesNarrow = 2
        const val narrowMaxWidthDp = 480
        const val paneWidthRatio = 0.4f
        const val paneMinWidthDp = 160
        const val paneGapDp = 19
        const val paneInsetEndDp = 40
        const val paneTopDp = 110
        const val paneBottomDp = 26
        const val paneFactRowPaddingDp = 6
        const val paneBlockGapDp = 15
        const val paneDescriptionMaxLines = 4
        const val paneBarWidthDp = 77
        const val paneBarHeightDp = 4
        const val paneSwapMs = 260
        const val chipFillAlpha = 0.2f
        const val chipPaddingHorizontalDp = 9
        const val chipPaddingVerticalDp = 2
        const val topTitleInsetStartRatio = 0.3f
        const val topTitleHeaderMinWidthDp = 200
        const val topTitleInsetEndRatio = 0.22f
        const val settingsPanelWidthDp = 422
        const val horizontalRowsLarge = 2
        const val horizontalRowsMedium = 3
        const val horizontalRowsSmall = 4
        const val homeArtScrimAlpha = 0.8f
        const val tilePlatformHeightDp = 18
        const val paneCoverWidthDp = 120
        const val paneCoverGapDp = 18
        const val paneTitleMaxHeightDp = 150
    }

    object GameSearch {
        const val columns = 5
        const val fieldGapDp = 6
        const val recentChipMaxWidthDp = 240
        const val recentChipGapDp = 6
    }

    object LibraryLanding {
        const val edgeInsetDp = 27
        const val contentPaddingDp = 13
        const val contentTopDp = 95
        const val cellMinWidthDp = 228
        const val cellHeightDp = 172
        const val cellGapDp = 15
        const val textInsetStartDp = 14
        const val textInsetTopDp = 13
        const val textGapDp = 10
        const val iconDp = 33
        const val fanWidthDp = 154
        const val fanInsetTopDp = 15
        const val fanOverhangEndDp = 13
        const val fanOverhangBottomDp = 18
        const val fanCoverWidthDp = 84
        const val fanCoverHeightDp = 113
        const val fanBackOffsetEndDp = 82
        const val fanMiddleOffsetEndDp = 44
        const val fanFrontOffsetEndDp = 3
        const val fanBackRotation = -9
        const val fanMiddleRotation = -3
        const val fanFrontRotation = 4
        const val fanBackDimAlpha = 0.4f
        const val fanMiddleDimAlpha = 0.2f
        const val fanCoverCount = 3
        const val fanGlyphDp = 64
        const val fanGlyphAlpha = 0.5f
        const val pictureShadeAlpha = 0.85f
        const val pictureShadeHeightRatio = 0.55f
        const val heldScale = 1.05f
    }

    object FilterDrawer {
        const val widthDp = 666
        const val drawerMaxScreenRatio = 0.6f
        const val categoryColumnWidthDp = 269
        const val categoryColumnNarrowDp = 140
        const val optionsMinWidthDp = 200
        const val columnGapDp = 13
        const val paddingTopDp = 38
        const val paddingHorizontalDp = 18
        const val currentCategoryFillAlpha = 0.1f
    }

    object PageCard {
        const val fillAlpha = 0.5f
    }

    object CollectionShelf {
        const val closedHeightDp = 84
        const val closedCoverWidthDp = 96
        const val closedCoverGapDp = 3
        const val closedCoverAlpha = 0.62f
        const val labelWidthDp = 440
        const val labelScrimSolidRatio = 0.45f
        const val labelScrimAlpha = 0.7f
        const val labelGapDp = 5
        const val paddingStartDp = 20
        const val openPaddingTopDp = 14
        const val openPaddingBottomDp = 16
        const val openHeadingGapDp = 12
        const val openFactGapDp = 14
        const val openCoverHeightDp = 206
        const val gapDp = 10
        const val coverGapDp = 10
        const val maxCovers = 12
        const val newBorderAlpha = 0.14f
        const val newDashDp = 4
        const val newIconGapDp = 14
        const val shelvesTopDp = 18
        const val jumpListStartDp = 34
        const val jumpListWidthDp = 30
        const val jumpListGapDp = 16
        const val jumpListMinShelves = 20
    }

    object ShaderChain {
        const val insetHorizontalDp = 40
        const val insetHorizontalNarrowDp = 28
        const val insetTopDp = 26
        const val insetTopNarrowDp = 22
        const val gapDp = 16
        const val gapNarrowDp = 14
        const val headerHeightDp = 40
        const val tabHeightDp = 40
        const val tabGapDp = 10
        const val tabGapNarrowDp = 8
        const val tabLabelGapDp = 10
        const val tabMinWidthDp = 150
        const val emptyTabWidthDp = 292
        const val bodyGapDp = 20
        const val previewWidthRatio = 0.58f
        const val panePaddingDp = 8
        const val paneFillAlpha = 0.05f
        const val paneRestAlpha = 0.8f
        const val previewBusyDelayMs = 250
        const val previewBusyAlpha = 0.4f
        const val rowHeightDp = 44
        const val groupHeaderHeightDp = 26
        const val groupHeaderGapDp = 8
        const val drawerWidthDp = 340
        const val footerHeightDp = 44
        const val optionsWidthDp = 360
    }

    object SettingsFrame {
        const val titleStartDp = 40
        const val sampleBesideMinWidthDp = 480
        const val sampleAboveHeightDp = 96
        const val titleTopShortDp = 14
        const val contentTopShortDp = 62
        const val titleTopDp = 26
        const val contentTopDp = 90
        const val contentBottomDp = 38
        const val railStartDp = 27
        const val railWidthDp = 243
        const val railWidthNarrowDp = 200
        const val twoPaneMinWidthDp = 560
        const val twoPaneMinAspect = 1.2f
        const val railSettleMs = 180
        const val skeletonRows = 6
        const val railRowHeightDp = 40
        const val railHeaderTopDp = 17
        const val railHeaderBottomDp = 5
        const val railCurrentDotDp = 6
        const val railCurrentDotGapDp = 9
        const val railBadgeMinWidthDp = 20
        const val railBadgePaddingDp = 5
        const val railBadgeFillAlpha = 0.14f
        const val searchFillAlpha = 0.07f
        const val searchIconDp = 17
        const val searchBottomDp = 5
        const val columnGapDp = 24
        const val columnEndDp = 27
        const val crumbBottomDp = 8
        const val crumbGapDp = 9
        const val crumbIconDp = 15
        const val fadeTopDp = 51
        const val fadeBottomDp = 64
        const val pinnedHeaderFadeDp = 12
        const val boxArtColumnWidthDp = 486
        const val boxArtColumnWidthNarrowDp = 474
        const val boxArtSampleGapDp = 26
        const val boxArtCoverWidthDp = 192
        const val boxArtCoverWidthNarrowDp = 179
        const val boxArtNameTopDp = 20
    }

    object BusyIndicator {
        const val sizeDp = 40
        const val cycleMs = 1400
        const val restAlpha = 0.25f
        const val peakAlpha = 1f
        const val waveWidthRatio = 0.5f
        const val hexGapRatio = 0.14f
    }

    object PairingCode {
        const val cellWidthDp = 36
        const val cellHeightDp = 44
    }

    object Social {
        const val edgeInsetDp = 40
        const val topInsetDp = 26
        const val columnGapDp = 24
        const val stripHeightDp = 40
        const val wideMinWidthDp = 1100
        const val paneMinWidthDp = 700
        const val sideWidthDp = 280
        const val sideNarrowWidthDp = 232
        const val railRowHeightDp = 40
        const val playingRowHeightDp = 48
        const val feedCardMinHeightDp = 120
        const val feedDoodleCardHeightDp = 200
        const val feedArtWidthDp = 120
        const val feedDoodleDp = 168
        const val feedCoverHeightDp = 80
        const val feedBadgeDp = 40
        const val feedBadgeOffsetXDp = 14
        const val feedBadgeOffsetYDp = 8
        const val artTintAlpha = 0.45f
        const val friendsListWidthDp = 420
        const val friendsListNarrowWidthDp = 340
        const val friendRowHeightDp = 48
        const val requestRowHeightDp = 56
        const val requestLabelsMinWidthDp = 400
        const val shortFocusedShare = 0.7f
        const val peekPaddingDp = 24
        const val peekAvatarDp = 64
        const val peekGameHeightDp = 152
        const val peekCoverHeightDp = 128
        const val peekMostPlayedMax = 4
        const val peekGraphHeightDp = 64
        const val peekShelfCoverHeightDp = 110
        const val alertRowHeightDp = 60
        const val alertAvatarDp = 36
        const val profileAvatarDp = 88
        const val profileFactRowHeightDp = 34
        const val shelfTileWidthDp = 124
        const val shelfCoverHeightDp = 144
        const val graphHeightDp = 132
        const val graphFillAlpha = 0.35f
        const val graphStrokeDp = 2
        const val postCardWidthDp = 560
        const val postCardNarrowWidthDp = 440
        const val postCoverHeightDp = 160
        const val createArtWidthDp = 384
        const val createArtNarrowWidthDp = 300
        const val createArtShortWidthDp = 150
        const val gameTileHeightDp = 156
        const val gameTileCoverHeightDp = 132
        const val gameTileShortHeightDp = 56
        const val gameTileCoverShortHeightDp = 40
        const val profileAvatarShortDp = 48
    }

    object DoodleEditor {
        const val sidePanelWidthDp = 220
        const val toolRowHeightDp = 64
        const val toolIconDp = 28
        const val swatchGapDp = 12
        const val actionHeightDp = 56
        const val canvasBorderDp = 2
    }

    object Screensaver {
        const val enterMs = 800
        const val leaveMs = 450
        const val blurDp = 28
        const val pictureFadeMs = 1400
        const val textOutMs = 450
        const val textInMs = 700
        const val edgeVerticalDp = 30
        const val driftMs = 24000
        const val driftScaleFrom = 1.05f
        const val driftScaleTo = 1.13f
        const val driftTravelRatio = 0.03f
        const val wallColumnWidthDp = 122
        const val wallGapDp = 14
        const val wallLoopMs = 90000
        const val wallTiltDegrees = -7
        const val wallScale = 1.25f
        const val wallCoverAspect = 0.72f
        const val wallShadeAlpha = 0.45f
        const val previewHeightDp = 190
        const val previewCanvasWidthDp = 853
        const val sharpArtWidthPx = 1000
    }

    object PatternEditor {
        const val toolPaneWidthDp = 212
        const val toolRowHeightDp = 32
        const val swatchHeightDp = 32
        const val flatStampBoxHeightDp = 96
        const val optionPaneWidthDp = 300
        const val compactPaneWidthDp = 256
        const val drawerWidthDp = 320
        const val splitToolsWidthDp = 440
        const val splitToolsHeightDp = 176
        const val wideFromDp = 760
        const val wideFromAspect = 1.45f
        const val sampleMinHeightDp = 120
        const val sampleMaxHeightDp = 240
        const val uprightSampleHeightDp = 180
        const val listTileMinWidthDp = 220
        const val listTileHeightDp = 132
        const val chooserSwatchWidthDp = 72
        const val chooserSwatchHeightDp = 36
    }

    object Setup {
        const val railSegmentHeightDp = 4
        const val railSegmentGapDp = 4
        const val railDoneAlpha = 0.45f
        const val faceButtonDp = 56
        const val miniFaceButtonDp = 24
        const val menuPillWidthDp = 64
        const val menuPillHeightDp = 24
        const val chipHeightDp = 24
        const val chipGrantedFillAlpha = 0.15f
        const val permissionRecheckMs = 1000
        const val qrSizeDp = 180
        const val shortQrSizeDp = 130
        const val fullQrMinWidthDp = 400
        const val checkExitHoldMs = 1500
        const val checkTestingRowAlpha = 0.38f
        const val sideLeadMinWidthDp = 640
        const val checkSideLeadMinWidthDp = 960
        const val checkFullArtMinWidthDp = 500
        const val checkFullArtMinHeightDp = 280
        const val compactScreenHeightDp = 480
        const val padArtWidthDp = 576
        const val padTaughtFillRatio = 0.3f
        const val padTaughtEdgeAlpha = 0.55f
    }

    object TouchControls {
        const val dpadDp = 192
        const val stickDp = 208
        const val faceButtonDp = 80
        const val faceGapDp = 10
        const val shoulderButtonDp = 77
        const val shoulderGapDp = 13
        const val shoulderInsetDp = 24
        const val systemButtonWidthDp = 93
        const val systemButtonHeightDp = 42
        const val systemGapDp = 16
        const val hotkeyButtonDp = 80
        const val hotkeyIconRatio = 0.52f
        const val edgeInsetDp = 8
        const val minTouchDp = 77
        const val minPinchScale = 0.5f
        const val maxPinchScale = 2f
        const val snapDistanceDp = 3
        const val editorDisabledAlpha = 0.3f
    }

    object ControlsGuide {
        const val maxWidthDp = 720
        const val maxArtWidthDp = 280
        const val remoteWidthDp = 480
        const val remoteKeyWidthDp = 180
    }

    object InputTour {
        const val widthRatioWide = 0.76f
        const val heightRatioWide = 0.8f
        const val widthRatioNarrow = 0.86f
        const val heightRatioNarrow = 0.82f
        const val fillRatioShort = 0.98f
        const val pulsePadMs = 460
        const val pulseLabelMs = 700
        const val demoStepMs = 1100
        const val demoSingleStepMs = 2600
        const val leaderAlpha = 0.26f
        const val cropFadeRatio = 0.45f
        const val introLargeTextMinWidthDp = 640
        const val introPadMinWidthDp = 440
        const val narrowScreenWidthDp = 700
        const val footerDotsMinWidthDp = 520
        const val pageDotDp = 7
        const val pageDotActiveWidthDp = 22
    }

}
