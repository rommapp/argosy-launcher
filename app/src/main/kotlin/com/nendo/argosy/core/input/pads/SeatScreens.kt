package com.nendo.argosy.core.input.pads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether a controller seat screen is open in this process. Joy-Con keys reach it untranslated, and
 * system button combos rest until it closes.
 */
object SeatScreens {
    private val owners = mutableSetOf<Any>()
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    @Synchronized
    fun onOpened(owner: Any) {
        owners += owner
        _open.value = true
    }

    @Synchronized
    fun onClosed(owner: Any) {
        owners -= owner
        _open.value = owners.isNotEmpty()
    }
}
