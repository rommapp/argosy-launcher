package com.nendo.argosy.ui.screens.apps

data class AppGroupOverrides(val gameApps: Set<String>, val nonGameApps: Set<String>)

data class AppsReorderMove(val toIndex: Int, val gameCount: Int)

internal fun isInGamesGroup(
    packageName: String,
    declaresGame: Boolean,
    gameApps: Set<String>,
    nonGameApps: Set<String>
): Boolean = packageName in gameApps || (declaresGame && packageName !in nonGameApps)

internal fun groupOverrides(apps: List<AppUi>, gameCount: Int): AppGroupOverrides {
    val games = apps.take(gameCount)
    val others = apps.drop(gameCount)
    return AppGroupOverrides(
        gameApps = games.filterNot { it.declaresGame }.map { it.packageName }.toSet(),
        nonGameApps = others.filter { it.declaresGame }.map { it.packageName }.toSet()
    )
}

private fun groupStart(index: Int, gameCount: Int): Int = if (index < gameCount) 0 else gameCount

private fun groupEnd(index: Int, gameCount: Int, total: Int): Int = if (index < gameCount) gameCount else total

internal fun appsGridStep(
    index: Int,
    direction: FocusDirection,
    gameCount: Int,
    total: Int,
    columns: Int
): Int? {
    if (index !in 0 until total || columns < 1) return null
    val start = groupStart(index, gameCount)
    val end = groupEnd(index, gameCount, total)
    val local = index - start
    val column = local % columns
    return when (direction) {
        FocusDirection.LEFT -> (index - 1).takeIf { column > 0 }
        FocusDirection.RIGHT -> (index + 1).takeIf { column < columns - 1 && index + 1 < end }
        FocusDirection.UP -> when {
            local >= columns -> index - columns
            start > 0 -> minOf(((gameCount - 1) / columns) * columns + column, gameCount - 1)
            else -> null
        }
        FocusDirection.DOWN -> when {
            index + columns < end -> index + columns
            local / columns < (end - start - 1) / columns -> end - 1
            end < total -> minOf(end + column, total - 1)
            else -> null
        }
    }
}

internal fun appsReorderStep(
    heldIndex: Int,
    direction: FocusDirection,
    gameCount: Int,
    total: Int,
    columns: Int
): AppsReorderMove? {
    if (heldIndex !in 0 until total || columns < 1) return null
    val inGames = heldIndex < gameCount
    val start = groupStart(heldIndex, gameCount)
    val end = groupEnd(heldIndex, gameCount, total)
    return when (direction) {
        FocusDirection.LEFT -> when {
            !inGames && heldIndex == gameCount -> AppsReorderMove(heldIndex, gameCount + 1)
            heldIndex > start -> AppsReorderMove(heldIndex - 1, gameCount)
            else -> null
        }
        FocusDirection.RIGHT -> when {
            inGames && heldIndex == gameCount - 1 -> AppsReorderMove(heldIndex, gameCount - 1)
            heldIndex + 1 < end -> AppsReorderMove(heldIndex + 1, gameCount)
            else -> null
        }
        FocusDirection.UP -> when {
            heldIndex - columns >= start -> AppsReorderMove(heldIndex - columns, gameCount)
            !inGames -> AppsReorderMove(gameCount, gameCount + 1)
            else -> null
        }
        FocusDirection.DOWN -> when {
            heldIndex + columns < end -> AppsReorderMove(heldIndex + columns, gameCount)
            inGames -> AppsReorderMove(gameCount - 1, gameCount - 1)
            else -> null
        }
    }
}

internal fun appsGridItemIndex(index: Int, gameCount: Int, showsGamesHeader: Boolean, showsAppsHeader: Boolean): Int =
    index + (if (showsGamesHeader) 1 else 0) + (if (index >= gameCount && showsAppsHeader) 1 else 0)
