package com.nendo.argosy.data.installer

import com.nendo.argosy.data.remote.github.VersionInfo

object InstallerUpdateRule {

    /**
     * Whether [latestTag] is newer than [tagAtInstall], or than [installedVersionName] when
     * Argosy did not install the app. A final release is newer than the prerelease of its version.
     */
    fun isUpdateAvailable(latestTag: String?, tagAtInstall: String?, installedVersionName: String?): Boolean {
        latestTag ?: return false
        val installed = tagAtInstall ?: installedVersionName ?: return false
        val latest = VersionInfo.parse(latestTag)
        val current = VersionInfo.parse(installed)
        if (latest == null || current == null) return tagAtInstall != null && latestTag != tagAtInstall
        val order = latest.compareTo(current)
        return order > 0 || (order == 0 && current.prerelease != null && latest.prerelease == null)
    }
}
