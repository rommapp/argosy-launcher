package com.nendo.argosy.ui.screens.running

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.resumeplayer.ResumePlayerCard
import com.nendo.argosy.ui.components.resumeplayer.ResumePlayerPanelLayer
import com.nendo.argosy.ui.components.resumeplayer.ResumePlayerUiState
import com.nendo.argosy.ui.components.resumeplayer.dismissesResumePanelOutside
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import java.time.Instant
import com.nendo.argosy.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import com.nendo.argosy.domain.model.MakeRoomStage
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.libretro.slot.GameSlots
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.components.RunPlayTimeChip
import com.nendo.argosy.ui.components.showsRunPlayTime
import com.nendo.argosy.ui.coil.AppIconData
import com.nendo.argosy.ui.common.GameArtBackdrop
import com.nendo.argosy.ui.common.ReportCoverGlowFocus
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberTaskSnapshotRequest
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.util.formatRelativeTime
import com.nendo.argosy.ui.common.rememberResolvedBackgroundPath
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.retro.pixelTelevision
import com.nendo.argosy.ui.retro.retroSkinFor
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun RunningAppsScreen(
    onBack: () -> Unit,
    onOpenGame: (Long) -> Unit,
    onOpenNowPlaying: (() -> Unit)? = null,
    viewModel: RunningAppsViewModel = hiltViewModel()
) {
    val controller = viewModel.controller
    LaunchedEffect(controller) {
        controller.openGame.collect { onOpenGame(it) }
    }
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(controller, onBack) { controller.createInputHandler(onBack) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_RUNNING)
                    controller.onVisible()
                }
                Lifecycle.Event.ON_PAUSE -> controller.onHidden()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_RUNNING)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.onHidden()
        }
    }

    RunningAppsContent(controller = controller, onOpenNowPlaying = onOpenNowPlaying)
}

/**
 * The Resume list without any host wiring: the host subscribes [controller]'s input handler and
 * starts and stops its polling. The menu's and the player panel's own input is taken here.
 * [onOpenNowPlaying] is null where the host cannot open an Argosy screen.
 */
@Composable
fun RunningAppsContent(
    controller: RunningAppsController,
    modifier: Modifier = Modifier,
    showsGameBackdrop: Boolean = true,
    presentsMusicOnCompanion: Boolean = true,
    onOpenNowPlaying: (() -> Unit)? = null
) {
    val uiState by controller.uiState.collectAsState()
    val player = controller.player
    val playerState by player.uiState.collectAsState()
    val menuInputHandler = remember(controller) { controller.createMenuInputHandler() }
    ModalInputEffect(active = uiState.menu != null, handler = menuInputHandler)
    DisposableEffect(player, onOpenNowPlaying) {
        player.setOpenNowPlaying(onOpenNowPlaying)
        onDispose { player.setOpenNowPlaying(null) }
    }

    val cardBounds = remember { mutableStateMapOf<Int, Rect>() }
    var screenOrigin by remember { mutableStateOf(Offset.Zero) }
    var playerCardBounds by remember { mutableStateOf<Rect?>(null) }
    var pageHeight by remember { mutableFloatStateOf(0f) }
    var footerHeight by remember { mutableFloatStateOf(0f) }
    val footerTop = pageHeight - footerHeight
    val playerCard = playerCardBounds?.translate(-screenOrigin)
    val gamesFocused = !playerState.holdsFocus
    uiState.focusedApp?.gameId?.let { ReportCoverGlowFocus(gameId = it, coverPath = rememberResolvedCoverPath(it, null)) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                screenOrigin = it.boundsInRoot().topLeft
                pageHeight = it.size.height.toFloat()
            }
            .dismissesResumePanelOutside(player, playerState, playerCard, footerTop)
    ) {
        if (showsGameBackdrop) FocusedGameBackdrop(gameId = uiState.focusedApp?.gameId)
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.running_header_title),
                    style = LocalArgosyType.current.screenTitle,
                    color = LocalArgosyTheme.current.textPrimary,
                    modifier = Modifier.padding(Dimens.spacingLg)
                )
                if (playerState.showsCard) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = Dimens.spacingMd, bottom = Dimens.spacingMd, end = Dimens.spacingLg),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        ResumePlayerCard(
                            controller = player,
                            state = playerState,
                            presentsOnCompanion = presentsMusicOnCompanion,
                            onPlaced = { playerCardBounds = it },
                            modifier = Modifier
                                .widthIn(max = ComponentDefaults.ResumePlayer.cardMaxWidthDp.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            }

            when {
                uiState.isLoading -> CenteredContent {
                    BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
                }
                uiState.apps.isEmpty() -> CenteredContent {
                    Text(
                        text = stringResource(R.string.running_empty_title),
                        style = LocalArgosyType.current.body,
                        color = LocalArgosyTheme.current.textSecondary
                    )
                }
                uiState.showsSnapshots -> RunningAppsCarousel(
                    uiState = uiState,
                    gamesFocused = gamesFocused,
                    onTap = controller::switchTo,
                    onLongPress = controller::openMenu,
                    onSnapshotPlaced = { taskId, bounds -> cardBounds[taskId] = bounds },
                    modifier = Modifier.weight(1f)
                )
                else -> RunningAppsList(
                    uiState = uiState,
                    gamesFocused = gamesFocused,
                    onTap = controller::switchTo,
                    onLongPress = controller::openMenu,
                    modifier = Modifier.weight(1f)
                )
            }

            val friends = uiState.focusedApp?.details?.friendsPlaying.orEmpty()
            if (friends.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Dimens.spacingMd),
                    contentAlignment = Alignment.Center
                ) {
                    FriendsPlayingRow(friends = friends, modifier = Modifier.fillMaxWidth(CARD_WIDTH_FRACTION))
                }
            }

            val hasApps = uiState.apps.isNotEmpty()
            if ((hasApps || playerState.showsCard) && uiState.resumingTaskId == null) {
                FooterHints(
                    leadingContent = if (hasApps) {
                        { SlotCartridges(uiState.apps, uiState.focusedApp?.taskId) }
                    } else {
                        null
                    },
                    hints = runningFooterHints(hasApps = hasApps, player = playerState),
                    onHintClick = { button ->
                        when {
                            button == InputButton.X && playerState.cardFocused -> player.openPanel()
                            button == InputButton.Y -> controller.requestClose(uiState.focusedIndex)
                            else -> Unit
                        }
                    }
                )
            }
            Box(modifier = Modifier.onGloballyPositioned { footerHeight = it.size.height.toFloat() }) {
                NavBarClearanceSpacer()
            }
        }

        if (playerState.showsCard) {
            ResumePlayerPanelLayer(
                controller = player,
                state = playerState,
                cardBounds = playerCard,
                bottomLimit = footerTop
            )
        }

        uiState.resumingTaskId?.let { taskId ->
            val app = uiState.apps.firstOrNull { it.taskId == taskId }
            val from = cardBounds[taskId]
            if (app != null && from != null) {
                ResumeZoom(app = app, from = from.translate(-screenOrigin)) {
                    controller.onResumeZoomFinished(taskId)
                }
            } else {
                LaunchedEffect(taskId) { controller.onResumeZoomFinished(taskId) }
            }
        }

        val menu = uiState.menu
        val menuApp = uiState.menuApp
        if (menu != null && menuApp != null) {
            Modal(
                title = menuApp.gameTitle ?: menuApp.label,
                subtitle = menuApp.details?.platformName.takeIf { menuApp.gameTitle != null },
                onDismiss = controller::dismissMenu
            ) {
                menu.entries.forEachIndexed { index, entry ->
                    OptionItem(
                        label = runningMenuLabel(entry),
                        icon = runningMenuIcon(entry),
                        isFocused = index == menu.focusIndex,
                        isDangerous = entry == RunningMenuEntry.Close || entry == RunningMenuEntry.CloseAll,
                        onClick = { controller.selectMenuAction(index) }
                    )
                }
            }
        }

        when (val confirm = uiState.confirm) {
            is RunningConfirm.CloseGame -> ArgosyConfirmModalHost(
                visible = true,
                title = stringResource(R.string.running_confirm_close_title, confirm.title),
                message = stringResource(R.string.running_confirm_close_message),
                confirmLabel = stringResource(R.string.running_confirm_close_confirm),
                destructive = true,
                onConfirm = controller::confirmClose,
                onDismiss = controller::dismissConfirm
            )
            is RunningConfirm.CloseAll -> ArgosyConfirmModalHost(
                visible = true,
                title = stringResource(R.string.running_confirm_close_all_title),
                message = stringResource(R.string.running_confirm_close_all_message),
                confirmLabel = stringResource(R.string.running_confirm_close_all_confirm),
                destructive = true,
                onConfirm = controller::confirmClose,
                onDismiss = controller::dismissConfirm
            )
            null -> Unit
        }
    }
}

@Composable
private fun runningFooterHints(hasApps: Boolean, player: ResumePlayerUiState): List<Pair<InputButton, String>> =
    buildList {
        if (player.cardFocused) add(InputButton.X to stringResource(R.string.running_player_hint_queue))
        if (hasApps && !player.holdsFocus) add(InputButton.Y to stringResource(R.string.running_hint_close))
    }

@Composable
private fun runningMenuLabel(entry: RunningMenuEntry): String = when (entry) {
    RunningMenuEntry.SwitchTo -> stringResource(R.string.running_menu_switch_to)
    is RunningMenuEntry.MoveTo -> stringResource(R.string.running_menu_move_to_display, entry.target.screenNumber)
    RunningMenuEntry.Close -> stringResource(R.string.running_menu_close)
    RunningMenuEntry.CloseAll -> stringResource(R.string.running_hint_close_all)
}

private fun runningMenuIcon(entry: RunningMenuEntry): ImageVector = when (entry) {
    RunningMenuEntry.SwitchTo -> Icons.Filled.PlayArrow
    is RunningMenuEntry.MoveTo -> Icons.Outlined.Monitor
    RunningMenuEntry.Close -> Icons.Filled.Close
    RunningMenuEntry.CloseAll -> Icons.Filled.Cancel
}

@Composable
private fun FocusedGameBackdrop(gameId: Long?) {
    Crossfade(
        targetState = gameId,
        animationSpec = tween(Motion.durationSlide, easing = Motion.argosyEase),
        label = "running-backdrop",
        modifier = Modifier.fillMaxSize()
    ) { id ->
        if (id != null) {
            GameArtBackdrop(
                rememberResolvedBackgroundPath(id, null) ?: rememberResolvedCoverPath(id, null)
            )
        }
    }
}

@Composable
private fun SlotCartridges(apps: List<RunningAppUi>, focusedTaskId: Int?) {
    val loaded = apps.filter { (it.slotIndex ?: 0) > 0 }
    val usedUnits = loaded.sumOf { GameSlots.weightOf(it.platformSlug) }
    val openUnits = (GameSlots.CAPACITY_UNITS - usedUnits).coerceAtLeast(0)
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        loaded.forEach { app -> Cartridge(app, focused = app.taskId == focusedTaskId) }
        repeat(openUnits) { OpenSlot() }
    }
}

@Composable
private fun Cartridge(app: RunningAppUi, focused: Boolean) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val weight = GameSlots.weightOf(app.platformSlug)
    val slug = app.platformSlug.orEmpty()
    val iconUri = remember(slug) { PlatformIconAssets.resolveAssetUri(context, slug) }
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val fill = theme.accent.copy(
        alpha = if (focused) CARTRIDGE_FOCUSED_FILL_ALPHA else CARTRIDGE_FILL_ALPHA
    )
    Box(
        modifier = Modifier
            .width(Dimens.runningCartridgeWidth * weight + Dimens.spacingXs * (weight - 1))
            .height(Dimens.runningCartridgeHeight)
            .clip(shape)
            .background(fill),
        contentAlignment = Alignment.Center
    ) {
        if (iconUri != null) {
            AsyncImage(
                model = iconUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(CARTRIDGE_ICON_FRACTION)
            )
        } else {
            Text(
                text = PlatformDefinitions.getBySlug(slug)?.shortName ?: slug,
                style = LocalArgosyType.current.caption,
                color = theme.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OpenSlot() {
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    Box(
        modifier = Modifier
            .width(Dimens.runningCartridgeWidth)
            .height(Dimens.runningCartridgeHeight)
            .clip(shape)
            .background(LocalArgosyTheme.current.surfaceOverlay)
    )
}

@Composable
private fun ColumnScope.CenteredContent(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun RunningAppsList(
    uiState: RunningAppsUiState,
    gamesFocused: Boolean,
    onTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(uiState.focusedIndex) {
        listState.animateScrollToItemCentered(uiState.focusedIndex, reduced)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.listGap)
    ) {
        itemsIndexed(uiState.apps, key = { _, app -> app.taskId }) { index, app ->
            RunningAppRow(
                app = app,
                isFocused = index == uiState.focusedIndex,
                showsFocus = gamesFocused,
                onClick = { onTap(index) },
                onLongClick = { onLongPress(index) }
            )
        }
    }
}

@Composable
private fun RunningAppsCarousel(
    uiState: RunningAppsUiState,
    gamesFocused: Boolean,
    onTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onSnapshotPlaced: (taskId: Int, boundsInRoot: Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val cardWidth = maxWidth * CARD_WIDTH_FRACTION
        val listState = rememberLazyListState()
        LaunchedEffect(uiState.focusedIndex) {
            listState.animateScrollToItem(uiState.focusedIndex)
        }
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(uiState.apps, key = { _, app -> app.taskId }) { index, app ->
                RunningAppCard(
                    app = app,
                    isFocused = index == uiState.focusedIndex,
                    showsFocus = gamesFocused,
                    onClick = { onTap(index) },
                    onLongClick = { onLongPress(index) },
                    closeStage = uiState.closing[app.taskId],
                    liveFrame = uiState.frontFrame.takeIf { app.taskId == uiState.frontTaskId },
                    onSnapshotPlaced = { bounds -> onSnapshotPlaced(app.taskId, bounds) },
                    modifier = Modifier
                        .width(cardWidth)
                        .animateItem(
                            fadeInSpec = null,
                            placementSpec = tween(Motion.durationContent, easing = Motion.argosyEase),
                            fadeOutSpec = tween(Motion.durationContent, easing = Motion.argosyEase)
                        )
                )
            }
        }
    }
}

@Composable
private fun RunningAppCard(
    app: RunningAppUi,
    isFocused: Boolean,
    showsFocus: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    closeStage: MakeRoomStage?,
    liveFrame: Bitmap?,
    onSnapshotPlaced: (boundsInRoot: Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val request = liveFrame ?: rememberTaskSnapshotRequest(app.snapshotPath, app.snapshotTakenAtMillis)
    val closed = closeStage == MakeRoomStage.CLOSED
    val closeMs = motionDuration(Motion.durationContent)
    val scale by animateFloatAsState(
        targetValue = if (closed) ComponentDefaults.LaunchOverlay.makeRoomClosedScale else 1f,
        animationSpec = tween(closeMs, easing = Motion.argosyEase),
        label = "runningCardScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (closed) ComponentDefaults.LaunchOverlay.makeRoomClosedAlpha else 1f,
        animationSpec = tween(closeMs, easing = Motion.argosyEase),
        label = "runningCardAlpha"
    )
    val saturation by animateFloatAsState(
        targetValue = if (closed) ComponentDefaults.LaunchOverlay.makeRoomClosedSaturation else 1f,
        animationSpec = tween(closeMs, easing = Motion.argosyEase),
        label = "runningCardSaturation"
    )
    val filter = remember(saturation) { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) }) }
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (PixelLook.isOn) {
                        Modifier.pixelTelevision(retroSkinFor(app.platformSlug.orEmpty()), lit = isFocused)
                    } else {
                        Modifier
                    }
                )
                .aspectRatio(CARD_ASPECT)
                .onGloballyPositioned { onSnapshotPlaced(it.boundsInRoot()) }
                .argosyFocusIndicators(
                    focused = isFocused && showsFocus && closeStage == null,
                    indicators = CARD_FOCUS,
                    shape = shape
                )
                .clip(shape)
                .background(theme.surfaceRaised),
            contentAlignment = Alignment.Center
        ) {
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = filter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = AppIconData(app.iconPackageName),
                    contentDescription = null,
                    colorFilter = filter,
                    modifier = Modifier
                        .size(Dimens.iconXl)
                        .clip(RoundedCornerShape(Dimens.radiusControl))
                )
            }
            app.details?.playedThisRunMs?.takeIf(::showsRunPlayTime)?.let { playedMs ->
                RunPlayTimeChip(
                    playedMs = playedMs,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Dimens.spacingSm)
                )
            }
            if (closeStage != null) CloseStatus(closeStage, isGame = app.gameId != null)
        }
        Row(
            modifier = Modifier.heightIn(min = Dimens.runningCardCaptionHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RunningAppThumb(app = app, modifier = Modifier.height(Dimens.runningCardCaptionHeight))
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            RunningAppTitles(app = app, isFocused = isFocused, modifier = Modifier.weight(1f))
            if (isFocused) {
                Spacer(modifier = Modifier.width(Dimens.spacingMd))
                RunningAppStats(app)
            }
        }
    }
}

@Composable
private fun ResumeZoom(app: RunningAppUi, from: Rect, onFilled: () -> Unit) {
    val request = rememberTaskSnapshotRequest(app.snapshotPath, app.snapshotTakenAtMillis)
    val screenRequest = rememberTaskSnapshotRequest(app.screenSnapshotPath, app.screenSnapshotTakenAtMillis)
    val reduced = reducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    val currentOnFilled by rememberUpdatedState(onFilled)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(Motion.durationSlide, easing = Motion.argosyEase))
        currentOnFilled()
    }
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val full = with(density) { Rect(0f, 0f, maxWidth.toPx(), maxHeight.toPx()) }
        val fraction = progress.value
        val rect = lerp(from, full, fraction)
        Box(
            modifier = Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { DpSize(rect.width.toDp(), rect.height.toDp()) })
                .clip(RoundedCornerShape(Dimens.radiusContainer * (1f - fraction)))
                .background(Color.Black)
        ) {
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - fraction }
                )
            }
            if (screenRequest != null || request != null) {
                AsyncImage(
                    model = screenRequest ?: request,
                    contentDescription = null,
                    contentScale = if (screenRequest != null) ContentScale.FillBounds else ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = fraction }
                )
            }
        }
    }
}

@Composable
private fun CloseStatus(stage: MakeRoomStage, isGame: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                LocalArgosyTheme.current.surfaceBase.copy(alpha = ComponentDefaults.LaunchOverlay.makeRoomDeepScrimAlpha)
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            if (stage == MakeRoomStage.CLOSED) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = LocalArgosyTheme.current.statusGood,
                    modifier = Modifier.size(Dimens.iconMd)
                )
            } else {
                BusyIndicator(modifier = Modifier.size(Dimens.iconMd))
            }
            Text(
                text = stringResource(
                    when {
                        stage == MakeRoomStage.CLOSED -> R.string.running_card_closed
                        isGame -> R.string.running_card_saving
                        else -> R.string.running_card_closing
                    }
                ),
                style = LocalArgosyType.current.row,
                color = LocalArgosyTheme.current.textPrimary
            )
        }
    }
}

@Composable
private fun RunningAppThumb(app: RunningAppUi, modifier: Modifier = Modifier) {
    val gameId = app.gameId
    if (gameId == null) {
        AsyncImage(
            model = AppIconData(app.iconPackageName),
            contentDescription = null,
            modifier = modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
        )
        return
    }
    val coverPath = rememberResolvedCoverPath(gameId, null)
    Box(
        modifier = modifier
            .aspectRatio(COVER_ASPECT)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(LocalArgosyTheme.current.surfaceRaised),
        contentAlignment = Alignment.Center
    ) {
        if (coverPath != null) {
            AsyncImage(
                model = rememberFileImageModel(coverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = AppIconData(app.iconPackageName),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(COVER_FALLBACK_ICON_FRACTION)
            )
        }
    }
}

@Composable
private fun RunningAppTitles(app: RunningAppUi, isFocused: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier) {
        Text(
            text = app.gameTitle ?: app.label,
            style = LocalArgosyType.current.row,
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val subtitle = if (app.gameTitle != null) app.details?.platformName ?: app.label else null
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = LocalArgosyType.current.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RunningAppStats(app: RunningAppUi) {
    val details = app.details
    Column(horizontalAlignment = Alignment.End) {
        if (details == null) {
            app.memoryMb?.let { megabytes -> StatText(stringResource(R.string.running_row_memory, megabytes)) }
            app.screenNumber?.let { number -> StatText(stringResource(R.string.running_row_screen, number)) }
            return@Column
        }
        details.lastSavedAtMillis?.let { savedAt ->
            val relative = formatRelativeTime(LocalContext.current, Instant.ofEpochMilli(savedAt).toString())
            StatText(stringResource(R.string.running_card_saved, relative))
        }
        if (details.raTotal > 0) RaProgress(details)
    }
}

@Composable
private fun StatText(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.fact,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1
    )
}

@Composable
private fun RaProgress(details: RunningGameDetails) {
    val tint = if (details.hardcore) {
        ColorTokens.Domain.AchievementTier.hardcore
    } else {
        ColorTokens.Domain.AchievementTier.softcore
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Icon(
            imageVector = Icons.Filled.EmojiEvents,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Text(
            text = stringResource(R.string.running_card_ra_progress, details.raEarned, details.raTotal),
            style = LocalArgosyType.current.fact,
            color = tint
        )
        ArgosyProgressBar(
            progress = details.raEarned.toFloat() / details.raTotal,
            tint = tint,
            modifier = Modifier.width(Dimens.runningRaBarWidth)
        )
        if (details.hardcore) {
            Text(
                text = stringResource(R.string.running_card_ra_hardcore),
                style = LocalArgosyType.current.caption,
                color = tint
            )
        }
    }
}

@Composable
private fun FriendsPlayingRow(friends: List<RunningFriendUi>, modifier: Modifier = Modifier) {
    val shown = friends.take(SHOWN_FRIENDS)
    val names = shown.map { it.displayName }
    val line = when (names.size) {
        1 -> stringResource(R.string.running_friends_one, names[0])
        2 -> stringResource(R.string.running_friends_two, names[0], names[1])
        else -> if (friends.size == SHOWN_FRIENDS) {
            stringResource(R.string.running_friends_three, names[0], names[1], names[2])
        } else {
            stringResource(R.string.running_friends_many, names[0], names[1], names[2])
        }
    }
    val overlap = Dimens.runningFriendAvatar / FRIEND_OVERLAP_DIVISOR
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(-overlap)) {
            shown.forEach { friend ->
                SocialAvatar(
                    displayName = friend.displayName,
                    avatarColor = friend.avatarColor,
                    size = Dimens.runningFriendAvatar,
                    avatarPngBase64 = friend.avatarPngBase64,
                    userId = friend.userId
                )
            }
            if (friends.size > SHOWN_FRIENDS) {
                Box(
                    modifier = Modifier
                        .size(Dimens.runningFriendAvatar)
                        .clip(CircleShape)
                        .background(LocalArgosyTheme.current.surfaceRaised),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.running_friends_more, friends.size - SHOWN_FRIENDS),
                        style = LocalArgosyType.current.caption,
                        color = LocalArgosyTheme.current.textPrimary
                    )
                }
            }
        }
        Text(
            text = line,
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RunningAppRow(
    app: RunningAppUi,
    isFocused: Boolean,
    showsFocus: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.menuRowHeightLg)
            .clip(shape)
            .argosyFocusIndicators(
                focused = isFocused && showsFocus,
                indicators = FocusIndicators.ListRow,
                shape = shape
            )
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RunningAppThumb(app = app, modifier = Modifier.height(Dimens.runningCardCaptionHeight))
        Spacer(modifier = Modifier.width(Dimens.spacingMd))
        RunningAppTitles(app = app, isFocused = true, modifier = Modifier.weight(1f))
        if (isFocused) {
            Spacer(modifier = Modifier.width(Dimens.spacingMd))
            RunningAppStats(app)
        }
    }
}

private val CARD_FOCUS = FocusIndicators(halo = true, ring = true)
private const val CARD_WIDTH_FRACTION = 0.5f
private const val CARD_ASPECT = 16f / 9f
private const val COVER_ASPECT = 3f / 4f
private const val CARTRIDGE_ICON_FRACTION = 0.7f
private const val CARTRIDGE_FILL_ALPHA = 0.24f
private const val CARTRIDGE_FOCUSED_FILL_ALPHA = 0.5f
private const val COVER_FALLBACK_ICON_FRACTION = 0.7f
private const val SHOWN_FRIENDS = 3
private const val FRIEND_OVERLAP_DIVISOR = 3
