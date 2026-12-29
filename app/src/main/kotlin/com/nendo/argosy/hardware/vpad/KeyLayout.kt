package com.nendo.argosy.hardware.vpad

/**
 * How one evdev absolute axis reaches Android, per a `.kl` axis line: [NORMAL] and [INVERT] name
 * one Android axis; [SPLIT] sends values below [AxisMapping.splitValue] to [AxisMapping.axis] and
 * values above it to [AxisMapping.highAxis].
 */
enum class AxisMode { NORMAL, INVERT, SPLIT }

data class AxisMapping(
    val axis: String,
    val mode: AxisMode = AxisMode.NORMAL,
    val splitValue: Int = 0,
    val highAxis: String? = null
)

/**
 * An Android key layout: evdev key scan codes to keycode labels and evdev absolute axes to axis
 * labels, as frameworks/native `KeyLayoutMap` reads them. Labels carry no `KEYCODE_` or `AXIS_`
 * prefix, matching the file.
 */
class KeyLayout(
    private val keys: Map<Int, String>,
    private val axes: Map<Int, AxisMapping>
) {
    fun keyLabel(scanCode: Int): String? = keys[scanCode]

    fun axisMapping(absCode: Int): AxisMapping? = axes[absCode]

    fun scanCodeFor(label: String): Int? = keys.entries.filter { it.value == label }.minOfOrNull { it.key }

    fun absCodeFor(axisLabel: String): Int? =
        axes.entries.filter { it.value.mode == AxisMode.NORMAL && it.value.axis == axisLabel }.minOfOrNull { it.key }

    /**
     * This layout with the keys in [labels] renamed, or removed where the label is null.
     */
    fun withKeyLabels(labels: Map<Int, String?>): KeyLayout {
        val named = labels.mapNotNull { (scanCode, label) -> label?.let { scanCode to it } }
        return KeyLayout(keys - labels.keys + named, axes)
    }

    val mappedAxisLabels: Set<String>
        get() = axes.values.flatMap { listOfNotNull(it.axis, it.highAxis) }.toSet()

    companion object {
        private val WHITESPACE = Regex("\\s+")

        fun parse(text: String): KeyLayout {
            val keys = mutableMapOf<Int, String>()
            val axes = mutableMapOf<Int, AxisMapping>()
            text.lineSequence()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .map { it.split(WHITESPACE) }
                .forEach { tokens ->
                    when (tokens[0]) {
                        "key" -> parseKey(tokens)?.let { (code, label) -> keys[code] = label }
                        "axis" -> parseAxis(tokens)?.let { (code, mapping) -> axes[code] = mapping }
                    }
                }
            return KeyLayout(keys, axes)
        }

        private fun parseKey(tokens: List<String>): Pair<Int, String>? {
            if (tokens.size < 3 || tokens[1] == "usage") return null
            val code = parseCode(tokens[1]) ?: return null
            return code to tokens[2]
        }

        private fun parseAxis(tokens: List<String>): Pair<Int, AxisMapping>? {
            if (tokens.size < 3) return null
            val code = parseCode(tokens[1]) ?: return null
            return when (tokens[2]) {
                "invert" -> tokens.getOrNull(3)?.let { code to AxisMapping(it, AxisMode.INVERT) }
                "split" -> {
                    val split = tokens.getOrNull(3)?.let(::parseCode) ?: return null
                    val low = tokens.getOrNull(4) ?: return null
                    val high = tokens.getOrNull(5) ?: return null
                    code to AxisMapping(low, AxisMode.SPLIT, split, high)
                }
                else -> code to AxisMapping(tokens[2])
            }
        }

        private fun parseCode(token: String): Int? =
            if (token.startsWith("0x") || token.startsWith("0X")) token.substring(2).toIntOrNull(16) else token.toIntOrNull()
    }
}
