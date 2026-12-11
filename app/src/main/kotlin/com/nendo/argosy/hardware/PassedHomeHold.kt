package com.nendo.argosy.hardware

/**
 * Times a Home hold on a press Argosy lets the system have. The hold's action runs [settleMs] after
 * the release, so the system's own Home, which still arrives on that release, lands first.
 */
class PassedHomeHold(
    private val holdMs: Long,
    private val settleMs: Long,
    private val schedule: (Runnable, Long) -> Unit,
    private val cancel: (Runnable) -> Unit
) {
    private var action: (() -> Unit)? = null
    private var held = false
    private var settled: Runnable? = null
    private val holdTimer = Runnable { held = true }

    fun onDown(action: (() -> Unit)?) {
        cancel(holdTimer)
        held = false
        this.action = action
        if (action != null) schedule(holdTimer, holdMs)
    }

    fun onUp() {
        cancel(holdTimer)
        val run = action?.takeIf { held }
        action = null
        held = false
        if (run != null) {
            val task = Runnable {
                settled = null
                run()
            }
            settled = task
            schedule(task, settleMs)
        }
    }

    fun reset() {
        cancel(holdTimer)
        settled?.let(cancel)
        settled = null
        action = null
        held = false
    }
}
