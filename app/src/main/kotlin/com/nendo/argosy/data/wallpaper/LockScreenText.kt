package com.nendo.argosy.data.wallpaper

private const val ELLIPSIS = "…"
private val TITLE_SEPARATORS = listOf(" - ", ": ")

internal data class SplitTitle(val series: String?, val name: String)

internal object LockScreenText {

    fun splitTitle(title: String): SplitTitle {
        val (index, separator) = TITLE_SEPARATORS
            .map { title.lastIndexOf(it) to it }
            .maxBy { (index, _) -> index }
        if (index <= 0) return SplitTitle(series = null, name = title)
        val name = title.substring(index + separator.length).trim()
        val series = title.substring(0, index).trim()
        return if (name.isEmpty() || series.isEmpty()) SplitTitle(series = null, name = title) else SplitTitle(series, name)
    }

    fun wrap(text: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        val lines = mutableListOf<String>()
        for (word in text.split(' ').filter { it.isNotEmpty() }) {
            val joined = lines.lastOrNull()?.let { "$it $word" }
            if (joined != null && measure(joined) <= maxWidth) lines[lines.lastIndex] = joined else lines += word
        }
        return lines
    }

    fun clip(text: String, maxWidth: Float, measure: (String) -> Float): String {
        if (measure(text) <= maxWidth) return text
        var words = text.split(' ').filter { it.isNotEmpty() }
        while (words.size > 1) {
            words = words.dropLast(1)
            val shorter = words.joinToString(" ") + ELLIPSIS
            if (measure(shorter) <= maxWidth) return shorter
        }
        val word = words.firstOrNull() ?: return ""
        return (word.length downTo 1).map { word.take(it) + ELLIPSIS }.firstOrNull { measure(it) <= maxWidth } ?: ELLIPSIS
    }
}
