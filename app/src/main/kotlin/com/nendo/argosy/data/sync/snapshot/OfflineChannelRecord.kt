package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.sync.SaveVersionKeys

internal fun List<SnapshotChannelEntity>.ofMainFileOrOnlyFile(game: GameEntity): SnapshotChannelEntity? {
    val mainFile = SaveVersionKeys.ofMainFile(game)
    return firstOrNull { it.romFileId == mainFile }
        ?: singleOrNull().takeIf { mainFile == SaveVersionKeys.MAIN_FILE }
}
