package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.emulator.GpuDriverManager
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.data.repository.BiosDownloadResult
import com.nendo.argosy.data.repository.BiosRepository
import com.nendo.argosy.data.repository.FirmwareBulkProgress
import com.nendo.argosy.data.repository.LocalBiosImportResult
import com.nendo.argosy.data.repository.LocalBiosImporter
import com.nendo.argosy.ui.common.isNextStep
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.screens.settings.BiosDownloadFailureItem
import com.nendo.argosy.ui.screens.settings.BiosFirmwareItem
import com.nendo.argosy.ui.screens.settings.BiosPlatformGroup
import com.nendo.argosy.ui.screens.settings.BiosState
import com.nendo.argosy.ui.screens.settings.DistributeResultItem
import com.nendo.argosy.ui.screens.settings.EmulatorBiosFolderEditor
import com.nendo.argosy.ui.screens.settings.EmulatorBiosFolderPick
import com.nendo.argosy.ui.screens.settings.GpuDriverInfo
import com.nendo.argosy.ui.screens.settings.PlatformDistributeResult
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TEXT_ENTRY_CONFIRM_BUTTON
import com.nendo.argosy.ui.components.TextEntryRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class BiosSettingsDelegate @Inject constructor(
    private val biosRepository: BiosRepository,
    private val firmwareDao: FirmwareDao,
    private val platformRepository: PlatformRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val gpuDriverManager: GpuDriverManager,
    private val localBiosImporter: LocalBiosImporter,
    private val notificationManager: NotificationManager
) {
    private val _state = MutableStateFlow(BiosState())
    val state: StateFlow<BiosState> = _state.asStateFlow()

    private val _launchFolderPicker = MutableSharedFlow<Unit>()
    val launchFolderPicker: SharedFlow<Unit> = _launchFolderPicker.asSharedFlow()

    private val _launchGpuDriverFilePicker = MutableSharedFlow<Unit>()
    val launchGpuDriverFilePicker: SharedFlow<Unit> = _launchGpuDriverFilePicker.asSharedFlow()

    private val _launchEmulatorFolderPicker = MutableSharedFlow<EmulatorBiosFolderPick>()
    val launchEmulatorFolderPicker: SharedFlow<EmulatorBiosFolderPick> = _launchEmulatorFolderPicker.asSharedFlow()

    fun updateState(newState: BiosState) {
        _state.value = newState
    }

    fun init(scope: CoroutineScope) {
        scope.launch {
            loadBiosState()
        }
    }

    suspend fun loadBiosState() {
        val prefs = preferencesRepository.preferences.first()
        biosRepository.reconcileDownloadedFirmware()
        val allFirmware = firmwareDao.getAllFirmware()
        val skipped = biosRepository.getSkippedFirmwareIds()
        val wanted = allFirmware.filterNot { it.rommId in skipped }
        val platforms = platformRepository.getAllPlatforms()

        val platformGroups = allFirmware
            .groupBy { it.platformSlug }
            .mapNotNull { (slug, items) ->
                val platform = platforms.find { it.slug == slug }
                if (platform != null) {
                    val firmwareItems = items.map { entity ->
                        BiosFirmwareItem(
                            id = entity.id,
                            rommId = entity.rommId,
                            platformSlug = entity.platformSlug,
                            fileName = entity.fileName,
                            fileSizeBytes = entity.fileSizeBytes,
                            isDownloaded = entity.localPath != null,
                            localPath = entity.localPath,
                            isSkipped = entity.localPath == null && entity.rommId in skipped,
                            isFromDevice = entity.isLocal
                        )
                    }
                    val wantedItems = items.filterNot { it.rommId in skipped }
                    BiosPlatformGroup(
                        platformSlug = slug,
                        platformName = platform.name,
                        totalFiles = wantedItems.size,
                        downloadedFiles = wantedItems.count { it.localPath != null },
                        firmwareItems = firmwareItems
                    )
                } else null
            }
            .sortedBy { it.platformName }

        val totalFiles = wanted.size
        val downloadedFiles = wanted.count { it.localPath != null }

        _state.update {
            it.copy(
                platformGroups = platformGroups,
                totalFiles = totalFiles,
                downloadedFiles = downloadedFiles,
                customBiosPath = prefs.storage.customBiosPath
            )
        }
    }

    fun togglePlatformExpanded(index: Int) {
        _state.update { state ->
            val newExpandedIndex = if (state.expandedPlatformIndex == index) -1 else index
            state.copy(expandedPlatformIndex = newExpandedIndex)
        }
    }

    fun downloadAllBios(scope: CoroutineScope) {
        if (_state.value.isDownloading) return
        scope.launch {
            _state.update { it.copy(isDownloading = true, downloadProgress = 0f) }

            val isComplete = _state.value.isComplete
            val progressCallback: FirmwareBulkProgress = {
                current, total, fileName, fileProgress, bytes, totalBytes ->
                _state.update {
                    it.copy(
                        downloadingFileName = fileName,
                        downloadProgress = if (total > 0) {
                            ((current - 1) + fileProgress) / total
                        } else {
                            0f
                        },
                        downloadingFileIndex = current,
                        downloadingFileCount = total,
                        downloadedBytes = bytes,
                        downloadTotalBytes = totalBytes
                    )
                }
            }

            val summary = if (isComplete) {
                biosRepository.redownloadAll(progressCallback)
            } else {
                biosRepository.downloadAllMissing(progressCallback)
            }

            val platforms = platformRepository.getAllPlatforms()
            val failures = summary.failures.map { failure ->
                BiosDownloadFailureItem(
                    fileName = failure.fileName,
                    platformName = platforms.find { it.slug == failure.platformSlug }?.name
                        ?: failure.platformSlug
                )
            }

            _state.update {
                it.copy(
                    isDownloading = false,
                    downloadingFileName = null,
                    downloadProgress = 0f,
                    downloadingFileIndex = 0,
                    downloadingFileCount = 0,
                    downloadedBytes = 0,
                    downloadTotalBytes = 0,
                    downloadFailures = failures,
                    showDownloadFailureModal = failures.isNotEmpty()
                )
            }

            loadBiosState()
        }
    }

    fun findLocalBios(scope: CoroutineScope) {
        if (_state.value.isFindingLocal || _state.value.isDownloading) return
        _state.update { it.copy(isFindingLocal = true) }
        scope.launch {
            val result = try {
                localBiosImporter.importFromGameFolder()
            } finally {
                _state.update { it.copy(isFindingLocal = false) }
            }
            announceLocalImport(result)
            loadBiosState()
        }
    }

    private fun announceLocalImport(result: LocalBiosImportResult) {
        when (result) {
            LocalBiosImportResult.NoGameFolder -> notificationManager.showError(
                NotificationText.Res(R.string.settings_bios_find_local_no_folder)
            )
            is LocalBiosImportResult.Completed -> {
                val title = if (result.added > 0) {
                    NotificationText.Plural(R.plurals.settings_bios_find_local_added, result.added, listOf(result.added))
                } else {
                    NotificationText.Res(R.string.settings_bios_find_local_none_added)
                }
                val wrong = result.wrongVersion
                notificationManager.show(
                    title = title,
                    subtitle = wrong.takeIf { it.isNotEmpty() }?.let {
                        NotificationText.Plural(
                            R.plurals.settings_bios_find_local_wrong_version,
                            it.size,
                            listOf(it.size, it.joinToString(", "))
                        )
                    },
                    type = when {
                        wrong.isNotEmpty() -> NotificationType.WARNING
                        result.added > 0 -> NotificationType.SUCCESS
                        else -> NotificationType.INFO
                    },
                    duration = if (wrong.isNotEmpty()) NotificationDuration.LONG else NotificationDuration.SHORT
                )
            }
        }
    }

    fun dismissDownloadFailureModal() {
        _state.update { it.copy(showDownloadFailureModal = false, downloadFailures = emptyList()) }
    }

    fun downloadBiosForPlatform(platformSlug: String, scope: CoroutineScope, onComplete: () -> Unit = {}) {
        if (_state.value.isDownloading) return
        scope.launch {
            _state.update { it.copy(isDownloading = true, downloadProgress = 0f) }

            val targets = biosRepository.platformDownloadTargets(platformSlug)
            var completed = 0
            val failedFiles = mutableListOf<String>()

            for (firmware in targets) {
                _state.update {
                    it.copy(
                        downloadingFileName = firmware.fileName,
                        downloadProgress = if (targets.isNotEmpty()) completed.toFloat() / targets.size else 0f
                    )
                }

                val result = biosRepository.downloadFirmware(firmware.rommId) { progress ->
                    _state.update {
                        val overallProgress = (completed + progress.progress) / targets.size
                        it.copy(
                            downloadProgress = overallProgress,
                            downloadingFileIndex = completed + 1,
                            downloadingFileCount = targets.size,
                            downloadedBytes = progress.bytesDownloaded,
                            downloadTotalBytes = progress.totalBytes
                        )
                    }
                }
                if (result is BiosDownloadResult.Error) failedFiles += firmware.fileName
                completed++
            }

            val platformName = platformRepository.getAllPlatforms()
                .find { it.slug == platformSlug }?.name ?: platformSlug
            val failures = failedFiles.map { BiosDownloadFailureItem(it, platformName) }

            _state.update {
                it.copy(
                    isDownloading = false,
                    downloadingFileName = null,
                    downloadProgress = 0f,
                    downloadFailures = failures,
                    showDownloadFailureModal = failures.isNotEmpty()
                )
            }

            loadBiosState()
            onComplete()
        }
    }

    fun downloadSingleBios(rommId: Long, scope: CoroutineScope) {
        if (_state.value.isDownloading) return
        scope.launch {
            val firmware = firmwareDao.getByRommId(rommId) ?: return@launch

            _state.update {
                it.copy(
                    isDownloading = true,
                    downloadingFileName = firmware.fileName,
                    downloadProgress = 0f
                )
            }

            biosRepository.downloadFirmware(rommId) { progress ->
                _state.update { it.copy(downloadProgress = progress.progress) }
            }

            _state.update {
                it.copy(
                    isDownloading = false,
                    downloadingFileName = null,
                    downloadProgress = 0f
                )
            }

            loadBiosState()
        }
    }

    fun requestPruneBios(firmware: BiosFirmwareItem) {
        if (!firmware.isDownloaded || _state.value.isDownloading) return
        _state.update { it.copy(pruneConfirm = firmware) }
    }

    fun dismissPruneBios() {
        _state.update { it.copy(pruneConfirm = null) }
    }

    fun confirmPruneBios(scope: CoroutineScope) {
        val firmware = _state.value.pruneConfirm ?: return
        _state.update { it.copy(pruneConfirm = null) }
        scope.launch {
            biosRepository.pruneFirmware(firmware.rommId)
            loadBiosState()
        }
    }

    fun distributeAllBios(scope: CoroutineScope) {
        if (_state.value.isDistributing) return
        scope.launch {
            _state.update { it.copy(isDistributing = true) }

            val detailedResults = biosRepository.distributeAllBiosToEmulatorsDetailed()
            val platforms = platformRepository.getAllPlatforms()

            val resultItems = detailedResults.map { result ->
                val emulatorDef = EmulatorRegistry.getById(result.emulatorId)
                val emulatorName = emulatorDef?.displayName ?: result.emulatorId

                fun platformName(slug: String) = platforms.find { it.slug == slug }?.name ?: slug
                val copied = result.platformResults.map { (slug, count) ->
                    PlatformDistributeResult(
                        platformSlug = slug,
                        platformName = platformName(slug),
                        filesCopied = count
                    )
                }
                val failed = result.failedPlatforms.map { (slug, failure) ->
                    PlatformDistributeResult(
                        platformSlug = slug,
                        platformName = platformName(slug),
                        filesCopied = 0,
                        failureRes = failure.labelRes,
                        isNextStep = failure.isNextStep
                    )
                }
                val platformResults = (copied + failed).sortedBy { it.platformName }

                DistributeResultItem(
                    emulatorId = result.emulatorId,
                    emulatorName = emulatorName,
                    platformResults = platformResults
                )
            }.sortedBy { it.emulatorName }

            val edenDistributed = resultItems.any { item ->
                item.emulatorId == "eden" && item.platformResults.any { it.filesCopied > 0 }
            }
            val shouldPromptGpuDriver = edenDistributed &&
                gpuDriverManager.isAdrenoGpuSupported() &&
                !checkHasGpuDriverInstalled()
            val recommendedDriver = if (shouldPromptGpuDriver) gpuDriverManager.getLatestDriverInfo() else null

            _state.update {
                it.copy(
                    isDistributing = false,
                    distributeResults = resultItems,
                    showDistributeResultModal = !shouldPromptGpuDriver && resultItems.isNotEmpty(),
                    showGpuDriverPrompt = shouldPromptGpuDriver,
                    deviceGpuName = if (shouldPromptGpuDriver) gpuDriverManager.getDeviceGpu() else null,
                    gpuDriverInfo = recommendedDriver?.let { driver -> GpuDriverInfo(name = driver.name) },
                    gpuDriverPromptFocusIndex = if (recommendedDriver == null) 1 else 0
                )
            }
        }
    }

    fun installBiosForPlatform(scope: CoroutineScope, platformSlug: String, emulatorId: String?) {
        if (_state.value.isDistributing) return
        if (emulatorId == null || PlatformDefinitions.getCanonicalSlug(platformSlug) == "switch") {
            distributeAllBios(scope)
            return
        }
        scope.launch {
            _state.update { it.copy(isDistributing = true) }
            val result = biosRepository.installBiosForPlatform(platformSlug, emulatorId)
            val platformName = platformRepository.getAllPlatforms().find { it.slug == platformSlug }?.name ?: platformSlug
            val failure = result.failure
            val item = DistributeResultItem(
                emulatorId = emulatorId,
                emulatorName = EmulatorRegistry.getById(emulatorId)?.displayName ?: emulatorId,
                platformResults = listOf(
                    PlatformDistributeResult(
                        platformSlug = platformSlug,
                        platformName = platformName,
                        filesCopied = result.copied,
                        failureRes = failure?.labelRes,
                        isNextStep = failure?.isNextStep ?: false
                    )
                )
            )
            _state.update {
                it.copy(
                    isDistributing = false,
                    distributeResults = listOf(item),
                    showDistributeResultModal = true
                )
            }
        }
    }

    fun dismissDistributeResultModal() {
        _state.update {
            it.copy(
                showDistributeResultModal = false,
                distributeResults = emptyList()
            )
        }
    }

    fun openFolderPicker(scope: CoroutineScope) {
        scope.launch {
            _launchFolderPicker.emit(Unit)
        }
    }

    fun openEmulatorFolderPicker(scope: CoroutineScope, pick: EmulatorBiosFolderPick) {
        scope.launch { _launchEmulatorFolderPicker.emit(pick) }
    }

    fun setEmulatorFolder(scope: CoroutineScope, emulatorId: String, path: String?, onApplied: () -> Unit) {
        scope.launch {
            biosRepository.setEmulatorBiosFolder(emulatorId, path)
            onApplied()
        }
    }

    fun openEmulatorFolderEditor(emulatorId: String, emulatorName: String, currentPath: String?) {
        _state.update {
            it.copy(emulatorFolderEditor = EmulatorBiosFolderEditor(emulatorId, emulatorName, currentPath.orEmpty()))
        }
    }

    fun closeEmulatorFolderEditor() {
        _state.update { it.copy(emulatorFolderEditor = null) }
    }

    fun setEmulatorFolderEditorText(text: String) {
        updateFolderEditor { it.copy(text = text) }
    }

    fun moveEmulatorFolderEditorRow(row: TextEntryRow) {
        updateFolderEditor { it.copy(focus = it.focus.copy(row = row)) }
    }

    fun moveEmulatorFolderEditorButton(delta: Int) {
        updateFolderEditor { editor ->
            if (editor.focus.row != TextEntryRow.BUTTONS) return@updateFolderEditor editor
            val next = (editor.focus.buttonIndex + delta).coerceIn(TEXT_ENTRY_CANCEL_BUTTON, TEXT_ENTRY_CONFIRM_BUTTON)
            editor.copy(focus = editor.focus.copy(buttonIndex = next))
        }
    }

    fun confirmEmulatorFolderEditor(scope: CoroutineScope, onApplied: () -> Unit) {
        val editor = _state.value.emulatorFolderEditor ?: return
        when {
            editor.focus.row == TextEntryRow.FIELD -> updateFolderEditor { it.copy(focus = it.focus.requestKeyboard()) }
            editor.focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> closeEmulatorFolderEditor()
            else -> submitEmulatorFolderEditor(scope, onApplied)
        }
    }

    fun submitEmulatorFolderEditor(scope: CoroutineScope, onApplied: () -> Unit) {
        val editor = _state.value.emulatorFolderEditor ?: return
        if (!editor.isValid) return
        setEmulatorFolder(scope, editor.emulatorId, editor.text.trim()) {
            closeEmulatorFolderEditor()
            onApplied()
        }
    }

    private fun updateFolderEditor(transform: (EmulatorBiosFolderEditor) -> EmulatorBiosFolderEditor) {
        _state.update { state ->
            val editor = state.emulatorFolderEditor ?: return@update state
            state.copy(emulatorFolderEditor = transform(editor))
        }
    }

    fun onBiosFolderSelected(path: String, scope: CoroutineScope) {
        scope.launch {
            _state.update { it.copy(customBiosPath = path, isBiosMigrating = true) }
            try {
                biosRepository.migrateToCustomPath(path)
            } finally {
                _state.update { it.copy(isBiosMigrating = false) }
                loadBiosState()
            }
        }
    }

    fun resetBiosToDefault(scope: CoroutineScope) {
        scope.launch {
            _state.update { it.copy(customBiosPath = null, biosPathActionIndex = 0, isBiosMigrating = true) }
            try {
                biosRepository.migrateToCustomPath(null)
            } finally {
                _state.update { it.copy(isBiosMigrating = false) }
                loadBiosState()
            }
        }
    }

    fun moveBiosPathActionFocus(delta: Int, hasCustomPath: Boolean): Boolean {
        val maxIndex = if (hasCustomPath) 1 else 0
        val current = _state.value.biosPathActionIndex
        val newIndex = current + delta

        return if (newIndex in 0..maxIndex) {
            _state.update { it.copy(biosPathActionIndex = newIndex) }
            true
        } else {
            false
        }
    }

    fun resetBiosPathActionFocus() {
        _state.update { it.copy(biosPathActionIndex = 0) }
    }

    fun moveActionFocus(delta: Int) {
        _state.update { state ->
            val maxIndex = if (state.totalFiles > 0) 1 else 0
            val newIndex = (state.actionIndex + delta).coerceIn(0, maxIndex)
            state.copy(actionIndex = newIndex)
        }
    }

    fun movePlatformSubFocus(delta: Int, hasDownloadButton: Boolean): Boolean {
        val maxIndex = if (hasDownloadButton) 1 else 0
        val current = _state.value.platformSubFocusIndex
        val newIndex = current + delta

        return if (newIndex in 0..maxIndex) {
            _state.update { it.copy(platformSubFocusIndex = newIndex) }
            true
        } else {
            false
        }
    }

    fun resetPlatformSubFocus() {
        _state.update { it.copy(platformSubFocusIndex = 0) }
    }

    private suspend fun checkHasGpuDriverInstalled(): Boolean {
        val edenPackage = biosRepository.findInstalledEdenPackage() ?: return false
        return gpuDriverManager.hasInstalledDriver(edenPackage)
    }

    fun installGpuDriver(scope: CoroutineScope) {
        scope.launch {
            val edenPackage = biosRepository.findInstalledEdenPackage() ?: return@launch
            val driverInfo = gpuDriverManager.getLatestDriverInfo() ?: return@launch

            _state.update {
                it.copy(
                    gpuDriverInfo = it.gpuDriverInfo?.copy(isInstalling = true)
                )
            }

            val success = gpuDriverManager.downloadAndInstallDriver(
                driverInfo = driverInfo,
                edenPackage = edenPackage,
                onProgress = { downloaded, total ->
                    val progress = if (total > 0) downloaded.toFloat() / total else 0f
                    _state.update {
                        it.copy(
                            gpuDriverInfo = it.gpuDriverInfo?.copy(installProgress = progress)
                        )
                    }
                }
            )

            _state.update {
                it.copy(
                    gpuDriverInfo = it.gpuDriverInfo?.copy(isInstalling = false),
                    showGpuDriverPrompt = false,
                    hasGpuDriverInstalled = success,
                    showDistributeResultModal = it.distributeResults.isNotEmpty()
                )
            }
        }
    }

    fun openGpuDriverFilePicker(scope: CoroutineScope) {
        scope.launch {
            _launchGpuDriverFilePicker.emit(Unit)
        }
    }

    fun installGpuDriverFromFile(filePath: String, scope: CoroutineScope) {
        scope.launch {
            val edenPackage = biosRepository.findInstalledEdenPackage() ?: return@launch

            _state.update {
                it.copy(
                    gpuDriverInfo = it.gpuDriverInfo?.copy(isInstalling = true)
                )
            }

            val success = gpuDriverManager.installDriverFromFile(filePath, edenPackage)

            _state.update {
                it.copy(
                    gpuDriverInfo = it.gpuDriverInfo?.copy(isInstalling = false),
                    showGpuDriverPrompt = false,
                    hasGpuDriverInstalled = success,
                    showDistributeResultModal = it.distributeResults.isNotEmpty()
                )
            }
        }
    }

    fun dismissGpuDriverPrompt() {
        _state.update {
            it.copy(
                showGpuDriverPrompt = false,
                gpuDriverInfo = null,
                showDistributeResultModal = it.distributeResults.isNotEmpty()
            )
        }
    }

    fun moveGpuDriverPromptFocus(delta: Int) {
        _state.update { state ->
            val newIndex = (state.gpuDriverPromptFocusIndex + delta).coerceIn(0, 2)
            state.copy(gpuDriverPromptFocusIndex = newIndex)
        }
    }
}
