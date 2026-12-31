package com.nendo.argosy.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.DimensionTokens

object Dimens {
    val spacingXs: Dp get() = DimensionTokens.Spacing.Xs.base.dp
    val spacingSm: Dp get() = DimensionTokens.Spacing.Sm.base.dp
    val spacingMd: Dp get() = DimensionTokens.Spacing.Md.base.dp
    val spacingLg: Dp get() = DimensionTokens.Spacing.Lg.base.dp
    val spacingXl: Dp get() = DimensionTokens.Spacing.Xl.base.dp
    val spacingXxl: Dp get() = DimensionTokens.Spacing.Xxl.base.dp

    val radiusContainer: Dp get() = cornerOf(DimensionTokens.Radius.container)
    val radiusControl: Dp get() = cornerOf(DimensionTokens.Radius.control)
    val radiusSmall: Dp get() = cornerOf(DimensionTokens.Radius.small)
    val radiusPill: Dp get() = cornerOf(DimensionTokens.Radius.pill)

    val gameCardWidth: Dp get() = DimensionTokens.Layout.gameCardWidth.dp
    val gameCardHeight: Dp get() = DimensionTokens.Layout.gameCardHeight.dp
    val coverPanelWidth: Dp get() = DimensionTokens.Layout.coverPanelWidth.dp
    val storageGameCoverWidth: Dp get() = DimensionTokens.Layout.storageGameCoverWidth.dp
    val storageGameCoverHeight: Dp get() = DimensionTokens.Layout.storageGameCoverHeight.dp
    val settingsItemMinHeight: Dp get() = DimensionTokens.Layout.settingsItemMinHeight.dp
    val menuRowHeight: Dp get() = DimensionTokens.Layout.menuRowHeight.dp
    val menuRowHeightLg: Dp get() = DimensionTokens.Layout.menuRowHeightLg.dp
    val listGap: Dp get() = DimensionTokens.Layout.listGap.dp
    val gapCompact: Dp get() = DimensionTokens.Layout.gapCompact.dp
    val gapTight: Dp get() = DimensionTokens.Layout.gapTight.dp
    val batteryIconHeight: Dp get() = DimensionTokens.Layout.batteryIconHeight.dp
    val batteryIconHeightSmall: Dp get() = DimensionTokens.Layout.batteryIconHeightSmall.dp
    val buttonHeight: Dp get() = DimensionTokens.Layout.buttonHeight.dp
    val buttonPaddingH: Dp get() = DimensionTokens.Layout.buttonPaddingH.dp
    val buttonPaddingV: Dp get() = DimensionTokens.Layout.buttonPaddingV.dp

    val mediaPosterWidth: Dp get() = DimensionTokens.Layout.mediaPosterWidth.dp
    val mediaPosterHeight: Dp get() = DimensionTokens.Layout.mediaPosterHeight.dp
    val mediaBackdropWidth: Dp get() = DimensionTokens.Layout.mediaBackdropWidth.dp
    val mediaBackdropHeight: Dp get() = DimensionTokens.Layout.mediaBackdropHeight.dp
    val mediaEpisodeRowHeight: Dp get() = DimensionTokens.Layout.mediaEpisodeRowHeight.dp
    val mediaSeasonTabHeight: Dp get() = DimensionTokens.Layout.mediaSeasonTabHeight.dp
    val mediaCastPortraitSize: Dp get() = DimensionTokens.Layout.mediaCastPortraitSize.dp
    val mediaCastTileWidth: Dp get() = DimensionTokens.Layout.mediaCastTileWidth.dp
    val mediaSimilarTileWidth: Dp get() = DimensionTokens.Layout.mediaSimilarTileWidth.dp
    val mediaSimilarTileHeight: Dp get() = DimensionTokens.Layout.mediaSimilarTileHeight.dp
    val mediaMenuRailWidth: Dp get() = DimensionTokens.Layout.mediaMenuRailWidth.dp
    val searchResultArtwork: Dp get() = DimensionTokens.Layout.searchResultArtwork.dp
    val searchPreviewCoverHeight: Dp get() = DimensionTokens.Layout.searchPreviewCoverHeight.dp
    val saveSyncRowCover: Dp get() = DimensionTokens.Layout.saveSyncRowCover.dp
    val saveSyncAttentionCover: Dp get() = DimensionTokens.Layout.saveSyncAttentionCover.dp
    val screenMapCardWidth: Dp get() = DimensionTokens.Layout.screenMapCardWidth.dp
    val seatCardMaxWidth: Dp get() = DimensionTokens.Layout.seatCardMaxWidth.dp
    val seatCardHeight: Dp get() = DimensionTokens.Layout.seatCardHeight.dp
    val seatArtSize: Dp get() = DimensionTokens.Layout.seatArtSize.dp
    val saveChannelTileWidth: Dp get() = DimensionTokens.Layout.saveChannelTileWidth.dp
    val saveChannelCardWidth: Dp get() = DimensionTokens.Layout.saveChannelCardWidth.dp
    val saveChannelRowHeight: Dp get() = DimensionTokens.Layout.saveChannelRowHeight.dp
    val saveChannelModalWidth: Dp get() = DimensionTokens.Layout.saveChannelModalWidth.dp
    val saveTimelineColumnWidth: Dp get() = DimensionTokens.Layout.saveTimelineColumnWidth.dp
    val saveTimelineLaneHeight: Dp get() = DimensionTokens.Layout.saveTimelineLaneHeight.dp
    val saveTimelineLabelWidth: Dp get() = DimensionTokens.Layout.saveTimelineLabelWidth.dp
    val saveTimelineDot: Dp get() = DimensionTokens.Layout.saveTimelineDot.dp
    val saveTimelineDotCurrent: Dp get() = DimensionTokens.Layout.saveTimelineDotCurrent.dp
    val saveTimelinePinMark: Dp get() = DimensionTokens.Layout.saveTimelinePinMark.dp
    val saveTimelineFloaterWidth: Dp get() = DimensionTokens.Layout.saveTimelineFloaterWidth.dp
    val saveTimelineFloaterThumb: Dp get() = DimensionTokens.Layout.saveTimelineFloaterThumb.dp
    val saveTimelineHeaderCover: Dp get() = DimensionTokens.Layout.saveTimelineHeaderCover.dp
    val gameArtBackdropBlur: Dp get() = DimensionTokens.Layout.gameArtBackdropBlur.dp
    val runningCardCaptionHeight: Dp get() = DimensionTokens.Layout.runningCardCaptionHeight.dp
    val runningRaBarWidth: Dp get() = DimensionTokens.Layout.runningRaBarWidth.dp
    val runningFriendAvatar: Dp get() = DimensionTokens.Layout.runningFriendAvatar.dp
    val runningCartridgeWidth: Dp get() = DimensionTokens.Layout.runningCartridgeWidth.dp
    val runningCartridgeHeight: Dp get() = DimensionTokens.Layout.runningCartridgeHeight.dp
    val dotSm: Dp get() = DimensionTokens.Dot.sm.dp
    val dotLg: Dp get() = DimensionTokens.Dot.lg.dp
    val avatarXs: Dp get() = DimensionTokens.Avatar.xs.dp
    val avatarSm: Dp get() = DimensionTokens.Avatar.sm.dp
    val avatarMd: Dp get() = DimensionTokens.Avatar.md.dp
    val avatarXl: Dp get() = DimensionTokens.Avatar.xl.dp
    val iconXs: Dp get() = DimensionTokens.Icon.xs.dp
    val iconSm: Dp get() = DimensionTokens.Icon.sm.dp
    val iconMd: Dp get() = DimensionTokens.Icon.md.dp
    val iconLg: Dp get() = DimensionTokens.Icon.lg.dp
    val iconXl: Dp get() = DimensionTokens.Icon.xl.dp

    val headerHeight: Dp get() = DimensionTokens.Layout.headerHeight.dp
    val headerHeightLg: Dp get() = DimensionTokens.Layout.headerHeightLg.dp
    val breadcrumbMaxWidth: Dp get() = DimensionTokens.Layout.breadcrumbMaxWidth.dp
    val modalWidth: Dp get() = DimensionTokens.Layout.modalWidth.dp
    val modalWidthLg: Dp get() = DimensionTokens.Layout.modalWidthLg.dp
    val quickPanelWidthWide: Dp get() = DimensionTokens.Layout.quickPanelWidthWide.dp
    val navDrawerWidth: Dp get() = DimensionTokens.Layout.navDrawerWidth.dp
    val navDrawerRowHeight: Dp get() = DimensionTokens.Layout.navDrawerRowHeight.dp
    val navDrawerRowGap: Dp get() = DimensionTokens.Layout.navDrawerRowGap.dp
    val navDrawerAccountRowHeight: Dp get() = DimensionTokens.Layout.navDrawerAccountRowHeight.dp
    val navDrawerFooterHeight: Dp get() = DimensionTokens.Layout.navDrawerFooterHeight.dp
    val quickPanelWidthMedia: Dp get() = DimensionTokens.Layout.quickPanelWidthMedia.dp
    val quickPanelRailWidth: Dp get() = DimensionTokens.Layout.quickPanelRailWidth.dp
    val quickPanelHeaderHeight: Dp get() = DimensionTokens.Layout.quickPanelHeaderHeight.dp
    val modalWidthXl: Dp get() = DimensionTokens.Layout.modalWidthXl.dp

    val playerTransportHeight: Dp get() = DimensionTokens.Layout.playerTransportHeight.dp
    val playerChromePadding: Dp get() = DimensionTokens.Layout.playerChromePadding.dp
    val playerScrubTrackHeight: Dp get() = DimensionTokens.Layout.playerScrubTrackHeight.dp
    val playerScrubThumbSize: Dp get() = DimensionTokens.Layout.playerScrubThumbSize.dp
    val playerTrickplayWidth: Dp get() = DimensionTokens.Layout.playerTrickplayWidth.dp
    val playerTrickplayHeight: Dp get() = DimensionTokens.Layout.playerTrickplayHeight.dp
    val playerSkipButtonWidth: Dp get() = DimensionTokens.Layout.playerSkipButtonWidth.dp
    val timelineTrackHeight: Dp get() = DimensionTokens.Layout.timelineTrackHeight.dp
    val timelineDotEmpty: Dp get() = DimensionTokens.Layout.timelineDotEmpty.dp
    val timelineDotActive: Dp get() = DimensionTokens.Layout.timelineDotActive.dp
    val timelineDotSelected: Dp get() = DimensionTokens.Layout.timelineDotSelected.dp
    val timelineCoverHeight: Dp get() = DimensionTokens.Layout.timelineCoverHeight.dp

    val borderThin = DimensionTokens.Border.thin.dp
    val borderMedium = DimensionTokens.Border.medium.dp
    val borderThick = DimensionTokens.Border.thick.dp

    val elevationNone = DimensionTokens.Elevation.none.dp
    val elevationSm = DimensionTokens.Elevation.sm.dp
    val elevationMd = DimensionTokens.Elevation.md.dp
    val elevationLg = DimensionTokens.Elevation.lg.dp
    val elevationFocused = DimensionTokens.Elevation.focused.dp
}

private fun cornerOf(units: Int): Dp = if (PixelLook.isOn) 0.dp else units.dp

/**
 * The corner radius of a shape inset by [gap] inside a shape of radius [outer]. A gap smaller than
 * [outer] gives the matched corner, [outer] minus [gap]. A wider gap gives [own], the role radius
 * of the inner shape. The result is never below zero.
 */
fun nestedRadius(outer: Dp, gap: Dp, own: Dp): Dp {
    val matched = if (gap < outer) outer - gap else own
    return matched.coerceAtLeast(0.dp)
}
