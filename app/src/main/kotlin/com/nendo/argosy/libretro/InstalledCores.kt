package com.nendo.argosy.libretro

import android.content.Context
import com.nendo.argosy.data.local.dao.CoreVersionDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * The built-in cores present on this device, downloaded or shipped inside the app.
 */
class InstalledCores @Inject constructor(
    @ApplicationContext context: Context,
    private val coreVersionDao: CoreVersionDao
) {
    private val downloadedDir = File(context.filesDir, "libretro/cores")
    private val bundledDir: String? = context.applicationInfo.nativeLibraryDir

    fun fileOf(core: LibretroCoreRegistry.CoreInfo): File = File(downloadedDir, core.fileName)

    fun downloaded(): List<LibretroCoreRegistry.CoreInfo> =
        LibretroCoreRegistry.getAllCores().filter { fileOf(it).exists() }

    fun all(): List<LibretroCoreRegistry.CoreInfo> =
        LibretroCoreRegistry.getAllCores().filter { fileOf(it).exists() || File(bundledDir, "lib${it.fileName}").exists() }

    /**
     * Ids of the installed cores whose file isn't marked as damaged.
     */
    suspend fun usableIds(): Set<String> = withContext(Dispatchers.IO) {
        val damaged = coreVersionDao.getCorrupted().map { it.coreId }.toSet()
        all().map { it.coreId }.toSet() - damaged
    }

    suspend fun has(coreId: String): Boolean = withContext(Dispatchers.IO) { all().any { it.coreId == coreId } }
}
