package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ScummvmGame

/**
 * Which files in a ScummVM save folder belong to one game. Every ScummVM game writes to the same
 * folder, as `<target>.<slot>` for most engines and under names of their own for the rest.
 */
class ScummvmSaveNames(private val game: ScummvmGame) {

    private val numbered = Regex("${Regex.escape(game.target)}-(\\d{2,3}\\.\\w+|game\\.\\d{3})", RegexOption.IGNORE_CASE)

    private val fixed: List<Regex> =
        setOfNotNull(game.engine, game.target.substringBefore('-').lowercase()).mapNotNull { ENGINE_NAMES[it] }

    val target: String get() = game.target

    /**
     * The autosave name of a game on the common naming scheme.
     */
    val autosave: String get() = "$target.s00"

    fun owns(name: String): Boolean {
        if ('/' in name || '\\' in name) return false
        if (name.startsWith("${game.target}.", ignoreCase = true)) {
            val suffix = name.drop(game.target.length + 1).lowercase()
            return suffix.isNotEmpty() && suffix !in FRONTEND_SUFFIXES && !suffix.startsWith("state")
        }
        return numbered.matches(name) || fixed.any { it.matches(name) }
    }

    companion object {
        const val CORE_ID = "scummvm"

        private val FRONTEND_SUFFIXES = setOf("srm", "rtc", "png", "tmp", "bak", "scummvm")

        private val ENGINE_NAMES = mapOf(
            "buried" to "buried\\..+",
            "cruise" to "cruise\\.s\\d{2}",
            "draci" to "draci\\.s\\d{2}",
            "dreamweb" to "dreamweb\\.d\\d{2}",
            "grim" to "(grim\\d{2}\\.gsv|efmi\\d{3}\\.(gsv|ps2))",
            "lure" to "lure\\.\\d{3}",
            "monkey4" to "efmi\\d{3}\\.(gsv|ps2)",
            "mortevielle" to "(mortevielle\\.\\d{3}|sav0\\.mor)",
            "msn1" to "msn_save\\.\\d{3}",
            "msn2" to "ms2_save\\.\\d{3}",
            "pegasus" to "pegasus-.+\\.sav",
            "queen" to "queen\\.s\\d{2}",
            "sky" to "sky-vm\\.(\\d{3}|sav)",
            "sword1" to "sword1\\.\\d{3}",
            "tony" to "tony\\.\\d{3}",
            "waynesworld" to "ww\\d{2}\\.sav"
        ).mapValues { Regex(it.value, RegexOption.IGNORE_CASE) }
    }
}
