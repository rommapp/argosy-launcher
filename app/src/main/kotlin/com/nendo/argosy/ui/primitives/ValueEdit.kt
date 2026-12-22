package com.nendo.argosy.ui.primitives

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult

/**
 * What Confirm does on a row whose control holds a value. [Adjust] enters edit mode, in which
 * Left and Right change the value. [Picker] leaves Confirm to the host, which opens the row's
 * list.
 */
enum class ValueRowKind { Adjust, Picker }

/**
 * Where a Left or Right press on the focused row goes. [Adjust] sends it to the value; [Navigate]
 * treats the row as one with no horizontal control; [Pass] leaves the host's own handling as it
 * is, for a row with no value control.
 */
enum class ValueRowHorizontal { Adjust, Navigate, Pass }

/**
 * Edit mode of the focused value row on one screen. A value control drawn as focused claims the
 * row through [ValueRowClaim]; a host that classifies its rows itself passes the kind to
 * [confirm] and [horizontal] instead. Confirm on an [ValueRowKind.Adjust] row enters edit mode;
 * Confirm, Back, Up and Down leave it, keeping the value. A new claim ends edit mode, so moving
 * focus by any route ends it too. Only [editing] is read in composition.
 *
 * A [direct] state has no edit mode: a focused [ValueRowKind.Adjust] row always draws as edited,
 * Confirm and Back stay with the host, and Left and Right always reach the host's own handling.
 * The quick panel is the one direct host.
 */
@Stable
class ValueEditState(private val direct: Boolean = false) {
    private val claims = ArrayList<Pair<Any, ValueRowKind>>()

    var editing: Boolean by mutableStateOf(false)
        private set

    val focusedKind: ValueRowKind?
        get() = claims.lastOrNull()?.second

    fun claim(owner: Any, kind: ValueRowKind) {
        val top = claims.lastOrNull()?.first
        claims.removeAll { it.first === owner }
        claims.add(owner to kind)
        if (direct) {
            editing = kind == ValueRowKind.Adjust
        } else if (top !== owner) {
            editing = false
        }
    }

    fun release(owner: Any) {
        val wasTop = claims.lastOrNull()?.first === owner
        claims.removeAll { it.first === owner }
        if (!wasTop) return
        editing = direct && focusedKind == ValueRowKind.Adjust
    }

    /**
     * Enters edit mode on an [ValueRowKind.Adjust] row, or leaves it while editing. False when
     * the press is the host's to handle.
     */
    fun confirm(kind: ValueRowKind? = focusedKind): Boolean = when {
        direct -> false
        editing -> {
            editing = false
            true
        }
        kind == ValueRowKind.Adjust -> {
            editing = true
            true
        }
        else -> false
    }

    fun back(): Boolean {
        if (direct || !editing) return false
        editing = false
        return true
    }

    fun leave() {
        if (!direct) editing = false
    }

    fun horizontal(kind: ValueRowKind? = focusedKind): ValueRowHorizontal = when {
        direct -> ValueRowHorizontal.Pass
        editing -> ValueRowHorizontal.Adjust
        kind != null -> ValueRowHorizontal.Navigate
        else -> ValueRowHorizontal.Pass
    }
}

fun EnumForm.valueRowKind(): ValueRowKind =
    if (this == EnumForm.List) ValueRowKind.Picker else ValueRowKind.Adjust

fun valueEditResult(entered: Boolean): InputResult =
    InputResult.handled(if (entered) SoundType.SELECT else SoundType.BACK)

fun valueEditAdjustResult(result: InputResult): InputResult =
    if (result.handled) result else InputResult.handled(SoundType.BOUNDARY)

val LocalValueEdit = staticCompositionLocalOf<ValueEditState?> { null }

/**
 * Claims the focused row for a value control of [kind] while [focused], and returns whether that
 * row is in edit mode. Outside a host that provides [LocalValueEdit] it claims nothing.
 */
@Composable
fun ValueRowClaim(focused: Boolean, kind: ValueRowKind): Boolean {
    val edit = LocalValueEdit.current ?: return false
    val owner = remember { Any() }
    DisposableEffect(edit, focused, kind) {
        if (focused) edit.claim(owner, kind)
        onDispose { edit.release(owner) }
    }
    return focused && kind == ValueRowKind.Adjust && edit.editing
}

/**
 * Whether a row drawn as [focused] is the one in edit mode on this screen.
 */
@Composable
fun rowEditing(focused: Boolean): Boolean = focused && LocalValueEdit.current?.editing == true
