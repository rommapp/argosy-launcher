package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.storage.StoragePathUtils

/**
 * The folders Argosy hands RetroArch at launch. [configFile] is the `CONFIGFILE` extra, the one
 * `retroarch.cfg` a launched game reads.
 */
object RetroArchLaunchPaths {
    fun dataDir(packageName: String): String = "/data/data/$packageName"

    fun externalDir(packageName: String): String =
        "${StoragePathUtils.primaryExternalRoot}/Android/data/$packageName/files"

    fun configFile(packageName: String): String = "${externalDir(packageName)}/retroarch.cfg"

    /**
     * Where RetroArch keeps the core [coreId] after downloading it, under the buildbot's file name.
     */
    fun coreFile(packageName: String, coreId: String): String {
        val fileName = coreFileNames[coreId] ?: "${coreId}_libretro_android.so"
        return "${dataDir(packageName)}/cores/$fileName"
    }

    private val coreFileNames = mapOf("azahar" to "azahar_libretro.so")
}
