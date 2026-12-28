package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.MostPlayedGame
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.UserProfileData
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneRepository
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.screens.social.milestones.ProfileMilestones
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val RELATIONSHIP_FRIEND = UserProfileData.RELATIONSHIP_FRIEND
private const val RELATIONSHIP_NONE = UserProfileData.RELATIONSHIP_NONE

data class UserProfileUiState(
    val profile: UserProfileData? = null,
    val isLoading: Boolean = true,
    val focus: ProfileFocus = ProfileFocus(),
    val actionsOnTop: Boolean = false,
    val posts: List<FeedEventDto> = emptyList(),
    val error: String? = null,
    val localIgdbIds: Set<Int> = emptySet(),
    val localUserId: String? = null,
    val localAvatarDoodle: String? = null,
    val friendAvatarPng: String? = null,
    val isMissing: Boolean = false,
    val milestones: MilestoneList? = null
) {
    val isOwn: Boolean get() = profile != null && profile.user.id == localUserId

    val ownAvatarDoodle: String?
        get() = localAvatarDoodle.takeIf { isOwn }

    val actionCount: Int
        get() = when (profile?.relationship) {
            RELATIONSHIP_FRIEND, RELATIONSHIP_NONE -> 1
            else -> 0
        }

    val stops: List<ProfileStop>
        get() = profileStops(
            mostPlayedCount = profile?.mostPlayed?.size ?: 0,
            hasGraph = profile?.dailyPlaytime?.any { it.hours > 0 } == true,
            postCount = posts.size,
            hasMilestones = milestones != null
        )
}

@HiltViewModel
class UserProfileViewModel @Inject constructor(
    private val socialRepository: SocialRepository,
    private val gameRepository: GameRepository,
    val notificationManager: NotificationManager,
    syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val milestoneRepository: MilestoneRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val userId: String = savedStateHandle["userId"] ?: ""

    private val _uiState = MutableStateFlow(UserProfileUiState())
    val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            syncPreferencesRepository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        localUserId = prefs.socialUserId,
                        localAvatarDoodle = prefs.socialAvatarDoodle.takeIf { prefs.socialAvatarUseDoodle }
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(milestoneRepository.own, milestoneRepository.friends, _uiState.map { it.localUserId }) { own, friends, ownId ->
                if (userId == ownId) own?.list else friends[userId].takeIf { own != null }
            }.distinctUntilChanged().collect { list -> _uiState.update { it.copy(milestones = list) } }
        }
        viewModelScope.launch {
            combine(milestoneRepository.own, _uiState.map { it.localUserId }) { own, ownId ->
                own?.isLive == true && ownId != null && ownId != userId
            }.distinctUntilChanged().collect { canAsk -> if (canAsk) milestoneRepository.requestFriend(userId) }
        }
        viewModelScope.launch {
            socialRepository.isProfileMissing.collect { missing -> _uiState.update { it.copy(isMissing = missing) } }
        }
        viewModelScope.launch {
            socialRepository.isLoadingProfile.drop(1).filterNot { it }.collect { _uiState.update { it.copy(isLoading = false) } }
        }
        viewModelScope.launch {
            socialRepository.friends.collect { friends ->
                val png = friends.firstOrNull { it.id == userId }?.quayPassAvatar
                _uiState.update { it.copy(friendAvatarPng = png) }
            }
        }
        viewModelScope.launch {
            socialRepository.feedEvents.collect { events ->
                val posts = events.filter { it.userId == userId }
                _uiState.update { it.copy(posts = posts) }
            }
        }
        viewModelScope.launch {
            socialRepository.connectionState.collect { state ->
                if (state !is SocialConnectionState.Connected) {
                    _uiState.update { it.copy(isLoading = false) }
                } else if (_uiState.value.profile == null) {
                    loadProfile()
                }
            }
        }
        viewModelScope.launch {
            socialRepository.userProfile.collect { profile ->
                if (profile != null && profile.user.id == userId) {
                    val igdbIds = profile.mostPlayed.map { it.igdbId }
                        .filter { gameRepository.getByIgdbId(it.toLong()) != null }
                        .toSet()
                    _uiState.update {
                        it.copy(
                            profile = profile,
                            isLoading = false,
                            localIgdbIds = igdbIds
                        )
                    }
                }
            }
        }
    }

    fun loadProfile() {
        _uiState.update { it.copy(isLoading = true) }
        if (!socialRepository.requestUserProfile(userId)) {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun setActionsOnTop(onTop: Boolean) {
        _uiState.update { it.copy(actionsOnTop = onTop) }
    }

    fun setFocus(focus: ProfileFocus) {
        _uiState.update { it.copy(focus = focus) }
    }

    private fun move(direction: NavDirection): InputResult {
        _uiState.update { state ->
            val result = profileNavigate(
                focus = state.focus,
                direction = direction,
                actionCount = state.actionCount,
                stops = state.stops,
                shelfCount = state.profile?.mostPlayed?.size ?: 0,
                actionsOnTop = state.actionsOnTop
            )
            state.copy(focus = result.focus)
        }
        return InputResult.HANDLED
    }

    fun toggleFavorite() {
        val profile = _uiState.value.profile ?: return
        if (profile.relationship != RELATIONSHIP_FRIEND) return
        if (!socialRepository.toggleFavoriteFriend(userId)) return
        _uiState.update {
            it.copy(
                profile = it.profile?.copy(isFavorite = !profile.isFavorite)
            )
        }
    }

    fun sendFriendRequest() {
        val profile = _uiState.value.profile ?: return
        if (profile.relationship != RELATIONSHIP_NONE) return
        socialRepository.sendFriendRequest(userId)
    }

    fun runRelationshipAction(): Boolean {
        when (_uiState.value.profile?.relationship) {
            RELATIONSHIP_FRIEND -> toggleFavorite()
            RELATIONSHIP_NONE -> sendFriendRequest()
            else -> return false
        }
        return true
    }

    fun openGame(game: MostPlayedGame, onNavigateToGameDetail: (Int) -> Unit) {
        viewModelScope.launch {
            val localId = gameRepository.getByIgdbId(game.igdbId.toLong())?.id
            if (localId != null) {
                onNavigateToGameDetail(localId.toInt())
            } else {
                notificationManager.show(
                    title = NotificationText.Res(R.string.notif_userprofile_game_not_in_library_input)
                )
            }
        }
    }

    fun createInputHandler(
        onBack: () -> Unit,
        onNavigateToGameDetail: (Int) -> Unit,
        onOpenPost: (String) -> Unit,
        onOpenMilestones: () -> Unit
    ): InputHandler = object : InputHandler {

        override fun onUp(): InputResult = move(NavDirection.UP)

        override fun onDown(): InputResult = move(NavDirection.DOWN)

        override fun onLeft(): InputResult = move(NavDirection.LEFT)

        override fun onRight(): InputResult = move(NavDirection.RIGHT)

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            val stops = state.stops
            val focus = normalizeProfileFocus(state.focus, state.actionCount, stops, state.profile?.mostPlayed?.size ?: 0)
            if (focus.onActions) {
                runRelationshipAction()
                return InputResult.HANDLED
            }
            when (val stop = stops.getOrNull(focus.stopIndex)) {
                ProfileStop.Milestones -> onOpenMilestones()
                ProfileStop.Shelf -> state.profile?.mostPlayed?.getOrNull(focus.shelfIndex)
                    ?.let { openGame(it, onNavigateToGameDetail) }
                is ProfileStop.Post -> state.posts.getOrNull(stop.index)?.let { onOpenPost(it.id) }
                ProfileStop.Graph, null -> {}
            }
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult =
            if (runRelationshipAction()) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onBack(): InputResult {
            onBack()
            return InputResult.HANDLED
        }
    }
}

@Composable
fun UserProfileScreen(
    userId: String,
    onBack: () -> Unit,
    onNavigateToGameDetail: (Int) -> Unit = {},
    onOpenPost: (String) -> Unit = {},
    onOpenMilestones: () -> Unit = {},
    viewModel: UserProfileViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onNavigateToGameDetail, onOpenPost, onOpenMilestones) {
        viewModel.createInputHandler(
            onBack = onBack,
            onNavigateToGameDetail = onNavigateToGameDetail,
            onOpenPost = onOpenPost,
            onOpenMilestones = onOpenMilestones
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_USER_PROFILE)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_USER_PROFILE)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(userId) {
        viewModel.loadProfile()
    }

    val uiState by viewModel.uiState.collectAsState()
    val profile = uiState.profile
    val tokens = ComponentDefaults.Social

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sideWidth = if (maxWidth >= tokens.wideMinWidthDp.dp) tokens.sideWidthDp.dp else tokens.sideNarrowWidthDp.dp
        val hasPane = maxWidth >= tokens.paneMinWidthDp.dp
        val actionsOnTop = isShortScreen()
        LaunchedEffect(actionsOnTop) { viewModel.setActionsOnTop(actionsOnTop) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = tokens.edgeInsetDp.dp,
                    end = tokens.edgeInsetDp.dp,
                    top = tokens.topInsetDp.dp,
                    bottom = withNavBarClearance(0.dp)
                ),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            IconActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.social_userprofile_hint_back),
                onClick = onBack
            )
            when {
                uiState.isLoading && profile == null ->
                    SocialMessage(title = stringResource(R.string.social_profile_loading), busy = true)
                profile == null -> SocialMessage(
                    title = stringResource(
                        if (uiState.isMissing) R.string.social_profile_missing else R.string.social_profile_unavailable_offline
                    )
                )
                else -> ProfileLayout(
                    user = profile.user,
                    profile = profile,
                    posts = uiState.posts,
                    focus = uiState.focus,
                    focused = true,
                    actions = when (profile.relationship) {
                        RELATIONSHIP_FRIEND -> listOf(
                            ProfileAction(
                                label = stringResource(
                                    if (profile.isFavorite) R.string.social_peek_remove_favorite else R.string.social_peek_add_favorite
                                ),
                                icon = if (profile.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                onClick = viewModel::toggleFavorite
                            )
                        )
                        RELATIONSHIP_NONE -> listOf(
                            ProfileAction(
                                label = stringResource(R.string.social_userprofile_add_friend),
                                icon = Icons.Default.PersonAdd,
                                onClick = viewModel::sendFriendRequest
                            )
                        )
                        else -> emptyList()
                    },
                    sideWidth = sideWidth,
                    hasPane = hasPane,
                    onFocus = viewModel::setFocus,
                    onOpenGame = { viewModel.openGame(it, onNavigateToGameDetail) },
                    onOpenPost = onOpenPost,
                    avatar = ProfileAvatar(doodle = uiState.ownAvatarDoodle, pngBase64 = uiState.friendAvatarPng),
                    milestones = uiState.milestones?.let { ProfileMilestones(it, isOwn = uiState.isOwn, onOpen = onOpenMilestones) }
                )
            }
        }
    }
}
