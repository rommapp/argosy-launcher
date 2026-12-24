package com.nendo.argosy.ui.common

import com.nendo.argosy.data.emulator.mainFileName
import com.nendo.argosy.data.sync.NamedVersion
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.VersionNames
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VersionNamesFromFiles @Inject constructor(
    private val versionFiles: VersionFileResolver
) : VersionNames {

    override suspend fun of(gameId: Long): List<NamedVersion> {
        val files = versionFiles.downloadedVersions(gameId)
        val fileNames = files.map(::fileNameOf)
        return files.zip(versionNamesOf(fileNames)) { file, name -> file to name }.mapIndexed { index, (file, name) ->
            NamedVersion(file.version, file.variantFileId, name, fileNames[index])
        }
    }

    override suspend fun nameOf(version: SaveVersion): String? {
        if (!versionFiles.hasOtherVersions(version.gameId)) return null
        val versions = of(version.gameId).takeIf { it.size > 1 } ?: return null
        return versions.firstOrNull { versionFiles.areSame(it.version, version) }?.name
    }

    override suspend fun nameOfSession(gameId: Long, variantFileId: Long?): String? {
        if (!versionFiles.hasOtherVersions(gameId)) return null
        return of(gameId).takeIf { it.size > 1 }?.firstOrNull { it.variantFileId == variantFileId }?.name
    }

    private fun fileNameOf(file: VersionFile): String {
        val onDevice = file.romPath?.let { File(it).name }
        val recorded = if (file.version.romFileId == SaveVersionKeys.MAIN_FILE) null else file.game.mainFileName
        return recorded ?: onDevice ?: file.game.rommFileName ?: file.game.title
    }
}

/**
 * A name for each file of one game: its tags, such as "USA" or "USA, Rev 1", or its title when it
 * has none. Names that would be the same twice are made longer until they differ.
 */
fun versionNamesOf(fileNames: List<String>): List<String> {
    val parts = fileNames.map(::parseRomFileName)
    val short = parts.map { it.tags.joinToString().ifEmpty { it.title } }
    val long = parts.map { part -> (listOf(part.title) + part.tags).joinToString() }
    return fileNames.indices.map { index ->
        when {
            short.count { it.equals(short[index], ignoreCase = true) } == 1 -> short[index]
            long.count { it.equals(long[index], ignoreCase = true) } == 1 -> long[index]
            else -> fileNames[index]
        }
    }
}
