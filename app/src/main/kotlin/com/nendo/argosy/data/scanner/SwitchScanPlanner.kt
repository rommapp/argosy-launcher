package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.emulator.SwitchPackage
import com.nendo.argosy.data.model.VariantCategory
import java.io.File

data class SwitchScanFile(val file: File, val folderPlatformSlug: String, val pkg: SwitchPackage?)

sealed interface SwitchScanEntry {
    val file: File

    data class Game(override val file: File, val platformSlug: String, val pkg: SwitchPackage?) : SwitchScanEntry

    /**
     * Update or add-on content of the game with [applicationId], or, when no id could be read, of
     * the game whose file sits in [ownerFolder].
     */
    data class AddOn(
        override val file: File,
        val applicationId: String?,
        val category: VariantCategory,
        val ownerFolder: File?
    ) : SwitchScanEntry

    data class Skip(override val file: File) : SwitchScanEntry
}

/**
 * Sorts the Switch-family files one local scan found into games, add-on content and native builds
 * that are not games of their own. A build is skipped when a dump of its application id is in
 * [libraryApplicationIds] or among [files]; the first build of an id with no dump stays a game.
 */
object SwitchScanPlanner {

    fun plan(files: List<SwitchScanFile>, libraryApplicationIds: Set<String>): List<SwitchScanEntry> {
        val dumpIds = files
            .filter { it.pkg?.kind == SwitchPackage.Kind.APPLICATION && !inAddOnFolder(it.file) }
            .mapNotNull { it.pkg?.applicationId }
            .toSet()
        val bases = dumpIds + libraryApplicationIds
        val keptBuilds = mutableSetOf<String>()
        return files.sortedBy { it.file.absolutePath }.map { scanned ->
            val file = scanned.file
            val pkg = scanned.pkg
            when {
                pkg == null && inAddOnFolder(file) ->
                    SwitchScanEntry.AddOn(file, null, folderCategory(file), file.parentFile?.parentFile)
                pkg == null -> SwitchScanEntry.Game(file, scanned.folderPlatformSlug, null)
                pkg.kind == SwitchPackage.Kind.BUILD ->
                    if (pkg.applicationId in bases || !keptBuilds.add(pkg.applicationId)) {
                        SwitchScanEntry.Skip(file)
                    } else {
                        SwitchScanEntry.Game(file, pkg.app.platformSlug, pkg)
                    }
                pkg.isAddOn -> SwitchScanEntry.AddOn(file, pkg.applicationId, pkg.category(), null)
                inAddOnFolder(file) && pkg.applicationId in bases ->
                    SwitchScanEntry.AddOn(file, pkg.applicationId, folderCategory(file), null)
                else -> SwitchScanEntry.Game(file, pkg.app.platformSlug, pkg)
            }
        }
    }

    fun inAddOnFolder(file: File): Boolean = file.parentFile?.name?.lowercase() in ZipExtractor.ADDON_FOLDERS

    private fun SwitchPackage.category(): VariantCategory =
        if (kind == SwitchPackage.Kind.UPDATE) VariantCategory.UPDATE else VariantCategory.DLC

    private fun folderCategory(file: File): VariantCategory =
        if (file.parentFile?.name?.lowercase() in DLC_FOLDERS) VariantCategory.DLC else VariantCategory.UPDATE

    private val DLC_FOLDERS = setOf("dlc", "dlcs")
}
