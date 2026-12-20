package com.nendo.argosy.padshim

/**
 * Thin JNI bindings for the evdev and uinput ioctls the virtual pad daemon needs and
 * `android.system.Os` does not expose. Every call that can fail returns a negative errno.
 *
 * The daemon runs under `app_process`, where `System.loadLibrary` cannot see the APK's native
 * library directory, so the library is loaded from an explicit path with [load].
 */
object PadShim {
    const val LIBRARY_FILE = "libargosypad.so"
    const val EVENT_FIELDS = 3
    const val ABS_FIELDS = 5

    @Volatile
    private var loaded = false

    val isLoaded: Boolean get() = loaded

    @Synchronized
    fun load(path: String) {
        if (loaded) return
        System.load(path)
        loaded = true
    }

    @JvmStatic external fun openNode(path: String, writable: Boolean): Int
    @JvmStatic external fun closeFd(fd: Int)
    @JvmStatic external fun grab(fd: Int, on: Boolean): Int

    /**
     * Bus, vendor, product and version, or null when the node refuses EVIOCGID.
     */
    @JvmStatic external fun identity(fd: Int): IntArray?
    @JvmStatic external fun name(fd: Int): String?
    @JvmStatic external fun uniq(fd: Int): String?
    @JvmStatic external fun phys(fd: Int): String?

    /**
     * The EVIOCGBIT bitmask for [type] (0 for the event-type mask) covering codes 0..[maxCode].
     */
    @JvmStatic external fun bits(fd: Int, type: Int, maxCode: Int): ByteArray?

    /**
     * The EVIOCGKEY bitmask of keys held down right now.
     */
    @JvmStatic external fun keyState(fd: Int): ByteArray?

    /**
     * Value, minimum, maximum, fuzz, flat and resolution of one absolute axis.
     */
    @JvmStatic external fun absInfo(fd: Int, code: Int): IntArray?

    /**
     * Reads pending events into [out] as (type, code, value) triples without blocking and
     * returns how many were read; 0 when none are pending.
     */
    @JvmStatic external fun readEvents(fd: Int, out: IntArray): Int

    /**
     * Polls [fds] for input for up to [timeoutMs] and writes each fd's revents into [revents].
     */
    @JvmStatic external fun pollFds(fds: IntArray, timeoutMs: Int, revents: IntArray): Int

    /**
     * Creates a uinput device. [absAxes] holds (code, min, max, fuzz, flat) groups; [ffMax] above
     * zero declares FF_RUMBLE with that many effect slots. Returns the uinput fd.
     */
    @JvmStatic external fun createUinput(
        name: String,
        bus: Int,
        vendor: Int,
        product: Int,
        version: Int,
        phys: String?,
        keys: IntArray,
        absAxes: IntArray,
        ffMax: Int
    ): Int

    @JvmStatic external fun uinputSysname(fd: Int): String?
    @JvmStatic external fun destroyUinput(fd: Int)

    /**
     * Writes [count] (type, code, value) triples from [events]; the caller includes SYN_REPORT.
     */
    @JvmStatic external fun emit(fd: Int, events: IntArray, count: Int): Int

    /**
     * Completes a uinput force-feedback upload by forwarding the effect to the physical pad
     * [physFd]. Returns the physical effect id. The client's upload always succeeds, so a pad
     * without rumble plays nothing instead of failing the emulator's call.
     */
    @JvmStatic external fun ffUpload(uinputFd: Int, requestId: Int, physFd: Int): Int
    @JvmStatic external fun ffErase(uinputFd: Int, requestId: Int, physFd: Int): Int
    @JvmStatic external fun ffPlay(uinputFd: Int, physFd: Int, virtualId: Int, value: Int): Int

    /**
     * Drops the effect mapping of [uinputFd], for when the physical pad behind it changes.
     */
    @JvmStatic external fun ffForget(uinputFd: Int)
}
