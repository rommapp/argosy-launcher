package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.netplay.LibretroNetplayOps
import com.nendo.argosy.data.netplay.LockstepGame
import com.nendo.argosy.data.netplay.RealLibretroNetplayOps
import com.nendo.argosy.data.netplay.SaveMoment
import com.nendo.argosy.util.Logger
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LinkedCoreNative
import java.nio.ByteBuffer
import java.util.zip.CRC32

/**
 * This player's own save as a match begins: the bytes, and when its cartridge clock began, in
 * seconds since 1970, if the game has one.
 */
class OwnSave(val bytes: ByteArray?, val clockStart: Long?)

/**
 * The two linked consoles in [view] as a match drives them. The host plays console 0.
 */
class LinkedGame(
    private val view: GLRetroView,
    private val localConsole: Int,
    private val own: OwnSave,
    private val core: LinkCore,
    private val ops: LibretroNetplayOps = RealLibretroNetplayOps,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 }
) : LockstepGame {

    override val framesPerSecond = core.framesPerSecond
    override val numbersPerInput = 1
    override val hasFailed: Boolean get() = linked { hasStopped() }

    override fun offer(): ByteArray {
        val bytes = own.bytes ?: ByteArray(0)
        return ByteBuffer.allocate(1 + Long.SIZE_BYTES + bytes.size).put(modeOf(linked { interpretsSome() }))
            .putLong(own.clockStart?.let { now() - it } ?: NO_CLOCK).put(bytes).array()
    }

    override fun makeStart(offer: ByteArray): ByteArray? {
        if (offer.size < 1 + Long.SIZE_BYTES) return null
        val data = ByteBuffer.wrap(offer)
        val doesGuestInterpret = data.get() == INTERPRETING
        val elapsed = data.long
        val guest = OwnSave(ByteArray(data.remaining()).also(data::get).takeIf { it.isNotEmpty() }, (now() - elapsed).takeIf { elapsed != NO_CLOCK })
        return linked {
            val isInterpreted = doesGuestInterpret || interpretsSome()
            if (isInterpreted && !interpretAll()) return@linked null
            if (!place(localConsole, own) || !place(1 - localConsole, guest)) return@linked null
            runFirstFrame()
            exportState()?.takeIf { importState(it) }?.let { byteArrayOf(modeOf(isInterpreted)) + it }
        }
    }

    override fun loadStart(start: ByteArray): Boolean = linked {
        val isInterpreted = start.firstOrNull() == INTERPRETING
        if (isInterpreted && !interpretAll() || !isInterpreted && interpretsSome()) return@linked false
        own.clockStart?.let { setClockStart(localConsole, it) }
        runFirstFrame()
        importState(start.copyOfRange(1, start.size))
    }

    private fun modeOf(isInterpreted: Boolean): Byte = if (isInterpreted) INTERPRETING else GENERATING

    private fun LinkedCoreNative.interpretAll(): Boolean {
        val (option, value) = core.interpreting ?: return false
        Logger.warn(TAG, "a device has no memory for generated code, both interpret the game")
        changeOption(option, value)
        return true
    }

    private fun LinkedCoreNative.place(console: Int, save: OwnSave): Boolean {
        save.clockStart?.let { setClockStart(console, it) }
        return save.bytes?.let { setSaveMemory(console, it) } ?: true
    }

    private fun runFirstFrame() = step(Array(CONSOLES) { IntArray(numbersPerInput) })

    override fun readInput(into: IntArray) {
        into[0] = ops.getInputPortBitmask(0)
    }

    override fun step(inputs: Array<IntArray>) {
        inputs.forEachIndexed { console, input -> ops.setInputPortState(console, input[0]) }
        ops.stepForNetplay(view)
    }

    override fun redraw() = ops.renderFrameOnly()

    override fun checksum(): Long = linked { checksum() }

    override val isSaving: Boolean
        get() = linked { lastSaveChange() > 0 && frameCount() - lastSaveChange() < QUIET_FRAMES }

    override fun savedMoment(): SaveMoment? = linked {
        val changedAt = lastSaveChange()
        if (changedAt <= 0 || frameCount() - changedAt != QUIET_FRAMES) return@linked null
        val saves = List(CONSOLES) { saveMemory(it) ?: ByteArray(0) }
        val both = CRC32().apply { saves.forEach(::update) }.value
        SaveMoment(frameCount(), both, saves[localConsole])
    }

    /**
     * When this player's cartridge clock began, with any change the game made to it.
     */
    fun ownClockStart(): Long? = linked { if (hasClock(localConsole)) clockStart(localConsole) else null }

    private fun <T> linked(block: LinkedCoreNative.() -> T): T = view.withLinkedCore(block)

    companion object {
        private const val TAG = "LinkedGame"
        private const val CONSOLES = 2
        private const val GENERATING: Byte = 0
        private const val INTERPRETING: Byte = 1
        private const val NO_CLOCK = Long.MIN_VALUE

        /**
         * How long both games leave their saves alone before the saves are finished, in frames.
         */
        const val QUIET_FRAMES = 120L
    }
}
