package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.domain.model.NavigationMenuPin
import com.nendo.argosy.util.DisplayAffinityHelper.Companion.resolveRoleDisplayIds
import com.nendo.argosy.util.DisplayAffinityHelper.Companion.resolveSecondaryDisplayId

data class NavigationMenuScreen(val key: String, val number: Int)

/**
 * The attached set's navigation menu pin beside the screens it can name, numbered as the screen
 * badges number them.
 */
data class NavigationMenuChoices(
    val pin: NavigationMenuPin = NavigationMenuPin.Control,
    val screens: List<NavigationMenuScreen> = emptyList()
) {
    val options: List<NavigationMenuPin>
        get() = listOf(NavigationMenuPin.Control, NavigationMenuPin.Presentation) +
            screens.map { NavigationMenuPin.Panel(it.key) }

    fun numberOf(pin: NavigationMenuPin): Int? {
        val panel = pin as? NavigationMenuPin.Panel ?: return null
        return screens.firstOrNull { it.key == panel.screenKey }?.number
    }
}

/**
 * The number of the screen each Control Screen choice puts control on. The defaults are the numbers
 * a device with one screen attached gives that screen and the next one connected.
 */
data class ControlScreenNumbers(val standard: Int = 2, val swapped: Int = 1) {
    val choices: List<DisplayRoleOverride>
        get() = DisplayRoleOverride.entries.sortedBy { numberFor(it) ?: 0 }

    fun numberFor(choice: DisplayRoleOverride): Int? = when (choice) {
        DisplayRoleOverride.AUTO -> null
        DisplayRoleOverride.STANDARD -> standard
        DisplayRoleOverride.SWAPPED -> swapped
    }
}

internal fun controlScreenNumbersOf(
    roleDisplayIds: Pair<Int, Int>?,
    numbers: Map<Int, Int>
): ControlScreenNumbers {
    val secondary = resolveSecondaryDisplayId(
        roleDisplayIds = roleDisplayIds,
        attachedIds = numbers.keys,
        positionalFallback = numbers.entries.sortedBy { it.value }.getOrNull(1)?.key
    )
    fun controlNumber(rolesSwapped: Boolean): Int? = resolveRoleDisplayIds(
        roleDisplayIds = roleDisplayIds,
        attachedIds = numbers.keys,
        secondaryDisplayId = secondary,
        rolesSwapped = rolesSwapped,
        dualScreenActive = true
    )?.let { (control, _) -> numbers[control] }

    val unattached = ControlScreenNumbers()
    return ControlScreenNumbers(
        standard = controlNumber(rolesSwapped = false) ?: unattached.standard,
        swapped = controlNumber(rolesSwapped = true) ?: unattached.swapped
    )
}
