package com.nendo.argosy.ui.screens.settings.libretro

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.emulator.LibretroSettingDef
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.primitives.enumForm

/**
 * Opens an enum's option list in the host: title, option labels, selected index, and the
 * callback for the picked index. A host that cannot show the shared picker supplies one.
 */
typealias LibretroEnumListOpener = (String, List<String>, Int, (Int) -> Unit) -> Unit

@Composable
fun LibretroSettingItem(
    setting: LibretroSettingDef,
    accessor: LibretroSettingsAccessor,
    isFocused: Boolean,
    isPerPlatform: Boolean = false,
    enablePicker: Boolean = true,
    pickerRequestToken: Int = 0,
    inSession: Boolean = false,
    modifier: Modifier = Modifier,
    onOpenList: LibretroEnumListOpener? = null
) {
    val displayValue = accessor.getDisplayValue(setting)
    val hasOverride = accessor.hasOverride(setting)
    val globalValue = accessor.getGlobalValue(setting)

    val subtitle = when {
        inSession && setting.appliesOnNextLaunch ->
            stringResource(R.string.settings_libretro_applies_next_launch)
        isPerPlatform && hasOverride -> stringResource(
            R.string.settings_shell_libretro_global_hint_template,
            formatGlobalHint(setting, globalValue)
        )
        else -> setting.subtitle?.let { stringResource(it) }
    }

    if (accessor.isActionItem(setting)) {
        val resolvedValue = displayValue.resolve()
        val (actionTitle, actionSubtitle) = when (setting.key) {
            "frame" -> stringResource(setting.title) to resolvedValue
            else -> resolvedValue to stringResource(R.string.settings_shell_libretro_configure_shader_effects_subtitle)
        }
        NavigationPreference(
            icon = Icons.Default.Tune,
            title = actionTitle,
            subtitle = actionSubtitle,
            isFocused = isFocused,
            onClick = { accessor.onAction(setting) }
        )
        return
    }

    if (accessor.isSwitch(setting)) {
        SwitchPreference(
            title = stringResource(setting.title),
            subtitle = subtitle,
            isEnabled = accessor.isSwitchEnabled(setting),
            isFocused = isFocused,
            isCustom = isPerPlatform && hasOverride,
            showResetButton = isPerPlatform && hasOverride && isFocused,
            onToggle = { accessor.toggle(setting) },
            onReset = { accessor.reset(setting) },
            isInteractive = !accessor.isLocked(setting)
        )
    } else if (setting.isSegmented) {
        val cycleType = setting.type as LibretroSettingDef.SettingType.Cycle
        val current = cycleType.options.indexOf(accessor.getValue(setting))
        val title = stringResource(setting.title)
        val labels = cycleType.labels.map { stringResource(it) }
        val select: (Int) -> Unit = { index -> accessor.cycle(setting, index - current.coerceAtLeast(0)) }
        if (onOpenList != null && enumForm(labels) == EnumForm.List) {
            CyclePreference(
                title = title,
                subtitle = subtitle,
                value = labels.getOrNull(current).orEmpty(),
                isFocused = isFocused,
                showResetButton = isPerPlatform && hasOverride && isFocused,
                onClick = { onOpenList(title, labels, current.coerceAtLeast(0), select) },
                onReset = { accessor.reset(setting) }
            )
            return
        }
        SegmentedPreference(
            title = title,
            subtitle = subtitle,
            options = labels,
            selectedIndex = current,
            isFocused = isFocused,
            onSelect = select,
            onReset = if (isPerPlatform && hasOverride && isFocused) ({ accessor.reset(setting) }) else null
        )
    } else {
        val cycleType = setting.type as? LibretroSettingDef.SettingType.Cycle
        val title = stringResource(setting.title)
        val cycleOptions = cycleType?.labels
            ?.takeIf { (enablePicker || onOpenList != null) && it.size > 1 }
            ?.map { stringResource(it) }
        val hostedList = onOpenList != null && cycleOptions != null &&
            enumForm(cycleOptions) == EnumForm.List
        val resolvedValue = displayValue.resolve()
        val cycleValue = cycleType?.labelResFor(resolvedValue)?.let { stringResource(it) } ?: resolvedValue
        CyclePreference(
            title = title,
            subtitle = subtitle,
            value = cycleValue,
            isFocused = isFocused,
            showResetButton = isPerPlatform && hasOverride && isFocused,
            onClick = {
                if (hostedList && onOpenList != null && cycleOptions != null && cycleType != null) {
                    val current = cycleType.options.indexOf(accessor.getValue(setting)).coerceAtLeast(0)
                    onOpenList(title, cycleOptions, current) { index -> accessor.cycle(setting, index - current) }
                } else {
                    accessor.cycle(setting, 1)
                }
            },
            onReset = { accessor.reset(setting) },
            options = cycleOptions.takeUnless { hostedList },
            onSelect = cycleOptions?.let { _ ->
                { index: Int ->
                    val current = cycleType.options
                        .indexOf(accessor.getValue(setting)).coerceAtLeast(0)
                    accessor.cycle(setting, index - current)
                }
            },
            pickerRequestToken = pickerRequestToken
        )
    }
}

@Composable
private fun SettingDisplayValue.resolve(): String = when (this) {
    is SettingDisplayValue.Raw -> text
    is SettingDisplayValue.Resource -> stringResource(resId)
}

@Composable
private fun formatGlobalHint(setting: LibretroSettingDef, globalValue: String): String {
    return when (val type = setting.type) {
        LibretroSettingDef.SettingType.Switch -> if (globalValue == "true") {
            stringResource(R.string.settings_shell_libretro_on_label)
        } else {
            stringResource(R.string.settings_shell_libretro_off_label)
        }
        is LibretroSettingDef.SettingType.Cycle ->
            type.labelResFor(globalValue)?.let { stringResource(it) } ?: globalValue
    }
}
