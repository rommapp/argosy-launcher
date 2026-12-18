package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.UiScaleStep

@get:StringRes
val UiScaleStep.labelRes: Int
    get() = when (this) {
        UiScaleStep.COMPACT -> R.string.settings_interface_ui_scale_compact
        UiScaleStep.DEFAULT -> R.string.settings_interface_ui_scale_default
        UiScaleStep.LARGE -> R.string.settings_interface_ui_scale_large
        UiScaleStep.EXTRA_LARGE -> R.string.settings_interface_ui_scale_extra_large
    }

@get:StringRes
val UiScaleStep.setupShortLabelRes: Int
    get() = when (this) {
        UiScaleStep.COMPACT -> R.string.setup_text_size_sm
        UiScaleStep.DEFAULT -> R.string.setup_text_size_md
        UiScaleStep.LARGE -> R.string.setup_text_size_lg
        UiScaleStep.EXTRA_LARGE -> R.string.setup_text_size_xl
    }
