package com.nendo.argosy.data.emulator.config.binding

import android.content.Context
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.config.ConfigRootRunner
import com.nendo.argosy.data.emulator.config.ConfigRootScripts
import com.nendo.argosy.data.emulator.config.EmulatorConfigWriter
import com.nendo.argosy.data.emulator.config.EmulatorEditLocks
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.hardware.vpad.VpadState
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One installed emulator as the virtual controller screens list it. [state] is null for an
 * emulator that takes no gamepad binding. [neutralised] names the user settings the binding sets
 * aside.
 */
data class EmulatorBindingReport(
    val emulatorId: String,
    val displayName: String,
    val packageName: String,
    val bindingClass: BindingClass,
    val state: BindingState?,
    val failure: BindingFailure?,
    val neutralised: List<Neutralised>
)

/**
 * What a restore pass left: [deferred] packages still hold a game and restore once it closes;
 * [userChanged] keys were changed by the player since Argosy wrote them and were left alone.
 */
data class BindingRestoreSummary(
    val restored: Int,
    val userChanged: Int,
    val deferred: List<String>,
    val failed: List<String>,
    val rootMissing: Boolean
)

/**
 * Writes and restores the controller bindings that point emulators at Argosy P1-P4.
 */
@Singleton
class ControllerBindings @Inject constructor(
    @ApplicationContext context: Context,
    locks: EmulatorEditLocks,
    private val configWriter: EmulatorConfigWriter,
    private val emulatorDetector: EmulatorDetector,
    private val controlsPreferences: ControlsPreferencesRepository
) {
    private val store = BindingUndoStore(File(context.filesDir, BindingUndoStore.DIR))
    private val engine = ControllerBindingEngine(
        files = RootBindingFiles(
            root = ConfigRootRunner { script -> RootShell.run(context, script) },
            workDir = File(context.cacheDir, ConfigRootScripts.WORK_DIR)
        ),
        store = store,
        locks = locks
    )

    private val _restoreOwed = MutableStateFlow(false)

    /**
     * Whether any emulator still holds a binding Argosy wrote and has not restored. Current once
     * [loadRestoreOwed] has run.
     */
    val restoreOwed: StateFlow<Boolean> = _restoreOwed.asStateFlow()

    suspend fun loadRestoreOwed() = withContext(Dispatchers.IO) { refreshOwed() }

    /**
     * Checks the binding of [emulatorId] before a launch and rewrites it when missing or changed.
     * Does nothing while virtual controllers are off, suspended or failed, or while [packageName]
     * holds a game.
     */
    suspend fun ensureForLaunch(emulatorId: String, packageName: String) = withContext(Dispatchers.IO) {
        val enabled = controlsPreferences.preferences.first().virtualControllersEnabled
        val spec = ControllerBindingSpecs.forEmulator(emulatorId) ?: return@withContext
        if (!launchGateOpen(enabled, VirtualPads.status.value.state, RootShell.isAvailable)) return@withContext
        if (configWriter.holdsGame(packageName)) return@withContext
        val outcome = engine.bind(spec, packageName)
        Logger.info(TAG, "launch gate | emulator=$emulatorId outcome=$outcome")
        refreshOwed()
    }

    /**
     * Binds every installed emulator Argosy writes a binding for, skipping any that holds a game.
     */
    suspend fun bindInstalled(): List<EmulatorBindingReport> = withContext(Dispatchers.IO) {
        installedReports { def, spec ->
            if (configWriter.holdsGame(def.packageName)) return@installedReports Assessed(BindingState.PENDING)
            when (val outcome = engine.bind(spec, def.packageName)) {
                BindOutcome.Bound, is BindOutcome.Written -> Assessed(BindingState.BOUND)
                BindOutcome.Pending -> Assessed(BindingState.PENDING)
                is BindOutcome.Failed -> Assessed(BindingState.FAILED, outcome.reason)
            }
        }.also { refreshOwed() }
    }

    suspend fun rebind(emulatorId: String): BindingFailure? = withContext(Dispatchers.IO) {
        val def = EmulatorRegistry.getById(emulatorId) ?: return@withContext null
        val spec = ControllerBindingSpecs.forEmulator(emulatorId) ?: return@withContext null
        if (!RootShell.isAvailable) return@withContext BindingFailure.NO_ROOT
        if (configWriter.holdsGame(def.packageName)) return@withContext BindingFailure.GAME_RUNNING
        val outcome = engine.bind(spec, def.packageName)
        refreshOwed()
        (outcome as? BindOutcome.Failed)?.reason
    }

    /**
     * Every installed emulator with its binding class and, for the ones Argosy writes, whether the
     * binding is in place. Reads each written binding through root.
     */
    suspend fun reports(): List<EmulatorBindingReport> = withContext(Dispatchers.IO) {
        installedReports { def, spec ->
            if (!RootShell.isAvailable) return@installedReports Assessed(BindingState.FAILED, BindingFailure.NO_ROOT)
            when (val check = engine.check(spec, def.packageName)) {
                BindingCheck.Bound -> Assessed(BindingState.BOUND)
                BindingCheck.Pending -> Assessed(BindingState.PENDING)
                is BindingCheck.Drifted -> Assessed(BindingState.PENDING, neutralised = check.neutralised)
                is BindingCheck.Blocked -> Assessed(BindingState.FAILED, check.reason)
            }
        }
    }

    /**
     * Restores every binding Argosy wrote, key by key, for each emulator that holds no game.
     */
    suspend fun restoreAll(): BindingRestoreSummary = withContext(Dispatchers.IO) {
        val packages = store.packages()
        if (packages.isEmpty()) return@withContext BindingRestoreSummary(0, 0, emptyList(), emptyList(), rootMissing = false)
        if (!RootShell.isAvailable) {
            return@withContext BindingRestoreSummary(0, 0, emptyList(), packages, rootMissing = true)
        }
        var restored = 0
        var userChanged = 0
        val deferred = mutableListOf<String>()
        val failed = mutableListOf<String>()
        packages.forEach { packageName ->
            if (configWriter.holdsGame(packageName)) {
                deferred += packageName
                return@forEach
            }
            val format = ControllerBindingSpecs.forPackage(packageName)?.format
            if (format == null) {
                failed += packageName
                return@forEach
            }
            val outcome = engine.restore(format, packageName)
            restored += outcome.restored
            userChanged += outcome.userChanged
            if (outcome.failure != null) failed += packageName
        }
        refreshOwed()
        BindingRestoreSummary(restored, userChanged, deferred, failed, rootMissing = false)
    }

    private data class Assessed(
        val state: BindingState?,
        val failure: BindingFailure? = null,
        val neutralised: List<Neutralised> = emptyList()
    )

    private suspend fun installedReports(
        assess: suspend (EmulatorDef, ControllerBindingSpec) -> Assessed
    ): List<EmulatorBindingReport> = emulatorDetector.detectEmulators()
        .map { it.def }
        .filter { it.packageName != EmulatorRegistry.BUILTIN_PACKAGE }
        .distinctBy { it.packageName }
        .map { def ->
            val bindingClass = EmulatorBindingClasses.classOf(def.id)
            val spec = ControllerBindingSpecs.forEmulator(def.id)
            val assessed = if (spec != null) assess(def, spec) else Assessed(EmulatorBindingClasses.stateOf(bindingClass))
            EmulatorBindingReport(
                emulatorId = def.id,
                displayName = def.displayName,
                packageName = def.packageName,
                bindingClass = bindingClass,
                state = assessed.state,
                failure = assessed.failure,
                neutralised = assessed.neutralised
            )
        }

    private fun refreshOwed() {
        _restoreOwed.value = store.packages().isNotEmpty()
    }

    companion object {
        private const val TAG = "ControllerBindings"

        /**
         * Whether a launch may write a binding: virtual controllers are on, root is reachable, and
         * the pad daemon is neither suspended nor failed, since a restore is owed then.
         */
        fun launchGateOpen(enabled: Boolean, daemonState: String, rootAvailable: Boolean): Boolean =
            enabled && rootAvailable && daemonState != VpadState.SUSPENDED && daemonState != VpadState.FAILED
    }
}
