package com.nendo.argosy.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.modifier.ModifierLocalModifierNode
import androidx.compose.ui.modifier.modifierLocalMapOf
import androidx.compose.ui.modifier.modifierLocalOf
import androidx.compose.ui.node.ModifierNodeElement

internal val ModifierLocalOnGlass = modifierLocalOf { false }

internal fun Modifier.marksGlass(onGlass: Boolean): Modifier = this then MarkGlassElement(onGlass)

internal fun Modifier.readsGlass(onRead: (Boolean) -> Unit): Modifier = this then ReadGlassElement(onRead)

private data class MarkGlassElement(val onGlass: Boolean) : ModifierNodeElement<MarkGlassNode>() {
    override fun create() = MarkGlassNode(onGlass)

    override fun update(node: MarkGlassNode) {
        node.onGlass = onGlass
        node.provide(ModifierLocalOnGlass, onGlass)
    }
}

private class MarkGlassNode(var onGlass: Boolean) : Modifier.Node(), ModifierLocalModifierNode {
    override val providedValues = modifierLocalMapOf(ModifierLocalOnGlass to onGlass)
}

private data class ReadGlassElement(val onRead: (Boolean) -> Unit) : ModifierNodeElement<ReadGlassNode>() {
    override fun create() = ReadGlassNode(onRead)

    override fun update(node: ReadGlassNode) {
        node.onRead = onRead
        node.report()
    }
}

private class ReadGlassNode(var onRead: (Boolean) -> Unit) : Modifier.Node(), ModifierLocalModifierNode {
    override fun onAttach() = report()

    fun report() {
        if (isAttached) onRead(ModifierLocalOnGlass.current)
    }
}
