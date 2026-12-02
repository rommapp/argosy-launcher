package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.ReleaseSource
import java.net.URI

sealed interface EmulatorDownloadSource {
    data object PlayStore : EmulatorDownloadSource
    data object GitHub : EmulatorDownloadSource
    data class Site(val host: String) : EmulatorDownloadSource
}

fun EmulatorDef.downloadSource(): EmulatorDownloadSource? {
    val url = when (val source = releaseSource) {
        is ReleaseSource.GitHub -> return EmulatorDownloadSource.GitHub
        is ReleaseSource.Gitea -> source.baseUrl
        is ReleaseSource.GitLab -> source.baseUrl
        is ReleaseSource.ReleaseFeed -> source.latestUrl
        null -> downloadUrl
    } ?: return null
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase()?.removePrefix("www.") ?: return null
    return when (host) {
        PLAY_STORE_HOST -> EmulatorDownloadSource.PlayStore
        GITHUB_HOST -> EmulatorDownloadSource.GitHub
        else -> EmulatorDownloadSource.Site(host)
    }
}

private const val PLAY_STORE_HOST = "play.google.com"
private const val GITHUB_HOST = "github.com"
