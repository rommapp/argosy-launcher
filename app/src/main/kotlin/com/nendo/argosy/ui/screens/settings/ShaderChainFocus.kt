package com.nendo.argosy.ui.screens.settings

/**
 * The actions of a shader tab's Options menu, in the order the menu lists them.
 */
enum class ShaderTabOption { MOVE_LEFT, MOVE_RIGHT, REMOVE }

/**
 * True while the Add Shader tab holds the tab focus. An empty chain has no other tab.
 */
val ShaderStackState.isAddTabFocused: Boolean get() = addTabFocused || entries.isEmpty()

/**
 * The tab that holds focus on the tab row. The Add Shader tab sits after the last shader.
 */
val ShaderStackState.tabFocusIndex: Int
    get() = if (isAddTabFocused) entries.size else selectedIndex.coerceIn(0, entries.lastIndex)

val ShaderStackState.isOptionsOpen: Boolean get() = optionsFocusIndex != null

/**
 * True while focus sits in the values of the selected shader. A shader with no values keeps
 * focus on its tab.
 */
val ShaderStackState.valuesFocused: Boolean
    get() = inValues && !isAddTabFocused && selectedShaderParams.isNotEmpty() && !showShaderPicker

/**
 * True while Back has something to close before the screen itself: the catalogue, the Options
 * menu or the values.
 */
val ShaderStackState.holdsBack: Boolean get() = showShaderPicker || isOptionsOpen || valuesFocused

/**
 * The tab [delta] steps from [current] on a row of [shaderCount] shaders and the Add Shader
 * tab, or null at either end. The row does not wrap.
 */
fun shaderTabStep(current: Int, delta: Int, shaderCount: Int): Int? =
    (current + delta).takeIf { it in 0..shaderCount && it != current }

/**
 * Whether [option] can run on the shader at [index] of a chain of [shaderCount].
 */
fun shaderTabOptionEnabled(option: ShaderTabOption, index: Int, shaderCount: Int): Boolean = when (option) {
    ShaderTabOption.MOVE_LEFT -> index in 1 until shaderCount
    ShaderTabOption.MOVE_RIGHT -> index in 0 until shaderCount - 1
    ShaderTabOption.REMOVE -> index in 0 until shaderCount
}

/**
 * The option focus lands on after [delta] steps from [current], skipping options that cannot
 * run. [current] itself when no other option can.
 */
fun shaderTabOptionStep(current: Int, delta: Int, index: Int, shaderCount: Int): Int {
    val options = ShaderTabOption.entries
    var next = current + delta
    while (next in options.indices) {
        if (shaderTabOptionEnabled(options[next], index, shaderCount)) return next
        next += delta
    }
    return current
}

/**
 * The option the menu opens on for the shader at [index]: the first that can run.
 */
fun shaderTabOptionOpeningFocus(index: Int, shaderCount: Int): Int =
    ShaderTabOption.entries.indexOfFirst { shaderTabOptionEnabled(it, index, shaderCount) }.coerceAtLeast(0)

fun <T> List<T>.swappedOrNull(from: Int, to: Int): List<T>? {
    if (from !in indices || to !in indices || from == to) return null
    return toMutableList().apply {
        val held = this[from]
        this[from] = this[to]
        this[to] = held
    }
}
