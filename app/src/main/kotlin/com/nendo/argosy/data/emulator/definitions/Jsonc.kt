package com.nendo.argosy.data.emulator.definitions

object Jsonc {

    private const val QUOTE = '\"'
    private const val ESCAPE = '\\'
    private const val SLASH = '/'
    private const val STAR = '*'
    private const val COMMA = ','
    private const val NEWLINE = '\n'
    private const val BLANK = ' '

    /**
     * [text] as plain JSON: every line or block comment outside a string literal and every
     * trailing comma before a closing brace or bracket becomes spaces, and line breaks stay, so a
     * parser error points at the same line and column of [text]. An unterminated block comment is
     * left in place for the parser to refuse.
     */
    fun toJson(text: String): String {
        val chars = text.toCharArray()
        val length = chars.size
        var pendingComma = -1
        var index = 0
        while (index < length) {
            val char = chars[index]
            when {
                char == QUOTE -> {
                    index = stringEnd(chars, index)
                    pendingComma = -1
                }
                char == SLASH && index + 1 < length && chars[index + 1] == SLASH -> {
                    while (index < length && chars[index] != NEWLINE) chars[index++] = BLANK
                }
                char == SLASH && index + 1 < length && chars[index + 1] == STAR -> {
                    val close = text.indexOf("*/", index + 2)
                    if (close < 0) return String(chars)
                    while (index < close + 2) {
                        if (chars[index] != NEWLINE) chars[index] = BLANK
                        index++
                    }
                }
                char == COMMA -> {
                    pendingComma = index
                    index++
                }
                char == '}' || char == ']' -> {
                    if (pendingComma >= 0) chars[pendingComma] = BLANK
                    pendingComma = -1
                    index++
                }
                else -> {
                    if (char > BLANK) pendingComma = -1
                    index++
                }
            }
        }
        return String(chars)
    }

    /**
     * The 1-based line and column of [offset] in [text], as `line:column`.
     */
    fun position(text: String, offset: Int): String {
        val bounded = offset.coerceIn(0, text.length)
        val before = text.substring(0, bounded)
        val line = before.count { it == NEWLINE } + 1
        val column = bounded - (before.lastIndexOf(NEWLINE) + 1) + 1
        return "$line:$column"
    }

    private fun stringEnd(chars: CharArray, start: Int): Int {
        var index = start + 1
        while (index < chars.size) {
            when (chars[index]) {
                ESCAPE -> index += 2
                QUOTE -> return index + 1
                else -> index++
            }
        }
        return chars.size
    }
}
