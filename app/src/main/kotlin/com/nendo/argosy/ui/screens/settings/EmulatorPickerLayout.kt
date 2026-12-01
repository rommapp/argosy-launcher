package com.nendo.argosy.ui.screens.settings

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

fun pickerIndexOf(info: EmulatorPickerInfo, emulatorId: String): Int? {
    val installed = info.installedEmulators.indexOfFirst { it.def.id == emulatorId }
    if (installed >= 0) return 1 + installed
    val downloadable = info.downloadableEmulators.indexOfFirst { it.id == emulatorId }
    return if (downloadable >= 0) pickerDownloadBaseIndex(info) + downloadable else null
}
