package com.nendo.argosy.data.cache

private val SWEPT_ART_PREFIXES = listOf(
    "cover_", "bg_", "steam_bg_", "game_logo_", "ss_", USER_SCREENSHOT_FILE_PREFIX
)
private val KEPT_ART_PREFIXES = listOf(
    "cover_override_", "cover_manual_", "bg_override_", "bg_custom_", "logo_override_"
)

data class ArtCacheFile(val path: String, val name: String, val lastModified: Long, val length: Long)

data class ArtSweepPlan(
    val orphanFiles: List<String>,
    val missingCachedPaths: Set<String>,
    val missingOverridePaths: Set<String>
)

/**
 * Whether [name] is a file the image cache writes for a `game_art` or `game_screenshots` cached
 * path, RomM gallery screenshots included. Override files, box faces, badges and app icons never
 * qualify.
 */
fun isSweptArtFileName(name: String): Boolean =
    SWEPT_ART_PREFIXES.any { name.startsWith(it) } && KEPT_ART_PREFIXES.none { name.startsWith(it) }

/**
 * Set difference between the art files listed on disk and the stored art paths. A swept art file
 * no cached or override path references is an orphan, and so is an upright 3D box sibling whose
 * source file is missing or differs from its key; neither is collected when modified at or after
 * [recentCutoff]. A local path not among [listedFiles] is reported missing; callers confirm a
 * missing path against the storage volume before clearing it.
 */
fun planArtSweep(
    listedFiles: Collection<ArtCacheFile>,
    cachedPaths: Collection<String>,
    overridePaths: Collection<String>,
    recentCutoff: Long
): ArtSweepPlan {
    val byPath = listedFiles.associateBy { it.path }
    val referenced = HashSet<String>(cachedPaths.size + overridePaths.size).apply {
        addAll(cachedPaths)
        addAll(overridePaths)
    }
    val orphans = listedFiles
        .filter { it.lastModified < recentCutoff && isOrphan(it, referenced, byPath) }
        .map { it.path }
    val onDisk = byPath.keys
    val isMissing: (String) -> Boolean = { path -> path.startsWith("/") && path !in onDisk }
    return ArtSweepPlan(
        orphanFiles = orphans,
        missingCachedPaths = cachedPaths.filterTo(HashSet(), isMissing),
        missingOverridePaths = overridePaths.filterTo(HashSet(), isMissing)
    )
}

private fun isOrphan(file: ArtCacheFile, referenced: Set<String>, byPath: Map<String, ArtCacheFile>): Boolean {
    val sibling = parseUprightBox3dSibling(file.name)
        ?: return isSweptArtFileName(file.name) && file.path !in referenced
    val sourcePath = "${file.path.substringBeforeLast('/')}/${sibling.sourceName}"
    return sibling.isStaleFor(byPath[sourcePath])
}
