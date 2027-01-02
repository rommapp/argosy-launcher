package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewCarousel
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.DRAWER_ACCOUNT_ROW_INDEX
import com.nendo.argosy.ui.DRAWER_NAV_ITEM_OFFSET
import com.nendo.argosy.ui.DrawerItem
import com.nendo.argosy.ui.DrawerState
import com.nendo.argosy.ui.EDIT_HOME_DRAWER_ITEM
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.drawerRouteAt
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.NavRow
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayEdge
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.quaypass.QuayPassIcons
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.ui.util.swipeTowardStart
import kotlinx.coroutines.flow.collectLatest

private const val ACCOUNT_AVATAR_GLYPH_RATIO = 0.6f

/**
 * The navigation drawer: a glass panel on the start edge holding the account row, the
 * destinations and the device strip. A tap beside the panel or a swipe toward the start edge
 * calls [onDismiss]. It captures no input; the host subscribes the drawer input handler.
 */
@Composable
fun MainDrawer(
    items: List<DrawerItem>,
    currentRoute: String?,
    drawerState: DrawerState,
    visible: Boolean,
    onNavigate: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        MainDrawerPanel(
            items = items,
            currentRoute = currentRoute,
            drawerState = drawerState,
            visible = visible,
            width = mainDrawerWidth(maxWidth),
            onNavigate = onNavigate,
            onDismiss = onDismiss,
            modifier = modifier
        )
    }

    if (visible) {
        FooterHints(hints = emptyList())
    }
}

internal fun mainDrawerWidth(screenWidth: Dp): Dp =
    (screenWidth * ComponentDefaults.NavDrawer.maxWidthRatio)
        .coerceIn(ComponentDefaults.NavDrawer.minWidthDp.dp, Dimens.navDrawerWidth)

@Composable
private fun MainDrawerPanel(
    items: List<DrawerItem>,
    currentRoute: String?,
    drawerState: DrawerState,
    visible: Boolean,
    width: Dp,
    onNavigate: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Overlay(
        onDismiss = onDismiss,
        modifier = modifier.swipeTowardStart(
            enabled = visible,
            commit = ComponentDefaults.NavDrawer.swipeCommitDp.dp,
            onSwipe = onDismiss
        ),
        visible = visible,
        tier = OverlayTier.Drawer,
        maxWidth = width,
        edge = OverlayEdge.Start,
        marksModalPresence = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = Dimens.spacingMd, top = Dimens.spacingMd, end = Dimens.spacingMd)
        ) {
            DrawerAccountRow(
                localUser = drawerState.localUser,
                localAvatarDoodle = drawerState.localAvatarDoodle,
                rommUsername = drawerState.rommUsername,
                rommAvatarUrl = drawerState.rommAvatarUrl,
                focused = drawerState.navFocusIndex == DRAWER_ACCOUNT_ROW_INDEX,
                onOpenAccounts = {
                    drawerRouteAt(items, DRAWER_ACCOUNT_ROW_INDEX)?.let(onNavigate)
                }
            )
            DrawerDivider()
            DrawerDestinations(
                items = items,
                currentRoute = currentRoute,
                focusedIndex = drawerState.navFocusIndex - DRAWER_NAV_ITEM_OFFSET,
                badgeFor = drawerState::badgeCountFor,
                onNavigate = onNavigate,
                modifier = Modifier.weight(1f)
            )
            DrawerDeviceStatus(serverState = drawerState.serverState)
        }
    }
}

@Composable
private fun DrawerDestinations(
    items: List<DrawerItem>,
    currentRoute: String?,
    focusedIndex: Int,
    badgeFor: (String) -> Int?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val centredIndex by rememberUpdatedState(focusedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))

    LaunchedEffect(listState, items.size, reduced) {
        if (items.isEmpty()) return@LaunchedEffect
        var placed = false
        snapshotFlow { centredIndex to listState.layoutInfo.viewportSize.height }
            .collectLatest { (index, viewportHeight) ->
                listState.scrollToItemCentered(index, animate = placed && !reduced)
                if (viewportHeight > 0) placed = true
            }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .scrollEdgeFade(listState),
        verticalArrangement = Arrangement.spacedBy(Dimens.navDrawerRowGap)
    ) {
        itemsIndexed(items, key = { _, item -> item.route }) { index, item ->
            val current = NavRing.routeMatches(item.route, currentRoute)
            val badge = badgeFor(item.route)
            Column {
                if (item.route == Screen.Settings.route) DrawerDivider()
                NavRow(
                    icon = getIconForRoute(item.route, filled = current),
                    label = stringResource(item.labelRes),
                    focused = index == focusedIndex,
                    current = current,
                    onClick = { onNavigate(item.route) },
                    minHeight = Dimens.navDrawerRowHeight,
                    trailing = { if (badge != null) DrawerBadge(badge) }
                )
            }
        }
    }
}

@Composable
private fun DrawerDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rowPaddingHorizontal, vertical = Dimens.spacingXs)
            .height(Dimens.borderThin)
            .background(LocalArgosyTheme.current.hairlineLow)
    )
}

internal enum class DrawerPicture { DRAWING, ROMM, SOCIAL_INITIAL }

internal fun drawerPictureOf(drawing: String?, rommAvatarUrl: String?, isInSocial: Boolean): DrawerPicture = when {
    !drawing.isNullOrBlank() -> DrawerPicture.DRAWING
    !rommAvatarUrl.isNullOrBlank() || !isInSocial -> DrawerPicture.ROMM
    else -> DrawerPicture.SOCIAL_INITIAL
}

@Composable
private fun DrawerAccountRow(
    localUser: SocialUser?,
    localAvatarDoodle: String?,
    rommUsername: String?,
    rommAvatarUrl: String?,
    focused: Boolean,
    onOpenAccounts: () -> Unit
) {
    val type = LocalArgosyType.current
    ArgosyRow(
        focused = focused,
        minHeight = Dimens.navDrawerAccountRowHeight,
        onClick = onOpenAccounts
    ) {
        when (drawerPictureOf(localAvatarDoodle, rommAvatarUrl, isInSocial = localUser != null)) {
            DrawerPicture.DRAWING, DrawerPicture.SOCIAL_INITIAL -> SocialAvatar(
                displayName = localUser?.displayName ?: rommUsername.orEmpty(),
                avatarColor = localUser?.avatarColor,
                size = Dimens.avatarXs,
                avatarDoodle = localAvatarDoodle,
                userId = localUser?.id
            )
            DrawerPicture.ROMM -> AccountAvatar(
                name = rommUsername,
                avatarUrl = rommAvatarUrl,
                size = Dimens.avatarXs
            )
        }
        RowText(
            label = rommUsername ?: stringResource(R.string.ui_drawer_account_none),
            modifier = Modifier.weight(1f),
            supporting = stringResource(R.string.ui_drawer_account_caption),
            focused = focused,
            labelStyle = type.row.copy(fontWeight = FontWeight.Bold),
            supportingStyle = type.caption,
            labelMaxLines = 1,
            supportingMaxLines = 1
        )
    }
}

@Composable
private fun AccountAvatar(
    name: String?,
    size: Dp,
    avatarUrl: String?
) {
    val theme = LocalArgosyTheme.current
    val initial = name?.trim()?.firstOrNull()?.uppercaseChar()?.toString()
    if (!avatarUrl.isNullOrBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(theme.surfaceOverlay)
        )
        return
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(theme.surfaceOverlay),
        contentAlignment = Alignment.Center
    ) {
        if (initial != null) {
            Text(
                text = initial,
                style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = theme.textSecondary,
                modifier = Modifier.size(size * ACCOUNT_AVATAR_GLYPH_RATIO)
            )
        }
    }
}

@Composable
private fun DrawerDeviceStatus(serverState: ServerState) {
    val theme = LocalArgosyTheme.current
    val isOnline = serverState == ServerState.ONLINE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.navDrawerFooterHeight)
            .padding(start = rowPaddingHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (serverState.isConfigured) {
            Icon(
                painter = painterResource(
                    if (isOnline) R.drawable.ic_romm_connected
                    else R.drawable.ic_romm_disconnected
                ),
                contentDescription = if (isOnline) {
                    stringResource(R.string.ui_drawer_server_connected)
                } else {
                    stringResource(R.string.ui_drawer_server_offline)
                },
                tint = if (isOnline) Color.Unspecified else theme.textDisabled,
                modifier = Modifier.size(Dimens.iconMd)
            )
        } else {
            Spacer(modifier = Modifier.size(Dimens.iconMd))
        }
        SystemStatusBar(
            contentColor = theme.textSecondary,
            scrim = false,
            allowWrap = true,
            showsNowPlayingLabel = false
        )
    }
}

@Composable
private fun DrawerBadge(count: Int) {
    val theme = LocalArgosyTheme.current
    val size = ComponentDefaults.NavDrawer.badgeSizeDp.dp
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .background(
                theme.textPrimary.copy(alpha = ComponentDefaults.NavDrawer.badgeFillAlpha),
                CircleShape
            )
            .padding(horizontal = Dimens.spacingXs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = count.toString(),
            style = LocalArgosyType.current.fact.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

internal fun getIconForRoute(route: String, filled: Boolean = true): ImageVector = when (route) {
    Screen.Home.route -> if (filled) Icons.Filled.Home else Icons.Outlined.Home
    EDIT_HOME_DRAWER_ITEM.route -> if (filled) Icons.Filled.Edit else Icons.Outlined.Edit
    Screen.Social.route -> if (filled) Icons.Filled.Groups else Icons.Outlined.Groups
    Screen.Library.route -> if (filled) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
    Screen.Collections.route ->
        if (filled) Icons.Filled.CollectionsBookmark else Icons.Outlined.CollectionsBookmark
    Screen.MediaLibrary.route -> if (filled) Icons.Filled.Movie else Icons.Outlined.Movie
    Screen.Music.route -> if (filled) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic
    Screen.Audiobooks.route -> if (filled) Icons.AutoMirrored.Filled.MenuBook else Icons.AutoMirrored.Outlined.MenuBook
    Screen.Downloads.route -> if (filled) Icons.Filled.Download else Icons.Outlined.Download
    Screen.SyncMonitor.route -> Icons.Filled.Sync
    Screen.SaveSync.route -> if (filled) Icons.Filled.CloudSync else Icons.Outlined.CloudSync
    Screen.Apps.route -> if (filled) Icons.Filled.Apps else Icons.Outlined.Apps
    Screen.Running.route -> if (filled) Icons.Filled.ViewCarousel else Icons.Outlined.ViewCarousel
    Screen.QuayPass.route -> QuayPassIcons.Encounter
    Screen.Settings.route -> if (filled) Icons.Filled.Settings else Icons.Outlined.Settings
    else -> if (filled) Icons.Filled.Apps else Icons.Outlined.Apps
}
