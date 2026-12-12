package com.nendo.argosy.ui.filebrowser

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.storage.StorageVolume
import com.nendo.argosy.data.preferences.FilePickerMode
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.argosy.data.storage.StorageVolumeDetector
import com.nendo.argosy.util.StorageAccess
import com.nendo.argosy.util.isTelevision
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val PICKED_FILES_DIR = "picked"

@HiltViewModel
class FileBrowserViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val volumeDetector: StorageVolumeDetector,
    private val fileAccessLayer: FileAccessLayer,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _state = MutableStateFlow(FileBrowserState())
    val state: StateFlow<FileBrowserState> = _state.asStateFlow()

    private val _resultPath = MutableSharedFlow<String>()
    val resultPath: SharedFlow<String> = _resultPath.asSharedFlow()

    private val _systemPickerRequests = MutableSharedFlow<Unit>()
    val systemPickerRequests: SharedFlow<Unit> = _systemPickerRequests.asSharedFlow()

    private val _closeRequests = MutableSharedFlow<Unit>()
    val closeRequests: SharedFlow<Unit> = _closeRequests.asSharedFlow()

    private val rememberedFocus = mutableMapOf<String, String>()

    private var openRequested = false

    private var startPath: String? = null

    private var listingJob: Job? = null

    init {
        recheckPermission()
    }

    fun hasPermission(): Boolean = _state.value.hasPermission

    fun recheckPermission() {
        viewModelScope.launch {
            val hasPermission = StorageAccess.isGranted(context)

            _state.update { it.copy(hasPermission = hasPermission) }

            if (hasPermission && _state.value.volumes.isEmpty()) {
                loadVolumes()
            }
        }
    }

    private fun loadVolumes() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }

            val volumes = withContext(Dispatchers.IO) {
                volumeDetector.detectStorageVolumes()
            }

            _state.update { state ->
                state.copy(
                    volumes = volumes,
                    isLoading = false
                )
            }

            if (openRequested) openStart()
        }
    }

    /**
     * Lists [initialPath] when it is a folder inside a storage volume, else the folder holding it
     * with the cursor on it, else the folder this browser last showed, else the first volume's
     * root, keeping only files [filter] matches. When the player's file picker is the system one,
     * it opens that picker instead and shows nothing until the picker answers.
     */
    fun open(filter: FileFilter?, initialPath: String?) {
        _state.update { it.copy(fileFilter = filter, systemPickerNoticeRes = null) }
        openRequested = true
        startPath = initialPath
        if (_state.value.volumes.isNotEmpty()) openStart()
        viewModelScope.launch {
            val chosen = preferencesRepository.userPreferences.first().filePicker
            if (FilePickerMode.resolve(chosen, context.isTelevision()) == FilePickerMode.SYSTEM) {
                _state.update { it.copy(systemPickerOnly = true) }
                _systemPickerRequests.emit(Unit)
            } else {
                _state.update { it.copy(systemPickerOnly = false) }
            }
        }
    }

    fun requestSystemPicker() {
        viewModelScope.launch { _systemPickerRequests.emit(Unit) }
    }

    fun onSystemPickerUnavailable() {
        _state.update {
            it.copy(systemPickerOnly = false, systemPickerNoticeRes = R.string.ui_file_browser_system_picker_unavailable)
        }
    }

    fun onSystemPickerResult(uri: Uri?) {
        if (uri == null) {
            if (_state.value.systemPickerOnly) viewModelScope.launch { _closeRequests.emit(Unit) }
            return
        }
        val folder = _state.value.mode == FileBrowserMode.FOLDER_SELECTION
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                if (folder) treePath(uri) else documentPath(uri) ?: copyIntoArgosy(uri)
            }
            if (path != null) {
                _resultPath.emit(path)
            } else {
                val notice = if (folder) {
                    R.string.ui_file_browser_system_folder_unsupported
                } else {
                    R.string.ui_file_browser_system_file_unreadable
                }
                _state.update { it.copy(systemPickerOnly = false, systemPickerNoticeRes = notice) }
            }
        }
    }

    private fun primaryRoot(): String = Environment.getExternalStorageDirectory().absolutePath

    private fun treePath(uri: Uri): String? = runCatching {
        storageDocumentPath(uri.authority, DocumentsContract.getTreeDocumentId(uri), primaryRoot())
    }.getOrNull()

    private fun documentPath(uri: Uri): String? = runCatching {
        if (!DocumentsContract.isDocumentUri(context, uri)) return null
        storageDocumentPath(uri.authority, DocumentsContract.getDocumentId(uri), primaryRoot())
    }.getOrNull()

    private fun copyIntoArgosy(uri: Uri): String? = runCatching {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.replace('/', '_')?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        val folder = File(context.filesDir, PICKED_FILES_DIR).apply { mkdirs() }
        val target = File(folder, "${System.currentTimeMillis()}_$name")
        val stream = resolver.openInputStream(uri) ?: return null
        stream.use { input -> target.outputStream().use { input.copyTo(it) } }
        target.absolutePath
    }.getOrNull()

    private fun openStart() {
        val state = _state.value
        list(
            browserStartCandidates(
                initialPath = startPath,
                rememberedFolder = state.currentPath,
                volumeRoots = state.volumes.map { it.path }
            )
        )
    }

    fun selectVolume(volume: StorageVolume) {
        val currentIndex = _state.value.volumes.indexOf(volume)
        if (currentIndex >= 0) {
            _state.update { it.copy(volumeFocusIndex = currentIndex) }
        }
        navigate(volume.path)
    }

    /**
     * Lists [path] with the cursor on [focusPath], else on the entry last focused there, else on
     * its first entry. The entry focused in the folder being left is remembered for a later return.
     */
    fun navigate(path: String, focusPath: String? = null) = list(listOf(BrowserLocation(path, focusPath)))

    private fun list(candidates: List<BrowserLocation>) {
        if (candidates.isEmpty()) return
        rememberFocus(_state.value)
        listingJob?.cancel()
        listingJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorRes = null) }

            val (location, result) = withContext(Dispatchers.IO) {
                firstListing(candidates)
            }
            when (result) {
                is DirectoryListing.Success -> {
                    val target = location.focusPath ?: rememberedFocus[location.folder.trimEnd('/')]
                    _state.update { state ->
                        state.copy(
                            currentPath = location.folder,
                            entries = result.entries,
                            focusedPane = FocusedPane.FILES,
                            isLoading = false
                        ).withFocusOn(target)
                    }
                }
                is DirectoryListing.Error -> {
                    _state.update { state ->
                        state.copy(
                            errorRes = result.messageRes,
                            isLoading = false
                        )
                    }
                }
            }
        }
    }

    private sealed interface DirectoryListing {
        data class Success(val entries: List<FileEntry>) : DirectoryListing
        data class Error(@StringRes val messageRes: Int) : DirectoryListing
    }

    private fun firstListing(candidates: List<BrowserLocation>): Pair<BrowserLocation, DirectoryListing> =
        candidates.asSequence()
            .map { it to loadDirectory(it.folder) }
            .firstOrNull { it.second is DirectoryListing.Success }
            ?: (candidates.last() to DirectoryListing.Error(R.string.ui_file_browser_error_unreadable))

    private fun loadDirectory(path: String): DirectoryListing {
        val isVolumeRoot = _state.value.volumes.any { samePath(it.path, path) }
        val fileFilter = _state.value.fileFilter

        val children = fileAccessLayer.listFiles(path)
            ?: return DirectoryListing.Error(R.string.ui_file_browser_error_unreadable)

        val entries = mutableListOf<FileEntry>()

        if (!isVolumeRoot) {
            parentPathOf(path)?.let { parentPath ->
                entries.add(
                    FileEntry(
                        name = "..",
                        path = parentPath,
                        isDirectory = true,
                        isParentLink = true
                    )
                )
            }
        }

        val visible = children.filter { !it.name.startsWith(".") }

        val sortedDirs = visible
            .filter { it.isDirectory }
            .sortedBy { it.name.lowercase() }
            .map { it.toFileEntry() }

        val sortedFiles = visible
            .filter { it.isFile }
            .filter { fileFilter?.matches(it.name) ?: true }
            .sortedBy { it.name.lowercase() }
            .map { it.toFileEntry() }

        entries.addAll(sortedDirs)
        entries.addAll(sortedFiles)
        return DirectoryListing.Success(entries)
    }

    private fun FileInfo.toFileEntry(): FileEntry = FileEntry(
        name = name,
        path = path,
        isDirectory = isDirectory,
        size = if (isFile) size else 0L,
        lastModified = lastModified
    )

    private fun rememberFocus(state: FileBrowserState) {
        if (state.currentPath.isEmpty()) return
        val entry = state.focusedEntry?.takeUnless { it.isParentLink } ?: return
        rememberedFocus[state.currentPath.trimEnd('/')] = entry.path
    }

    fun goUp() {
        val state = _state.value
        if (state.isAtVolumeRoot) return
        parentPathOf(state.currentPath)?.let { navigate(it, focusPath = state.currentPath) }
    }

    fun moveFocus(delta: Int): Boolean {
        var moved = false
        _state.update { state ->
            when (state.focusedPane) {
                FocusedPane.VOLUMES -> {
                    val maxIndex = state.systemPickerRowIndex
                    val newIndex = (state.volumeFocusIndex + delta).coerceIn(0, maxIndex)
                    moved = newIndex != state.volumeFocusIndex
                    state.copy(volumeFocusIndex = newIndex)
                }
                FocusedPane.FILES -> {
                    val next = state.withFileFocusMoved(delta)
                    moved = next.fileFocusIndex != state.fileFocusIndex
                    next
                }
            }
        }
        return moved
    }

    fun switchPane(direction: Int) {
        _state.update { state ->
            val newPane = when {
                direction < 0 && state.focusedPane == FocusedPane.FILES -> FocusedPane.VOLUMES
                direction > 0 && state.focusedPane == FocusedPane.VOLUMES -> FocusedPane.FILES
                else -> state.focusedPane
            }
            state.copy(focusedPane = newPane)
        }
    }

    fun confirmFocusedItem() {
        val state = _state.value
        when (state.focusedPane) {
            FocusedPane.VOLUMES -> {
                val volume = state.volumes.getOrNull(state.volumeFocusIndex)
                when {
                    volume != null -> selectVolume(volume)
                    state.volumeFocusIndex == state.systemPickerRowIndex -> requestSystemPicker()
                }
            }
            FocusedPane.FILES -> {
                val action = state.focusedAction
                if (action != null) {
                    performAction(action)
                } else {
                    state.focusedEntry?.let { openEntry(it) }
                }
            }
        }
    }

    fun openEntry(entry: FileEntry) {
        when {
            entry.isParentLink -> goUp()
            entry.isDirectory -> navigate(entry.path)
            _state.value.mode != FileBrowserMode.FOLDER_SELECTION -> selectPath(entry.path)
        }
    }

    fun performAction(action: FileBrowserAction) {
        if (action !in _state.value.actions) return
        when (action) {
            FileBrowserAction.USE_FOLDER -> selectPath(_state.value.currentPath)
            FileBrowserAction.NEW_FOLDER -> showCreateFolderDialog()
        }
    }

    private fun selectPath(path: String) {
        viewModelScope.launch {
            _resultPath.emit(path)
        }
    }

    fun setMode(mode: FileBrowserMode) {
        _state.update { it.copy(mode = mode) }
    }

    private fun showCreateFolderDialog() {
        _state.update {
            it.copy(
                showCreateFolderDialog = true,
                newFolderName = "",
                createFolderErrorRes = null
            )
        }
    }

    fun dismissCreateFolderDialog() {
        _state.update {
            it.copy(
                showCreateFolderDialog = false,
                newFolderName = "",
                createFolderErrorRes = null
            )
        }
    }

    fun setNewFolderName(name: String) {
        _state.update { it.copy(newFolderName = name, createFolderErrorRes = null) }
    }

    fun confirmCreateFolder() {
        val state = _state.value
        val folderName = state.newFolderName.trim()

        if (folderName.isEmpty()) {
            _state.update {
                it.copy(createFolderErrorRes = R.string.ui_file_browser_new_folder_error_empty)
            }
            return
        }

        if (folderName.contains("/") || folderName.contains("\\")) {
            _state.update {
                it.copy(createFolderErrorRes = R.string.ui_file_browser_new_folder_error_invalid)
            }
            return
        }

        viewModelScope.launch {
            val newPath = "${state.currentPath.trimEnd('/')}/$folderName"
            val success = withContext(Dispatchers.IO) {
                if (fileAccessLayer.exists(newPath)) {
                    _state.update {
                        it.copy(
                            createFolderErrorRes =
                                R.string.ui_file_browser_new_folder_error_exists
                        )
                    }
                    return@withContext false
                }
                if (!fileAccessLayer.mkdirs(newPath)) {
                    _state.update {
                        it.copy(
                            createFolderErrorRes =
                                R.string.ui_file_browser_new_folder_error_failed
                        )
                    }
                    return@withContext false
                }
                true
            }

            if (success) {
                dismissCreateFolderDialog()
                navigate(state.currentPath, focusPath = newPath)
            }
        }
    }
}
