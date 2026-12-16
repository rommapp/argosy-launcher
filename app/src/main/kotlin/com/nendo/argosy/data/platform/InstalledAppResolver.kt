package com.nendo.argosy.data.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class LaunchableApp(
    val packageName: String,
    val displayName: String
)

@Singleton
class InstalledAppResolver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Every launchable package except Argosy itself. Known emulators and preinstalled
     * system apps stay in: this backs the manual picker, which is the only way to bind
     * an emulator to a platform Argosy does not recognise.
     */
    fun getLaunchableApps(): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(intent, 0)
        val selfPackage = context.packageName

        return resolveInfos.asSequence()
            .filter { it.activityInfo.applicationInfo.packageName != selfPackage }
            .distinctBy { it.activityInfo.applicationInfo.packageName }
            .map { info ->
                LaunchableApp(
                    packageName = info.activityInfo.applicationInfo.packageName,
                    displayName = info.loadLabel(pm).toString()
                )
            }
            .sortedBy { it.displayName.lowercase() }
            .toList()
    }

    fun isAppInstalled(packageName: String): Boolean {
        return runCatching {
            context.packageManager.getApplicationInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    /**
     * Single ACTION_VIEW activity declared by [packageName], or null when absent or ambiguous.
     */
    fun resolveUniqueViewActivity(packageName: String, platformSlug: String? = null): String? {
        val generic = queryViewActivities(
            packageName,
            Intent(Intent.ACTION_VIEW).setPackage(packageName).setType("application/octet-stream")
        )
        if (generic.isNotEmpty()) return generic.singleOrNull()

        val canonical = platformSlug?.let(PlatformDefinitions::getCanonicalSlug)
        val extensions = canonical?.let { PlatformDefinitions.getBySlug(it)?.extensions }.orEmpty()
        val matched = linkedSetOf<String>()
        for (ext in extensions) {
            val probeUri = Uri.parse("content://argosy.probe/game.$ext")
            val intent = Intent(Intent.ACTION_VIEW)
                .setPackage(packageName)
                .setDataAndType(probeUri, "application/octet-stream")
            matched += queryViewActivities(packageName, intent)
            if (matched.size > 1) return null
        }
        return matched.singleOrNull()
    }

    private fun queryViewActivities(packageName: String, intent: Intent): List<String> =
        runCatching {
            context.packageManager
                .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .filter { it.activityInfo.packageName == packageName }
                .map { it.activityInfo.name }
                .distinct()
        }.onFailure {
            Logger.warn(TAG, "Failed querying ACTION_VIEW activities for $packageName", it)
        }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "InstalledAppResolver"
    }
}
