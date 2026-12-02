package com.nendo.argosy.data.download

import com.nendo.argosy.data.storage.matchMountKey
import java.io.File

internal object StagingVolumes {
    private const val APP_DATA_SEGMENT = "/Android/data/"

    fun volumeRootOf(appDirPath: String): String? =
        appDirPath.indexOf(APP_DATA_SEGMENT).takeIf { it > 0 }?.let { appDirPath.substring(0, it) }

    fun appDirFor(destinationPath: String, appDirsByVolumeRoot: Map<String, File>): File? =
        matchMountKey(destinationPath, appDirsByVolumeRoot.keys)?.let(appDirsByVolumeRoot::get)
}
