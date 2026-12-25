package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotState

/**
 * The states a snapshot holds for one core. A bank goes by the name RomM's web player gives the
 * core, and an older one by Argosy's own core id.
 */
object StateBanks {
    private val WEB_PLAYER_NAMES = mapOf("mednafen_vb" to "beetle_vb")

    fun serverCoreOf(core: String): String =
        WEB_PLAYER_NAMES[core] ?: EmulatorRegistry.toServerEmulator(EmulatorRegistry.BUILTIN_ID, core)

    fun hasOwnServerName(core: String): Boolean = serverCoreOf(core) != core

    /**
     * What [snapshot] holds for [core] by slot, under either name. A slot both names have gives the
     * state uploaded last.
     */
    fun statesOf(snapshot: RomMSnapshot, core: String): Map<String, RomMSnapshotState> {
        val shared = snapshot.states[serverCoreOf(core)].orEmpty()
        val underOwnId = snapshot.states[core].orEmpty()
        return (shared.keys + underOwnId.keys).associateWith { slot ->
            listOfNotNull(shared[slot], underOwnId[slot]).maxBy { it.id }
        }
    }

    /**
     * Every state [snapshot] holds by core and slot, with a core that goes by two names listed once.
     */
    fun allOf(snapshot: RomMSnapshot): Map<String, Map<String, RomMSnapshotState>> {
        val (repeated, shown) = snapshot.states.keys.partition { hasOwnServerName(it) && serverCoreOf(it) in snapshot.states }
        val ownIdOf = repeated.associateBy(::serverCoreOf)
        return shown.associateWith { core -> statesOf(snapshot, ownIdOf[core] ?: core) }
    }

    /**
     * The state hashes a push of [states] names, by core and slot. A bank [parent] has under
     * Argosy's own core id gets the same states as the one under the server's name.
     */
    fun manifestOf(states: List<StatePart>, parent: RomMSnapshot?): Map<String, Map<String, String>> = buildMap {
        states.groupBy { it.core }.forEach { (core, parts) ->
            val slots = parts.associate { it.slot to it.hash }
            put(serverCoreOf(core), slots)
            if (!parent?.states?.get(core).isNullOrEmpty()) put(core, slots)
        }
    }
}
