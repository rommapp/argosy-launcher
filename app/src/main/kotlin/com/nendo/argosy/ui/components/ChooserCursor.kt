package com.nendo.argosy.ui.components

fun <T> initialChoiceIndex(
    items: List<T>,
    isCurrent: (T) -> Boolean,
    isChoosable: (T) -> Boolean = { true }
): Int {
    val current = items.indexOfFirst { isChoosable(it) && isCurrent(it) }
    if (current >= 0) return current
    return items.indexOfFirst(isChoosable).coerceAtLeast(0)
}
