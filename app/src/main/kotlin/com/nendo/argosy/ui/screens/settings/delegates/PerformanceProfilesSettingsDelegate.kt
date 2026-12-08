package com.nendo.argosy.ui.screens.settings.delegates

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.preferences.PerformancePreferencesRepository
import com.nendo.argosy.data.repository.PerformanceProfileRepository
import com.nendo.argosy.hardware.ClockLimitControl
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.DeviceTuning
import com.nendo.argosy.hardware.PerformanceProfileSession
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TEXT_ENTRY_CONFIRM_BUTTON
import com.nendo.argosy.ui.components.TextEntryFocus
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.screens.settings.PerformanceLimitRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfileAction
import com.nendo.argosy.ui.screens.settings.PerformanceProfileEditorState
import com.nendo.argosy.ui.screens.settings.PerformanceProfileRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfilesState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

class PerformanceProfilesSettingsDelegate @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PerformanceProfileRepository,
    private val preferences: PerformancePreferencesRepository,
    private val session: PerformanceProfileSession,
    private val device: DeviceTuning,
    private val clockLimits: ClockLimitControl
) {
    private val _state = MutableStateFlow(PerformanceProfilesState())
    val state: StateFlow<PerformanceProfilesState> = _state.asStateFlow()

    fun start(scope: CoroutineScope) {
        scope.launch {
            val available = withContext(Dispatchers.IO) { clockLimits.isAvailable }
            _state.update { it.copy(available = available) }
            if (!available) return@launch
            launch {
                preferences.performanceTuning.collect { on -> _state.update { it.copy(tuningEnabled = on) } }
            }
            launch {
                repository.profiles
                    .map { profiles -> profiles.map { it.toRow(device.usable(it)) } }
                    .flowOn(Dispatchers.IO)
                    .collect { rows -> _state.update { it.copy(profiles = rows) } }
            }
            launch {
                repository.observeAssignment(ProfileTier.DEFAULT, PerformanceProfileRepository.DEFAULT_SCOPE_KEY)
                    .collect { id -> _state.update { it.copy(defaultProfileId = id) } }
            }
        }
    }

    fun setTuningEnabled(scope: CoroutineScope, enabled: Boolean) {
        _state.update { it.copy(tuningEnabled = enabled) }
        scope.launch { preferences.setPerformanceTuning(enabled) }
    }

    fun cycleDefault(scope: CoroutineScope, direction: Int) {
        val state = _state.value
        val choices = state.defaultChoices
        val current = choices.indexOf(state.defaultProfileId).coerceAtLeast(0)
        selectDefault(scope, (current + direction).mod(choices.size))
    }

    fun selectDefault(scope: CoroutineScope, index: Int) {
        val id = _state.value.defaultChoices.getOrElse(index) { return }
        _state.update { it.copy(defaultProfileId = id) }
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.assign(ProfileTier.DEFAULT, PerformanceProfileRepository.DEFAULT_SCOPE_KEY, id)
            }
        }
    }

    fun openOptions(profileId: String) {
        _state.update { state ->
            if (state.profile(profileId) == null) return@update state
            state.copy(optionsFor = profileId, optionsFocusIndex = 0)
        }
    }

    fun closeOptions() {
        _state.update { it.copy(optionsFor = null, optionsFocusIndex = 0) }
    }

    fun moveOptionsFocus(delta: Int) {
        _state.update { state ->
            state.copy(optionsFocusIndex = (state.optionsFocusIndex + delta).mod(PerformanceProfileAction.entries.size))
        }
    }

    fun selectOption(scope: CoroutineScope, index: Int = _state.value.optionsFocusIndex) {
        val state = _state.value
        closeOptions()
        val profile = state.profile(state.optionsFor) ?: return
        val action = PerformanceProfileAction.entries.getOrNull(index) ?: return
        when (action) {
            PerformanceProfileAction.RENAME -> _state.update {
                it.copy(renameFor = profile.id, renameText = profile.name, renameFocus = TextEntryFocus())
            }
            PerformanceProfileAction.DUPLICATE -> duplicate(scope, profile.id)
            PerformanceProfileAction.DELETE -> _state.update { it.copy(deleteFor = profile.id) }
        }
    }

    fun updateRenameText(text: String) {
        _state.update { it.copy(renameText = text) }
    }

    fun moveRenameRow(row: TextEntryRow) {
        _state.update { it.copy(renameFocus = it.renameFocus.copy(row = row)) }
    }

    fun moveRenameButton(delta: Int) {
        _state.update { state ->
            if (state.renameFocus.row != TextEntryRow.BUTTONS) return@update state
            val next = (state.renameFocus.buttonIndex + delta)
                .coerceIn(TEXT_ENTRY_CANCEL_BUTTON, TEXT_ENTRY_CONFIRM_BUTTON)
            state.copy(renameFocus = state.renameFocus.copy(buttonIndex = next))
        }
    }

    fun confirmRename(scope: CoroutineScope) {
        val focus = _state.value.renameFocus
        when {
            focus.row == TextEntryRow.FIELD -> _state.update { it.copy(renameFocus = it.renameFocus.requestKeyboard()) }
            focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> dismissRename()
            else -> submitRename(scope)
        }
    }

    fun submitRename(scope: CoroutineScope) {
        val state = _state.value
        val id = state.renameFor ?: return
        val name = state.renameText.trim()
        if (name.isEmpty()) return
        dismissRename()
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.getProfile(id)?.let { repository.saveProfile(it.copy(name = name)) }
            }
        }
    }

    fun dismissRename() {
        _state.update { it.copy(renameFor = null, renameText = "", renameFocus = TextEntryFocus()) }
    }

    fun dismissDelete() {
        _state.update { it.copy(deleteFor = null) }
    }

    fun confirmDelete(scope: CoroutineScope) {
        val id = _state.value.deleteFor ?: return
        dismissDelete()
        scope.launch { withContext(Dispatchers.IO) { repository.deleteProfile(id) } }
    }

    private fun duplicate(scope: CoroutineScope, profileId: String) {
        val taken = _state.value.profiles.map { it.name }.toSet()
        scope.launch {
            withContext(Dispatchers.IO) {
                val source = repository.getProfile(profileId) ?: return@withContext
                val name = firstFreeProfileName(taken, DUPLICATE_FIRST_NUMBER) {
                    context.getString(R.string.settings_perf_profiles_duplicate_name, source.name, it)
                }
                repository.saveProfile(source.copy(id = PerformanceProfile.newUserId(), name = name))
            }
        }
    }

    /**
     * Saves the live limits as a new profile named "Profile N" and returns its id, or null when
     * the device cannot write limits.
     */
    suspend fun createProfile(): String? {
        val profiles = _state.value.profiles
        val name = firstFreeProfileName(profiles.map { it.name }.toSet(), profiles.size + 1) {
            context.getString(R.string.settings_perf_profiles_new_name, it)
        }
        if (!session.saveAsNew(name)) return null
        return session.active.value?.profileId
    }

    /**
     * Loads [profileId] into the editor and applies it live. False when the profile is gone, was
     * made on other hardware, or the device cannot write limits.
     */
    suspend fun openEditor(profileId: String): Boolean {
        val loaded = withContext(Dispatchers.IO) {
            val profile = repository.getProfile(profileId)?.takeIf(device::usable) ?: return@withContext null
            val steps = device.steps?.takeIf { s -> s.gpuHz.isNotEmpty() && s.cpuGroups.all { it.stepsKhz.isNotEmpty() } }
                ?: return@withContext null
            profile to steps
        } ?: return false
        val (profile, steps) = loaded
        if (!session.pick(profileId)) return false
        val rows = performanceLimitRows(profile.cpuMaxKhz, profile.gpuMaxHz, steps)
        _state.update {
            it.copy(editor = PerformanceProfileEditorState(profile.id, profile.name, rows, rows.map { row -> row.index }))
        }
        return true
    }

    /**
     * Moves limit [row] by [delta] steps and writes it live. False when the limit already sits at
     * that end of its steps.
     */
    fun stepLimit(scope: CoroutineScope, row: Int, delta: Int): Boolean {
        val limit = _state.value.editor?.limits?.getOrNull(row) ?: return false
        val next = limit.index + delta
        if (next !in limit.steps.indices) return false
        setLimitIndex(scope, row, next)
        return true
    }

    fun setLimitIndex(scope: CoroutineScope, row: Int, index: Int) {
        val before = _state.value.editor ?: return
        _state.update { state ->
            val editor = state.editor ?: return@update state
            state.copy(
                editor = editor.copy(
                    limits = editor.limits.mapIndexed { i, limit ->
                        if (i == row) limit.copy(index = index.coerceIn(limit.steps.indices)) else limit
                    }
                )
            )
        }
        val after = _state.value.editor ?: return
        if (after.limits == before.limits) return
        scope.launch { session.setLimits(ClockLimits(after.cpuMaxKhz, after.gpuMaxHz)) }
    }

    fun saveEditor(scope: CoroutineScope) {
        val editor = _state.value.editor ?: return
        if (editor.saving) return
        _state.update { it.copy(editor = it.editor?.copy(saving = true)) }
        val indices = editor.limits.map { it.index }
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.getProfile(editor.profileId)?.let {
                    repository.saveProfile(it.copy(cpuMaxKhz = editor.cpuMaxKhz, gpuMaxHz = editor.gpuMaxHz))
                }
            }
            if (_state.value.editor?.limits?.map { it.index } == indices) session.pick(editor.profileId)
            _state.update { state ->
                val current = state.editor?.takeIf { it.profileId == editor.profileId } ?: return@update state
                state.copy(editor = current.copy(saving = false, savedIndices = indices))
            }
        }
    }

    fun requestDiscard() {
        _state.update { state -> state.copy(editor = state.editor?.copy(showDiscardPrompt = true)) }
    }

    fun keepEditing() {
        _state.update { state -> state.copy(editor = state.editor?.copy(showDiscardPrompt = false)) }
    }

    suspend fun discardEdits() {
        val id = _state.value.editor?.profileId ?: return
        keepEditing()
        session.pick(id)
    }

    fun closeEditor(scope: CoroutineScope) {
        _state.update { it.copy(editor = null) }
        scope.launch { session.restoreIfIdle() }
    }

    private fun PerformanceProfile.toRow(usable: Boolean) = PerformanceProfileRow(
        id = id,
        name = name,
        deviceModel = deviceModel,
        cpuMaxKhz = cpuMaxKhz,
        gpuMaxHz = gpuMaxHz,
        usable = usable
    )

    private companion object {
        const val DUPLICATE_FIRST_NUMBER = 2
    }
}

private const val KHZ_PER_GHZ = 1_000_000.0
private const val HZ_PER_MHZ = 1_000_000

internal fun formatGhz(khz: Int, locale: Locale): String = String.format(locale, "%.2f", khz / KHZ_PER_GHZ)

internal fun gpuMhz(hz: Int): Int = hz / HZ_PER_MHZ

internal fun firstFreeProfileName(taken: Set<String>, start: Int, nameFor: (Int) -> String): String =
    generateSequence(start) { it + 1 }.map(nameFor).first { it !in taken }

internal fun stepIndexAtOrBelow(ascending: List<Int>, value: Int): Int =
    ascending.indexOfLast { it <= value }.coerceAtLeast(0)

internal fun performanceLimitRows(cpuMaxKhz: List<Int>, gpuMaxHz: Int, steps: ClockSteps): List<PerformanceLimitRow> {
    val cpu = steps.cpuGroups.mapIndexed { i, group ->
        val value = cpuMaxKhz.getOrNull(i) ?: group.stepsKhz.last()
        PerformanceLimitRow(group.cpus, isGpu = false, steps = group.stepsKhz, index = stepIndexAtOrBelow(group.stepsKhz, value))
    }
    val gpu = PerformanceLimitRow(emptyList(), isGpu = true, steps = steps.gpuHz, index = stepIndexAtOrBelow(steps.gpuHz, gpuMaxHz))
    return cpu + gpu
}
