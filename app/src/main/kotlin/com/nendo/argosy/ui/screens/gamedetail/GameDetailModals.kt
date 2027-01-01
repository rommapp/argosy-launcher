package com.nendo.argosy.ui.screens.gamedetail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.savechannel.SaveChannelModal
import com.nendo.argosy.ui.components.AddToCollectionModal
import com.nendo.argosy.ui.components.CollectionItem
import com.nendo.argosy.ui.components.DiscPickerModal
import com.nendo.argosy.ui.components.InputButton
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.ui.components.MemcardPickerModal
import com.nendo.argosy.ui.components.SyncOverlay
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog
import com.nendo.argosy.ui.screens.gamedetail.layout.credits
import com.nendo.argosy.ui.screens.gamedetail.modals.ArtFramingModal
import com.nendo.argosy.ui.screens.gamedetail.modals.ArtPickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.CorePickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.EmulatorPickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.ExtractionFailedModal
import com.nendo.argosy.ui.screens.gamedetail.modals.FilePickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.MissingDiscModal
import com.nendo.argosy.ui.screens.gamedetail.modals.MoreOptionsModal
import com.nendo.argosy.ui.screens.gamedetail.modals.PerGameSettingsModal
import com.nendo.argosy.ui.screens.gamedetail.modals.PermissionRequiredModal
import com.nendo.argosy.ui.screens.gamedetail.modals.PlayOptionsModal
import com.nendo.argosy.ui.screens.gamedetail.modals.RatingPickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.RatingsStatusModal
import com.nendo.argosy.ui.screens.gamedetail.modals.StatusPickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.SteamLauncherPickerModal
import com.nendo.argosy.ui.screens.gamedetail.modals.fileBrowserTitleRes
import com.nendo.argosy.ui.screens.settings.components.AppPickerModal

private data class FilePickerTally(
    val adds: List<com.nendo.argosy.data.model.FilePickerRow>,
    val removes: List<com.nendo.argosy.data.model.FilePickerRow>,
    val selected: List<com.nendo.argosy.data.model.FilePickerRow>,
    val fileCount: Int
)

private fun filePickerTally(
    fileRows: List<com.nendo.argosy.data.model.FilePickerRow>,
    selectedIds: Set<Long>
): FilePickerTally {
    val isSelected = { row: com.nendo.argosy.data.model.FilePickerRow -> row.rommFileId in selectedIds }
    return FilePickerTally(
        adds = fileRows.filter { !it.isFolder && !it.isLocked && !it.isDownloaded && isSelected(it) },
        removes = fileRows.filter { !it.isFolder && !it.isLocked && it.isDownloaded && !isSelected(it) },
        selected = fileRows.filter { !it.isFolder && isSelected(it) },
        fileCount = fileRows.count { !it.isFolder }
    )
}

@Composable
internal fun GameDetailModals(
    onNavigateToPlatformSettings: (Long) -> Unit,
    game: GameDetailUi,
    uiState: GameDetailUiState,
    viewModel: GameDetailViewModel,
    inputHandler: com.nendo.argosy.ui.input.InputHandler,
    onBack: () -> Unit
) {
    val pickerState by viewModel.pickerModalDelegate.state.collectAsState()
    val steamBackupsState by viewModel.steamBackupsDelegate.state.collectAsState()

    MoreOptionsModal(
        uiState = uiState,
        controller = viewModel.moreOptions,
        hasSteamBackups = steamBackupsState.isAvailable,
        wrapMode = { viewModel.menuWrapMode },
        onAction = { row -> viewModel.runMoreOption(row, onBack, onNavigateToPlatformSettings) },
        onCycleLaunchDisplay = viewModel::cycleLaunchDisplay,
        onDismiss = viewModel::closeMoreOptions
    )

    if (steamBackupsState.visible) {
        com.nendo.argosy.ui.screens.gamedetail.modals.SteamBackupsModal(
            gameTitle = game.title,
            state = steamBackupsState,
            delegate = viewModel.steamBackupsDelegate
        )
    }

    AnimatedVisibility(
        visible = uiState.perGameSettings.visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        PerGameSettingsModal(
            gameTitle = game.title,
            state = uiState.perGameSettings,
            valueEditing = viewModel.perGameValueEdit.editing,
            onEmulatorClick = viewModel::showEmulatorPicker,
            onCoreClick = viewModel::showCorePicker,
            onChangeSavePath = viewModel::openPerGameSavePathBrowser,
            onResetSavePath = viewModel::clearPerGameSavePath,
            onMemcardClick = viewModel::openPerGameMemcardPicker,
            onCycleDisplayTarget = viewModel::cyclePerGameDisplayTarget,
            onCycleExtension = viewModel::cyclePerGameExtension,
            onCycleBackend = viewModel::cyclePerGameBackend,
            onOpenGpuDriverPicker = viewModel::openPerGameGpuDriverPicker,
            onSelectGpuDriverEntry = viewModel::selectPerGameGpuDriverEntry,
            onDismissGpuDriverPicker = viewModel::dismissPerGameGpuDriverPicker,
            onOpenProfilePicker = viewModel::openPerGameProfilePicker,
            onSelectProfile = viewModel::selectPerGameProfile,
            onDismissProfilePicker = viewModel::dismissPerGameProfilePicker,
            onPlatformSettings = {
                viewModel.dismissPerGameSettings()
                onNavigateToPlatformSettings(game.platformId)
            },
            onDismiss = viewModel::dismissPerGameSettings
        )
    }

    if (uiState.perGameSettings.showPathBrowser) {
        com.nendo.argosy.ui.filebrowser.FileBrowserScreen(
            mode = com.nendo.argosy.ui.filebrowser.FileBrowserMode.FOLDER_SELECTION,
            title = stringResource(R.string.gamedetail_per_game_save_path_browser_title),
            initialPath = uiState.perGameSettings.savePath,
            onPathSelected = viewModel::setPerGameSavePath,
            onDismiss = viewModel::dismissPerGameSavePathBrowser
        )
    }

    if (uiState.perGameSettings.showMemcardPicker) {
        com.nendo.argosy.ui.components.MemcardPickerModal(
            cards = uiState.perGameSettings.memcardPickerCards,
            focusIndex = uiState.perGameSettings.memcardPickerFocusIndex,
            selectedCardPath = uiState.perGameSettings.selectedMemcardPath ?: "",
            onSelectCard = viewModel::selectPerGameMemcard,
            onDismiss = viewModel::dismissPerGameMemcardPicker
        )
    }

    val speedrunSplitsState by viewModel.speedrunSplitsDelegate.state.collectAsState()
    if (speedrunSplitsState.visible) {
        com.nendo.argosy.ui.screens.gamedetail.modals.SpeedrunSplitsModal(
            gameTitle = game.title,
            state = speedrunSplitsState,
            delegate = viewModel.speedrunSplitsDelegate
        )
    }

    com.nendo.argosy.ui.screens.pattern.PatternChooserHost(viewModel.pattern, viewModel.viewModelScope)
    com.nendo.argosy.ui.screens.gamedetail.modals.DownloadAsHost(viewModel.downloadAs, viewModel.viewModelScope)

    val renaming by viewModel.rename.renaming.collectAsState()
    renaming?.let {
        com.nendo.argosy.ui.screens.collections.dialogs.CollectionNameDialog(
            title = stringResource(R.string.gamedetail_rename_game_title),
            label = stringResource(R.string.gamedetail_rename_game_label),
            confirmLabel = stringResource(R.string.gamedetail_rename_game_confirm),
            initialName = it.title,
            gamepadInput = true,
            onDismiss = viewModel.rename::dismiss,
            onSubmit = viewModel::renameGame
        )
    }

    val metadataMatchState by viewModel.metadataMatchDelegate.state.collectAsState()
    if (metadataMatchState.visible) {
        com.nendo.argosy.ui.screens.gamedetail.modals.MetadataMatchModal(
            gameTitle = game.title,
            state = metadataMatchState,
            delegate = viewModel.metadataMatchDelegate
        )
    }

    AnimatedVisibility(
        visible = uiState.showPlayOptions,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        PlayOptionsModal(
            focusIndex = uiState.playOptionsFocusIndex,
            hasSaves = uiState.hasCasualSaves,
            hasHardcoreSave = uiState.hasHardcoreSave,
            hasRASupport = uiState.hasRASupport,
            hardcoreAvailable = uiState.hardcoreAvailable,
            isOnline = uiState.isOnline,
            canSkipSync = uiState.isOnline,
            statesAvailable = uiState.statesAvailable,
            versionName = uiState.playOptionsVersionName,
            onAction = viewModel::handlePlayOption,
            onDismiss = viewModel::dismissPlayOptions
        )
    }

    AnimatedVisibility(
        visible = uiState.showRatingsStatusMenu,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        RatingsStatusModal(
            game = game,
            focusIndex = uiState.ratingsStatusFocusIndex,
            onAction = { action -> viewModel.handleMoreOptionAction(action, onBack) },
            onDismiss = viewModel::dismissRatingsStatusMenu
        )
    }

    AnimatedVisibility(
        visible = pickerState.showFilePicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val fileRows = pickerState.filePickerRows
        val selectedIds = pickerState.filePickerSelected
        val tally = remember(fileRows, selectedIds) { filePickerTally(fileRows, selectedIds) }
        val adds = tally.adds
        val removes = tally.removes
        val selected = tally.selected
        val noChangesSummary = stringResource(R.string.gamedetail_file_picker_summary_no_changes)
        val addedSummary = stringResource(
            R.string.gamedetail_file_picker_summary_added,
            adds.size,
            com.nendo.argosy.util.formatBytes(adds.sumOf { it.sizeBytes })
        )
        val removedSummary = stringResource(
            R.string.gamedetail_file_picker_summary_removed,
            removes.size,
            com.nendo.argosy.util.formatBytes(removes.sumOf { it.sizeBytes })
        )
        val selectionSummary = stringResource(
            R.string.gamedetail_file_picker_summary_selection,
            selected.size,
            tally.fileCount,
            com.nendo.argosy.util.formatBytes(selected.sumOf { it.sizeBytes })
        )
        val summary = if (pickerState.filePickerManageMode) {
            when {
                adds.isEmpty() && removes.isEmpty() -> noChangesSummary
                else -> buildList {
                    if (adds.isNotEmpty()) add(addedSummary)
                    if (removes.isNotEmpty()) add(removedSummary)
                }.joinToString("   ")
            }
        } else {
            selectionSummary
        }
        FilePickerModal(
            gameTitle = uiState.game?.title ?: "",
            title = if (pickerState.filePickerManageMode) {
                stringResource(R.string.gamedetail_file_picker_title_manage)
            } else {
                stringResource(R.string.gamedetail_file_picker_title_choose)
            },
            rows = pickerState.visibleFilePickerRows,
            selectedIds = pickerState.filePickerSelected,
            focusIndex = pickerState.filePickerFocusIndex,
            summary = summary,
            onToggleRow = viewModel::toggleFilePickerRow,
            onSelectAll = viewModel::toggleFilePickerSelectAll,
            onConfirm = viewModel::confirmFilePicker,
            onDismiss = viewModel::dismissFilePicker,
            allRows = fileRows,
            collapsedFolders = pickerState.filePickerCollapsed,
            onToggleCollapse = viewModel.pickerModalDelegate::toggleFilePickerFolderCollapse,
            manageMode = pickerState.filePickerManageMode
        )
    }

    AnimatedVisibility(
        visible = pickerState.showEmulatorPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        EmulatorPickerModal(
            availableEmulators = pickerState.availableEmulators,
            builtinCore = pickerState.builtinCore,
            currentEmulatorName = game.emulatorName,
            focusIndex = pickerState.emulatorPickerFocusIndex,
            onSelectEmulator = viewModel.pickerModalDelegate::selectEmulator,
            onSelectOtherApp = viewModel::showOtherAppPicker,
            onDismiss = viewModel.pickerModalDelegate::dismissEmulatorPicker
        )
    }

    AnimatedVisibility(
        visible = pickerState.showAppPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        AppPickerModal(
            title = stringResource(R.string.gamedetail_app_picker_title, game.title),
            intro = stringResource(R.string.gamedetail_app_picker_intro),
            apps = pickerState.appPickerApps,
            focusIndex = pickerState.appPickerFocusIndex,
            showCreateProfileToggle = true,
            createCustomProfile = pickerState.appPickerSaveAsCustom,
            onToggleCreateProfile = viewModel.pickerModalDelegate::toggleAppPickerSaveAsCustom,
            onItemTap = viewModel.pickerModalDelegate::focusAppPickerRow,
            onConfirm = viewModel.pickerModalDelegate::confirmAppPickerSelection,
            onDismiss = viewModel.pickerModalDelegate::dismissAppPicker
        )
    }

    AnimatedVisibility(
        visible = pickerState.showSteamLauncherPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        SteamLauncherPickerModal(
            availableLaunchers = pickerState.availableSteamLaunchers,
            currentLauncherName = game.steamLauncherName,
            currentLauncherPackage = game.steamLauncherPackage,
            isAutomatic = !game.steamLauncherSetManually,
            focusIndex = pickerState.steamLauncherPickerFocusIndex,
            onSelectLauncher = viewModel.pickerModalDelegate::selectSteamLauncher,
            onDismiss = viewModel.pickerModalDelegate::dismissSteamLauncherPicker
        )
    }

    AnimatedVisibility(
        visible = pickerState.showCorePicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        CorePickerModal(
            availableCores = pickerState.availableCores,
            selectedCoreId = uiState.selectedCoreId,
            focusIndex = pickerState.corePickerFocusIndex,
            isBuiltIn = uiState.game?.isBuiltInEmulator == true,
            onSelectCore = viewModel.pickerModalDelegate::selectCore,
            onDismiss = viewModel.pickerModalDelegate::dismissCorePicker
        )
    }

    AnimatedVisibility(
        visible = pickerState.showDiscPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        DiscPickerModal(
            discs = pickerState.discPickerOptions,
            focusIndex = pickerState.discPickerFocusIndex,
            onSelectDisc = viewModel.pickerModalDelegate::selectDisc,
            onDismiss = viewModel::dismissDiscPicker
        )
    }

    uiState.memcardPickerState?.let { memcardPicker ->
        MemcardPickerModal(
            cards = memcardPicker.cards,
            focusIndex = uiState.memcardPickerFocusIndex,
            selectedCardPath = null,
            onSelectCard = viewModel::selectMemcard,
            onDismiss = viewModel::dismissMemcardPicker
        )
    }

    uiState.launchVariantPickerState?.let { launchVariantPicker ->
        com.nendo.argosy.ui.screens.gamedetail.modals.VariantPickerModal(
            variants = launchVariantPicker.variants,
            focusIndex = uiState.launchVariantPickerFocusIndex,
            onSelectVariant = viewModel::selectLaunchVariant,
            onDismiss = viewModel::dismissLaunchVariantPicker
        )
    }

    AnimatedVisibility(
        visible = pickerState.showVariantPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        com.nendo.argosy.ui.screens.gamedetail.modals.VariantPickerModal(
            variants = pickerState.variantPickerOptions,
            focusIndex = pickerState.variantPickerFocusIndex,
            onSelectVariant = { fileId -> viewModel.pickerModalDelegate.confirmVariantSelection(fileId) },
            onDownloadVariant = { fileId -> viewModel.downloadVariant(fileId) },
            activeFileId = pickerState.variantPickerActiveFileId,
            showActiveMarker = true,
            onDismiss = viewModel.pickerModalDelegate::dismissVariantPicker
        )
    }

    AnimatedVisibility(
        visible = pickerState.showArtPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        pickerState.artFraming?.let { framing ->
            ArtFramingModal(
                gameTitle = game.title,
                framing = framing,
                onMove = viewModel.pickerModalDelegate::frameArtAt,
                onConfirm = viewModel::confirmArtFraming,
                onDismiss = viewModel::dismissArtPicker
            )
        } ?: ArtPickerModal(
            gameTitle = game.title,
            slot = pickerState.artPickerSlot,
            slots = pickerState.artPickerSlots,
            candidates = pickerState.artCandidates,
            focusIndex = pickerState.artPickerFocusIndex,
            isLoading = pickerState.artPickerLoading,
            errorMessage = pickerState.artPickerError,
            canSearch = pickerState.artPickerCanSearch,
            query = pickerState.artPickerQuery,
            searchFocused = pickerState.artPickerSearchFocused,
            keyboardOpen = pickerState.artPickerKeyboardOpen,
            onQueryChange = viewModel::setArtPickerQuery,
            onOpenKeyboard = viewModel::openArtPickerKeyboard,
            onCloseKeyboard = viewModel::closeArtPickerKeyboard,
            onSearch = { viewModel.searchArtwork() },
            onChooseFile = viewModel::openArtFileBrowser,
            onSelect = viewModel::selectArtCandidate,
            onSelectSlot = viewModel::selectArtSlot,
            onDismiss = viewModel::dismissArtPicker
        )
    }
    if (pickerState.showArtFileBrowser) {
        com.nendo.argosy.ui.filebrowser.FileBrowserScreen(
            mode = com.nendo.argosy.ui.filebrowser.FileBrowserMode.FILE_SELECTION,
            title = stringResource(pickerState.artPickerSlot.fileBrowserTitleRes),
            fileFilter = com.nendo.argosy.ui.filebrowser.FileFilter(
                extensions = setOf("png", "jpg", "jpeg", "webp")
            ),
            initialPath = uiState.game?.let { shown ->
                when (pickerState.artPickerSlot) {
                    com.nendo.argosy.data.model.ArtSlot.COVER -> shown.coverPath
                    com.nendo.argosy.data.model.ArtSlot.BACKGROUND,
                    com.nendo.argosy.data.model.ArtSlot.COLUMNS -> shown.backgroundPath
                    com.nendo.argosy.data.model.ArtSlot.BOX_SPINE -> shown.boxSpinePath
                    com.nendo.argosy.data.model.ArtSlot.BOX_BACK -> shown.boxBackPath
                    com.nendo.argosy.data.model.ArtSlot.BOX_3D -> shown.box3dPath
                    com.nendo.argosy.data.model.ArtSlot.LOGO -> null
                }
            },
            onPathSelected = viewModel::selectArtFile,
            onDismiss = viewModel::closeArtFileBrowser
        )
    }

    AnimatedVisibility(
        visible = uiState.showRatingPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        RatingPickerModal(
            type = uiState.ratingPickerType,
            value = uiState.ratingPickerValue,
            onValueChange = viewModel::setRatingValue,
            onAdjust = viewModel::changeRatingValue,
            onConfirm = viewModel::confirmRating,
            onDismiss = viewModel::dismissRatingPicker
        )
    }

    AnimatedVisibility(
        visible = uiState.showStatusPicker,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        StatusPickerModal(
            selectedValue = uiState.statusPickerValue,
            currentValue = uiState.game?.status,
            onSelect = viewModel::selectStatus,
            onDismiss = viewModel::dismissStatusPicker
        )
    }

    AnimatedVisibility(
        visible = uiState.showMissingDiscPrompt,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        MissingDiscModal(
            missingDiscNumbers = uiState.missingDiscNumbers,
            onDismiss = viewModel::dismissMissingDiscPrompt
        )
    }

    AnimatedVisibility(
        visible = uiState.showExtractionFailedPrompt && uiState.extractionFailedInfo != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        uiState.extractionFailedInfo?.let { info ->
            ExtractionFailedModal(
                info = info,
                focusIndex = uiState.extractionPromptFocusIndex,
                onRetry = viewModel::confirmExtractionPromptSelection,
                onRedownload = {
                    viewModel.moveExtractionPromptFocus(1)
                    viewModel.confirmExtractionPromptSelection()
                },
                onDismiss = viewModel::dismissExtractionPrompt
            )
        }
    }

    val siblingChoiceState by viewModel.siblingChoiceState.collectAsState()
    com.nendo.argosy.ui.screens.common.SiblingChoiceModalHost(
        state = siblingChoiceState,
        onMove = viewModel::moveSiblingChoiceFocus,
        onFocus = viewModel::setSiblingChoiceFocus,
        onConfirm = viewModel::confirmSiblingChoice,
        onDismiss = viewModel::dismissSiblingChoice
    )

    SaveChannelModal(
        state = uiState.saveChannel,
        savePath = uiState.saveChannel.savePath,
        onRenameTextChange = viewModel::updateRenameText,
        onRenameConfirm = viewModel::confirmRename,
        onRenameCancel = viewModel::dismissRenameDialog,
        onSlotClick = viewModel::tapSaveSlot,
        onHistoryClick = viewModel::tapSaveHistory,
        onTabSwitch = viewModel::switchSaveTab,
        onStateClick = viewModel::tapSaveState,
        onDismissScreenshotPreview = viewModel::dismissScreenshotPreview,
        onSlotPickerClick = viewModel::tapSlotPickerItem,
        onHintClick = { button ->
            when (button) {
                InputButton.A -> inputHandler.onConfirm()
                InputButton.B -> inputHandler.onBack()
                InputButton.X -> inputHandler.onContextMenu()
                InputButton.Y -> inputHandler.onSecondaryAction()
                else -> Unit
            }
        },
        onDismiss = viewModel::dismissSaveCacheDialog,
        coverPath = com.nendo.argosy.ui.common.rememberResolvedCoverPath(game.id, game.coverPath),
        snapshotActions = viewModel.snapshotViewActions,
        versionActions = viewModel.saveVersionActions,
        onSync = { inputHandler.onNextSection() }
    )

    PermissionRequiredModal(
        isVisible = uiState.showPermissionModal,
        onGrantPermission = viewModel::openAllFilesAccessSettings,
        onDisableSync = viewModel::disableSaveSync,
        onDismiss = viewModel::dismissPermissionModal
    )

    SyncOverlay(
        syncProgress = if (uiState.isSyncing && uiState.syncOverlayState == null) uiState.syncProgress else null,
        gameTitle = game.title
    )

    AnimatedVisibility(
        visible = uiState.showScreenshotViewer,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        com.nendo.argosy.ui.screens.gamedetail.components.ScreenshotViewerOverlay(
            screenshots = game.screenshots,
            currentIndex = uiState.viewerScreenshotIndex,
            onNavigate = viewModel::moveViewerIndex,
            onDismiss = viewModel::closeScreenshotViewer,
            onSetBackground = viewModel::setCurrentScreenshotAsBackground,
            videoPaused = uiState.viewerVideoPaused,
            onToggleVideo = viewModel::toggleViewerVideoPlayback
        )
    }

    AnimatedVisibility(
        visible = uiState.showAddToCollectionModal,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        AddToCollectionModal(
            collections = uiState.collections.map { c ->
                CollectionItem(c.id, c.name, c.isInCollection)
            },
            focusIndex = uiState.collectionModalFocusIndex,
            showCreateOption = true,
            onToggleCollection = viewModel::toggleGameInCollection,
            onCreate = viewModel::showCreateCollectionFromModal,
            onDismiss = viewModel::dismissAddToCollectionModal
        )
    }

    if (uiState.showDescription) {
        com.nendo.argosy.ui.screens.gamedetail.modals.DescriptionModal(
            title = game.title,
            description = game.description.orEmpty(),
            credits = game.credits,
            onDismiss = viewModel::dismissDescription
        )
    }

    com.nendo.argosy.ui.common.GameConfirmHost(viewModel.gameConfirm)

    com.nendo.argosy.ui.screens.running.RunningGameCloseHost(viewModel.runningGameMenu)

    com.nendo.argosy.ui.screens.stream.StreamLaunchHost(viewModel.streamLauncher)

    if (uiState.showCreateCollectionDialog) {
        CreateCollectionDialog(
            onDismiss = viewModel::hideCreateCollectionDialog,
            onCreate = { name ->
                viewModel.createCollectionFromModal(name)
                viewModel.hideCreateCollectionDialog()
            }
        )
    }
}
