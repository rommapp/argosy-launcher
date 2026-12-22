package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.config.TextLine
import com.nendo.argosy.data.emulator.config.TextLines

internal object RetroArchCfg {
    private val ENTRY = Regex("^\\s*([^#;=\\s][^=]*?)\\s*=\\s*(.*?)\\s*$")

    fun parse(text: String): Map<String, String> {
        val values = linkedMapOf<String, String>()
        TextLines.split(text).forEach { line -> entryOf(line.content)?.let { (key, value) -> values[key] = value } }
        return values
    }

    fun normalize(value: String): String = value.trim().removeSurrounding("\"")

    fun set(text: String, values: Map<String, String?>): String {
        if (values.isEmpty()) return text
        val lines = TextLines.split(text)
        val eol = TextLines.eolOf(lines)
        val written = mutableSetOf<String>()
        val kept = lines.mapNotNull { line ->
            val key = entryOf(line.content)?.first ?: return@mapNotNull line
            if (key !in values) return@mapNotNull line
            val value = values[key] ?: return@mapNotNull null
            written += key
            TextLine(line(key, value), line.eol)
        }
        val added = values.mapNotNull { (key, value) -> value?.takeIf { key !in written }?.let { line(key, it) } }
        return TextLines.join(if (added.isEmpty()) kept else TextLines.append(kept, added, eol))
    }

    fun render(values: Map<String, String>): String = values.entries.joinToString("") { (key, value) -> line(key, value) + "\n" }

    private fun line(key: String, value: String): String = "$key = \"$value\""

    private fun entryOf(content: String): Pair<String, String>? {
        val match = ENTRY.matchEntire(content) ?: return null
        return match.groupValues[1] to normalize(match.groupValues[2])
    }
}
