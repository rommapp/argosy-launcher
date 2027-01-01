package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.FileNames

private const val UNRANKED_SORT_ORDER = 999

internal fun RomMPlatform.toPlatformEntity(
    logoUrl: String?,
    existing: PlatformEntity?,
    defaultSyncEnabled: Boolean = true
): PlatformEntity {
    val kept = existing?.takeIf { it.id > 0 }
    val effectiveSlug = PlatformDefinitions.resolveImportSlug(slug, displayName ?: name, fsSlug)
    val isSubPlatform = !effectiveSlug.equals(slug, ignoreCase = true)
    val platformDef = PlatformDefinitions.getBySlug(effectiveSlug)
    val romRules = PlatformDefinitions.definitionFor(effectiveSlug)
    val derivedNames = PlatformDefinitions.importDisplayNames(slug, fsSlug, effectiveSlug)
    val customLabel = customName?.takeIf { it.isNotBlank() }
    val normalizedName = customLabel ?: if (isSubPlatform) {
        derivedNames?.first ?: platformDef?.name ?: name
    } else {
        displayName ?: derivedNames?.first ?: name
    }
    return PlatformEntity(
        id = id,
        slug = FileNames.sanitizeSlug(effectiveSlug),
        fsSlug = fsSlug?.let(FileNames::sanitizeSlug),
        name = normalizedName,
        shortName = derivedNames?.second ?: platformDef?.shortName ?: normalizedName,
        romExtensions = romRules?.extensions?.joinToString(",") ?: "",
        gameCount = romCount,
        isVisible = kept?.isVisible ?: true,
        logoPath = logoUrl ?: kept?.logoPath,
        sortOrder = kept?.sortOrder ?: romRules?.sortOrder ?: UNRANKED_SORT_ORDER,
        lastScanned = kept?.lastScanned,
        syncEnabled = kept?.syncEnabled ?: defaultSyncEnabled,
        customRomPath = kept?.customRomPath,
        combineContent = kept?.combineContent ?: false,
        decompressNsw = kept?.decompressNsw ?: true,
        skipFullSync = kept?.skipFullSync ?: false,
        downloadFormat = kept?.downloadFormat
    )
}
