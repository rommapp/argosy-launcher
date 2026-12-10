package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RetroArchRootCoreInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val isAvailable: Boolean get() = RootShell.isAvailable

    /**
     * Copies the core at [source] into the private `cores` folder of [retroArchPackage], owned by
     * that app and carrying its data folder's SELinux label, so RetroArch loads it like a core it
     * downloaded. Returns false when root is unavailable or any step fails.
     */
    fun install(source: String, retroArchPackage: String, fileName: String): Boolean {
        if (!RootShell.isAvailable) return false
        val appDir = RootShell.quote("/data/data/$retroArchPackage")
        val coresDir = RootShell.quote("/data/data/$retroArchPackage/cores")
        val dest = RootShell.quote("/data/data/$retroArchPackage/cores/$fileName")
        val script = """
            set -e
            uid=${'$'}(stat -c %u $appDir)
            label=${'$'}(stat -c %C $appDir)
            mkdir -p $coresDir
            cp ${RootShell.quote(source)} $dest
            chown ${'$'}uid:${'$'}uid $coresDir $dest
            chmod 600 $dest
            chcon "${'$'}label" $coresDir $dest
            test -s $dest
            ls -lZ $dest
        """.trimIndent()
        val result = RootShell.run(context, script)
        if (result?.succeeded == true) return true
        Logger.warn(TAG, "Core install into $retroArchPackage failed: exit=${result?.exitCode} ${result?.output}")
        return false
    }

    private companion object {
        const val TAG = "RetroArchRootCoreInstaller"
    }
}
