package com.nendo.argosy.data.local.entity

import java.io.File

data class RomPathOwnerRow(val gameId: Long, val path: String)

/**
 * The games other than [gameId] with a file called [baseName], extension and folder ignored.
 */
fun List<RomPathOwnerRow>.othersNamed(gameId: Long, baseName: String): Set<Long> =
    filter { it.gameId != gameId && File(it.path).nameWithoutExtension.equals(baseName, ignoreCase = true) }
        .map { it.gameId }
        .toSet()
