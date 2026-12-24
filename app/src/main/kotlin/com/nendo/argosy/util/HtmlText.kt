package com.nendo.argosy.util

private val BREAK = Regex("(?i)<br\\s*/?>|</p>")
private val TAG = Regex("<[^>]*>")
private val BLANK_LINES = Regex("\n{3,}")

/**
 * [html] as plain text: break tags become line breaks, every other tag is dropped, and the few
 * entities a synopsis carries are decoded.
 */
fun plainText(html: String): String = html
    .replace(BREAK, "\n")
    .replace(TAG, "")
    .replace("&nbsp;", " ")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&amp;", "&")
    .replace(BLANK_LINES, "\n\n")
    .trim()
