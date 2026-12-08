package com.nendo.argosy.hardware

import android.os.Build
import com.nendo.argosy.BuildConfig
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * CPU and GPU ceilings on chip families Argosy has tested. Every call blocks on sysfs or
 * root-shell I/O, so callers run them off the main thread.
 */
@Singleton
class ClockLimitControl internal constructor(
    val board: String,
    private val allowUntested: Boolean,
    private val detect: () -> ClockLimitWriter?,
    private val execute: (String) -> Result<*>
) {
    @Inject
    constructor() : this(
        Build.BOARD,
        BuildConfig.DEBUG,
        { ClockLimitWriter.detect(File("/")) },
        DevicePerformanceResolver::executeAsRoot
    )

    private val writer: ClockLimitWriter? by lazy {
        if (allowUntested || board in TESTED_BOARDS) detect() else null
    }

    val isAvailable: Boolean get() = writer != null

    val stock: ClockLimits? get() = writer?.stock

    val steps: ClockSteps? get() = writer?.steps

    fun apply(limits: ClockLimits): Boolean = writer?.apply(limits, execute) ?: false

    fun clear(): Boolean = writer?.clear(execute) ?: false

    internal companion object {
        val TESTED_BOARDS = setOf("kalama", "kona", "pineapple", "sun")
    }
}
