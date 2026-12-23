package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import kotlinx.coroutines.CoroutineScope

internal fun displaySwitch(
    key: String,
    @StringRes labelRes: Int,
    isOn: (DisplayState) -> Boolean,
    change: (DisplaySettingsDelegate, CoroutineScope, Boolean) -> Unit,
    @StringRes subtitleRes: Int? = null,
    visibleWhen: (DisplayState) -> Boolean = { true }
) = SettingsRow.Toggle(
    key = key,
    labelRes = labelRes,
    isOn = { isOn(it.display) },
    change = { vm, on -> change(vm.displayDelegate, vm.viewModelScope, on) },
    subtitle = { subtitleRes?.let { stringResource(it) } },
    confirmResult = { InputResult.HANDLED },
    visibleWhen = { visibleWhen(it.display) }
)
