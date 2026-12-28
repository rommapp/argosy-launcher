package com.nendo.argosy.data.permissions

import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.domain.model.ArgosyPermission
import kotlinx.coroutines.flow.first

/**
 * Whether usage access, while it is missing, is missing by the player's choice: they went on
 * without it in setup, or turned it off after it had been on. Root leaves it off then.
 */
suspend fun AppPreferencesRepository.isUsageAccessOffByChoice(): Boolean =
    preferences.first().usageAccessDeclined ||
        wasUsageAccessTurnedOff() ||
        ArgosyPermission.USAGE_ACCESS in permissionRecord().acknowledged.orEmpty()
