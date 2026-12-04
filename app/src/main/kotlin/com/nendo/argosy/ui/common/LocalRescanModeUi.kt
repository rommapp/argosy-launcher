package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.metadata.LocalRescanMode

@get:StringRes
val LocalRescanMode.labelRes: Int
    get() = when (this) {
        LocalRescanMode.NEW_GAMES -> R.string.settings_metadata_scan_mode_new_title
        LocalRescanMode.NEW_AND_MATCHED -> R.string.settings_metadata_scan_mode_update_title
    }

@get:StringRes
val LocalRescanMode.descriptionRes: Int
    get() = when (this) {
        LocalRescanMode.NEW_GAMES -> R.string.settings_metadata_scan_mode_new_subtitle
        LocalRescanMode.NEW_AND_MATCHED -> R.string.settings_metadata_scan_mode_update_subtitle
    }
