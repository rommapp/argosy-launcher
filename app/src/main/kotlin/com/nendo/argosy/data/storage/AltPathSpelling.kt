package com.nendo.argosy.data.storage

import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicLong

/**
 * The spellings of the alternate route [altPath]. Android caches a file's contents, size and
 * existence for each spelling of its path, and a spelling already used can answer with what the
 * file was before its own app changed it. [fresh] gives one not used before.
 */
class AltPathSpelling(private val altPath: String) {

    private val first = altPath.indexOfFirst { it.code > LAST_ASCII }
    private val prefix = if (first < 0) altPath else altPath.substring(0, first)
    private val suffix = if (first < 0) "" else altPath.substring(altPath.indexOfLast { it.code > LAST_ASCII } + 1)
    private val digits = if (first < 0) emptyList() else List(RADIX) { altPath[first] + it }
    private val pattern = if (first < 0) {
        Regex(Regex.escape(altPath))
    } else {
        Regex(Regex.escape(prefix) + digits.joinToString("", "[", "]+") + Regex.escape(suffix))
    }
    private val counter = AtomicLong(SecureRandom().nextLong() ushr SEED_SHIFT)

    fun fresh(): String {
        if (digits.isEmpty()) return altPath
        val number = counter.getAndIncrement().toString(RADIX).padStart(LENGTH, '0')
        return prefix + number.map { digits[it.digitToInt()] }.joinToString("") + suffix
    }

    fun isIn(path: String): Boolean = pattern.containsMatchIn(path)

    fun replaceIn(path: String, plain: String): String =
        pattern.replace(path, Regex.escapeReplacement(plain))

    private companion object {
        const val LAST_ASCII = 0x7F
        const val RADIX = 3
        const val LENGTH = 26
        const val SEED_SHIFT = 24
    }
}
