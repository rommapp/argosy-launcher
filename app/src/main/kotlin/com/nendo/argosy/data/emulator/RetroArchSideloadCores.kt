package com.nendo.argosy.data.emulator

import android.content.Context
import android.content.Intent
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class SideloadCoreNotice(
    val coreName: String,
    val folder: String,
    val placed: Boolean,
    val retroArchPackage: String
)

@Singleton
class RetroArchSideloadCores @Inject constructor(
    @ApplicationContext private val context: Context,
    private val coreManager: LibretroCoreManager,
    private val configParser: RetroArchConfigParser,
    private val fileAccessLayer: FileAccessLayer,
    private val rootInstaller: RetroArchRootCoreInstaller
) {
    private val _notice = MutableStateFlow<SideloadCoreNotice?>(null)
    val notice: StateFlow<SideloadCoreNotice?> = _notice.asStateFlow()

    suspend fun stageIfSideloaded(retroArchPackage: String, coreId: String?) {
        if (coreId == null || !EmulatorRegistry.isSideloadedRetroArchCore(coreId)) return
        val coreInfo = LibretroCoreRegistry.getCoreById(coreId) ?: return
        val source = sourceFor(coreId)
        val installed = source != null && rootInstaller.isAvailable &&
            withContext(Dispatchers.IO) { rootInstaller.install(source, retroArchPackage, coreInfo.fileName) }
        if (installed) return
        val folder = withContext(Dispatchers.IO) { configParser.coreAssetsDirectory(retroArchPackage) }
        val placed = source != null && withContext(Dispatchers.IO) { place(source, coreInfo.fileName, folder) }
        _notice.value = SideloadCoreNotice(coreInfo.displayName, folder, placed, retroArchPackage)
    }

    fun dismiss() {
        _notice.value = null
    }

    fun openRetroArch() {
        val retroArchPackage = _notice.value?.retroArchPackage
        _notice.value = null
        val intent = retroArchPackage?.let { context.packageManager.getLaunchIntentForPackage(it) } ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private suspend fun sourceFor(coreId: String): String? =
        coreManager.getCorePathForCoreId(coreId)
            ?: coreManager.downloadCoreById(coreId).getOrElse {
                Logger.warn(TAG, "Core $coreId could not be fetched for RetroArch", it)
                return null
            }.path

    private fun place(source: String, fileName: String, folder: String): Boolean {
        val dest = File(folder, fileName).path
        val folderReady = fileAccessLayer.exists(folder) || fileAccessLayer.mkdirs(folder)
        val copied = folderReady && fileAccessLayer.copyFile(source, dest)
        if (!copied) Logger.warn(TAG, "Core could not be copied to $dest")
        return copied
    }

    private companion object {
        const val TAG = "RetroArchSideloadCores"
    }
}
