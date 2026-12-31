package com.nendo.argosy.data.launcher

import android.content.Context
import com.nendo.argosy.domain.model.LaunchPromptOption

object SteamLaunchers {
    val all: List<SteamLauncher> = listOf(
        GameNativeLauncher,
        DroidDeckLauncher
    )

    fun getInstalled(context: Context): List<SteamLauncher> =
        all.filter { it.isInstalled(context) }

    fun getByPackage(packageName: String): SteamLauncher? =
        all.find { it.packageName == packageName }

    fun getPreferred(context: Context): SteamLauncher? =
        getInstalled(context).firstOrNull()

    private val promptOptions: Map<SteamLauncher, LaunchPromptOption> = mapOf(
        GameNativeLauncher to LaunchPromptOption.LAUNCH_WITH_GAMENATIVE,
        DroidDeckLauncher to LaunchPromptOption.LAUNCH_WITH_DROIDDECK
    )

    fun promptOptionFor(packageName: String): LaunchPromptOption? =
        promptOptions.entries.find { it.key.packageName == packageName }?.value

    fun forPromptOption(option: LaunchPromptOption): SteamLauncher? =
        promptOptions.entries.find { it.value == option }?.key

    /**
     * Installed launch candidates. Multiple reports retain the launch-time choice;
     * one candidate can launch directly.
     */
    fun launchCandidates(
        storedPackage: String?,
        pinned: Boolean,
        reporting: List<String>,
        isInstalled: (String) -> Boolean
    ): List<String> {
        val stored = storedPackage?.takeIf { getByPackage(it) != null && isInstalled(it) }
        if (pinned && stored != null) return listOf(stored)
        val reported = reporting.distinct().filter { promptOptionFor(it) != null && isInstalled(it) }
        if (reported.size > 1) return reported
        if (stored != null) return listOf(stored)
        if (storedPackage != null) return reported
        return all.firstOrNull { isInstalled(it.packageName) }?.let { listOf(it.packageName) }.orEmpty()
    }

    fun displayNameForPackage(launcherPackage: String): String =
        getByPackage(launcherPackage)?.displayName ?: launcherPackage
}
