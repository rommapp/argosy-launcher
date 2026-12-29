package com.nendo.argosy.hardware.vpad

/**
 * The gamepads the daemon can't put on a Pn, by node, with the descriptor Android gives them: those
 * that only number their buttons, and those that share their node with a keyboard.
 */
class UntakenNodes {
    private val descriptors = mutableMapOf<String, String>()

    /**
     * Whether [node] is such a pad. Any other node with one of these verdicts is no controller.
     */
    fun covers(node: NodeFacts, verdict: NodeVerdict): Boolean =
        verdict in VERDICTS && node.keys.any { it in PAD_BUTTONS }

    fun add(path: String, descriptor: String) {
        descriptors[path] = descriptor
    }

    fun retain(present: Set<String>) {
        descriptors.keys.retainAll(present)
    }

    /**
     * The descriptors to leave to the app. One that Android also gives a node in [listed] the daemon
     * takes, may still take or hasn't looked at is left out, as both are one controller.
     */
    fun descriptors(listed: Collection<EventHubDevice>, skipped: Map<String, NodeVerdict>): List<String> =
        descriptors.values.distinct().filter { descriptor ->
            listed.none { it.descriptor == descriptor && skipped[it.path] !in VERDICTS }
        }.sorted()

    private companion object {
        val VERDICTS = setOf(NodeVerdict.NOT_GAMEPAD, NodeVerdict.HAS_LETTER_KEYS)
        val PAD_BUTTONS = 0x120..0x13f
    }
}
