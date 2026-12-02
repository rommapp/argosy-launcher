package com.nendo.argosy.data.preferences

import com.nendo.argosy.ui.theme.generated.ComponentDefaults

enum class SurfaceMaterial {
    AUTO,
    SOLID,
    TRANSLUCENT,
    GLASS;

    companion object {
        fun fromString(value: String?): SurfaceMaterial =
            entries.find { it.name == value } ?: AUTO
    }
}

fun clampSurfaceMaterialStrength(strength: Int): Int =
    strength.coerceIn(ComponentDefaults.SurfaceMaterial.strengthMin, ComponentDefaults.SurfaceMaterial.strengthMax)
