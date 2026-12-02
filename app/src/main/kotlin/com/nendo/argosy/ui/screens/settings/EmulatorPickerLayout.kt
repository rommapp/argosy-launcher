package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.emulator.InstalledEmulator

fun pickerDownloadBaseIndex(info: EmulatorPickerInfo): Int =
    if (info.installedEmulators.isEmpty()) 0 else 1 + info.installedEmulators.size

fun pickerItemCount(info: EmulatorPickerInfo): Int =
    pickerDownloadBaseIndex(info) + info.downloadableEmulators.size + 1

fun pickerEmulatorIdAt(info: EmulatorPickerInfo, index: Int): String? {
    val downloadBase = pickerDownloadBaseIndex(info)
    return when {
        index in 1 until downloadBase -> info.installedEmulators[index - 1].def.id
        index >= downloadBase -> info.downloadableEmulators.getOrNull(index - downloadBase)?.id
        else -> null
    }
}

fun pickerIsAutoCurrent(info: EmulatorPickerInfo): Boolean = info.selectedEmulatorName == null

fun pickerIsCurrent(info: EmulatorPickerInfo, emulator: InstalledEmulator): Boolean =
    emulator.def.displayName == info.selectedEmulatorName

fun pickerInitialFocus(info: EmulatorPickerInfo): Int {
    if (info.installedEmulators.isEmpty() || pickerIsAutoCurrent(info)) return 0
    val installed = info.installedEmulators.indexOfFirst { pickerIsCurrent(info, it) }
    return if (installed >= 0) 1 + installed else 0
}

fun pickerIndexOf(info: EmulatorPickerInfo, emulatorId: String): Int? {
    val installed = info.installedEmulators.indexOfFirst { it.def.id == emulatorId }
    if (installed >= 0) return 1 + installed
    val downloadable = info.downloadableEmulators.indexOfFirst { it.id == emulatorId }
    return if (downloadable >= 0) pickerDownloadBaseIndex(info) + downloadable else null
}
