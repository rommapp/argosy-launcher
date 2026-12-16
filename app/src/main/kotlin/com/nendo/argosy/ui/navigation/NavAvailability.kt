package com.nendo.argosy.ui.navigation

import com.nendo.argosy.data.music.library.MusicLibrary
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What decides whether a drawer page exists right now. The drawer, the floating nav bar,
 * shoulder paging and the nav ring editor all filter [NavRing.PAGES] through [allows].
 */
data class NavAvailability(
    val socialConnected: Boolean = false,
    val mediaSignedIn: Boolean = false,
    val hasMusicSources: Boolean = false,
    val serverState: ServerState = ServerState.NOT_CONFIGURED
) {
    fun allows(route: String): Boolean = when (NavRing.token(route)) {
        NavRing.token(Screen.Social.route) -> socialConnected
        NavRing.token(Screen.MediaLibrary.route) -> mediaSignedIn
        NavRing.token(Screen.Music.route) -> hasMusicSources
        NavRing.token(Screen.SyncMonitor.route), NavRing.token(Screen.SaveSync.route) -> serverState.isConfigured
        else -> true
    }
}

@Singleton
class NavAvailabilitySource @Inject constructor(
    socialRepository: SocialRepository,
    jellyfinPreferencesRepository: JellyfinPreferencesRepository,
    musicLibrary: MusicLibrary,
    romMRepository: RomMRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val state: StateFlow<NavAvailability> = combine(
        socialRepository.connectionState.map { it is SocialConnectionState.Connected },
        jellyfinPreferencesRepository.preferences.map { it.isSignedIn },
        musicLibrary.configuredSources().map { it.isNotEmpty() },
        romMRepository.serverState
    ) { social, media, music, server ->
        NavAvailability(social, media, music, server)
    }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, NavAvailability())
}
