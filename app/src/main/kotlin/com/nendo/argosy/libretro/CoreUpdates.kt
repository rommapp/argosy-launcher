package com.nendo.argosy.libretro

data class PendingCoreUpdate(
    val coreInfo: LibretroCoreRegistry.CoreInfo,
    val installedVersion: String,
    val latestVersion: String
)
