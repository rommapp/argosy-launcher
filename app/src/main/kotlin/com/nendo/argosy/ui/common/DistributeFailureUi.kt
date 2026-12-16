package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.BiosRepository.DistributeFailure

val DistributeFailure.isNextStep: Boolean
    get() = this == DistributeFailure.PICK_FIRMWARE_IN_EMULATOR ||
        this == DistributeFailure.PICK_KEYS_AND_FIRMWARE_IN_EMULATOR ||
        this == DistributeFailure.OPEN_EMULATOR_ONCE ||
        this == DistributeFailure.FOLDER_NEEDS_ROOT

@get:StringRes
val DistributeFailure.labelRes: Int
    get() = when (this) {
        DistributeFailure.FILES_MISSING -> R.string.settings_bios_distribute_failure_files_missing
        DistributeFailure.KEYS_MISMATCH -> R.string.settings_bios_distribute_failure_keys_mismatch
        DistributeFailure.EMULATOR_MISSING -> R.string.settings_bios_distribute_failure_emulator_missing
        DistributeFailure.INSTALL_FAILED -> R.string.settings_bios_distribute_failure_install_failed
        DistributeFailure.PICK_FIRMWARE_IN_EMULATOR -> R.string.settings_bios_distribute_pick_firmware_in_emulator
        DistributeFailure.PICK_KEYS_AND_FIRMWARE_IN_EMULATOR ->
            R.string.settings_bios_distribute_pick_keys_and_firmware_in_emulator
        DistributeFailure.OPEN_EMULATOR_ONCE -> R.string.settings_bios_distribute_failure_open_emulator_once
        DistributeFailure.FOLDER_NEEDS_ROOT -> R.string.settings_bios_distribute_failure_folder_needs_root
    }
