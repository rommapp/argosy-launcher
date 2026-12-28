package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.ui.components.FooterHintItem
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.components.FooterHintsWithState
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.components.friends.messageRes
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
fun SocialScreen(
    onBack: () -> Unit,
    onDrawerToggle: () -> Unit,
    onOpenEventDetail: (String) -> Unit = {},
    onCreatePost: () -> Unit = {},
    onViewProfile: (String) -> Unit = {},
    onNavigateToGameDetail: (Int) -> Unit = {},
    onNavigateToSocialSettings: () -> Unit = {},
    onNavigateToAvatarEditor: () -> Unit = {},
    viewModel: SocialViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onDrawerToggle, onOpenEventDetail, onCreatePost, onViewProfile, onNavigateToGameDetail, onNavigateToSocialSettings, onNavigateToAvatarEditor) {
        viewModel.createInputHandler(
            onBack = onBack,
            onOpenEventDetail = onOpenEventDetail,
            onCreatePost = onCreatePost,
            onViewProfile = onViewProfile,
            onShareScreenshot = {
                viewModel.notificationManager.show(
                    title = NotificationText.Res(R.string.notif_social_share_screenshot_soon_quickaction)
                )
            },
            onDrawerToggle = onDrawerToggle,
            onNavigateToGameDetail = onNavigateToGameDetail,
            onNavigateToSocialSettings = onNavigateToSocialSettings,
            onNavigateToAvatarEditor = onNavigateToAvatarEditor
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SOCIAL)
                if (viewModel.uiState.value.isConnected) {
                    viewModel.refresh()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SOCIAL)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val optionsState by viewModel.feedOptionsDelegate.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.launchEvents.collect { event ->
            when (event) {
                is SocialLaunchEvent.LaunchError -> {
                    viewModel.notificationManager.show(
                        title = NotificationText.Raw(event.message),
                        type = com.nendo.argosy.core.notification.NotificationType.ERROR
                    )
                }
            }
        }
    }

    LaunchedEffect(uiState.isConnected) {
        if (uiState.isConnected && uiState.activeFeedEvents.isEmpty()) {
            viewModel.loadFeed()
        }
    }

    LaunchedEffect(uiState.selectedTab) {
        if (uiState.selectedTab == SocialTab.NOTIFICATIONS && uiState.isConnected && uiState.notifications.isEmpty()) {
            viewModel.loadNotifications()
        }
    }

    LaunchedEffect(uiState.selectedTab, uiState.isConnected) {
        if (uiState.selectedTab == SocialTab.PROFILE && uiState.isConnected) {
            val needsLoad = uiState.userProfile == null ||
                uiState.userProfile?.user?.id != uiState.connectedUser?.id
            if (needsLoad) viewModel.loadProfile()
        }
    }

    val focusedEvent = uiState.focusedEvent
    val tokens = ComponentDefaults.Social

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sideWidth = if (maxWidth >= tokens.wideMinWidthDp.dp) tokens.sideWidthDp.dp else tokens.sideNarrowWidthDp.dp
        val listWidth = if (maxWidth >= tokens.wideMinWidthDp.dp) tokens.friendsListWidthDp.dp else tokens.friendsListNarrowWidthDp.dp
        val hasPane = maxWidth >= tokens.paneMinWidthDp.dp
        val actionsOnTop = isShortScreen()
        LaunchedEffect(actionsOnTop) { viewModel.setProfileActionsOnTop(actionsOnTop) }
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
            SocialTabStrip(
                selectedTab = uiState.selectedTab,
                focused = uiState.focusZone == SocialFocusZone.STRIP,
                unreadCount = uiState.unreadCount,
                onTabSelected = viewModel::selectTab
            )

            Box(modifier = Modifier.weight(1f)) {
                val connection = uiState.connectionState
                when {
                    connection is SocialConnectionState.Connecting ->
                        SocialMessage(title = stringResource(R.string.social_feed_loading_connecting), busy = true)
                    connection is SocialConnectionState.Failed ->
                        SocialMessage(
                            title = connection.failure?.let { stringResource(it.messageRes) }
                                ?: stringResource(R.string.social_error_prefix, connection.reason)
                        )
                    connection !is SocialConnectionState.Connected -> SocialMessage(
                        title = stringResource(R.string.social_notconnected_title),
                        body = stringResource(R.string.social_notconnected_body)
                    )
                    else -> when (uiState.selectedTab) {
                        SocialTab.FEED -> FeedTab(
                            uiState = uiState,
                            sideWidth = sideWidth,
                            showRail = hasPane || uiState.focusZone == SocialFocusZone.RAIL,
                            showFeed = hasPane || uiState.focusZone != SocialFocusZone.RAIL,
                            onRailItem = { item ->
                                viewModel.focusRailItem(item)
                                viewModel.activateRailItem(item, onCreatePost, onViewProfile)
                            },
                            onOpenEvent = { index, id ->
                                viewModel.focusFeedEvent(index)
                                onOpenEventDetail(id)
                            },
                            onViewProfile = onViewProfile
                        )
                        SocialTab.FRIENDS -> FriendsTabContent(
                            rows = uiState.friendRows,
                            peekInfo = uiState.friendPeek,
                            focusedIndex = uiState.focusedFriendIndex,
                            listFocused = uiState.focusZone == SocialFocusZone.CONTENT,
                            peekFocused = uiState.focusZone == SocialFocusZone.PEEK,
                            peekFocus = uiState.peekFocus,
                            peekRows = uiState.peekRows,
                            joinable = uiState.focusedFriendEntry?.friend?.id in uiState.joinableFriendIds,
                            listWidth = listWidth,
                            hasPane = hasPane,
                            onFocusRow = viewModel::focusFriend,
                            onPeekStop = { index, stop ->
                                viewModel.focusFriend(index)
                                viewModel.activatePeekStop(stop, onViewProfile)
                            },
                            netplayPreflight = { session -> viewModel.runNetplayPreflight(session) },
                            onJoinableChanged = viewModel::reportFriendNetplayJoinable
                        )
                        SocialTab.NOTIFICATIONS -> if (uiState.isLoadingNotifications && uiState.notifications.isEmpty()) {
                            SocialMessage(title = stringResource(R.string.social_notifications_loading), busy = true)
                        } else {
                            NotificationsTabContent(
                                notifications = uiState.notifications,
                                unreadCount = uiState.unreadCount,
                                focusedIndex = uiState.focusedNotificationIndex,
                                listFocused = uiState.focusZone == SocialFocusZone.CONTENT,
                                headerFocused = uiState.focusZone == SocialFocusZone.HEADER,
                                onReadAll = viewModel::markAllNotificationsRead,
                                onNotificationTap = { viewModel.openNotification(it, onOpenEventDetail) }
                            )
                        }
                        SocialTab.PROFILE -> ProfileTabContent(
                            uiState = uiState,
                            sideWidth = sideWidth,
                            hasPane = hasPane,
                            onEditAvatar = viewModel::showAvatarModal,
                            onFriendCode = viewModel::showFriendCode,
                            onSettings = onNavigateToSocialSettings,
                            onFocus = viewModel::setProfileFocus,
                            onOpenGame = { viewModel.openMostPlayed(it, onNavigateToGameDetail) },
                            onOpenPost = onOpenEventDetail
                        )
                    }
                }
            }
        }
    }

    val likeHint = stringResource(
        if (focusedEvent?.isLikedByMe == true) R.string.social_feed_hint_unlike else R.string.social_feed_hint_like
    )
    val showLikeHint = uiState.isConnected && uiState.selectedTab == SocialTab.FEED &&
        uiState.focusZone == SocialFocusZone.CONTENT && focusedEvent != null
    FooterHintsWithState(
        hints = remember(showLikeHint, likeHint) {
            if (showLikeHint) listOf(FooterHintItem(InputButton.Y, likeHint)) else emptyList()
        },
        onHintClick = { button -> if (button == InputButton.Y) viewModel.likeCurrentEvent() }
    )

    if (uiState.showAvatarModal) {
        AvatarOptionsModal(
            options = uiState.avatarModalOptions,
            focusIndex = uiState.avatarModalFocusIndex,
            onAction = { option ->
                when (option) {
                    AvatarModalOption.EDIT_DOODLE -> {
                        viewModel.hideAvatarModal()
                        onNavigateToAvatarEditor()
                    }
                    else -> viewModel.confirmAvatarModalOption(option)
                }
            },
            onDismiss = { viewModel.hideAvatarModal() }
        )
    }

    if (uiState.showFriendCodeModal) {
        val friendCode by viewModel.friendCode.collectAsState()
        com.nendo.argosy.ui.components.friends.FriendCodeModal(
            code = friendCode?.code,
            url = friendCode?.url,
            onRegenerate = viewModel::regenerateFriendCode,
            onDismiss = viewModel::hideFriendCode
        )
    }

    if (optionsState.showOptionsModal) {
        FeedOptionsModal(
            focusIndex = optionsState.optionsModalFocusIndex,
            userName = focusedEvent?.profileName,
            hasEvent = focusedEvent != null,
            isCommunityMode = uiState.feedMode == FeedMode.COMMUNITY,
            onAction = { option ->
                viewModel.feedOptionsDelegate.hideOptionsModal()
                when (option) {
                    FeedOption.CREATE_POST -> onCreatePost()
                    FeedOption.FIND_COMMUNITIES -> viewModel.showCommunitySearch()
                    FeedOption.VIEW_PROFILE -> focusedEvent?.user?.profileId?.let { onViewProfile(it) }
                    FeedOption.SHARE_SCREENSHOT -> {
                        viewModel.notificationManager.show(
                            title = NotificationText.Res(R.string.notif_social_share_screenshot_soon_feedmenu)
                        )
                    }
                    FeedOption.REPORT_POST -> viewModel.feedOptionsDelegate.showReportReasonModal()
                    FeedOption.HIDE_POST -> viewModel.hideCurrentEvent()
                }
            },
            onDismiss = { viewModel.feedOptionsDelegate.hideOptionsModal() }
        )
    }

    if (optionsState.showReportReasonModal) {
        ReportReasonModal(
            focusIndex = optionsState.reportReasonFocusIndex,
            onReasonSelect = { reason ->
                viewModel.feedOptionsDelegate.hideReportReasonModal()
                viewModel.reportCurrentEvent(reason)
                viewModel.notificationManager.show(
                    title = NotificationText.Res(R.string.notif_social_post_reported)
                )
            },
            onDismiss = { viewModel.feedOptionsDelegate.hideReportReasonModal() }
        )
    }

    if (uiState.showCommunitySearch) {
        val following = stringResource(R.string.social_communitysearch_following)
        val follow = stringResource(R.string.social_communitysearch_follow)
        GamePickerModal(
            title = stringResource(R.string.social_communitysearch_modal_title),
            placeholder = stringResource(R.string.social_communitysearch_placeholder),
            query = uiState.communitySearchQuery,
            results = uiState.communitySearchResults,
            focusIndex = uiState.communitySearchFocusIndex,
            searchFocused = uiState.communitySearchFieldFocused,
            keyboardOpen = uiState.communitySearchKeyboardOpen,
            onQueryChange = viewModel::updateCommunitySearchQuery,
            onOpenKeyboard = viewModel::openCommunitySearchKeyboard,
            onCloseKeyboard = viewModel::closeCommunitySearchKeyboard,
            onSelectIndex = { index ->
                uiState.communitySearchResults.getOrNull(index)?.igdbId?.let { igdbId ->
                    viewModel.toggleCommunityFollow(igdbId)
                    viewModel.hideCommunitySearch()
                }
            },
            onDismiss = viewModel::hideCommunitySearch,
            emptyLabel = stringResource(R.string.social_communitysearch_no_results),
            valueFor = { item ->
                item.igdbId?.let { id -> if (uiState.communityFollows.any { it.igdbGameId == id }) following else follow }
            }
        )
    }
}

@Composable
private fun SocialTabStrip(
    selectedTab: SocialTab,
    focused: Boolean,
    unreadCount: Int,
    onTabSelected: (SocialTab) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier.fillMaxWidth().height(ComponentDefaults.Social.stripHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SocialTab.entries.forEach { tab ->
            val isSelected = tab == selectedTab
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSelected) pageCardFill() else androidx.compose.ui.graphics.Color.Transparent, shape)
                    .argosyFocusIndicators(focused = focused && isSelected, indicators = FocusIndicators.TabRow, shape = shape)
                    .clip(shape)
                    .clickableNoFocus { onTabSelected(tab) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(
                        when (tab) {
                            SocialTab.FEED -> R.string.social_tabbar_feed
                            SocialTab.FRIENDS -> R.string.social_tabbar_friends
                            SocialTab.NOTIFICATIONS -> R.string.social_tabbar_alerts
                            SocialTab.PROFILE -> R.string.social_tabbar_profile
                        }
                    ),
                    style = type.body.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold),
                    color = if (isSelected) theme.textPrimary else theme.textFaint,
                    maxLines = 1
                )
                if (tab == SocialTab.NOTIFICATIONS && unreadCount > 0) {
                    CountBadge(
                        text = if (unreadCount > 99) stringResource(R.string.social_tabbar_unread_overflow) else unreadCount.toString()
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedTab(
    uiState: SocialUiState,
    sideWidth: Dp,
    showRail: Boolean,
    showFeed: Boolean,
    onRailItem: (FeedRailItem) -> Unit,
    onOpenEvent: (Int, String) -> Unit,
    onViewProfile: (String) -> Unit
) {
    val events = remember(uiState.activeFeedEvents, uiState.feedFilter) { uiState.visibleFeedEvents }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val focusIndex = uiState.feedFocusIndex

    LaunchedEffect(focusIndex, uiState.feedMode, uiState.feedFilter) {
        if (focusIndex in events.indices) listState.scrollToItemCentered(focusIndex, animate = !reduced)
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.Social.columnGapDp.dp)) {
        if (showRail) {
            FeedRail(
                uiState = uiState,
                modifier = if (showFeed) Modifier.width(sideWidth) else Modifier.weight(1f),
                onRailItem = onRailItem
            )
        }
        if (showFeed) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when {
                    uiState.activeFeedLoading && events.isEmpty() -> SocialMessage(
                        title = stringResource(
                            if (uiState.feedMode == FeedMode.COMMUNITY) R.string.social_feed_loading_community
                            else R.string.social_feed_loading_friends
                        ),
                        busy = true
                    )
                    events.isEmpty() -> SocialMessage(
                        title = stringResource(R.string.social_emptyfeed_title),
                        body = stringResource(
                            if (uiState.feedMode == FeedMode.COMMUNITY) R.string.social_emptyfeed_body_community
                            else R.string.social_emptyfeed_body_friends
                        )
                    )
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().scrollEdgeFade(listState),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                        contentPadding = PaddingValues(bottom = Dimens.spacingXl)
                    ) {
                        itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
                            PostCard(
                                event = event,
                                focused = uiState.focusZone == SocialFocusZone.CONTENT && index == focusIndex,
                                onClick = { onOpenEvent(index, event.id) },
                                onPosterClick = onViewProfile
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun railKey(item: FeedRailItem): String = when (item) {
    FeedRailItem.CreatePost -> "rail_create"
    is FeedRailItem.Show -> "rail_show_${item.mode.name}"
    is FeedRailItem.Posts -> "rail_posts_${item.filter.name}"
    FeedRailItem.FindCommunities -> "rail_find"
    is FeedRailItem.Playing -> "rail_playing_${item.friendId}"
}

@Composable
private fun FeedRail(uiState: SocialUiState, modifier: Modifier, onRailItem: (FeedRailItem) -> Unit) {
    val rail = uiState.feedRail
    val playing = uiState.playingFriends
    val listState: LazyListState = rememberLazyListState()
    val reduced = reducedMotion()
    val railFocused = uiState.focusZone == SocialFocusZone.RAIL

    LaunchedEffect(uiState.feedRailIndex, railFocused) {
        if (railFocused && uiState.feedRailIndex in rail.indices) {
            listState.scrollToItemCentered(uiState.feedRailIndex, animate = !reduced)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxHeight().scrollEdgeFade(listState),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        contentPadding = PaddingValues(bottom = Dimens.spacingXl)
    ) {
        itemsIndexed(rail, key = { _, item -> railKey(item) }) { index, item ->
            val focused = railFocused && index == uiState.feedRailIndex
            val previous = rail.getOrNull(index - 1)
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                when (item) {
                    FeedRailItem.CreatePost -> ActionButton(
                        label = stringResource(R.string.social_rail_create_post),
                        icon = Icons.Default.Add,
                        focused = focused,
                        onClick = { onRailItem(item) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    is FeedRailItem.Show -> {
                        if (previous !is FeedRailItem.Show) {
                            SocialHeader(title = stringResource(R.string.social_rail_header_show), modifier = Modifier.padding(top = Dimens.spacingSm))
                        }
                        RailChoiceRow(
                            label = stringResource(
                                if (item.mode == FeedMode.FRIENDS) R.string.social_rail_show_friends else R.string.social_rail_show_community
                            ),
                            chosen = item.mode == uiState.feedMode,
                            focused = focused,
                            onClick = { onRailItem(item) }
                        )
                    }
                    FeedRailItem.FindCommunities -> ActionButton(
                        label = stringResource(R.string.social_rail_find_communities),
                        icon = Icons.Default.Search,
                        focused = focused,
                        onClick = { onRailItem(item) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    is FeedRailItem.Posts -> {
                        if (previous !is FeedRailItem.Posts) {
                            SocialHeader(title = stringResource(R.string.social_rail_header_posts), modifier = Modifier.padding(top = Dimens.spacingSm))
                        }
                        RailChoiceRow(
                            label = stringResource(item.filter.labelRes),
                            chosen = item.filter == uiState.feedFilter,
                            focused = focused,
                            onClick = { onRailItem(item) }
                        )
                    }
                    is FeedRailItem.Playing -> {
                        if (previous !is FeedRailItem.Playing) {
                            SocialHeader(
                                title = stringResource(R.string.social_rail_header_playing),
                                count = playing.size.toString(),
                                modifier = Modifier.padding(top = Dimens.spacingSm)
                            )
                        }
                        playing.firstOrNull { it.id == item.friendId }?.let { friend ->
                            PlayingRow(friend = friend, focused = focused, onClick = { onRailItem(item) })
                        }
                    }
                }
            }
        }
    }
}

private val FeedFilter.labelRes: Int
    get() = when (this) {
        FeedFilter.ALL -> R.string.social_rail_posts_all
        FeedFilter.DOODLES -> R.string.social_rail_posts_doodles
        FeedFilter.REVIEWS -> R.string.social_rail_posts_reviews
        FeedFilter.UNLOCKS -> R.string.social_rail_posts_unlocks
        FeedFilter.TEXT -> R.string.social_rail_posts_text
    }

@Composable
private fun RailChoiceRow(label: String, chosen: Boolean, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentDefaults.Social.railRowHeightDp.dp)
            .background(if (chosen) pageCardFill() else androidx.compose.ui.graphics.Color.Transparent, shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = LocalArgosyType.current.body.copy(fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold),
            color = if (chosen || focused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (chosen) StateDot(color = if (focused) theme.accent else theme.textPrimary)
    }
}

@Composable
private fun PlayingRow(friend: Friend, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val title = friend.currentGame?.title.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentDefaults.Social.playingRowHeightDp.dp)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SocialAvatar(
            displayName = friend.displayName,
            avatarColor = friend.avatarColor,
            size = Dimens.avatarXs,
            avatarPngBase64 = friend.quayPassAvatar
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = friend.displayName,
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (friendState(friend) == FriendState.HOSTING) stringResource(R.string.social_rail_playing_hosting, title) else title,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        StateDot(color = theme.statusGood)
    }
}
