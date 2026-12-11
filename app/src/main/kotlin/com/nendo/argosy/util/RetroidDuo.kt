package com.nendo.argosy.util

import android.os.Build

/**
 * Retroid's Duo family opens its control panel on a Home double tap, which the system sees only when
 * both presses reach it, so Argosy's accessibility service lets Home through on these devices.
 */
object RetroidDuo {
    fun matches(model: String? = Build.MODEL): Boolean = model?.contains("pocket duo", ignoreCase = true) == true
}
