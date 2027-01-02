package com.nendo.argosy.ui.navigation

import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.music.library.MusicLibrary
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.ui.DrawerItem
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
 * What decides whether a drawer page is listed right now: whether its feature is set up, and
 * whether the player hid it. The drawer, the floating nav bar, shoulder paging and the nav ring
 * editor all list [pages]. A page the player hid still opens from every other entry point.
 */
data class NavAvailability(
    val socialConnected: Boolean = false,
    val mediaSignedIn: Boolean = false,
    val hasMusicSources: Boolean = false,
    val serverState: ServerState = ServerState.NOT_CONFIGURED,
    val hiddenPages: Set<String> = emptySet(),
    val hasAudiobooks: Boolean = false
) {
    fun allows(route: String): Boolean {
        val pageToken = NavRing.token(route)
        if (pageToken in hiddenPages && NavRing.isHideable(pageToken)) return false
        return when (pageToken) {
            NavRing.token(Screen.Social.route), NavRing.token(Screen.QuayPass.route) -> socialConnected
            NavRing.token(Screen.MediaLibrary.route) -> mediaSignedIn
            NavRing.token(Screen.Music.route) -> hasMusicSources
            NavRing.token(Screen.Audiobooks.route) -> hasAudiobooks
            NavRing.token(Screen.SyncMonitor.route), NavRing.token(Screen.SaveSync.route) -> serverState.isConfigured
            else -> true
        }
    }

    fun pages(): List<DrawerItem> = NavRing.PAGES.filter { allows(it.route) }
}

@Singleton
class NavAvailabilitySource @Inject constructor(
    socialRepository: SocialRepository,
    jellyfinPreferencesRepository: JellyfinPreferencesRepository,
    musicLibrary: MusicLibrary,
    romMRepository: RomMRepository,
    controlsPreferencesRepository: ControlsPreferencesRepository,
    audiobookRepository: AudiobookRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val state: StateFlow<NavAvailability> = combine(
        socialRepository.connectionState.map { it is SocialConnectionState.Connected },
        jellyfinPreferencesRepository.preferences.map { it.isSignedIn },
        musicLibrary.configuredSources().map { it.isNotEmpty() },
        romMRepository.serverState,
        controlsPreferencesRepository.preferences.map { NavRing.resolveHiddenPages(it.drawerHiddenPages) }
    ) { social, media, music, server, hidden ->
        NavAvailability(social, media, music, server, hidden)
    }
        .combine(audiobookRepository.servers) { pages, servers -> pages.copy(hasAudiobooks = servers.isNotEmpty()) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, NavAvailability())
}
