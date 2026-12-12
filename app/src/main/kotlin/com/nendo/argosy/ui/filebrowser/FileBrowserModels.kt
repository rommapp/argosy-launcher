package com.nendo.argosy.ui.filebrowser

import androidx.annotation.StringRes
import com.nendo.argosy.core.media.AudioFileTypes
import com.nendo.argosy.core.storage.StorageVolume

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long = 0L,
    val lastModified: Long = 0L,
    val isParentLink: Boolean = false
)

enum class FocusedPane {
    VOLUMES,
    FILES
}

enum class FileBrowserMode {
    FOLDER_SELECTION,
    FILE_SELECTION,
    FILE_OR_FOLDER_SELECTION
}

enum class FileBrowserAction {
    USE_FOLDER,
    NEW_FOLDER
}

enum class FileBrowserConfirm {
    OPEN,
    CHOOSE
}

data class FileFilter(
    val extensions: Set<String> = emptySet(),
    val mimeTypes: Set<String> = emptySet()
) {
    fun matches(fileName: String): Boolean {
        if (extensions.isEmpty()) return true
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return extensions.contains(ext)
    }

    companion object {
        val AUDIO = FileFilter(
            extensions = AudioFileTypes.EXTENSIONS
        )

        val CERTIFICATE = FileFilter(
            extensions = setOf("crt", "cer", "pem", "der")
        )

        val CLIENT_CERTIFICATE = FileFilter(
            extensions = setOf("p12", "pfx")
        )

        val IMAGE = FileFilter(
            extensions = setOf("png", "jpg", "jpeg", "webp")
        )

        val SHADER_IMPORT = FileFilter(
            extensions = setOf("glsl", "glslp", "slang", "slangp", "zip")
        )
    }
}

data class FileBrowserState(
    val volumes: List<StorageVolume> = emptyList(),
    val currentPath: String = "",
    val entries: List<FileEntry> = emptyList(),
    val focusedPane: FocusedPane = FocusedPane.FILES,
    val volumeFocusIndex: Int = 0,
    val fileFocusIndex: Int = 0,
    val mode: FileBrowserMode = FileBrowserMode.FOLDER_SELECTION,
    val fileFilter: FileFilter? = null,
    val isLoading: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val hasPermission: Boolean = true,
    val showCreateFolderDialog: Boolean = false,
    val newFolderName: String = "",
    @StringRes val createFolderErrorRes: Int? = null,
    val systemPickerOnly: Boolean = false,
    @StringRes val systemPickerNoticeRes: Int? = null
) {
    val systemPickerRowIndex: Int
        get() = volumes.size

    val systemPickerFocused: Boolean
        get() = focusedPane == FocusedPane.VOLUMES && volumeFocusIndex == systemPickerRowIndex

    val actions: List<FileBrowserAction>
        get() = when {
            currentPath.isEmpty() -> emptyList()
            mode == FileBrowserMode.FOLDER_SELECTION ->
                listOf(FileBrowserAction.USE_FOLDER, FileBrowserAction.NEW_FOLDER)
            mode == FileBrowserMode.FILE_OR_FOLDER_SELECTION -> listOf(FileBrowserAction.USE_FOLDER)
            else -> emptyList()
        }

    val firstEntryIndex: Int
        get() = if (entries.isEmpty()) 0 else actions.size

    val focusedAction: FileBrowserAction?
        get() = actions.getOrNull(fileFocusIndex)

    val focusedEntry: FileEntry?
        get() = entries.getOrNull(fileFocusIndex - actions.size)

    val isAtVolumeRoot: Boolean
        get() = volumes.any { samePath(it.path, currentPath) }

    /**
     * What A does on the focused row: opens a folder, volume or dialog, or chooses a path as the
     * answer. Null when A does nothing there.
     */
    val confirmAction: FileBrowserConfirm?
        get() = when (focusedPane) {
            FocusedPane.VOLUMES -> FileBrowserConfirm.OPEN
            FocusedPane.FILES -> when (focusedAction) {
                FileBrowserAction.USE_FOLDER -> FileBrowserConfirm.CHOOSE
                FileBrowserAction.NEW_FOLDER -> FileBrowserConfirm.OPEN
                null -> focusedEntry?.let { entry ->
                    when {
                        entry.isDirectory -> FileBrowserConfirm.OPEN
                        mode != FileBrowserMode.FOLDER_SELECTION -> FileBrowserConfirm.CHOOSE
                        else -> null
                    }
                }
            }
        }

    /**
     * This listing with the file cursor on the entry at [path], or on the first entry when [path]
     * is null or not listed here.
     */
    fun withFocusOn(path: String?): FileBrowserState {
        val index = path?.let { target ->
            entries.indexOfFirst { !it.isParentLink && samePath(it.path, target) }
        } ?: -1
        return copy(fileFocusIndex = if (index >= 0) actions.size + index else firstEntryIndex)
    }

    fun withFileFocusMoved(delta: Int): FileBrowserState {
        val rowCount = actions.size + entries.size
        if (rowCount == 0) return this
        return copy(fileFocusIndex = (fileFocusIndex + delta).mod(rowCount))
    }
}

data class BrowserLocation(val folder: String, val focusPath: String? = null)

internal fun browserStartCandidates(
    initialPath: String?,
    rememberedFolder: String?,
    volumeRoots: List<String>
): List<BrowserLocation> = buildList {
    initialPath?.takeIf { path -> volumeRoots.any { isWithin(path, it) } }?.let { path ->
        path.trimEnd('/').takeIf { it.isNotEmpty() }?.let { add(BrowserLocation(it)) }
        parentPathOf(path)?.let { add(BrowserLocation(it, path)) }
    }
    rememberedFolder?.takeIf { it.isNotEmpty() }?.let { add(BrowserLocation(it)) }
    volumeRoots.firstOrNull()?.let { add(BrowserLocation(it)) }
}

internal fun samePath(a: String, b: String): Boolean = a.trimEnd('/') == b.trimEnd('/')

private fun isWithin(path: String, root: String): Boolean {
    val folder = root.trimEnd('/')
    return samePath(path, folder) || path.startsWith("$folder/")
}

internal fun parentPathOf(path: String): String? {
    val trimmed = path.trimEnd('/')
    if (trimmed.isEmpty() || trimmed == "/") return null
    val idx = trimmed.lastIndexOf('/')
    if (idx <= 0) return null
    return trimmed.substring(0, idx)
}

