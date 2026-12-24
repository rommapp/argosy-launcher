package com.nendo.argosy.data.emulator

/**
 * The disc a file's name says it is, in the styles multi-disc sets use: `(Disc 1)`,
 * `(Disk 1 of 2)`, `[CD2]`, `(Disc B)`, `(Disc II)` and `Game_CD1_[SLUS-01041]`.
 */
object DiscNames {
    private const val WORD = "(?:disc|disk|disque|cd)"
    private val BRACKETED = Regex("[(\\[]$WORD[ _-]?(\\d+)(?:[ _]of[ _]\\d+)?[)\\]]", RegexOption.IGNORE_CASE)
    private val LETTERED = Regex("[(\\[]$WORD (A|B|C|D|I|II|III|IV)[)\\]]", RegexOption.IGNORE_CASE)
    private val LOOSE = Regex("(?<![A-Za-z0-9])$WORD[ _-]?(\\d{1,2})(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
    private val LETTERS = mapOf("A" to 1, "B" to 2, "C" to 3, "D" to 4, "I" to 1, "II" to 2, "III" to 3, "IV" to 4)

    fun numberOf(fileName: String): Int? =
        firstGroup(BRACKETED, fileName)?.toIntOrNull()
            ?: firstGroup(LETTERED, fileName)?.let { LETTERS[it.uppercase()] }
            ?: firstGroup(LOOSE, fileName)?.toIntOrNull()

    fun isSet(fileNames: Collection<String>): Boolean = fileNames.mapNotNull(::numberOf).distinct().size >= 2

    /**
     * The text before the disc number in [fileName], or null when it names no disc.
     */
    fun titleBeforeNumber(fileName: String): String? =
        listOf(BRACKETED, LETTERED, LOOSE).firstNotNullOfOrNull { it.find(fileName) }
            ?.let { fileName.substring(0, it.range.first).trim() }

    private fun firstGroup(pattern: Regex, text: String): String? = pattern.find(text)?.groupValues?.get(1)
}
