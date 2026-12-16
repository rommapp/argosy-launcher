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
        val out = StringBuilder(text.length)
        var pendingComma = -1
        var index = 0
        while (index < text.length) {
            val char = text[index]
            val next = text.getOrNull(index + 1)
            when {
                char == QUOTE -> {
                    val end = stringEnd(text, index)
                    out.append(text, index, end)
                    pendingComma = -1
                    index = end
                }
                char == SLASH && next == SLASH -> {
                    val end = text.indexOf(NEWLINE, index).let { if (it < 0) text.length else it }
                    blankOut(out, text, index, end)
                    index = end
                }
                char == SLASH && next == STAR -> {
                    val close = text.indexOf("*/", index + 2)
                    if (close < 0) {
                        out.append(text, index, text.length)
                        index = text.length
                    } else {
                        blankOut(out, text, index, close + 2)
                        index = close + 2
                    }
                }
                char.isWhitespace() -> {
                    out.append(char)
                    index++
                }
                else -> {
                    if ((char == '}' || char == ']') && pendingComma >= 0) out.setCharAt(pendingComma, BLANK)
                    pendingComma = if (char == COMMA) out.length else -1
                    out.append(char)
                    index++
                }
            }
        }
        return out.toString()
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

    private fun stringEnd(text: String, start: Int): Int {
        var index = start + 1
        while (index < text.length) {
            when (text[index]) {
                ESCAPE -> index += 2
                QUOTE -> return index + 1
                else -> index++
            }
        }
        return text.length
    }

    private fun blankOut(out: StringBuilder, text: String, start: Int, end: Int) {
        for (i in start until end) out.append(if (text[i] == NEWLINE) NEWLINE else BLANK)
    }
}
