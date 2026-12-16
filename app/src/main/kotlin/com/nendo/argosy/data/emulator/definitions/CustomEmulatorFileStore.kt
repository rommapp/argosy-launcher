package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.StoragePathUtils
import com.nendo.argosy.util.Logger
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DefinitionFolder {
    data object Missing : DefinitionFolder
    data object Unreadable : DefinitionFolder
    data class Files(val files: List<DefinitionFileContent>) : DefinitionFolder
}

/**
 * The `.json` and `.jsonc` files under `<extStorage>/Argosy/emulators`. Every write lands through a temporary
 * file that replaces the target only once it is complete.
 */
@Singleton
class CustomEmulatorFileStore internal constructor(
    private val fal: FileAccessLayer,
    private val rootPath: () -> String
) {
    @Inject
    constructor(fal: FileAccessLayer) : this(fal, { StoragePathUtils.primaryExternalRoot })

    val dirPath: String
        get() = "${rootPath()}/$RELATIVE_DIR"

    fun relativePathOf(fileName: String): String = "$RELATIVE_DIR/$fileName"

    fun readAll(): DefinitionFolder {
        val dir = dirPath
        if (!fal.exists(dir) || !fal.isDirectory(dir)) return DefinitionFolder.Missing
        val entries = runCatching { fal.listFiles(dir) }
            .onFailure { Logger.warn(TAG, "Failed listing custom emulator directory: $dir", it) }
            .getOrNull()
            ?: return DefinitionFolder.Unreadable
        val files = entries
            .filter { file -> file.isFile && DEFINITION_EXTENSIONS.any { file.extension.equals(it, ignoreCase = true) } }
            .sortedBy { it.name.lowercase() }
            .map { read(it.name, it.path) }
        return DefinitionFolder.Files(files)
    }

    private fun read(fileName: String, path: String): DefinitionFileContent {
        if (fal.length(path) > UserTierRules.MAX_FILE_BYTES) {
            return DefinitionFileContent(fileName, null, DefinitionErrorCode.FILE_TOO_LARGE)
        }
        val bytes = runCatching { fal.readBytes(path) }
            .onFailure { Logger.warn(TAG, "Failed reading custom emulator file $fileName", it) }
            .getOrNull()
            ?: return DefinitionFileContent(fileName, null, DefinitionErrorCode.UNREADABLE_FILE)
        if (bytes.size > UserTierRules.MAX_FILE_BYTES) {
            return DefinitionFileContent(fileName, null, DefinitionErrorCode.FILE_TOO_LARGE)
        }
        return DefinitionFileContent(fileName, bytes.decodeToString())
    }

    fun ensureDir(): Boolean = fal.exists(dirPath) || fal.mkdirs(dirPath)

    fun exists(fileName: String): Boolean = fal.exists(pathOf(fileName))

    fun readBytes(fileName: String): ByteArray? =
        runCatching { fal.readBytes(pathOf(fileName)) }
            .onFailure { Logger.warn(TAG, "Failed to read custom emulator definition $fileName", it) }
            .getOrNull()

    fun write(fileName: String, bytes: ByteArray): Boolean = replaceDefinitionFile(fal, pathOf(fileName), bytes)

    fun delete(fileName: String): Boolean = fal.delete(pathOf(fileName))

    private fun pathOf(fileName: String): String = "$dirPath/$fileName"

    companion object {
        private const val TAG = "CustomEmulatorFileStore"
        private val DEFINITION_EXTENSIONS = listOf("json", "jsonc")
        private const val RELATIVE_DIR = CustomEmulatorRepository.RELATIVE_DIR
    }
}

internal fun replaceDefinitionFile(fal: FileAccessLayer, path: String, bytes: ByteArray): Boolean {
    val tempPath = "$path.writing"
    if (!fal.writeBytes(tempPath, bytes) || fal.length(tempPath) != bytes.size.toLong()) {
        fal.delete(tempPath)
        return false
    }
    if (fal.move(tempPath, path)) return true
    Logger.warn("CustomEmulatorFileStore", "Failed to replace custom emulator definition $path")
    fal.delete(tempPath)
    return false
}
