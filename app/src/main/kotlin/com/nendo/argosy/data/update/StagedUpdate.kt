package com.nendo.argosy.data.update

import android.content.pm.ApplicationInfo
import com.nendo.argosy.util.RootShell

/**
 * The root route for updating Argosy while it is a persistent system app: the package manager
 * stages the apk and applies it on the next boot, keeping the system and persistent flags.
 */
object StagedUpdate {

    fun isPersistentSystemApp(flags: Int): Boolean =
        flags and ApplicationInfo.FLAG_SYSTEM != 0 && flags and ApplicationInfo.FLAG_PERSISTENT != 0

    fun script(packageName: String, apkPath: String): String {
        val owner = RootShell.quote("appPackageName = $packageName;")
        return "for id in \$(pm get-stagedsessions --only-ready | grep -F $owner | " +
            "sed 's/^sessionId = \\([0-9]*\\);.*/\\1/'); do pm install-abandon \"\$id\"; done\n" +
            "pm install --staged -r ${RootShell.quote(apkPath)}"
    }

    fun succeeded(exitCode: Int?, output: List<String>): Boolean =
        exitCode == 0 && output.lastOrNull { it.isNotBlank() }?.trim()?.startsWith("Success") == true
}
