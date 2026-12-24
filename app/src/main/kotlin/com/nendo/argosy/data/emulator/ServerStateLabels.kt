package com.nendo.argosy.data.emulator

/**
 * The emulator label RomM keeps on a save state, which names the core for libretro players.
 */
object ServerStateLabels {

    /**
     * Whether a server state labelled [label] is one [coreId] under [emulatorId] can load. A label
     * that names no core matches every core of its kind of emulator.
     */
    fun matches(label: String?, emulatorId: String, coreId: String?): Boolean {
        val wanted = EmulatorRegistry.toServerEmulator(emulatorId, coreId)
        if (label.isNullOrBlank() || label.equals(wanted, ignoreCase = true)) return true
        if (isLibretroPlayer(emulatorId)) return isLibretroPlayer(label)
        return EmulatorRegistry.toServerEmulator(label, null) == wanted
    }

    private fun isLibretroPlayer(id: String): Boolean =
        id == EmulatorRegistry.BUILTIN_ID || id == EmulatorRegistry.LEGACY_BUILTIN_ID || RetroArchPathResolver.isRetroArch(id)
}
