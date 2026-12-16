package com.nendo.argosy.ui.screens.social

import android.content.Intent
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.netplay.NetplayPreflightChecker
import com.nendo.argosy.data.netplay.NetplayPreflightResult
import com.nendo.argosy.data.preferences.QuickNavigationSource
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.CommunityFollow
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.SocialRepository.FriendCode
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.MostPlayedGame
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialNotification
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.data.social.UserProfileData
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.doodle.GamePickerItem
import com.nendo.argosy.ui.screens.doodle.toGamePickerItems
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "SocialViewModel"
private const val PROFILE_ACTION_COUNT = 3
private const val LOAD_MORE_MARGIN = 3

enum class SocialTab { FEED, FRIENDS, NOTIFICATIONS, PROFILE }
enum class FeedMode { FRIENDS, COMMUNITY }

enum class AvatarModalOption(@StringRes val labelRes: Int) {
    EDIT_DOODLE(R.string.social_avatar_option_edit_doodle),
    USE_DOODLE(R.string.social_avatar_option_use_doodle),
    USE_INITIALS(R.string.social_avatar_option_use_initials)
}

data class SocialUiState(
    val connectionState: SocialConnectionState = SocialConnectionState.Disconnected,
    val selectedTab: SocialTab = SocialTab.FEED,
    val focusZone: SocialFocusZone = SocialFocusZone.CONTENT,
    val feedMode: FeedMode = FeedMode.FRIENDS,
    val feedFilter: FeedFilter = FeedFilter.ALL,
    val feedRailIndex: Int = 0,
    val events: List<FeedEventDto> = emptyList(),
    val communityEvents: List<FeedEventDto> = emptyList(),
    val friends: List<Friend> = emptyList(),
    val receivedRequests: List<Friend> = emptyList(),
    val sentRequests: List<Friend> = emptyList(),
    val notifications: List<SocialNotification> = emptyList(),
    val communityFollows: List<CommunityFollow> = emptyList(),
    val focusedEventIndex: Int = 0,
    val focusedFriendIndex: Int = 0,
    val peekFocus: PeekFocus = PeekFocus(),
    val focusedNotificationIndex: Int = 0,
    val profileFocus: ProfileFocus = ProfileFocus(),
    val userProfile: UserProfileData? = null,
    val isLoadingProfile: Boolean = false,
    val localIgdbIds: Set<Int> = emptySet(),
    val isLoading: Boolean = false,
    val hasMore: Boolean = false,
    val isCommunityLoading: Boolean = false,
    val communityHasMore: Boolean = false,
    val unreadCount: Int = 0,
    val isLoadingNotifications: Boolean = false,
    val notificationsHasMore: Boolean = false,
    val socialOnlineStatus: Boolean = true,
    val socialShowNowPlaying: Boolean = true,
    val socialNotifyFriendOnline: Boolean = true,
    val socialNotifyFriendPlaying: Boolean = true,
    val socialSuppressNotificationsInGame: Boolean = false,
    val showCommunitySearch: Boolean = false,
    val communitySearchQuery: String = "",
    val communitySearchResults: List<GamePickerItem> = emptyList(),
    val communitySearchFocusIndex: Int = 0,
    val communitySearchFieldFocused: Boolean = true,
    val communitySearchKeyboardOpen: Boolean = false,
    val joinableFriendIds: Set<String> = emptySet(),
    val friendPeek: UserProfileData? = null,
    val avatarDoodle: String? = null,
    val avatarUseDoodle: Boolean = false,
    val showAvatarModal: Boolean = false,
    val showFriendCodeModal: Boolean = false,
    val avatarModalFocusIndex: Int = 0
) {
    val activeAvatarDoodle: String?
        get() = avatarDoodle.takeIf { avatarUseDoodle }

    val avatarModalOptions: List<AvatarModalOption>
        get() = buildList {
            add(AvatarModalOption.EDIT_DOODLE)
            if (avatarDoodle != null && !avatarUseDoodle) add(AvatarModalOption.USE_DOODLE)
            if (avatarUseDoodle) add(AvatarModalOption.USE_INITIALS)
        }

    val isConnected: Boolean
        get() = connectionState is SocialConnectionState.Connected

    val connectedUser: SocialUser?
        get() = (connectionState as? SocialConnectionState.Connected)?.user

    val activeFeedEvents: List<FeedEventDto>
        get() = if (feedMode == FeedMode.COMMUNITY) communityEvents else events

    val visibleFeedEvents: List<FeedEventDto>
        get() = filterFeed(activeFeedEvents, feedFilter)

    val activeFeedLoading: Boolean
        get() = if (feedMode == FeedMode.COMMUNITY) isCommunityLoading else isLoading

    val activeFeedHasMore: Boolean
        get() = if (feedMode == FeedMode.COMMUNITY) communityHasMore else hasMore

    val feedFocusIndex: Int
        get() = focusedEventIndex.coerceIn(0, (visibleFeedEvents.size - 1).coerceAtLeast(0))

    val focusedEvent: FeedEventDto?
        get() = visibleFeedEvents.getOrNull(feedFocusIndex)

    val playingFriends: List<Friend>
        get() = friends.filter { it.currentGame != null && friendState(it) != FriendState.ONLINE && it.isOnlineNow }

    val feedRail: List<FeedRailItem>
        get() = feedRailItems(feedMode, playingFriends.map { it.id })

    val focusedRailItem: FeedRailItem?
        get() = feedRail.getOrNull(feedRailIndex)

    val focusedNotification: SocialNotification?
        get() = notifications.getOrNull(focusedNotificationIndex)

    val friendRows: List<FriendRow>
        get() = buildFriendRows(receivedRequests, sentRequests, friends)

    val friendsTabCount: Int
        get() = receivedRequests.size + sentRequests.size + friends.size

    val focusedFriendEntry: FriendRow?
        get() = friendRows.getOrNull(focusedFriendIndex)

    val peekRows: List<List<FriendPeekStop>>
        get() = focusedFriendEntry?.let { row ->
            val profile = friendPeek?.takeIf { it.user.id == row.friend.id }
            friendPeekRows(
                row.kind,
                hasGame = row.group == FriendGroup.IN_GAME && row.friend.currentGame != null,
                hasHistory = profile != null && (profile.mostPlayed.isNotEmpty() || profile.dailyPlaytime.any { it.hours > 0 })
            )
        }.orEmpty()

    val ownPosts: List<FeedEventDto>
        get() = connectedUser?.id?.let { id -> events.filter { it.userId == id } }.orEmpty()

    val profileStopList: List<ProfileStop>
        get() = profileStops(
            mostPlayedCount = userProfile?.mostPlayed?.size ?: 0,
            hasGraph = userProfile?.dailyPlaytime?.any { it.hours > 0 } == true,
            postCount = ownPosts.size
        )
}

sealed class SocialLaunchEvent {
    data class LaunchError(val message: String) : SocialLaunchEvent()
}

@HiltViewModel
class SocialViewModel @Inject constructor(
    private val socialRepository: SocialRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val gameRepository: GameRepository,
    private val netplayPreflightChecker: NetplayPreflightChecker,
    private val netplayJoinService: com.nendo.argosy.data.netplay.NetplayJoinService,
    private val launchGameUseCase: LaunchGameUseCase,
    private val gameStartRouter: com.nendo.argosy.ui.screens.common.GameStartRouter,
    val notificationManager: NotificationManager,
    private val quickNavigation: QuickNavigationSource
) : ViewModel() {

    private val _launchEvents = MutableSharedFlow<SocialLaunchEvent>(extraBufferCapacity = 4)
    val launchEvents: SharedFlow<SocialLaunchEvent> = _launchEvents.asSharedFlow()

    suspend fun runNetplayPreflight(
        session: NetplaySession
    ): NetplayPreflightResult = netplayPreflightChecker.check(session)

    fun reportFriendNetplayJoinable(friendId: String, joinable: Boolean) {
        _uiState.update { state ->
            val current = state.joinableFriendIds
            val next = when {
                joinable && friendId !in current -> current + friendId
                !joinable && friendId in current -> current - friendId
                else -> current
            }
            if (next === current) state else state.copy(joinableFriendIds = next)
        }
    }

    fun launchNetplayJoin(friend: Friend, session: NetplaySession) {
        netplayJoinService.start(session, friend)
    }

    @Suppress("unused")
    private fun legacyLaunchNetplayJoin(friend: Friend, session: NetplaySession) {
        viewModelScope.launch {
            notificationManager.show(
                title = NotificationText.Res(R.string.social_viewmodel_legacy_joining_title, listOf(session.gameTitle)),
                subtitle = NotificationText.Res(R.string.social_viewmodel_legacy_checking_compatibility),
                duration = com.nendo.argosy.core.notification.NotificationDuration.LONG
            )
            val preflight = netplayPreflightChecker.check(session)
            if (preflight !is NetplayPreflightResult.Joinable) {
                _launchEvents.emit(SocialLaunchEvent.LaunchError("This session is not joinable"))
                return@launch
            }
            val gameId = preflight.gameId ?: run {
                val igdbId = session.gameIgdbId?.toLong()
                    ?: return@launch _launchEvents.emit(SocialLaunchEvent.LaunchError("Missing game id for session"))
                gameRepository.getByIgdbId(igdbId)?.id
                    ?: return@launch _launchEvents.emit(SocialLaunchEvent.LaunchError("Local game not found"))
            }
            when (val result = launchGameUseCase(gameId = gameId, allowVariantPrompt = false)) {
                is LaunchResult.Success -> {
                    val decorated = Intent(result.intent).apply {
                        putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_SESSION_ID, session.sessionId)
                        putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_HOST_USER_ID, friend.id)
                        if (preflight.resolvedCorePath != null) {
                            putExtra(LibretroActivity.EXTRA_CORE_PATH, preflight.resolvedCorePath)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    gameStartRouter.start(gameId, decorated)
                }
                is LaunchResult.Error -> {
                    _launchEvents.emit(SocialLaunchEvent.LaunchError(result.message))
                }
                LaunchResult.Cancelled -> Unit
                else -> {
                    _launchEvents.emit(SocialLaunchEvent.LaunchError("Couldn't launch ${friend.currentGame?.title ?: "game"}"))
                }
            }
        }
    }

    val feedOptionsDelegate = FeedOptionsDelegate()
    private var communitySearchJob: Job? = null

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                _uiState.map { state ->
                    state.focusedFriendEntry?.takeIf { it.kind == FriendRowKind.FRIEND }?.friend?.id
                }.distinctUntilChanged(),
                socialRepository.peekProfiles
            ) { friendId, profiles ->
                friendId?.let { socialRepository.requestPeekProfile(it) }
                friendId?.let { profiles[it] }
            }.distinctUntilChanged().collect { profile ->
                _uiState.update { it.copy(friendPeek = profile) }
            }
        }
        viewModelScope.launch {
            combine(
                socialRepository.connectionState,
                socialRepository.feedEvents,
                socialRepository.friends,
                socialRepository.isLoadingFeed,
                socialRepository.feedHasMore
            ) { connection, events, friends, isLoading, hasMore ->
                data class FriendsFeedState(
                    val connection: SocialConnectionState,
                    val events: List<FeedEventDto>,
                    val friends: List<Friend>,
                    val isLoading: Boolean,
                    val hasMore: Boolean
                )
                FriendsFeedState(connection, events, friends, isLoading, hasMore)
            }.collect { fs ->
                val acceptedFriends = fs.friends.filter { it.isAccepted }
                val received = fs.friends.filter { it.requestReceived }
                val sent = fs.friends.filter { it.requestSent }
                val friendsTabCount = acceptedFriends.size + received.size + sent.size
                _uiState.update { current ->
                    current.copy(
                        connectionState = fs.connection,
                        events = fs.events,
                        friends = acceptedFriends,
                        receivedRequests = received,
                        sentRequests = sent,
                        focusedEventIndex = current.focusedEventIndex.coerceIn(0, fs.events.size.coerceAtLeast(1) - 1),
                        focusedFriendIndex = current.focusedFriendIndex.coerceIn(0, friendsTabCount.coerceAtLeast(1) - 1),
                        isLoading = fs.isLoading,
                        hasMore = fs.hasMore
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                socialRepository.notifications,
                socialRepository.unreadCount,
                socialRepository.isLoadingNotifications,
                socialRepository.notificationsHasMore
            ) { notifications, unread, loading, hasMore ->
                data class NotifState(
                    val notifications: List<SocialNotification>,
                    val unread: Int,
                    val loading: Boolean,
                    val hasMore: Boolean
                )
                NotifState(notifications, unread, loading, hasMore)
            }.collect { ns ->
                _uiState.update { current ->
                    current.copy(
                        notifications = ns.notifications,
                        unreadCount = ns.unread,
                        isLoadingNotifications = ns.loading,
                        notificationsHasMore = ns.hasMore,
                        focusedNotificationIndex = current.focusedNotificationIndex.coerceIn(
                            0, ns.notifications.size.coerceAtLeast(1) - 1
                        )
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                socialRepository.communityFeed,
                socialRepository.communityFollows,
                socialRepository.isLoadingCommunityFeed,
                socialRepository.communityFeedHasMore
            ) { communityEvents, follows, loading, hasMore ->
                data class CommunityState(
                    val events: List<FeedEventDto>,
                    val follows: List<CommunityFollow>,
                    val loading: Boolean,
                    val hasMore: Boolean
                )
                CommunityState(communityEvents, follows, loading, hasMore)
            }.collect { cs ->
                _uiState.update { current ->
                    current.copy(
                        communityEvents = cs.events,
                        communityFollows = cs.follows,
                        isCommunityLoading = cs.loading,
                        communityHasMore = cs.hasMore,
                        focusedEventIndex = if (current.feedMode == FeedMode.COMMUNITY) {
                            current.focusedEventIndex.coerceIn(0, cs.events.size.coerceAtLeast(1) - 1)
                        } else current.focusedEventIndex
                    )
                }
            }
        }

        viewModelScope.launch {
            syncPreferencesRepository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        avatarDoodle = prefs.socialAvatarDoodle,
                        avatarUseDoodle = prefs.socialAvatarUseDoodle
                    )
                }
            }
        }

        viewModelScope.launch {
            preferencesRepository.userPreferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        socialOnlineStatus = prefs.sync.socialOnlineStatusEnabled,
                        socialShowNowPlaying = prefs.sync.socialShowNowPlaying,
                        socialNotifyFriendOnline = prefs.sync.socialNotifyFriendOnline,
                        socialNotifyFriendPlaying = prefs.sync.socialNotifyFriendPlaying,
                        socialSuppressNotificationsInGame = prefs.sync.socialSuppressNotificationsInGame
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                socialRepository.userProfile,
                socialRepository.isLoadingProfile
            ) { profile, loading ->
                profile to loading
            }.collect { (profile, loading) ->
                val currentUserId = _uiState.value.connectedUser?.id
                val isOwnProfile = profile == null || profile.user.id == currentUserId
                if (!isOwnProfile) return@collect
                val igdbIds = if (profile != null && profile != _uiState.value.userProfile) {
                    resolveLocalIgdbIds(profile.mostPlayed.map { it.igdbId })
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        userProfile = profile,
                        isLoadingProfile = loading,
                        localIgdbIds = igdbIds ?: it.localIgdbIds
                    )
                }
            }
        }
    }

    fun loadFeed() {
        val state = _uiState.value
        if (state.feedMode == FeedMode.COMMUNITY) {
            socialRepository.requestCommunityFeed()
        } else {
            socialRepository.requestFeed()
        }
    }

    fun toggleFeedMode() {
        val current = _uiState.value
        val newMode = if (current.feedMode == FeedMode.FRIENDS) FeedMode.COMMUNITY else FeedMode.FRIENDS
        Log.d(TAG, "toggleFeedMode: ${current.feedMode} -> $newMode")
        _uiState.update { it.copy(feedMode = newMode, focusedEventIndex = 0) }
        if (newMode == FeedMode.COMMUNITY && current.communityEvents.isEmpty()) {
            socialRepository.requestCommunityFeed()
            socialRepository.requestCommunityFollows()
        }
    }

    fun setFeedMode(mode: FeedMode) {
        if (_uiState.value.feedMode != mode) toggleFeedMode()
    }

    fun setFeedFilter(filter: FeedFilter) {
        _uiState.update { it.copy(feedFilter = filter, focusedEventIndex = 0) }
    }

    fun showCommunitySearch() {
        _uiState.update {
            it.copy(
                showCommunitySearch = true,
                communitySearchQuery = "",
                communitySearchResults = emptyList(),
                communitySearchFocusIndex = 0,
                communitySearchFieldFocused = true,
                communitySearchKeyboardOpen = false
            )
        }
        viewModelScope.launch {
            val items = gameRepository.getRecentlyPlayed(10).toGamePickerItems(gameRepository)
            _uiState.update { it.copy(communitySearchResults = items) }
        }
    }

    fun hideCommunitySearch() {
        _uiState.update { it.copy(showCommunitySearch = false, communitySearchKeyboardOpen = false) }
        communitySearchJob?.cancel()
    }

    fun openCommunitySearchKeyboard() {
        _uiState.update { it.copy(communitySearchFieldFocused = true, communitySearchKeyboardOpen = true) }
    }

    fun closeCommunitySearchKeyboard() {
        _uiState.update { it.copy(communitySearchKeyboardOpen = false) }
    }

    fun updateCommunitySearchQuery(query: String) {
        _uiState.update {
            it.copy(
                communitySearchQuery = query,
                communitySearchFocusIndex = 0
            )
        }
        communitySearchJob?.cancel()
        if (query.isBlank()) {
            viewModelScope.launch {
                val items = gameRepository.getRecentlyPlayed(10).toGamePickerItems(gameRepository)
                _uiState.update { it.copy(communitySearchResults = items) }
            }
            return
        }
        communitySearchJob = viewModelScope.launch {
            delay(300)
            val items = gameRepository.searchForQuickMenu(query, 15).first().toGamePickerItems(gameRepository)
            _uiState.update { it.copy(communitySearchResults = items) }
        }
    }

    fun moveCommunitySearchFocus(delta: Int) {
        val state = _uiState.value
        val maxIndex = state.communitySearchResults.size - 1
        if (maxIndex < 0) return
        val newIndex = (state.communitySearchFocusIndex + delta).coerceIn(0, maxIndex)
        _uiState.update { it.copy(communitySearchFocusIndex = newIndex) }
    }

    fun focusCommunitySearchField() {
        _uiState.update { it.copy(communitySearchFieldFocused = true) }
    }

    fun focusCommunitySearchList() {
        _uiState.update {
            it.copy(
                communitySearchFieldFocused = false,
                communitySearchFocusIndex = 0
            )
        }
    }

    fun toggleCommunityFollow(igdbId: Int) {
        val isFollowed = _uiState.value.communityFollows.any { it.igdbGameId == igdbId }
        if (isFollowed) {
            socialRepository.unfollowCommunity(igdbId)
        } else {
            socialRepository.followCommunity(igdbId)
        }
    }

    fun refresh() {
        _uiState.update { it.copy(focusedEventIndex = 0) }
        loadFeed()
    }

    private fun defaultZone(state: SocialUiState, tab: SocialTab): SocialFocusZone = when (tab) {
        SocialTab.FEED -> if (state.visibleFeedEvents.isEmpty()) SocialFocusZone.RAIL else SocialFocusZone.CONTENT
        SocialTab.NOTIFICATIONS -> when {
            state.notifications.isNotEmpty() -> SocialFocusZone.CONTENT
            state.unreadCount > 0 -> SocialFocusZone.HEADER
            else -> SocialFocusZone.STRIP
        }
        SocialTab.FRIENDS, SocialTab.PROFILE -> SocialFocusZone.CONTENT
    }

    fun switchTab(delta: Int): Boolean {
        val tabs = SocialTab.entries
        val currentOrdinal = _uiState.value.selectedTab.ordinal
        val newOrdinal = (currentOrdinal + delta).coerceIn(0, tabs.size - 1)
        if (newOrdinal == currentOrdinal) return false
        _uiState.update { state ->
            state.copy(
                selectedTab = tabs[newOrdinal],
                focusZone = if (state.focusZone == SocialFocusZone.STRIP) state.focusZone else defaultZone(state, tabs[newOrdinal])
            )
        }
        return true
    }

    fun selectTab(tab: SocialTab) {
        switchTab(tab.ordinal - _uiState.value.selectedTab.ordinal)
    }

    private fun setZone(zone: SocialFocusZone) {
        _uiState.update { it.copy(focusZone = zone) }
    }

    private fun enterTabContent() {
        _uiState.update { it.copy(focusZone = defaultZone(it, it.selectedTab)) }
    }

    fun focusFeedEvent(index: Int) {
        _uiState.update { it.copy(focusedEventIndex = index, focusZone = SocialFocusZone.CONTENT) }
    }

    private fun moveFocus(delta: Int): Boolean {
        val state = _uiState.value
        val events = state.visibleFeedEvents
        if (events.isEmpty()) return false

        val currentIndex = state.feedFocusIndex
        val newIndex = (currentIndex + delta).coerceIn(0, events.size - 1)
        if (newIndex == currentIndex) return false
        _uiState.update { it.copy(focusedEventIndex = newIndex) }

        if (newIndex >= events.size - LOAD_MORE_MARGIN && state.activeFeedHasMore && !state.activeFeedLoading) {
            if (state.feedMode == FeedMode.COMMUNITY) {
                socialRepository.loadMoreCommunityFeed()
            } else {
                socialRepository.loadMoreFeed()
            }
        }
        return true
    }

    private fun moveRailFocus(delta: Int): Boolean {
        val state = _uiState.value
        val newIndex = (state.feedRailIndex + delta).coerceIn(0, (state.feedRail.size - 1).coerceAtLeast(0))
        if (newIndex == state.feedRailIndex) return false
        _uiState.update { it.copy(feedRailIndex = newIndex) }
        return true
    }

    fun focusRailItem(item: FeedRailItem) {
        _uiState.update { state ->
            val index = state.feedRail.indexOf(item)
            if (index < 0) state else state.copy(feedRailIndex = index, focusZone = SocialFocusZone.RAIL)
        }
    }

    fun activateRailItem(item: FeedRailItem, onCreatePost: () -> Unit, onViewProfile: (String) -> Unit) {
        when (item) {
            FeedRailItem.CreatePost -> onCreatePost()
            is FeedRailItem.Show -> setFeedMode(item.mode)
            is FeedRailItem.Posts -> setFeedFilter(item.filter)
            FeedRailItem.FindCommunities -> showCommunitySearch()
            is FeedRailItem.Playing -> onViewProfile(item.friendId)
        }
    }

    private fun moveFriendFocus(delta: Int): Boolean {
        val state = _uiState.value
        if (state.friendsTabCount == 0) return false
        val currentIndex = state.focusedFriendIndex
        val newIndex = (currentIndex + delta).coerceIn(0, state.friendsTabCount - 1)
        if (newIndex == currentIndex) return false
        _uiState.update { it.copy(focusedFriendIndex = newIndex) }
        return true
    }

    fun focusFriend(index: Int) {
        _uiState.update { it.copy(focusedFriendIndex = index, focusZone = SocialFocusZone.CONTENT) }
    }

    private fun enterPeek() {
        _uiState.update { state ->
            if (state.peekRows.isEmpty()) state else state.copy(focusZone = SocialFocusZone.PEEK, peekFocus = PeekFocus())
        }
    }

    fun activatePeekStop(stop: FriendPeekStop, onViewProfile: (String) -> Unit) {
        val state = _uiState.value
        val friend = state.focusedFriendEntry?.friend ?: return
        when (stop) {
            FriendPeekStop.ACCEPT -> {
                acceptRequest(friend.id)
                setZone(SocialFocusZone.CONTENT)
            }
            FriendPeekStop.DECLINE -> {
                declineRequest(friend.id)
                setZone(SocialFocusZone.CONTENT)
            }
            FriendPeekStop.CANCEL_REQUEST -> {
                cancelRequest(friend.id)
                setZone(SocialFocusZone.CONTENT)
            }
            FriendPeekStop.VIEW_PROFILE, FriendPeekStop.HISTORY -> onViewProfile(friend.id)
            FriendPeekStop.FAVORITE -> toggleFavoriteFriend(friend.id)
            FriendPeekStop.GAME -> {
                val session = friend.currentGame?.netplaySession
                if (session != null && friend.id in state.joinableFriendIds) launchNetplayJoin(friend, session)
            }
        }
    }

    private fun moveNotificationFocus(delta: Int): Boolean {
        val state = _uiState.value
        if (state.notifications.isEmpty()) return false
        val currentIndex = state.focusedNotificationIndex
        val newIndex = (currentIndex + delta).coerceIn(0, state.notifications.size - 1)
        if (newIndex == currentIndex) return false
        _uiState.update { it.copy(focusedNotificationIndex = newIndex) }
        if (newIndex >= state.notifications.size - LOAD_MORE_MARGIN && state.notificationsHasMore && !state.isLoadingNotifications) {
            socialRepository.loadMoreNotifications()
        }
        return true
    }

    fun openNotification(notification: SocialNotification, onOpenEventDetail: (String) -> Unit) {
        markNotificationRead(notification.id)
        when (notification.type) {
            "comment", "like_milestone" -> notification.eventId?.let { onOpenEventDetail(it) }
            "friend_request", "friend_accepted", "friend_added" -> selectTab(SocialTab.FRIENDS)
        }
    }

    fun setProfileFocus(focus: ProfileFocus) {
        _uiState.update { it.copy(profileFocus = focus, focusZone = SocialFocusZone.CONTENT) }
    }

    fun openMostPlayed(game: MostPlayedGame, onNavigateToGameDetail: (Int) -> Unit) {
        viewModelScope.launch {
            val localGame = gameRepository.getByIgdbId(game.igdbId.toLong())
            if (localGame != null) {
                onNavigateToGameDetail(localGame.id.toInt())
            } else {
                notificationManager.show(
                    title = NotificationText.Res(R.string.notif_social_game_not_in_library)
                )
            }
        }
    }

    fun loadProfile(userId: String? = null) {
        val effectiveUserId = userId ?: _uiState.value.connectedUser?.id
        socialRepository.requestUserProfile(effectiveUserId)
    }

    private suspend fun resolveLocalIgdbIds(igdbIds: List<Int>): Set<Int> {
        return igdbIds.filter { igdbId ->
            gameRepository.getByIgdbId(igdbId.toLong()) != null
        }.toSet()
    }

    fun setSocialOnlineStatus(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSocialOnlineStatusEnabled(enabled)
        }
    }

    fun setSocialShowNowPlaying(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSocialShowNowPlaying(enabled)
        }
    }

    fun setSocialNotifyFriendOnline(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSocialNotifyFriendOnline(enabled)
        }
    }

    fun setSocialNotifyFriendPlaying(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSocialNotifyFriendPlaying(enabled)
        }
    }

    fun setSocialSuppressNotificationsInGame(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSocialSuppressNotificationsInGame(enabled)
        }
    }

    fun loadNotifications() {
        socialRepository.requestNotifications()
    }

    fun markNotificationRead(id: String) {
        socialRepository.markNotificationRead(id)
    }

    fun markAllNotificationsRead() {
        socialRepository.markAllNotificationsRead()
    }

    fun toggleFavoriteFriend(friendId: String) {
        socialRepository.toggleFavoriteFriend(friendId)
    }

    fun acceptRequest(userId: String) {
        socialRepository.acceptFriend(userId)
    }

    fun declineRequest(userId: String) {
        socialRepository.removeFriend(userId)
    }

    fun cancelRequest(userId: String) {
        socialRepository.removeFriend(userId)
    }

    fun likeCurrentEvent() {
        val event = _uiState.value.focusedEvent
        Log.d(TAG, "likeCurrentEvent: event=${event?.id}, currentlyLiked=${event?.isLikedByMe}")
        event?.let { socialRepository.likeEvent(it.id) }
    }

    fun hideCurrentEvent() {
        val event = _uiState.value.focusedEvent
        Log.d(TAG, "hideCurrentEvent: event=${event?.id}")
        event?.let { socialRepository.hideEvent(it.id) }
    }

    fun reportCurrentEvent(reason: ReportReason) {
        val event = _uiState.value.focusedEvent
        Log.d(TAG, "reportCurrentEvent: event=${event?.id}, reason=${reason.value}")
        event?.let {
            if (socialRepository.reportEvent(it.id, reason.value)) {
                socialRepository.hideEvent(it.id)
            }
        }
    }

    fun showAvatarModal() {
        _uiState.update { it.copy(showAvatarModal = true, avatarModalFocusIndex = 0) }
    }

    val friendCode: StateFlow<FriendCode?> = socialRepository.friendCode

    fun showFriendCode() {
        _uiState.update { it.copy(showFriendCodeModal = true) }
        if (socialRepository.friendCode.value == null) socialRepository.requestFriendCode()
    }

    fun hideFriendCode() {
        _uiState.update { it.copy(showFriendCodeModal = false) }
    }

    fun regenerateFriendCode() {
        socialRepository.regenerateFriendCode()
    }

    fun hideAvatarModal() {
        _uiState.update { it.copy(showAvatarModal = false) }
    }

    fun moveAvatarModalFocus(delta: Int) {
        _uiState.update { state ->
            val count = state.avatarModalOptions.size
            state.copy(avatarModalFocusIndex = (state.avatarModalFocusIndex + delta).mod(count))
        }
    }

    fun confirmAvatarModal(onNavigateToAvatarEditor: () -> Unit) {
        val state = _uiState.value
        when (val option = state.avatarModalOptions.getOrNull(state.avatarModalFocusIndex)) {
            AvatarModalOption.EDIT_DOODLE -> {
                hideAvatarModal()
                onNavigateToAvatarEditor()
            }
            null -> hideAvatarModal()
            else -> confirmAvatarModalOption(option)
        }
    }

    fun confirmAvatarModalOption(option: AvatarModalOption) {
        when (option) {
            AvatarModalOption.EDIT_DOODLE -> hideAvatarModal()
            AvatarModalOption.USE_DOODLE -> {
                viewModelScope.launch { syncPreferencesRepository.setSocialAvatarUseDoodle(true) }
                hideAvatarModal()
            }
            AvatarModalOption.USE_INITIALS -> {
                viewModelScope.launch { syncPreferencesRepository.setSocialAvatarUseDoodle(false) }
                hideAvatarModal()
            }
        }
    }

    fun createInputHandler(
        onBack: () -> Unit,
        onOpenEventDetail: (String) -> Unit,
        onCreatePost: () -> Unit,
        onViewProfile: (String) -> Unit,
        onShareScreenshot: () -> Unit,
        onDrawerToggle: () -> Unit,
        onNavigateToGameDetail: (Int) -> Unit = {},
        onNavigateToSocialSettings: () -> Unit = {},
        onNavigateToAvatarEditor: () -> Unit = {}
    ): InputHandler = object : InputHandler {

        private fun focusedUserName(): String? = _uiState.value.focusedEvent?.user?.displayName
        private fun hasEvent(): Boolean = _uiState.value.focusedEvent != null
        private fun isCommunityMode(): Boolean = _uiState.value.feedMode == FeedMode.COMMUNITY
        private fun anyModalShowing(): Boolean = with(feedOptionsDelegate.state.value) {
            showOptionsModal || showReportReasonModal
        } || _uiState.value.showCommunitySearch || _uiState.value.showAvatarModal || _uiState.value.showFriendCodeModal

        private fun handled(moved: Boolean): InputResult = if (moved) InputResult.HANDLED else InputResult.UNHANDLED

        private fun moveInModal(delta: Int): InputResult? {
            val delegateState = feedOptionsDelegate.state.value
            val state = _uiState.value
            return when {
                state.showAvatarModal -> {
                    moveAvatarModalFocus(delta)
                    InputResult.HANDLED
                }
                state.showCommunitySearch -> {
                    when {
                        delta > 0 && state.communitySearchFieldFocused -> focusCommunitySearchList()
                        delta < 0 && !state.communitySearchFieldFocused && state.communitySearchFocusIndex == 0 ->
                            focusCommunitySearchField()
                        !state.communitySearchFieldFocused -> moveCommunitySearchFocus(delta)
                    }
                    InputResult.HANDLED
                }
                delegateState.showReportReasonModal -> {
                    feedOptionsDelegate.moveReportReasonFocus(delta)
                    InputResult.HANDLED
                }
                delegateState.showOptionsModal -> {
                    feedOptionsDelegate.moveOptionsFocus(delta, focusedUserName(), hasEvent(), isCommunityMode())
                    InputResult.HANDLED
                }
                else -> null
            }
        }

        private fun move(direction: NavDirection): InputResult {
            val state = _uiState.value
            if (state.focusZone == SocialFocusZone.STRIP) {
                return when (direction) {
                    NavDirection.LEFT -> handled(switchTab(-1))
                    NavDirection.RIGHT -> handled(switchTab(1))
                    NavDirection.DOWN -> {
                        enterTabContent()
                        InputResult.HANDLED
                    }
                    NavDirection.UP -> InputResult.UNHANDLED
                }
            }
            return when (state.selectedTab) {
                SocialTab.FEED -> moveFeed(state, direction)
                SocialTab.FRIENDS -> moveFriends(state, direction)
                SocialTab.NOTIFICATIONS -> moveAlerts(state, direction)
                SocialTab.PROFILE -> moveProfile(state, direction)
            }
        }

        private fun toZone(zone: SocialFocusZone): InputResult {
            setZone(zone)
            return InputResult.HANDLED
        }

        private fun moveFeed(state: SocialUiState, direction: NavDirection): InputResult {
            if (state.focusZone == SocialFocusZone.RAIL) {
                return when (direction) {
                    NavDirection.UP -> if (moveRailFocus(-1)) InputResult.HANDLED else toZone(SocialFocusZone.STRIP)
                    NavDirection.DOWN -> {
                        moveRailFocus(1)
                        InputResult.HANDLED
                    }
                    NavDirection.RIGHT ->
                        if (state.visibleFeedEvents.isEmpty()) InputResult.HANDLED else toZone(SocialFocusZone.CONTENT)
                    NavDirection.LEFT -> InputResult.UNHANDLED
                }
            }
            return when (direction) {
                NavDirection.UP -> if (moveFocus(-1)) InputResult.HANDLED else toZone(SocialFocusZone.STRIP)
                NavDirection.DOWN -> {
                    moveFocus(1)
                    InputResult.HANDLED
                }
                NavDirection.LEFT -> toZone(SocialFocusZone.RAIL)
                NavDirection.RIGHT -> InputResult.UNHANDLED
            }
        }

        private fun moveFriends(state: SocialUiState, direction: NavDirection): InputResult {
            if (state.focusZone == SocialFocusZone.PEEK) {
                val result = peekNavigate(state.peekFocus, direction, state.peekRows)
                _uiState.update {
                    it.copy(
                        peekFocus = result.focus,
                        focusZone = if (result.leave) SocialFocusZone.CONTENT else it.focusZone
                    )
                }
                return InputResult.HANDLED
            }
            return when (direction) {
                NavDirection.UP -> if (moveFriendFocus(-1)) InputResult.HANDLED else toZone(SocialFocusZone.STRIP)
                NavDirection.DOWN -> {
                    moveFriendFocus(1)
                    InputResult.HANDLED
                }
                NavDirection.RIGHT -> {
                    enterPeek()
                    InputResult.HANDLED
                }
                NavDirection.LEFT -> InputResult.UNHANDLED
            }
        }

        private fun moveAlerts(state: SocialUiState, direction: NavDirection): InputResult {
            if (state.focusZone == SocialFocusZone.HEADER) {
                return when (direction) {
                    NavDirection.UP -> toZone(SocialFocusZone.STRIP)
                    NavDirection.DOWN ->
                        if (state.notifications.isEmpty()) InputResult.HANDLED else toZone(SocialFocusZone.CONTENT)
                    else -> InputResult.UNHANDLED
                }
            }
            return when (direction) {
                NavDirection.UP -> when {
                    moveNotificationFocus(-1) -> InputResult.HANDLED
                    state.unreadCount > 0 -> toZone(SocialFocusZone.HEADER)
                    else -> toZone(SocialFocusZone.STRIP)
                }
                NavDirection.DOWN -> {
                    moveNotificationFocus(1)
                    InputResult.HANDLED
                }
                else -> InputResult.UNHANDLED
            }
        }

        private fun moveProfile(state: SocialUiState, direction: NavDirection): InputResult {
            val result = profileNavigate(
                focus = state.profileFocus,
                direction = direction,
                actionCount = PROFILE_ACTION_COUNT,
                stops = state.profileStopList,
                shelfCount = state.userProfile?.mostPlayed?.size ?: 0
            )
            return when (result.exit) {
                NavDirection.UP -> toZone(SocialFocusZone.STRIP)
                null -> {
                    _uiState.update { it.copy(profileFocus = result.focus) }
                    InputResult.HANDLED
                }
                else -> InputResult.UNHANDLED
            }
        }

        override fun onUp(): InputResult = moveInModal(-1) ?: move(NavDirection.UP)

        override fun onDown(): InputResult = moveInModal(1) ?: move(NavDirection.DOWN)

        override fun onLeft(): InputResult {
            if (anyModalShowing()) return InputResult.HANDLED
            return move(NavDirection.LEFT)
        }

        override fun onRight(): InputResult {
            if (anyModalShowing()) return InputResult.HANDLED
            return move(NavDirection.RIGHT)
        }

        private fun confirmModal(): Boolean {
            val state = _uiState.value
            if (state.showAvatarModal) {
                confirmAvatarModal(onNavigateToAvatarEditor)
                return true
            }
            if (state.showCommunitySearch) {
                if (state.communitySearchFieldFocused) {
                    openCommunitySearchKeyboard()
                } else {
                    val item = state.communitySearchResults.getOrNull(state.communitySearchFocusIndex)
                    item?.igdbId?.let {
                        toggleCommunityFollow(it)
                        hideCommunitySearch()
                    }
                }
                return true
            }
            val delegateState = feedOptionsDelegate.state.value
            if (delegateState.showReportReasonModal) {
                val reason = feedOptionsDelegate.resolveReportReason()
                feedOptionsDelegate.hideReportReasonModal()
                reportCurrentEvent(reason)
                return true
            }
            if (delegateState.showOptionsModal) {
                val focusedEvent = state.focusedEvent
                val selectedOption = feedOptionsDelegate.resolveOptionAction(
                    focusedEvent?.user?.displayName,
                    focusedEvent != null,
                    isCommunityMode()
                )
                feedOptionsDelegate.hideOptionsModal()
                when (selectedOption) {
                    FeedOption.CREATE_POST -> onCreatePost()
                    FeedOption.FIND_COMMUNITIES -> showCommunitySearch()
                    FeedOption.VIEW_PROFILE -> focusedEvent?.user?.id?.let { onViewProfile(it) }
                    FeedOption.SHARE_SCREENSHOT -> onShareScreenshot()
                    FeedOption.REPORT_POST -> feedOptionsDelegate.showReportReasonModal()
                    FeedOption.HIDE_POST -> hideCurrentEvent()
                    null -> {}
                }
                return true
            }
            return false
        }

        private fun confirmProfile(state: SocialUiState) {
            val stops = state.profileStopList
            val focus = normalizeProfileFocus(
                state.profileFocus, PROFILE_ACTION_COUNT, stops, state.userProfile?.mostPlayed?.size ?: 0
            )
            if (focus.onActions) {
                when (focus.actionIndex) {
                    0 -> showAvatarModal()
                    1 -> showFriendCode()
                    else -> onNavigateToSocialSettings()
                }
                return
            }
            when (val stop = stops.getOrNull(focus.stopIndex)) {
                ProfileStop.Shelf -> state.userProfile?.mostPlayed?.getOrNull(focus.shelfIndex)
                    ?.let { openMostPlayed(it, onNavigateToGameDetail) }
                is ProfileStop.Post -> state.ownPosts.getOrNull(stop.index)?.let { onOpenEventDetail(it.id) }
                ProfileStop.Graph, null -> {}
            }
        }

        override fun onConfirm(): InputResult {
            if (confirmModal()) return InputResult.HANDLED
            val state = _uiState.value
            if (state.focusZone == SocialFocusZone.STRIP) {
                enterTabContent()
                return InputResult.HANDLED
            }
            when (state.selectedTab) {
                SocialTab.FEED ->
                    if (state.focusZone == SocialFocusZone.RAIL) {
                        state.focusedRailItem?.let { activateRailItem(it, onCreatePost, onViewProfile) }
                    } else {
                        state.focusedEvent?.let { onOpenEventDetail(it.id) }
                    }
                SocialTab.FRIENDS ->
                    if (state.focusZone == SocialFocusZone.PEEK) {
                        peekStopAt(state.peekFocus, state.peekRows)?.let { activatePeekStop(it, onViewProfile) }
                    } else {
                        enterPeek()
                    }
                SocialTab.NOTIFICATIONS ->
                    if (state.focusZone == SocialFocusZone.HEADER) {
                        markAllNotificationsRead()
                    } else {
                        state.focusedNotification?.let { openNotification(it, onOpenEventDetail) }
                    }
                SocialTab.PROFILE -> confirmProfile(state)
            }
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            if (_uiState.value.showAvatarModal) {
                hideAvatarModal()
                return InputResult.HANDLED
            }
            if (_uiState.value.showCommunitySearch) {
                hideCommunitySearch()
                return InputResult.HANDLED
            }
            val delegateState = feedOptionsDelegate.state.value
            if (delegateState.showReportReasonModal) {
                feedOptionsDelegate.hideReportReasonModal()
                return InputResult.HANDLED
            }
            if (delegateState.showOptionsModal) {
                feedOptionsDelegate.hideOptionsModal()
                return InputResult.HANDLED
            }
            if (_uiState.value.focusZone == SocialFocusZone.PEEK) {
                setZone(SocialFocusZone.CONTENT)
                return InputResult.HANDLED
            }
            onBack()
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult {
            if (anyModalShowing()) return InputResult.HANDLED
            onDrawerToggle()
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            if (anyModalShowing()) return InputResult.HANDLED
            val state = _uiState.value
            return when (state.selectedTab) {
                SocialTab.FEED -> {
                    if (state.focusZone != SocialFocusZone.CONTENT) return InputResult.UNHANDLED
                    likeCurrentEvent()
                    InputResult.HANDLED
                }
                SocialTab.FRIENDS -> {
                    val row = state.focusedFriendEntry?.takeIf { it.kind == FriendRowKind.FRIEND }
                        ?: return InputResult.UNHANDLED
                    toggleFavoriteFriend(row.friend.id)
                    InputResult.HANDLED
                }
                else -> InputResult.UNHANDLED
            }
        }

        override fun onSelect(): InputResult {
            if (anyModalShowing()) return InputResult.HANDLED
            if (_uiState.value.selectedTab != SocialTab.FEED) return InputResult.UNHANDLED
            feedOptionsDelegate.showOptionsModal()
            return InputResult.HANDLED
        }

        override fun onContextMenu(): InputResult {
            if (anyModalShowing()) return InputResult.HANDLED
            val state = _uiState.value
            if (state.selectedTab != SocialTab.NOTIFICATIONS || state.unreadCount == 0) return InputResult.UNHANDLED
            markAllNotificationsRead()
            return InputResult.HANDLED
        }

        private val quickNavigationOn: Boolean get() = quickNavigation.enabled.value

        override fun onPrevSection(): InputResult = shoulderOrTrigger(onShoulder = true, direction = -1)

        override fun onNextSection(): InputResult = shoulderOrTrigger(onShoulder = true, direction = 1)

        override fun onPrevTrigger(): InputResult = shoulderOrTrigger(onShoulder = false, direction = -1)

        override fun onNextTrigger(): InputResult = shoulderOrTrigger(onShoulder = false, direction = 1)

        private fun shoulderOrTrigger(onShoulder: Boolean, direction: Int): InputResult = when {
            anyModalShowing() -> InputResult.HANDLED
            onShoulder != quickNavigationOn -> tabStep(direction)
            else -> InputResult.UNHANDLED
        }

        private fun tabStep(direction: Int): InputResult {
            if (!anyModalShowing()) switchTab(direction)
            return InputResult.HANDLED
        }
    }
}
