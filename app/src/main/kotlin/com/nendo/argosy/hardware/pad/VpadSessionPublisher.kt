package com.nendo.argosy.hardware.pad

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.core.input.isArgosyVirtual
import com.nendo.argosy.core.input.pads.SeatScreens
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.entity.HotkeyEntity
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.MappingPlatforms
import com.nendo.argosy.hardware.SystemHotkeyConfig
import com.nendo.argosy.hardware.vpad.ActionCodes
import com.nendo.argosy.hardware.vpad.VpadConfig
import com.nendo.argosy.hardware.vpad.VpadForeground
import com.nendo.argosy.hardware.vpad.VpadLauncher
import com.nendo.argosy.hardware.vpad.VpadPadSession
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * An external emulator holding the screen during its own session, as the accessibility service
 * sees it.
 */
data class ExternalFront(val packageName: String, val displayId: Int)

/**
 * What a game slot reports about its session's pads: whether its game screen is in front, whether
 * a menu or capture there takes the keys, the mapping of each physical pad by controller id, the
 * hotkey combos that fire for each pad, as HotkeyManager.firingCombos gives them, and whether a
 * seat screen is open there.
 */
data class PadSessionReport(
    val gameId: Long,
    val platformSlug: String?,
    val displayId: Int,
    val inFront: Boolean,
    val suspended: Boolean,
    val mappings: Map<String, Map<InputSource, Int>>,
    val hotkeyCombos: Map<String, List<List<Int>>> = emptyMap(),
    val seatScreenOpen: Boolean = false
)

/**
 * The main process's single writer of the session fields of the pad daemon's `config.json`: which
 * mapping applies to the pads now, which keys the daemon forwards raw for hotkeys, and which live
 * combos keep their completing press off the Pn.
 */
@Singleton
class VpadSessionPublisher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val inputConfigRepository: InputConfigRepository,
    private val controlsPreferences: ControlsPreferencesRepository,
    private val playSessionTracker: PlaySessionTracker,
    private val gameRepository: GameRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val externalFront = MutableStateFlow<ExternalFront?>(null)
    private val slotReports = MutableStateFlow<Map<Int, PadSessionReport>>(emptyMap())
    private val foreignAppInFront = MutableStateFlow(false)
    private val _accessibilityBound = MutableStateFlow(false)
    private var started = false

    /**
     * Whether the accessibility service runs, which external-emulator remaps need.
     */
    val accessibilityBound: StateFlow<Boolean> = _accessibilityBound.asStateFlow()

    /**
     * The external emulator in front during its own session, or null while anything else is.
     */
    val externalInFront: StateFlow<ExternalFront?> = externalFront.asStateFlow()

    /**
     * Whether a seat screen is open, the launcher's or that of the built-in game in front.
     */
    val seatScreenOpen: Flow<Boolean> = combine(SeatScreens.open, slotReports) { here, reports ->
        here || reports.values.any { it.inFront && it.seatScreenOpen }
    }.distinctUntilChanged()

    fun onAccessibilityBound(bound: Boolean) {
        _accessibilityBound.value = bound
        if (!bound) {
            externalFront.value = null
            foreignAppInFront.value = false
        }
    }

    fun onExternalFront(front: ExternalFront?) {
        externalFront.value = front
    }

    /**
     * Whether the system Back combo and guide act now, as SystemHotkeyDetector reads it.
     */
    fun onForeignAppInFront(inFront: Boolean) {
        foreignAppInFront.value = inFront
    }

    fun onSlotReport(slotIndex: Int, report: PadSessionReport) = slotReports.update { it + (slotIndex to report) }

    fun onSlotGone(slotIndex: Int) = slotReports.update { it - slotIndex }

    fun start() {
        if (started) return
        started = true
        val dir = VpadLauncher.directory(context).apply { mkdirs() }
        scope.launch {
            combine(inputConfigRepository.observeEnabledHotkeys(), controlsPreferences.preferences) { hotkeys, prefs ->
                rawHotkeyKeys(hotkeys, prefs)
            }
                .distinctUntilChanged()
                .collectLatest { keys ->
                    runCatching { VpadConfig.writeHotkeys(dir, keys) }
                        .onFailure { Logger.warn(TAG, "hotkey keys not written", it) }
                }
        }
        scope.launch {
            seatScreenOpen.collectLatest { open ->
                runCatching { VpadConfig.writeSeatScreen(dir, open) }
                    .onFailure { Logger.warn(TAG, "seat screen not written", it) }
            }
        }
        scope.launch {
            combine(slotReports, externalFront, externalPads(), companionKeyFocus()) { reports, front, external, companion ->
                sessionOf(reports, front, external, companion)
            }
                .distinctUntilChanged()
                .collectLatest { (foreground, pads) ->
                    runCatching { VpadConfig.writeSession(dir, foreground, pads) }
                        .onFailure { Logger.warn(TAG, "session not written", it) }
                }
        }
        scope.launch {
            combine(
                controlsPreferences.preferences,
                _accessibilityBound,
                foreignAppInFront,
                VirtualPads.status.map { status -> status.pads.map { it.controllerId }.toSet() }.distinctUntilChanged(),
                inGameCombos()
            ) { prefs, bound, foreign, padIds, inGame ->
                LiveCombos.resolve(
                    systemFor = { controllerId -> systemCombos(prefs, prefs.controllerProfiles.forController(controllerId)) },
                    systemReaderBound = bound,
                    foreignAppInFront = foreign,
                    padIds = padIds,
                    inGame = inGame
                )
            }
                .distinctUntilChanged()
                .collectLatest { combos ->
                    runCatching { VpadConfig.writeLiveCombos(dir, combos) }
                        .onFailure { Logger.warn(TAG, "live combos not written", it) }
                }
        }
    }

    private fun inGameCombos(): Flow<Map<String, List<List<Int>>>?> =
        combine(slotReports, companionKeyFocus()) { reports, companionFocus ->
            reports.values.firstOrNull { it.inFront }
                ?.takeIf { !it.suspended && !companionFocus }
                ?.hotkeyCombos
        }.distinctUntilChanged()

    private fun systemCombos(prefs: ControlsPreferences, profile: ControllerProfile) = SystemHotkeyConfig.resolve(
        enabled = prefs.systemHotkeysEnabled,
        customHome = prefs.systemHomeCombo,
        customBack = prefs.systemBackCombo,
        swapAB = profile.swapAB,
        swapStartSelect = profile.swapStartSelect,
        customScreenshot = prefs.systemScreenshotCombo
    )

    private fun sessionOf(
        reports: Map<Int, PadSessionReport>,
        front: ExternalFront?,
        external: VpadPadSession?,
        companionFocus: Boolean
    ): Pair<VpadForeground, VpadPadSession?> {
        val builtIn = reports.values.firstOrNull { it.inFront }
        if (builtIn != null) {
            val foreground = VpadForeground(
                active = true,
                suspended = builtIn.suspended || companionFocus,
                packageName = context.packageName,
                displayId = builtIn.displayId
            )
            return foreground to builtIn.padSession()
        }
        if (front != null && external != null) {
            return VpadForeground(true, companionFocus, front.packageName, front.displayId) to external
        }
        val kept = reports.values.firstOrNull()?.padSession() ?: external
        return VpadForeground(packageName = front?.packageName) to kept
    }

    private fun PadSessionReport.padSession() = VpadPadSession(platformSlug, gameId, mappings)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun externalPads(): Flow<VpadPadSession?> = combine(
        playSessionTracker.activeSession,
        VirtualPads.status.map { status -> status.pads.map { it.controllerId }.toSet() }.distinctUntilChanged(),
        inputConfigRepository.observeControllerMappings(),
        externalFront.map { it != null }.distinctUntilChanged()
    ) { session, padIds, _, _ -> session to padIds }
        .mapLatest { (session, padIds) ->
            session?.takeIf { it.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE && !it.isStream }
                ?.let { runCatching { resolveExternal(it, padIds) }.getOrNull() }
        }

    private suspend fun resolveExternal(session: ActiveSession, padIds: Set<String>): VpadPadSession? {
        val slug = gameRepository.getById(session.gameId)?.platformSlug?.takeIf { it.isNotEmpty() } ?: return null
        val platformId = MappingPlatforms.dbPlatformIdForSlug(slug)
        val mappings = padIds.mapNotNull { controllerId ->
            val device = physicalDevice(controllerId)
            val mapping = if (device != null) {
                inputConfigRepository.getOrCreateExtendedMappingForDevice(device, platformId, session.gameId)
            } else {
                inputConfigRepository.getExtendedMappingForController(controllerId, platformId, session.gameId)
            }
            mapping?.let { controllerId to it }
        }.toMap()
        return VpadPadSession(slug, session.gameId, mappings)
    }

    private fun physicalDevice(controllerId: String): InputDevice? =
        InputDevice.getDeviceIds().asSequence()
            .mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { !it.isArgosyVirtual() && controllerIdOf(it) == controllerId }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun companionKeyFocus(): Flow<Boolean> =
        DualScreenManagerHolder.instanceFlow.flatMapLatest { it?.companionKeyFocus ?: flowOf(false) }

    private fun rawHotkeyKeys(hotkeys: List<HotkeyEntity>, prefs: ControlsPreferences): Set<Int> {
        val keys = mutableSetOf(KeyEvent.KEYCODE_BUTTON_MODE)
        hotkeys.forEach { keys += inputConfigRepository.parseHotkeyCombo(it) }
        listOf(false, true).forEach { swapAB ->
            listOf(false, true).forEach { swapStartSelect ->
                val combos = SystemHotkeyConfig.resolve(
                    enabled = true,
                    customHome = prefs.systemHomeCombo,
                    customBack = prefs.systemBackCombo,
                    swapAB = swapAB,
                    swapStartSelect = swapStartSelect,
                    customScreenshot = prefs.systemScreenshotCombo
                )
                keys += combos.homeCombo + combos.backCombo + combos.screenshotCombo
            }
        }
        return keys.filterTo(sortedSetOf()) { it in ActionCodes.KEYCODES }
    }

    private companion object {
        const val TAG = "VpadSessionPublisher"
    }
}
