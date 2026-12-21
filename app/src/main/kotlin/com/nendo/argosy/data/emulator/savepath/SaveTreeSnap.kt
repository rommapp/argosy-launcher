package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.emulator.BUILTIN_SAVES_TOKEN
import com.nendo.argosy.data.emulator.SavePathConfig

/**
 * Moves a picked folder onto the save base an emulator's packaged paths describe: `azaharrf`,
 * `azaharrf/sdmc/Nintendo 3DS/x` and `azaharrf/config` all give `azaharrf/sdmc/Nintendo 3DS`.
 */
object SaveTreeSnap {

    private const val FILES_DIR = "files"
    private const val ANCESTOR_LEVELS = 2
    private val STORAGE_TOKENS = listOf("{extStorage}", "{anyStorage}")

    /**
     * The folder chains below the emulator's own folder that [config]'s packaged paths describe,
     * deepest first. Flat save folders and paths still holding a placeholder give none.
     */
    fun chainsFor(config: SavePathConfig): List<List<String>> {
        val folderTree = config.usesFolderBasedSaves || config.usesGciFormat || config.usesGameIdSubfolder
        return config.defaultPaths
            .mapNotNull { chainOf(it) }
            .filter { it.isNotEmpty() && (folderTree || it.size >= 2) }
            .distinctBy { chain -> chain.map { it.lowercase() } }
            .sortedByDescending { it.size }
    }

    fun chainOf(pattern: String): List<String>? {
        val segments = pattern.split('/').filter { it.isNotEmpty() }
        val chain = when {
            BUILTIN_SAVES_TOKEN in segments -> segments.drop(segments.indexOf(BUILTIN_SAVES_TOKEN) + 1)
            FILES_DIR in segments -> segments.drop(segments.lastIndexOf(FILES_DIR) + 1)
            segments.firstOrNull() in STORAGE_TOKENS -> segments.drop(2)
            else -> return null
        }
        return chain.takeIf { links -> links.none { it.startsWith("{") } }
    }

    /**
     * The save base a user-set folder for [config]'s emulator stands for, however far into or
     * around the emulator's save tree it points. Every read of a stored override goes through it.
     */
    fun snapOverride(path: String, config: SavePathConfig, isDirectory: (String) -> Boolean): String =
        snap(path, chainsFor(config), isDirectory)

    fun snap(path: String, chains: List<List<String>>, isDirectory: (String) -> Boolean): String {
        val trimmed = path.trimEnd('/')
        for (chain in chains) {
            within(trimmed, chain)?.let { return it }
        }
        for (chain in chains) {
            below(trimmed, chain, isDirectory)?.let { return it }
        }
        for (chain in chains) {
            beside(trimmed, chain, isDirectory)?.let { return it }
        }
        return trimmed
    }

    /**
     * The folder above the chain when [path] already runs into it, for save bases the chain is
     * appended to: `x/Azahar/sdmc` and `x/Azahar/sdmc/Nintendo 3DS/title` give `x` for the chain
     * `Azahar/sdmc/Nintendo 3DS`.
     */
    fun baseAbove(path: String, chains: List<List<String>>): String {
        val segments = path.trimEnd('/').split('/')
        for (chain in chains) {
            for (index in 1 until segments.size) {
                val overlap = minOf(segments.size - index, chain.size)
                if ((0 until overlap).all { segments[index + it].equals(chain[it], ignoreCase = true) }) {
                    return segments.take(index).joinToString("/")
                }
            }
        }
        return path.trimEnd('/')
    }

    private fun within(path: String, chain: List<String>): String? {
        val segments = path.split('/')
        for (index in segments.indices.reversed()) {
            val link = chain.indexOfFirst { it.equals(segments[index], ignoreCase = true) }
            if (link < 0) continue
            val anchored = link == 0 || link == chain.lastIndex ||
                (index > 0 && segments[index - 1].equals(chain[link - 1], ignoreCase = true))
            if (!anchored) continue
            return (segments.take(index + 1) + chain.drop(link + 1)).joinToString("/")
        }
        return null
    }

    private fun below(path: String, chain: List<String>, isDirectory: (String) -> Boolean): String? {
        for (start in chain.indices) {
            val rest = chain.drop(start)
            listOf(path, "$path/$FILES_DIR")
                .firstOrNull { isDirectory("$it/${rest.first()}") }
                ?.let { return (listOf(it) + rest).joinToString("/") }
        }
        return null
    }

    private fun beside(path: String, chain: List<String>, isDirectory: (String) -> Boolean): String? {
        var parent = path.substringBeforeLast('/', "")
        repeat(ANCESTOR_LEVELS) {
            if (parent.isEmpty()) return null
            if (isDirectory("$parent/${chain.first()}")) return (listOf(parent) + chain).joinToString("/")
            parent = parent.substringBeforeLast('/', "")
        }
        return null
    }
}
