package com.nendo.argosy.ui.screens.quaypass

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.quaypass.QuayPassService
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.quaypass.QuayPassIcons
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatClockDateTime
import java.time.Instant

private const val COVER_ASPECT = 3f / 4f
private const val BLOCKED_CARD_ALPHA = 0.45f

@Composable
fun QuayPassCheckInScreen(
    onBack: () -> Unit,
    viewModel: QuayPassCheckInViewModel = hiltViewModel()
) {
    val cards by viewModel.cards.collectAsState()
    val serviceState by viewModel.serviceState.collectAsState()
    val ticketBalance by viewModel.ticketBalance.collectAsState()
    val greeting by viewModel.greeting.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val inputDispatcher = LocalInputDispatcher.current
    var arrivalTrigger by remember { mutableIntStateOf(0) }
    var arrivalPopup by remember { mutableStateOf<ArrivalPopup?>(null) }

    LaunchedEffect(Unit) {
        viewModel.arrivals.collect { popup ->
            arrivalPopup = popup
            arrivalTrigger++
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.markAllSeen() }
    }

    val handler = remember(viewModel, onBack) { viewModel.createInputHandler(onBack) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, handler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(handler, forRoute = Screen.QuayPass.route)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(handler, forRoute = Screen.QuayPass.route)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val reduced = reducedMotion()
    LaunchedEffect(uiState.focusedIndex, cards.size) {
        if (uiState.focusedIndex in cards.indices) {
            gridState.animateScrollToItemCentered(uiState.focusedIndex, reduced)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            CheckInHeader(
                serviceState = serviceState,
                ticketBalance = ticketBalance,
                greetingFocused = uiState.greetingFocused,
                onGreeting = { if (!uiState.arrivalSequenceRunning) viewModel.openGreetingEditor() }
            )
            if (cards.isEmpty()) {
                EmptyState(modifier = Modifier.weight(1f))
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(ComponentDefaults.CheckIn.columns),
                        state = gridState,
                        contentPadding = PaddingValues(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                    ) {
                        itemsIndexed(cards, key = { _, card -> card.key }) { index, card ->
                            val focused = index == uiState.focusedIndex && !uiState.greetingFocused
                            CheckInCardView(
                                card = card,
                                isFocused = focused,
                                actionRes = card.primaryActionRes.takeIf { focused && !uiState.arrivalSequenceRunning },
                                visible = card.key !in uiState.pendingArrivals,
                                snapReveal = card.key in uiState.rushedArrivals,
                                showTicketAward = card.key in uiState.revealedArrivals,
                                ticketAward = uiState.ticketAwardPerEncounter,
                                onClick = { viewModel.onCardTapped(index) }
                            )
                        }
                    }
                    if (uiState.arrivalSequenceRunning) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickableNoFocus { viewModel.rushArrivals() }
                        )
                    }
                }
            }

            NavBarClearanceSpacer()
        }
        QuayPassArrivalOverlay(
            trigger = arrivalTrigger,
            name = arrivalPopup?.name ?: "",
            greeting = arrivalPopup?.greeting,
            avatarBitmap = remember(arrivalPopup?.avatarPngBase64) {
                decodePngAvatar(arrivalPopup?.avatarPngBase64)
            },
            onFinished = {}
        )
    }

    if (uiState.showGreetingEditor) {
        GreetingEditModal(
            initial = greeting,
            onSubmit = {
                viewModel.setGreeting(it)
                viewModel.dismissGreetingEditor()
            },
            onDismiss = { viewModel.dismissGreetingEditor() }
        )
    }
}

@Composable
private fun CheckInHeader(
    serviceState: QuayPassService.QuayPassRunState,
    ticketBalance: Int,
    greetingFocused: Boolean,
    onGreeting: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val running = serviceState == QuayPassService.QuayPassRunState.RUNNING
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = if (running) QuayPassIcons.Encounter else QuayPassIcons.Off,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Text(
            text = stringResource(R.string.quaypass_checkin_header_title),
            style = type.screenTitle,
            color = theme.textPrimary
        )
        Text(
            text = stringResource(serviceState.statusRes),
            style = type.body,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = Dimens.spacingSm)
        )
        TicketBalanceChip(ticketBalance)
        ActionButton(
            label = stringResource(R.string.quaypass_checkin_footer_greeting),
            onClick = onGreeting,
            focused = greetingFocused,
            glyph = InputButton.Y,
            icon = Icons.Default.ChatBubbleOutline
        )
    }
}

@get:StringRes
private val CheckInCard.primaryActionRes: Int?
    get() = when (action) {
        null -> null
        CheckInAction.ACCEPT -> R.string.quaypass_checkin_footer_accept
        CheckInAction.ADD_FRIEND -> R.string.quaypass_checkin_footer_add_friend
    }

private val QuayPassService.QuayPassRunState.statusRes: Int
    get() = when (this) {
        QuayPassService.QuayPassRunState.RUNNING -> R.string.quaypass_checkin_state_running
        QuayPassService.QuayPassRunState.DISABLED -> R.string.quaypass_checkin_state_disabled
        QuayPassService.QuayPassRunState.NOT_LINKED -> R.string.quaypass_checkin_state_not_linked
        QuayPassService.QuayPassRunState.AWAITING_REGISTRATION ->
            R.string.quaypass_checkin_state_awaiting_registration
        QuayPassService.QuayPassRunState.AWAITING_CREDENTIAL ->
            R.string.quaypass_checkin_state_awaiting_credential
        QuayPassService.QuayPassRunState.KEY_EXPIRED -> R.string.quaypass_checkin_state_key_expired
        QuayPassService.QuayPassRunState.CREDENTIAL_REJECTED ->
            R.string.quaypass_checkin_state_credential_rejected
        QuayPassService.QuayPassRunState.BLUETOOTH_OFF -> R.string.quaypass_checkin_state_bluetooth_off
        QuayPassService.QuayPassRunState.PERMISSIONS_MISSING ->
            R.string.quaypass_checkin_state_permissions_missing
        QuayPassService.QuayPassRunState.BLE_UNSUPPORTED -> R.string.quaypass_checkin_state_ble_unsupported
    }

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = stringResource(R.string.quaypass_checkin_empty_title),
                style = type.row,
                color = theme.textPrimary
            )
            Text(
                text = stringResource(R.string.quaypass_checkin_empty_message),
                style = type.body,
                color = theme.textSecondary
            )
        }
    }
}

@Composable
private fun CheckInCardView(
    card: CheckInCard,
    isFocused: Boolean,
    @StringRes actionRes: Int?,
    visible: Boolean,
    snapReveal: Boolean,
    showTicketAward: Boolean,
    ticketAward: Int,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val avatarBitmap = remember(card.avatarPngBase64) { decodePngAvatar(card.avatarPngBase64) }
    val cardShape = RoundedCornerShape(Dimens.radiusContainer)
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            !visible -> 0f
            card.isBlocked -> BLOCKED_CARD_ALPHA
            else -> 1f
        },
        animationSpec = if (snapReveal) snap() else MotionTokens.Tween.page,
        label = "arrival-fade"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentDefaults.CheckIn.cardHeightDp.dp)
            .graphicsLayer { alpha = cardAlpha }
            .clip(cardShape)
            .background(theme.surfaceRaised)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = cardShape)
            .clickableNoFocus(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingMd)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap,
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .size(Dimens.avatarXl)
                            .clip(CircleShape)
                    )
                } else {
                    SocialAvatar(displayName = card.username, avatarColor = null, size = Dimens.avatarXl)
                }
                CardIdentity(card = card, isFocused = isFocused, modifier = Modifier.weight(1f))
                if (!card.lastGameTitle.isNullOrBlank()) {
                    LastGame(title = card.lastGameTitle.orEmpty(), coverUrl = card.coverThumbUrl)
                }
            }
            val encountered = formatTimestamp(LocalContext.current, card.encounteredAt)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacingXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(
                    text = if (card.meetCount > 1) {
                        stringResource(R.string.quaypass_checkin_card_meet_count, card.meetCount, encountered)
                    } else {
                        encountered
                    },
                    style = type.fact,
                    color = theme.textFaint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (actionRes != null) {
                    ActionButton(
                        label = stringResource(actionRes),
                        onClick = onClick,
                        primary = true,
                        glyph = InputButton.A
                    )
                }
            }
        }
        if (showTicketAward) {
            TicketAwardChip(
                amount = ticketAward,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spacingSm)
            )
        }
    }
}

@Composable
private fun CardIdentity(card: CheckInCard, isFocused: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier) {
        Text(
            text = card.displayName
                ?: stringResource(R.string.quaypass_checkin_card_name_fallback, card.username),
            style = type.row.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val relationship = when {
            card.isBlocked -> stringResource(R.string.quaypass_checkin_card_blocked)
            card.isFriend -> stringResource(R.string.quaypass_checkin_card_friend_badge)
            card.requestReceived -> stringResource(R.string.quaypass_checkin_card_request_received)
            card.requestSent -> stringResource(R.string.quaypass_checkin_card_request_sent)
            card.displayName != null ->
                stringResource(R.string.quaypass_checkin_card_username_subtitle, card.username)
            else -> null
        }
        if (relationship != null) {
            Text(
                text = relationship,
                style = type.fact,
                color = if (isFocused) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!card.greeting.isNullOrBlank()) {
            Spacer(Modifier.height(Dimens.spacingSm))
            Text(
                text = card.greeting.orEmpty(),
                style = type.body,
                color = theme.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LastGame(title: String, coverUrl: String?) {
    val theme = LocalArgosyTheme.current
    val width = ComponentDefaults.CheckIn.coverWidthDp.dp
    Column(
        modifier = Modifier.width(width),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        val coverModifier = Modifier
            .weight(1f, fill = false)
            .aspectRatio(COVER_ASPECT)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceOverlay)
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = coverModifier
            )
        } else {
            Box(modifier = coverModifier)
        }
        Text(
            text = title,
            style = LocalArgosyType.current.fact,
            color = theme.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TicketAwardChip(amount: Int, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Text(
        text = stringResource(R.string.quaypass_checkin_card_ticket_award, amount),
        style = LocalArgosyType.current.fact,
        color = theme.statusWarning,
        modifier = modifier
            .background(theme.surfaceSunken, RoundedCornerShape(Dimens.radiusSmall))
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
    )
}

private fun decodePngAvatar(base64: String?): ImageBitmap? = base64?.let {
    runCatching {
        val bytes = android.util.Base64.decode(it, android.util.Base64.NO_WRAP)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

private fun formatTimestamp(context: Context, instant: Instant): String =
    formatClockDateTime(context, instant.toEpochMilli())
