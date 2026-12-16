package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.BiosFolderSource

@get:StringRes
val BiosFolderSource.labelRes: Int
    get() = when (this) {
        BiosFolderSource.CUSTOM -> R.string.settings_platform_bios_folder_source_custom
        BiosFolderSource.RETROARCH_CONFIG -> R.string.settings_platform_bios_folder_source_retroarch
        BiosFolderSource.DEFAULT -> R.string.settings_platform_bios_folder_source_default
    }
