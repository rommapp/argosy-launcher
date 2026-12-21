package com.nendo.argosy.ui.input

/**
 * One analog trigger read as launcher input. Crossing [PRESS_DEPTH] is a single press. Past
 * [HOLD_DEPTH] the trigger is held and repeats; falling back under [HOLD_DEPTH] ends the hold and
 * releases the key. A new press needs the trigger back under [PRESS_DEPTH] first.
 */
class TriggerPull {

    enum class Signal { DOWN, UP, HOLD_START, HOLD_END }

    private enum class Stage { IDLE, PRESSED, HELD, RELEASED }

    private var stage = Stage.IDLE

    val isIdle: Boolean get() = stage == Stage.IDLE

    fun update(depth: Float): List<Signal> = when (stage) {
        Stage.IDLE -> when {
            depth >= HOLD_DEPTH -> enter(Stage.HELD, Signal.DOWN, Signal.HOLD_START)
            depth >= PRESS_DEPTH -> enter(Stage.PRESSED, Signal.DOWN)
            else -> emptyList()
        }
        Stage.PRESSED -> when {
            depth >= HOLD_DEPTH -> enter(Stage.HELD, Signal.HOLD_START)
            depth < PRESS_DEPTH -> enter(Stage.IDLE, Signal.UP)
            else -> emptyList()
        }
        Stage.HELD -> when {
            depth < PRESS_DEPTH -> enter(Stage.IDLE, Signal.HOLD_END, Signal.UP)
            depth < HOLD_DEPTH -> enter(Stage.RELEASED, Signal.HOLD_END, Signal.UP)
            else -> emptyList()
        }
        Stage.RELEASED -> when {
            depth >= HOLD_DEPTH -> enter(Stage.HELD, Signal.DOWN, Signal.HOLD_START)
            depth < PRESS_DEPTH -> enter(Stage.IDLE)
            else -> emptyList()
        }
    }

    fun reset(): List<Signal> = when (stage) {
        Stage.HELD -> enter(Stage.IDLE, Signal.HOLD_END, Signal.UP)
        Stage.PRESSED -> enter(Stage.IDLE, Signal.UP)
        else -> enter(Stage.IDLE)
    }

    private fun enter(next: Stage, vararg signals: Signal): List<Signal> {
        stage = next
        return signals.toList()
    }

    companion object {
        const val PRESS_DEPTH = 0.25f
        const val HOLD_DEPTH = 0.5f
    }
}
