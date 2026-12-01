package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.VideoOverlayPart
import com.nendo.argosy.domain.model.VideoOverlayStyle
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.VideoOverlayPreview
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal sealed class VideoOverlayItem(
    val key: String,
    val section: String,
    val visibleWhen: (VideoOverlayStyle) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this is SearchableSetting

    class Header(key: String, section: String, val titleRes: Int) : VideoOverlayItem(key, section)

    sealed class Row(
        key: String,
        section: String,
        @StringRes override val labelRes: Int,
        visibleWhen: (VideoOverlayStyle) -> Boolean = { true }
    ) : VideoOverlayItem(key, section, visibleWhen), SearchableSetting

    data class Part(val part: VideoOverlayPart) : Row(
        key = "videoOverlayPart_${part.name}",
        section = SECTION_CAPTION,
        labelRes = part.labelRes,
        visibleWhen = { part != VideoOverlayPart.LOGO || it.shows(VideoOverlayPart.NAME) }
    )

    data class Stat(val stat: PresentationStat) : Row(
        key = "videoOverlayStat_${stat.name}",
        section = SECTION_STATS,
        labelRes = presentationStatLabelRes(stat)
    )

    companion object {
        const val SECTION_CAPTION = "caption"
        const val SECTION_STATS = "stats"

        val ALL: List<VideoOverlayItem>
            get() = listOf(
                Header("captionHeader", SECTION_CAPTION, R.string.settings_video_overlay_section_caption)
            ) + VideoOverlayPart.entries.map { Part(it) } + listOf(
                Header("statsHeader", SECTION_STATS, R.string.settings_video_overlay_section_stats)
            ) + PRESENTATION_MENU_STATS.map { Stat(it) }
    }
}

@get:StringRes
internal val VideoOverlayPart.labelRes: Int
    get() = when (this) {
        VideoOverlayPart.COVER -> R.string.settings_video_overlay_part_cover
        VideoOverlayPart.ROW_NAME -> R.string.settings_video_overlay_part_row_name
        VideoOverlayPart.NAME -> R.string.settings_video_overlay_part_name
        VideoOverlayPart.LOGO -> R.string.settings_video_overlay_part_logo
        VideoOverlayPart.PLATFORM -> R.string.settings_video_overlay_part_platform
        VideoOverlayPart.DESCRIPTION -> R.string.settings_video_overlay_part_description
    }

internal val videoOverlayLayout = SettingsLayout<VideoOverlayItem, VideoOverlayStyle>(
    allItems = VideoOverlayItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, style -> item.visibleWhen(style) },
    sectionOf = { it.section }
)

internal fun videoOverlayMaxFocusIndex(style: VideoOverlayStyle): Int =
    videoOverlayLayout.maxFocusIndex(style)

internal fun videoOverlayItemAtFocusIndex(index: Int, style: VideoOverlayStyle): VideoOverlayItem? =
    videoOverlayLayout.itemAtFocusIndex(index, style)

internal fun videoOverlaySections(style: VideoOverlayStyle) = videoOverlayLayout.buildSections(style)

internal fun toggleVideoOverlayItem(style: VideoOverlayStyle, item: VideoOverlayItem, shown: Boolean): VideoOverlayStyle? =
    when (item) {
        is VideoOverlayItem.Part -> style.withPart(item.part, shown)
        is VideoOverlayItem.Stat -> style.withStat(item.stat, shown)
        is VideoOverlayItem.Header -> null
    }

internal fun VideoOverlayStyle.shows(item: VideoOverlayItem): Boolean = when (item) {
    is VideoOverlayItem.Part -> shows(item.part)
    is VideoOverlayItem.Stat -> shows(item.stat)
    is VideoOverlayItem.Header -> false
}

@Composable
fun VideoOverlaySection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val style = uiState.display.videoOverlayStyle
    val visibleItems = remember(style) { videoOverlayLayout.visibleItems(style) }
    val sections = remember(style) { videoOverlayLayout.buildSections(style) }
    val focused = videoOverlayItemAtFocusIndex(uiState.focusedIndex, style)

    fun isFocused(item: VideoOverlayItem): Boolean =
        uiState.focusedIndex == videoOverlayLayout.focusIndexOf(item, style)

    val preview: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.TopCenter) {
            VideoOverlayPreview(
                style = style,
                focusedPart = (focused as? VideoOverlayItem.Part)?.part,
                focusedStat = (focused as? VideoOverlayItem.Stat)?.stat
            )
        }
    }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        SectionPaneLayout(
            items = visibleItems,
            sections = sections,
            focusedIndex = uiState.focusedIndex,
            focusToListIndex = { videoOverlayLayout.focusToListIndex(it, style) },
            itemKey = { it.key },
            isNavItem = { false },
            isHeader = { it is VideoOverlayItem.Header },
            onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) { item ->
            when (item) {
                is VideoOverlayItem.Header -> Text(
                    text = stringResource(item.titleRes).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = Dimens.spacingXs)
                )
                is VideoOverlayItem.Row -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (item == VideoOverlayItem.Part(VideoOverlayPart.LOGO)) {
                        stringResource(R.string.settings_video_overlay_part_logo_subtitle)
                    } else {
                        null
                    },
                    isEnabled = style.shows(item),
                    isFocused = isFocused(item),
                    onToggle = { shown ->
                        viewModel.setFocusIndex(videoOverlayLayout.focusIndexOf(item, style))
                        toggleVideoOverlayItem(style, item, shown)?.let(viewModel::setVideoOverlayStyle)
                    }
                )
            }
        }
    }

    val aspectRatioClass = LocalUiScale.current.aspectRatioClass
    val wide = aspectRatioClass == AspectRatioClass.ULTRA_WIDE || aspectRatioClass == AspectRatioClass.WIDE
    val paneShare = ComponentDefaults.VideoOverlayPreview.paneWidthRatio
    if (wide) {
        Row(
            modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
        ) {
            preview(Modifier.weight(paneShare).fillMaxHeight())
            list(Modifier.weight(1f - paneShare).fillMaxHeight())
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            preview(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = ComponentDefaults.VideoOverlayPreview.maxHeightDp.dp)
            )
            list(Modifier.weight(1f).fillMaxWidth())
        }
    }
}
