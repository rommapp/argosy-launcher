package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.ListSection
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.SectionFocusedScroll
import com.nendo.argosy.ui.primitives.rowRestFill
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.ExpandedChildItem
import com.nendo.argosy.ui.components.ImageCachePreference
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.screens.settings.BiosFirmwareItem
import com.nendo.argosy.ui.screens.settings.BiosPlatformGroup
import com.nendo.argosy.ui.screens.settings.BiosDownloadFailureItem
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.DistributeResultItem
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.settingsRowItems
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.isShortScreen
import kotlinx.coroutines.launch

internal sealed class BiosItem(val key: String, val section: String) {
    val isFocusable: Boolean get() = this is SearchableSetting || this is Platform || this is FirmwareFile

    sealed class Row(key: String, section: String, @StringRes override val labelRes: Int) :
        BiosItem(key, section), SearchableSetting

    data object Summary : Row("summary", "actions", R.string.settings_bios_summary_title)
    data object BiosPath : Row("biosPath", "actions", R.string.settings_bios_path_title)
    data object FindLocal : Row("findLocal", "actions", R.string.settings_bios_find_local_title)
    data object PlatformsHeader : BiosItem("platformsHeader", "platforms")
    data object EmptyNotice : BiosItem("emptyNotice", "platforms")
    data class Platform(val group: BiosPlatformGroup, val index: Int) : BiosItem("platform_${group.platformSlug}", "platforms")
    data class FirmwareFile(val firmware: BiosFirmwareItem, val platformIndex: Int, val fileIndex: Int) :
        BiosItem("firmware_${firmware.id}", "platforms")
    data object FooterNote : BiosItem("footerNote", "footer")
}

internal fun buildBiosItems(
    platformGroups: List<BiosPlatformGroup>,
    expandedIndex: Int
): List<BiosItem> = buildList {
    add(BiosItem.Summary)
    add(BiosItem.BiosPath)
    add(BiosItem.FindLocal)
    add(BiosItem.PlatformsHeader)

    if (platformGroups.isEmpty()) {
        add(BiosItem.EmptyNotice)
    } else {
        for ((index, group) in platformGroups.withIndex()) {
            add(BiosItem.Platform(group, index))
            if (index == expandedIndex) {
                for ((fileIndex, firmware) in group.firmwareItems.withIndex()) {
                    add(BiosItem.FirmwareFile(firmware, index, fileIndex))
                }
            }
        }
    }

    add(BiosItem.FooterNote)
}

internal fun createBiosLayout(items: List<BiosItem>) =
    SettingsLayout<BiosItem, Unit>(
        allItems = items,
        isFocusable = { it.isFocusable },
        visibleWhen = { _, _ -> true },
        sectionOf = { it.section }
    )

internal val biosSettingsLayout = createBiosLayout(buildBiosItems(emptyList(), -1))

internal data class BiosLayoutInfo(
    val layout: SettingsLayout<BiosItem, Unit>,
    val items: List<BiosItem>
)

internal fun createBiosLayoutInfo(
    platformGroups: List<BiosPlatformGroup>,
    expandedIndex: Int
): BiosLayoutInfo {
    val items = buildBiosItems(platformGroups, expandedIndex)
    return BiosLayoutInfo(createBiosLayout(items), items)
}

internal fun biosItemAtFocusIndex(
    index: Int,
    platformGroups: List<BiosPlatformGroup>,
    expandedIndex: Int
): BiosItem? {
    val items = buildBiosItems(platformGroups, expandedIndex)
    return createBiosLayout(items).itemAtFocusIndex(index, Unit)
}

internal fun biosMaxFocusIndex(
    platformGroups: List<BiosPlatformGroup>,
    expandedIndex: Int
): Int {
    val items = buildBiosItems(platformGroups, expandedIndex)
    return createBiosLayout(items).maxFocusIndex(Unit)
}

internal fun biosSections(
    platformGroups: List<BiosPlatformGroup>,
    expandedIndex: Int
): List<ListSection> {
    val items = buildBiosItems(platformGroups, expandedIndex)
    return createBiosLayout(items).buildSections(Unit)
}

@Composable
fun BiosSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val listState = rememberLazyListState()
    val bios = uiState.bios

    val allItems = remember(bios.platformGroups, bios.expandedPlatformIndex) {
        buildBiosItems(bios.platformGroups, bios.expandedPlatformIndex)
    }
    val layout = remember(allItems) { createBiosLayout(allItems) }
    val visibleItems = remember(allItems) { layout.visibleItems(Unit) }
    val sections = remember(allItems) { layout.buildSections(Unit) }

    fun isFocused(item: BiosItem): Boolean =
        uiState.focusedIndex == layout.focusIndexOf(item, Unit)

    SectionFocusedScroll(
        listState = listState,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        sections = sections,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        settingsRowItems(
            visibleItems,
            key = { it.key },
            focusIndexOf = { layout.focusIndexOf(it, Unit) }
        ) { item ->
            when (item) {
                is BiosItem.Summary -> BiosSummaryCard(
                    totalFiles = bios.totalFiles,
                    downloadedFiles = bios.downloadedFiles,
                    isDownloading = bios.isDownloading,
                    downloadingFileName = bios.downloadingFileName,
                    downloadProgress = bios.downloadProgress,
                    downloadingFileIndex = bios.downloadingFileIndex,
                    downloadingFileCount = bios.downloadingFileCount,
                    downloadedBytes = bios.downloadedBytes,
                    downloadTotalBytes = bios.downloadTotalBytes,
                    isDistributing = bios.isDistributing,
                    isFocused = isFocused(item),
                    actionIndex = bios.actionIndex,
                    onDownloadAll = { viewModel.downloadAllBios() },
                    onDistributeAll = { viewModel.distributeAllBios() }
                )

                is BiosItem.BiosPath -> {
                    val pathDisplay = bios.customBiosPath?.let { path ->
                        val folderName = path.substringAfterLast("/")
                        if (folderName.equals("bios", ignoreCase = true)) {
                            folderName
                        } else {
                            "$folderName/bios"
                        }
                    } ?: stringResource(R.string.settings_bios_path_internal)

                    ImageCachePreference(
                        title = stringResource(item.labelRes),
                        displayPath = pathDisplay,
                        hasCustomPath = bios.customBiosPath != null,
                        isFocused = isFocused(item),
                        actionIndex = bios.biosPathActionIndex,
                        isMigrating = bios.isBiosMigrating,
                        onChange = { viewModel.openBiosFolderPicker() },
                        onReset = { viewModel.resetBiosToDefault() }
                    )
                }

                is BiosItem.FindLocal -> ActionPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (bios.isFindingLocal) {
                        stringResource(R.string.settings_bios_find_local_searching)
                    } else {
                        stringResource(R.string.settings_bios_find_local_subtitle)
                    },
                    isFocused = isFocused(item),
                    icon = Icons.Default.Search,
                    isEnabled = !bios.isFindingLocal,
                    onClick = { viewModel.findLocalBios() }
                )

                BiosItem.PlatformsHeader -> GroupHeader(
                    title = stringResource(R.string.settings_bios_section_platforms),
                    modifier = Modifier.padding(top = Dimens.spacingMd)
                )

                BiosItem.EmptyNotice -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimens.spacingLg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (uiState.server.connectionStatus == ConnectionStatus.NOT_CONFIGURED) {
                                stringResource(R.string.settings_bios_empty_notice_local)
                            } else {
                                stringResource(R.string.settings_bios_empty_notice)
                            },
                            style = LocalArgosyType.current.body,
                            color = LocalArgosyTheme.current.textSecondary
                        )
                    }
                }

                is BiosItem.Platform -> {
                    val isExpanded = bios.expandedPlatformIndex == item.index
                    val itemFocused = isFocused(item)
                    BiosPlatformItem(
                        group = item.group,
                        isFocused = itemFocused,
                        isExpanded = isExpanded,
                        subFocusIndex = if (itemFocused) bios.platformSubFocusIndex else 0,
                        onClick = { viewModel.toggleBiosPlatformExpanded(item.index) },
                        onDownload = { viewModel.downloadBiosForPlatform(item.group.platformSlug) }
                    )
                }

                is BiosItem.FirmwareFile -> {
                    val isThisDownloading = bios.isDownloading &&
                        bios.downloadingFileName == item.firmware.fileName
                    ExpandedChildItem(
                        title = item.firmware.fileName,
                        value = when {
                            item.firmware.isDownloaded && item.firmware.isFromDevice ->
                                stringResource(R.string.settings_bios_firmware_from_device)
                            item.firmware.isDownloaded ->
                                stringResource(R.string.settings_bios_firmware_downloaded)
                            isThisDownloading ->
                                stringResource(R.string.settings_bios_firmware_downloading)
                            item.firmware.isSkipped ->
                                stringResource(R.string.settings_bios_firmware_removed)
                            else -> formatBytes(item.firmware.fileSizeBytes)
                        },
                        isFocused = isFocused(item),
                        onClick = {
                            when {
                                item.firmware.isDownloaded -> viewModel.requestPruneBios(item.firmware)
                                !isThisDownloading -> viewModel.downloadSingleBios(item.firmware.rommId)
                            }
                        }
                    )
                }

                BiosItem.FooterNote -> {
                    Spacer(modifier = Modifier.height(Dimens.spacingMd))
                    Text(
                        text = if (uiState.server.connectionStatus == ConnectionStatus.NOT_CONFIGURED) {
                            stringResource(R.string.settings_bios_footer_note_local)
                        } else {
                            stringResource(R.string.settings_bios_footer_note)
                        },
                        style = LocalArgosyType.current.caption,
                        color = LocalArgosyTheme.current.textFaint,
                        modifier = Modifier.padding(horizontal = Dimens.spacingSm)
                    )
                }
            }
        }
    }

    ArgosyConfirmModalHost(
        visible = bios.pruneConfirm != null,
        title = stringResource(R.string.settings_bios_prune_confirm_title),
        message = stringResource(
            R.string.settings_bios_prune_confirm_message,
            bios.pruneConfirm?.fileName.orEmpty()
        ),
        confirmLabel = stringResource(R.string.settings_bios_prune_confirm_action),
        destructive = true,
        onConfirm = { viewModel.confirmPruneBios() },
        onDismiss = { viewModel.dismissPruneBios() }
    )

    if (bios.showGpuDriverPrompt) {
        GpuDriverPromptModal(
            gpuName = bios.deviceGpuName,
            driverName = bios.gpuDriverInfo?.name,
            isInstalling = bios.gpuDriverInfo?.isInstalling == true,
            installProgress = bios.gpuDriverInfo?.installProgress ?: 0f,
            focusIndex = bios.gpuDriverPromptFocusIndex,
            onInstallRecommended = { viewModel.installGpuDriver() },
            onInstallFromFile = { viewModel.openGpuDriverFilePicker() },
            onSkip = { viewModel.dismissGpuDriverPrompt() }
        )
    }
}

@Composable
internal fun DistributeResultModal(
    results: List<DistributeResultItem>,
    onDismiss: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val scrollStepPx = with(LocalDensity.current) { (Dimens.menuRowHeight * 3).toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val inputHandler = remember {
        object : InputHandler {
            private fun scroll(direction: Int) {
                scope.launch { listState.animateScrollBy(direction * scrollStepPx) }
            }

            override fun onUp(): InputResult {
                scroll(-1)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                scroll(1)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
        }
    }

    ModalInputEffect(active = true, handler = inputHandler)

    val totalFiles = results.sumOf { emulator ->
        emulator.platformResults.sumOf { it.filesCopied }
    }
    val cardFill = rowRestFill()

    Modal(
        centered = true,
        title = stringResource(R.string.settings_bios_distribute_result_title),
        subtitle = stringResource(
            R.string.settings_bios_distribute_result_message,
            totalFiles,
            results.count { emulator -> emulator.platformResults.any { it.filesCopied > 0 } }
        ),
        baseWidth = Dimens.modalWidth,
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.A to stringResource(R.string.settings_bios_distribute_result_dismiss)
        ),
        onHintClick = { onDismiss() }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            items(results.size, key = { results[it].emulatorName }) { index ->
                val emulator = results[index]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardFill, RoundedCornerShape(Dimens.radiusControl))
                        .padding(Dimens.spacingSm)
                ) {
                    Text(
                        text = emulator.emulatorName,
                        style = type.row,
                        color = theme.textPrimary
                    )

                    emulator.platformResults.forEach { platform ->
                        val failureRes = platform.failureRes
                        val rowModifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Dimens.spacingMd, top = Dimens.spacingXs)
                        if (failureRes != null) {
                            Column(modifier = rowModifier) {
                                Text(
                                    text = platform.platformName,
                                    style = type.body,
                                    color = theme.textSecondary
                                )
                                Text(
                                    text = stringResource(failureRes),
                                    style = type.body,
                                    color = if (platform.isNextStep) theme.textFaint else theme.statusCritical
                                )
                            }
                        } else {
                            Row(modifier = rowModifier, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = platform.platformName,
                                    style = type.body,
                                    color = theme.textSecondary
                                )
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.settings_bios_distribute_result_files,
                                        platform.filesCopied,
                                        platform.filesCopied
                                    ),
                                    style = type.fact,
                                    color = theme.textFaint
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BiosDownloadFailureModal(
    failures: List<BiosDownloadFailureItem>,
    onDismiss: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val scrollStepPx = with(LocalDensity.current) { (Dimens.menuRowHeight * 3).toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val inputHandler = remember {
        object : InputHandler {
            private fun scroll(direction: Int) {
                scope.launch { listState.animateScrollBy(direction * scrollStepPx) }
            }

            override fun onUp(): InputResult {
                scroll(-1)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                scroll(1)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
        }
    }

    ModalInputEffect(active = true, handler = inputHandler)

    val cardFill = rowRestFill()

    Modal(
        centered = true,
        title = stringResource(R.string.settings_bios_download_failed_title),
        subtitle = pluralStringResource(
            R.plurals.settings_bios_download_failed_message,
            failures.size,
            failures.size
        ),
        baseWidth = Dimens.modalWidth,
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.A to stringResource(R.string.settings_bios_download_failed_dismiss)
        ),
        onHintClick = { onDismiss() }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            items(failures.size, key = { failures[it].fileName }) { index ->
                val failure = failures[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardFill, RoundedCornerShape(Dimens.radiusControl))
                        .padding(Dimens.spacingSm),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = failure.fileName,
                        style = type.body,
                        color = theme.textPrimary
                    )
                    Text(
                        text = failure.platformName,
                        style = type.fact,
                        color = theme.textFaint
                    )
                }
            }
        }
    }
}

@Composable
private fun GpuDriverPromptModal(
    gpuName: String?,
    driverName: String?,
    isInstalling: Boolean,
    installProgress: Float,
    focusIndex: Int,
    onInstallRecommended: () -> Unit,
    onInstallFromFile: () -> Unit,
    onSkip: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current

    Modal(
        centered = true,
        title = stringResource(R.string.settings_bios_gpu_prompt_title),
        baseWidth = Dimens.modalWidth,
        onDismiss = if (isInstalling) null else onSkip
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (gpuName != null) {
                Text(
                    text = stringResource(R.string.settings_bios_gpu_prompt_detected, gpuName),
                    style = type.body,
                    color = theme.textSecondary
                )
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
            }

            Text(
                text = stringResource(R.string.settings_bios_gpu_prompt_message),
                style = type.body,
                color = theme.textSecondary
            )

            if (driverName != null) {
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
                Text(
                    text = stringResource(R.string.settings_bios_gpu_prompt_recommended, driverName),
                    style = type.body,
                    color = theme.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(Dimens.spacingMd))

            if (isInstalling) {
                Text(
                    text = stringResource(R.string.settings_bios_gpu_prompt_installing),
                    style = type.fact,
                    color = theme.textSecondary
                )
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                ArgosyProgressBar(progress = installProgress)
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    ActionButton(
                        label = stringResource(R.string.settings_bios_gpu_prompt_install),
                        icon = Icons.Default.InstallMobile,
                        onClick = onInstallRecommended,
                        enabled = driverName != null,
                        focused = focusIndex == 0,
                        primary = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ActionButton(
                        label = stringResource(R.string.settings_bios_gpu_prompt_install_from_file),
                        icon = Icons.Default.FileOpen,
                        onClick = onInstallFromFile,
                        focused = focusIndex == 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ActionButton(
                        label = stringResource(R.string.settings_bios_gpu_prompt_skip),
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        onClick = onSkip,
                        focused = focusIndex == 2,
                        glyph = InputButton.B,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun BiosSummaryCard(
    totalFiles: Int,
    downloadedFiles: Int,
    isDownloading: Boolean,
    downloadingFileName: String?,
    downloadProgress: Float,
    downloadingFileIndex: Int,
    downloadingFileCount: Int,
    downloadedBytes: Long,
    downloadTotalBytes: Long,
    isDistributing: Boolean,
    isFocused: Boolean,
    actionIndex: Int,
    onDownloadAll: () -> Unit,
    onDistributeAll: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val contentColor = rowLabelColor(isFocused)

    val missingFiles = totalFiles - downloadedFiles
    val isComplete = totalFiles > 0 && missingFiles == 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowRestFill(), shape)
            .argosyFocusIndicators(isFocused, FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .padding(Dimens.spacingMd)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RowIcon(icon = Icons.Default.Memory, focused = isFocused)
                Spacer(modifier = Modifier.width(Dimens.spacingSm))
                Column {
                    Text(
                        text = stringResource(R.string.settings_bios_summary_title),
                        style = type.row,
                        color = contentColor
                    )
                    Text(
                        text = when {
                            totalFiles == 0 -> stringResource(R.string.settings_bios_summary_empty)
                            isComplete ->
                                stringResource(R.string.settings_bios_summary_complete, totalFiles)
                            else -> stringResource(
                                R.string.settings_bios_summary_partial,
                                downloadedFiles,
                                totalFiles
                            )
                        },
                        style = type.body,
                        color = theme.textSecondary
                    )
                }
            }

            Icon(
                imageVector = if (isComplete) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isComplete) theme.statusGood else theme.statusCritical,
                modifier = Modifier.size(Dimens.iconMd)
            )
        }

        if (isDownloading) {
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            Text(
                text = stringResource(
                    R.string.settings_bios_summary_downloading,
                    downloadingFileName ?: "..."
                ),
                style = type.body,
                color = theme.textSecondary
            )
            Spacer(modifier = Modifier.height(Dimens.spacingXs))
            ArgosyProgressBar(progress = downloadProgress)
            if (downloadTotalBytes > 0 || downloadingFileCount > 1) {
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (downloadTotalBytes > 0) {
                            stringResource(
                                R.string.settings_bios_summary_downloading_size,
                                formatBytes(downloadedBytes),
                                formatBytes(downloadTotalBytes)
                            )
                        } else {
                            ""
                        },
                        style = type.fact,
                        color = theme.textFaint
                    )
                    if (downloadingFileCount > 1) {
                        Text(
                            text = stringResource(
                                R.string.settings_bios_summary_downloading_count,
                                downloadingFileIndex,
                                downloadingFileCount
                            ),
                            style = type.fact,
                            color = theme.textFaint
                        )
                    }
                }
            }
        }

        if (isDistributing) {
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                BusyIndicator(
                    modifier = Modifier.size(Dimens.spacingMd),
                    tint = contentColor
                )
                Text(
                    text = stringResource(R.string.settings_bios_summary_distributing),
                    style = type.body,
                    color = theme.textSecondary
                )
            }
        }

        if (totalFiles > 0 && !isDownloading && !isDistributing) {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                val downloadSelected = isFocused && actionIndex == 0
                ActionButton(
                    label = if (missingFiles > 0) {
                        stringResource(R.string.settings_bios_summary_download_missing, missingFiles)
                    } else {
                        stringResource(R.string.settings_bios_summary_redownload)
                    },
                    icon = Icons.Default.Download.takeIf { !isShortScreen() },
                    onClick = onDownloadAll,
                    focused = downloadSelected,
                    primary = true,
                    modifier = Modifier.weight(1f)
                )

                val distributeSelected = isFocused && actionIndex == 1
                val distributeEnabled = downloadedFiles > 0
                ActionButton(
                    label = stringResource(R.string.settings_bios_summary_distribute),
                    icon = Icons.Default.FolderCopy,
                    onClick = onDistributeAll,
                    focused = distributeSelected,
                    enabled = distributeEnabled,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BiosPlatformItem(
    group: BiosPlatformGroup,
    isFocused: Boolean,
    isExpanded: Boolean,
    subFocusIndex: Int,
    onClick: () -> Unit,
    onDownload: () -> Unit
) {
    val downloadSubFocused = isFocused && subFocusIndex == 1

    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onClick
    ) {
        RowIcon(
            icon = if (group.isComplete) Icons.Default.CheckCircle else Icons.Default.Memory,
            focused = isFocused,
            tint = if (group.isComplete) LocalArgosyTheme.current.statusGood else null
        )
        RowText(
            label = group.platformName,
            supporting = group.statusText,
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
        ActionButton(
            label = if (group.isComplete) {
                stringResource(R.string.settings_bios_platform_redownload)
            } else {
                stringResource(R.string.settings_bios_platform_download)
            },
            onClick = onDownload,
            focused = downloadSubFocused
        )
        Icon(
            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = LocalArgosyTheme.current.textFaint,
            modifier = Modifier.size(Dimens.iconSm)
        )
    }
}

