package com.swordfish.libretrodroid

/**
 * One console's player's time as a match begins: seconds since 1970 in UTC, and how many seconds
 * their local time is ahead of UTC.
 */
data class ConsoleClock(val seconds: Long, val utcOffset: Int)

/**
 * Two consoles joined by a link cable, each running its own game on its own copy of [corePath].
 * The player on this device plays [localConsole], 0 or 1. With [clocks], one for each console, a core
 * that can takes its game's time from there and not from the device.
 */
data class LinkedGames(val corePath: String, val gamePaths: List<String>, val localConsole: Int, val clocks: List<ConsoleClock>? = null)

/**
 * The linked game loaded in the player. Everything but [prepare] belongs on the player's GL thread.
 * A clock start is the moment a cartridge clock began, in seconds since 1970. [frameCount] starts
 * again at [importState], and [lastSaveChange] is the count at the last change to either save, or -1.
 * [interpretsSome] tells that a copy of the core found no memory for the code it generates, and
 * [changeOption] takes effect at the end of the next frame.
 */
object LinkedCoreNative {
    init {
        System.loadLibrary("libretrodroid")
    }

    fun prepare(games: LinkedGames) = prepare(
        games.corePath, games.gamePaths[0], games.gamePaths[1], games.localConsole,
        games.clocks?.flatMap { listOf(it.seconds, it.utcOffset.toLong()) }?.toLongArray()
    )

    private external fun prepare(corePath: String, firstGame: String, secondGame: String, localConsole: Int, clocks: LongArray?)
    external fun isConnected(): Boolean
    external fun hasStopped(): Boolean
    external fun interpretsSome(): Boolean
    external fun changeOption(key: String, value: String)
    external fun show(console: Int)
    external fun exportState(): ByteArray?
    external fun importState(state: ByteArray): Boolean
    external fun checksum(): Long
    external fun frameCount(): Long
    external fun lastSaveChange(): Long
    external fun saveMemory(console: Int): ByteArray?
    external fun setSaveMemory(console: Int, save: ByteArray): Boolean
    external fun hasClock(console: Int): Boolean
    external fun clockStart(console: Int): Long
    external fun setClockStart(console: Int, start: Long): Boolean
}
