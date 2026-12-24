package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile

internal fun List<SnapshotChannelEntity>.ofVersion(file: VersionFile): SnapshotChannelEntity? {
    if (!file.isMain) return firstOrNull { it.romFileId == file.version.romFileId }
    val mainFile = SaveVersionKeys.ofMainFile(file.game)
    return firstOrNull { it.romFileId == mainFile }
        ?: singleOrNull().takeIf { mainFile == SaveVersionKeys.MAIN_FILE }
}
