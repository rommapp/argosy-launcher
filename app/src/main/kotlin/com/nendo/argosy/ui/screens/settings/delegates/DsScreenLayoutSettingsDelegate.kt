package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.preferences.DsScreenLayout
import com.nendo.argosy.data.preferences.DsScreenLayoutPreferencesRepository
import com.nendo.argosy.data.preferences.DsScreenOrientation
import com.nendo.argosy.data.preferences.step
import com.nendo.argosy.ui.screens.settings.DsScreenLayoutSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class DsScreenLayoutSettingsDelegate @Inject constructor(
    private val preferences: DsScreenLayoutPreferencesRepository
) {
    private val _state = MutableStateFlow(DsScreenLayoutSettingsState())
    val state: StateFlow<DsScreenLayoutSettingsState> = _state.asStateFlow()

    fun observe(scope: CoroutineScope) {
        preferences.layouts.onEach { layouts ->
            _state.update { it.copy(upright = layouts.upright, sideways = layouts.sideways) }
        }.launchIn(scope)
    }

    fun select(scope: CoroutineScope, orientation: DsScreenOrientation, layout: DsScreenLayout) {
        _state.update { state ->
            when (orientation) {
                DsScreenOrientation.UPRIGHT -> state.copy(upright = layout)
                DsScreenOrientation.SIDEWAYS -> state.copy(sideways = layout)
            }
        }
        scope.launch { preferences.setLayout(orientation, layout) }
    }

    fun cycle(scope: CoroutineScope, orientation: DsScreenOrientation, direction: Int) {
        select(scope, orientation, _state.value.layoutFor(orientation).step(direction))
    }
}
