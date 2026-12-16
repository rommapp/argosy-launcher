package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.remote.github.VersionFormatter
import com.nendo.argosy.ui.common.builtinCoreSubtitle
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.core.emulator.EmulatorDownloadState
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowChosenMark
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.screens.settings.EmulatorPickerInfo
import com.nendo.argosy.ui.screens.settings.pickerDownloadBaseIndex
import com.nendo.argosy.ui.screens.settings.pickerIsAutoCurrent
import com.nendo.argosy.ui.screens.settings.pickerIsCurrent
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

private data class PickerLayoutState(
    val hasInstalled: Boolean,
    val hasDownloadable: Boolean
)

private sealed class PickerItem(
    val key: String,
    val visibleWhen: (PickerLayoutState) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this !is DownloadHeader

    data object AutoItem : PickerItem("auto", { it.hasInstalled })

    class InstalledItem(val emulator: InstalledEmulator, val itemIndex: Int) : PickerItem(
        key = "installed_${emulator.def.id}"
    )

    data object DownloadHeader : PickerItem("downloadHeader", { it.hasDownloadable })

    class DownloadableItem(val emulator: EmulatorDef, val itemIndex: Int) : PickerItem(
        key = "downloadable_${emulator.id}"
    )

    class OtherAppItem(val itemIndex: Int) : PickerItem(key = "otherApp")

    companion object {
        fun buildItems(info: EmulatorPickerInfo): List<PickerItem> {
            val items = mutableListOf<PickerItem>()
            items.add(AutoItem)
            info.installedEmulators.forEachIndexed { index, emulator ->
                items.add(InstalledItem(emulator, 1 + index))
            }
            items.add(DownloadHeader)
            val downloadBaseIndex = pickerDownloadBaseIndex(info)
            info.downloadableEmulators.forEachIndexed { index, emulator ->
                items.add(DownloadableItem(emulator, downloadBaseIndex + index))
            }
            items.add(OtherAppItem(downloadBaseIndex + info.downloadableEmulators.size))
            return items
        }
    }
}

private fun createPickerLayout(items: List<PickerItem>) = SettingsLayout<PickerItem, PickerLayoutState>(
    allItems = items,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) }
)

@Composable
fun EmulatorPickerPopup(
    info: EmulatorPickerInfo,
    focusIndex: Int,
    onItemTap: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()

    val layoutState = remember(info.installedEmulators.size, info.downloadableEmulators.size) {
        PickerLayoutState(
            hasInstalled = info.installedEmulators.isNotEmpty(),
            hasDownloadable = info.downloadableEmulators.isNotEmpty()
        )
    }

    val allItems = remember(info) { PickerItem.buildItems(info) }
    val layout = remember(allItems) { createPickerLayout(allItems) }
    val visibleItems = remember(layoutState, allItems) { layout.visibleItems(layoutState) }

    fun isFocused(item: PickerItem): Boolean =
        focusIndex == layout.focusIndexOf(item, layoutState)

    FocusedScroll(
        listState = listState,
        focusedIndex = layout.focusToListIndex(focusIndex, layoutState)
    )

    ModalPresenceEffect()
    Modal(
        centered = true,
        title = stringResource(R.string.settings_emulator_picker_title),
        subtitle = info.platformName,
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.DPAD to stringResource(R.string.settings_emulator_picker_hint_navigate),
            InputButton.A to stringResource(R.string.settings_emulator_picker_hint_select),
            InputButton.B to stringResource(R.string.settings_emulator_picker_hint_close)
        ),
        onHintClick = { button ->
            when (button) {
                InputButton.A -> onConfirm()
                InputButton.B -> onDismiss()
                else -> Unit
            }
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            items(visibleItems, key = { it.key }) { item ->
                when (item) {
                    PickerItem.AutoItem -> {
                        val isCurrentEmulator = pickerIsAutoCurrent(info)
                        EmulatorPickerItem(
                            name = stringResource(R.string.settings_emulator_picker_auto_name),
                            subtitle = stringResource(R.string.settings_emulator_picker_auto_subtitle),
                            isFocused = isFocused(item),
                            isCurrentEmulator = isCurrentEmulator,
                            isDownload = false,
                            onClick = { onItemTap(0) }
                        )
                    }

                    is PickerItem.InstalledItem -> {
                        val isCurrentEmulator = pickerIsCurrent(info, item.emulator)
                        val updateInfo = info.updates[item.emulator.def.id]
                        val isDownloading = info.downloadingEmulatorId == item.emulator.def.id
                        val downloadState = if (isDownloading) info.downloadState else EmulatorDownloadState.Idle
                        val isDisabled = info.downloadState !is EmulatorDownloadState.Idle && !isDownloading

                        val subtitle = when {
                            downloadState is EmulatorDownloadState.Downloading ->
                                stringResource(
                                    R.string.settings_emulator_picker_installed_downloading_progress,
                                    (downloadState.progress * 100).toInt()
                                )
                            downloadState is EmulatorDownloadState.WaitingForInstall ->
                                stringResource(R.string.settings_emulator_picker_installed_installing)
                            downloadState is EmulatorDownloadState.Failed ->
                                stringResource(R.string.settings_emulator_picker_installed_download_error)
                            updateInfo != null -> {
                                val current = updateInfo.currentVersion?.let { VersionFormatter.formatForDisplay(it) }
                                    ?: stringResource(R.string.settings_emulator_picker_version_unknown)
                                val latest = VersionFormatter.formatForDisplay(updateInfo.latestVersion)
                                stringResource(R.string.settings_emulator_picker_version_update_arrow, current, latest)
                            }
                            item.emulator.def.id == EmulatorRegistry.BUILTIN_ID && info.builtinCore != null ->
                                builtinCoreSubtitle(info.builtinCore, R.string.settings_emulator_picker_builtin_core_build)
                            else -> {
                                val versionSuffix = item.emulator.versionName?.let {
                                    " - ${VersionFormatter.formatForDisplay(it)}"
                                } ?: ""
                                val baseLabel = if (EmulatorRegistry.isCustom(item.emulator.def.id)) {
                                    stringResource(R.string.settings_emulator_picker_installed_custom_label)
                                } else {
                                    stringResource(R.string.settings_emulator_picker_installed_label)
                                }
                                baseLabel + versionSuffix
                            }
                        }

                        EmulatorPickerItem(
                            name = item.emulator.def.displayName,
                            subtitle = subtitle,
                            isFocused = isFocused(item),
                            isCurrentEmulator = isCurrentEmulator,
                            isDownload = false,
                            hasUpdate = updateInfo != null,
                            downloadState = downloadState,
                            isDisabled = isDisabled,
                            onClick = { if (!isDisabled) onItemTap(item.itemIndex) }
                        )
                    }

                    PickerItem.DownloadHeader -> GroupHeader(
                        title = stringResource(R.string.settings_emulator_picker_download_header),
                        modifier = Modifier.padding(top = Dimens.spacingSm, bottom = Dimens.spacingXs)
                    )

                    is PickerItem.DownloadableItem -> {
                        val isDownloading = info.downloadingEmulatorId == item.emulator.id
                        val downloadState = if (isDownloading) info.downloadState else EmulatorDownloadState.Idle
                        val isDisabled = info.downloadState !is EmulatorDownloadState.Idle && !isDownloading

                        val subtitle = when {
                            downloadState is EmulatorDownloadState.Downloading ->
                                stringResource(
                                    R.string.settings_emulator_picker_downloadable_downloading_progress,
                                    (downloadState.progress * 100).toInt()
                                )
                            downloadState is EmulatorDownloadState.WaitingForInstall ->
                                stringResource(R.string.settings_emulator_picker_downloadable_installing)
                            downloadState is EmulatorDownloadState.Failed ->
                                stringResource(R.string.settings_emulator_picker_downloadable_download_error)
                            else -> when (val source = item.emulator.downloadSource()) {
                                EmulatorDownloadSource.PlayStore ->
                                    stringResource(R.string.settings_emulator_picker_source_play_store)
                                EmulatorDownloadSource.GitHub ->
                                    stringResource(R.string.settings_emulator_picker_source_github)
                                is EmulatorDownloadSource.Site -> source.host
                                null -> null
                            }
                        }

                        EmulatorPickerItem(
                            name = item.emulator.displayName,
                            subtitle = subtitle,
                            isFocused = isFocused(item),
                            isCurrentEmulator = false,
                            isDownload = true,
                            downloadState = downloadState,
                            isDisabled = isDisabled,
                            onClick = { if (!isDisabled) onItemTap(item.itemIndex) }
                        )
                    }

                    is PickerItem.OtherAppItem -> {
                        EmulatorPickerItem(
                            name = stringResource(R.string.settings_emulator_picker_other_app_name),
                            subtitle = stringResource(R.string.settings_emulator_picker_other_app_subtitle),
                            isFocused = isFocused(item),
                            isCurrentEmulator = false,
                            isDownload = false,
                            onClick = { onItemTap(item.itemIndex) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmulatorPickerItem(
    name: String,
    subtitle: String?,
    isFocused: Boolean,
    isCurrentEmulator: Boolean,
    isDownload: Boolean,
    hasUpdate: Boolean = false,
    downloadState: EmulatorDownloadState = EmulatorDownloadState.Idle,
    isDisabled: Boolean = false,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val focused = isFocused && !isDisabled
    val isFailed = downloadState is EmulatorDownloadState.Failed
    val showsProgress = downloadState is EmulatorDownloadState.Downloading ||
        downloadState is EmulatorDownloadState.WaitingForInstall

    val animatedProgress by animateFloatAsState(
        targetValue = when (downloadState) {
            is EmulatorDownloadState.Downloading -> downloadState.progress
            is EmulatorDownloadState.WaitingForInstall -> 1f
            else -> 0f
        },
        label = "download_progress"
    )

    ArgosyRow(
        focused = focused,
        enabled = !isDisabled,
        onClick = onClick,
        below = if (showsProgress) {
            {
                ArgosyProgressBar(
                    progress = animatedProgress.coerceIn(0f, 1f),
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
            }
        } else {
            null
        }
    ) {
        RowText(
            label = name,
            supporting = subtitle,
            supportingStyle = LocalArgosyType.current.caption,
            supportingColor = if (isFailed) theme.statusCritical else null,
            focused = focused,
            chosen = isCurrentEmulator,
            modifier = Modifier.weight(1f)
        )
        when {
            isFailed -> RowIcon(
                icon = Icons.Default.Close,
                focused = focused,
                critical = true,
                size = Dimens.iconSm
            )
            isCurrentEmulator && !hasUpdate -> RowChosenMark()
            hasUpdate -> RowIcon(
                icon = Icons.Default.SystemUpdate,
                focused = focused,
                tint = if (focused) null else theme.statusInfo,
                size = Dimens.iconSm,
                contentDescription = stringResource(R.string.settings_emulator_picker_update_available_desc)
            )
            isDownload -> RowIcon(
                icon = Icons.Default.Cloud,
                focused = focused,
                size = Dimens.iconSm
            )
        }
    }
}
