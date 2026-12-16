package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.preferences.SystemKeyboardPreferencesRepository
import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.data.preferences.step
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ime.SystemKeyboards
import com.nendo.argosy.ui.screens.settings.ArgosyKeyboardSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ArgosyKeyboardSettingsDelegate @Inject constructor(
    private val systemKeyboards: SystemKeyboards,
    private val preferences: SystemKeyboardPreferencesRepository
) {
    private val _state = MutableStateFlow(ArgosyKeyboardSettingsState())
    val state: StateFlow<ArgosyKeyboardSettingsState> = _state.asStateFlow()

    private var awaitingSystemSettings = false

    fun observeSize(scope: CoroutineScope) {
        preferences.size.onEach { size ->
            _state.update { it.copy(size = size) }
        }.launchIn(scope)
    }

    fun refreshStatus(scope: CoroutineScope) {
        scope.launch {
            val status = withContext(Dispatchers.IO) {
                systemKeyboards.syncWithHome()
                systemKeyboards.argosyKeyboardStatus()
            }
            _state.update { it.copy(status = status) }
            if (awaitingSystemSettings && status != ArgosyKeyboardStatus.OFF) {
                awaitingSystemSettings = false
                if (status == ArgosyKeyboardStatus.ENABLED) systemKeyboards.showPicker()
            }
        }
    }

    fun activate(scope: CoroutineScope) {
        when (_state.value.status) {
            ArgosyKeyboardStatus.OFF -> scope.launch {
                val selected = withContext(Dispatchers.IO) { systemKeyboards.selectArgosyKeyboardWithRoot() }
                if (selected) {
                    refreshStatus(scope)
                } else {
                    awaitingSystemSettings = true
                    systemKeyboards.openSettings()
                }
            }
            ArgosyKeyboardStatus.ENABLED -> {
                systemKeyboards.showPicker()
                refreshStatus(scope)
            }
            ArgosyKeyboardStatus.ACTIVE, ArgosyKeyboardStatus.UNAVAILABLE -> Unit
        }
    }

    fun setSize(scope: CoroutineScope, size: SystemKeyboardSize) {
        _state.update { it.copy(size = size) }
        scope.launch { preferences.setSize(size) }
    }

    fun cycleSize(scope: CoroutineScope, direction: Int) {
        setSize(scope, _state.value.size.step(direction))
    }
}
