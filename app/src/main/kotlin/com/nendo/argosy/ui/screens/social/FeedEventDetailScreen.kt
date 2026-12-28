package com.nendo.argosy.ui.screens.social

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.FeedComment
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.FeedEventType
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.friends.UserAvatar
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.parseInlineMarkdown
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatRelativeTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val COMMENT_INPUT_MAX_LINES = 4
private const val EVEN_SHARE = 0.5f

data class FeedEventDetailUiState(
    val event: FeedEventDto? = null,
    val comments: List<FeedComment> = emptyList(),
    val isLoading: Boolean = true,
    val focus: PostPageFocus = PostPageFocus(),
    val stacked: Boolean = false,
    val commentText: String = "",
    val commentKeyboardOpen: Boolean = false,
    val localGameId: Long? = null,
    val localPlayMinutes: Int = 0,
    val localUserId: String? = null,
    val localAvatarDoodle: String? = null
) {
    val focusedComment: FeedComment?
        get() = comments.getOrNull(focus.commentIndex).takeIf { focus.onComments }

    val onAddComment: Boolean
        get() = focus.onComments && focus.commentIndex >= comments.size
}

@HiltViewModel
class FeedEventDetailViewModel @Inject constructor(
    private val socialRepository: SocialRepository,
    private val gameRepository: GameRepository,
    syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedEventDetailUiState())
    val uiState: StateFlow<FeedEventDetailUiState> = _uiState.asStateFlow()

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
    }

    fun loadEvent(eventId: String) {
        socialRepository.getEvent(eventId)
        socialRepository.requestEventComments(eventId)
        viewModelScope.launch {
            combine(
                socialRepository.feedEvents,
                socialRepository.eventComments
            ) { events, commentsMap ->
                val event = events.find { it.id == eventId }
                val embeddedComments = event?.comments ?: emptyList()
                val realtimeComments = commentsMap[eventId] ?: emptyList()
                val allComments = mergeComments(embeddedComments, realtimeComments)
                event to allComments
            }.collect { (event, comments) ->
                val igdbId = event?.igdbId ?: event?.game?.igdbId
                val localGame = if (igdbId != null && _uiState.value.localGameId == null) {
                    gameRepository.getByIgdbId(igdbId.toLong())
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        event = event,
                        isLoading = event == null,
                        comments = comments,
                        focus = state.focus.copy(commentIndex = state.focus.commentIndex.coerceIn(0, comments.size)),
                        localGameId = state.localGameId ?: localGame?.id,
                        localPlayMinutes = localGame?.playTimeMinutes ?: state.localPlayMinutes
                    )
                }
            }
        }
    }

    private fun mergeComments(
        embedded: List<FeedComment>,
        realtime: List<FeedComment>
    ): List<FeedComment> {
        if (realtime.isEmpty()) return embedded
        if (embedded.isEmpty()) return realtime
        val embeddedIds = embedded.map { it.id }.toSet()
        val newComments = realtime.filter { it.id !in embeddedIds }
        return embedded + newComments
    }

    fun likeEvent() {
        _uiState.value.event?.let { event ->
            socialRepository.likeEvent(event.id)
        }
    }

    fun updateCommentText(text: String) {
        _uiState.update { it.copy(commentText = text) }
    }

    fun submitComment() {
        val state = _uiState.value
        val event = state.event ?: return
        val text = state.commentText.trim()
        if (text.isEmpty()) return

        if (!socialRepository.commentEvent(event.id, text)) return
        _uiState.update { it.copy(commentText = "", commentKeyboardOpen = false) }
    }

    fun openCommentKeyboard() {
        _uiState.update {
            it.copy(
                focus = it.focus.copy(onComments = true, commentIndex = it.comments.size),
                commentKeyboardOpen = true
            )
        }
    }

    fun closeCommentKeyboard() {
        _uiState.update { it.copy(commentKeyboardOpen = false) }
    }

    fun setStacked(stacked: Boolean) {
        _uiState.update { it.copy(stacked = stacked) }
    }

    fun setFocus(focus: PostPageFocus) {
        _uiState.update { it.copy(focus = focus) }
    }

    private fun move(direction: NavDirection): InputResult {
        if (_uiState.value.commentKeyboardOpen) return InputResult.HANDLED
        _uiState.update { state ->
            state.copy(
                focus = postPageNavigate(
                    focus = state.focus,
                    direction = direction,
                    hasPoster = state.event?.user != null,
                    hasGame = state.localGameId != null,
                    commentCount = state.comments.size,
                    stacked = state.stacked
                )
            )
        }
        return InputResult.HANDLED
    }

    fun createInputHandler(
        onBack: () -> Unit,
        onNavigateToGame: (Long) -> Unit,
        onViewProfile: (String) -> Unit = {}
    ): InputHandler = object : InputHandler {
        override fun onUp(): InputResult = move(NavDirection.UP)
        override fun onDown(): InputResult = move(NavDirection.DOWN)
        override fun onLeft(): InputResult = move(NavDirection.LEFT)
        override fun onRight(): InputResult = move(NavDirection.RIGHT)

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            when {
                state.commentKeyboardOpen -> submitComment()
                state.onAddComment -> openCommentKeyboard()
                state.focus.onComments -> state.focusedComment?.user?.profileId?.let(onViewProfile)
                state.focus.postStop == PostPageStop.POSTER && state.event?.user != null ->
                    state.event.user.profileId?.let(onViewProfile)
                state.focus.postStop == PostPageStop.VIEW_GAME && state.localGameId != null ->
                    onNavigateToGame(state.localGameId)
                else -> likeEvent()
            }
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            if (_uiState.value.commentKeyboardOpen) {
                closeCommentKeyboard()
                return InputResult.HANDLED
            }
            onBack()
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            likeEvent()
            return InputResult.HANDLED
        }

        override fun onContextMenu(): InputResult {
            val gameId = _uiState.value.localGameId ?: return InputResult.UNHANDLED
            onNavigateToGame(gameId)
            return InputResult.HANDLED
        }
    }
}

@Composable
fun FeedEventDetailScreen(
    eventId: String,
    onBack: () -> Unit,
    onNavigateToGame: (Long) -> Unit = {},
    onViewProfile: (String) -> Unit = {},
    viewModel: FeedEventDetailViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onNavigateToGame, onViewProfile) {
        viewModel.createInputHandler(
            onBack = onBack,
            onNavigateToGame = onNavigateToGame,
            onViewProfile = onViewProfile
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = "social/event")
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = "social/event")
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(eventId) {
        viewModel.loadEvent(eventId)
    }

    val uiState by viewModel.uiState.collectAsState()
    val commentFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var commentSystemKeyboard by remember { mutableStateOf(false) }
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.Social

    LaunchedEffect(uiState.commentKeyboardOpen) {
        if (uiState.commentKeyboardOpen) focusManager.clearFocus()
    }

    ControllerKeyboardSession(
        open = uiState.commentKeyboardOpen,
        label = stringResource(R.string.social_eventdetail_comment_keyboard_label),
        text = uiState.commentText,
        onTextChange = viewModel::updateCommentText,
        onSubmit = viewModel::submitComment,
        onClose = viewModel::closeCommentKeyboard,
        submitLabel = stringResource(R.string.social_eventdetail_comment_keyboard_submit),
        placeholder = stringResource(R.string.social_eventdetail_comment_input_placeholder),
        canSubmit = uiState.commentText.isNotBlank(),
        onSystemKeyboard = {
            viewModel.closeCommentKeyboard()
            commentFocusRequester.requestFocus()
            keyboardController?.show()
        }
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val stacked = maxWidth < tokens.paneMinWidthDp.dp
        val postWidth = if (maxWidth >= tokens.wideMinWidthDp.dp) tokens.postCardWidthDp.dp else tokens.postCardNarrowWidthDp.dp
        LaunchedEffect(stacked) { viewModel.setStacked(stacked) }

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                IconActionButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.social_eventdetail_hint_back),
                    onClick = { inputHandler.onBack() }
                )
                Text(text = stringResource(R.string.social_post_screen_title), style = type.screenTitle, color = theme.textPrimary)
            }
            val event = uiState.event
            if (uiState.isLoading || event == null) {
                SocialMessage(title = stringResource(R.string.social_post_loading), busy = true)
            } else {
                val post: @Composable (Modifier) -> Unit = { modifier ->
                    PostBody(
                        event = event,
                        uiState = uiState,
                        modifier = modifier,
                        onViewProfile = onViewProfile,
                        onLike = viewModel::likeEvent,
                        onViewGame = { uiState.localGameId?.let(onNavigateToGame) }
                    )
                }
                val comments: @Composable (Modifier) -> Unit = { modifier ->
                    CommentsColumn(
                        uiState = uiState,
                        modifier = modifier,
                        commentFocusRequester = commentFocusRequester,
                        systemKeyboardActive = commentSystemKeyboard,
                        onSystemKeyboardFocus = { focused ->
                            commentSystemKeyboard = focused
                            if (focused) viewModel.closeCommentKeyboard()
                        },
                        onCommentTextChange = viewModel::updateCommentText,
                        onSubmitComment = viewModel::submitComment,
                        onAddComment = viewModel::openCommentKeyboard,
                        onViewProfile = onViewProfile
                    )
                }
                if (stacked) {
                    val postShare by animateFloatAsState(
                        targetValue = when {
                            !isShortScreen() -> EVEN_SHARE
                            uiState.focus.onComments -> 1f - tokens.shortFocusedShare
                            else -> tokens.shortFocusedShare
                        },
                        animationSpec = if (reducedMotion()) snap() else tween(Motion.durationSlide, easing = Motion.argosyEase),
                        label = "post-share"
                    )
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                        post(Modifier.fillMaxWidth().weight(postShare))
                        comments(Modifier.fillMaxWidth().weight(1f - postShare))
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(tokens.columnGapDp.dp)) {
                        post(Modifier.width(postWidth))
                        comments(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun PostBody(
    event: FeedEventDto,
    uiState: FeedEventDetailUiState,
    modifier: Modifier,
    onViewProfile: (String) -> Unit,
    onLike: () -> Unit,
    onViewGame: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val focus = uiState.focus
    val postFocused = !focus.onComments && !uiState.commentKeyboardOpen
    val scrollState = rememberScrollState()
    val lines = postLines(event)
    val doodle = event.doodleData
    val title = event.gameTitle
    val short = isShortScreen()
    var opened by remember(event.id) { mutableStateOf(false) }
    LaunchedEffect(event.id, focus.postStop) {
        if (short && opened) {
            scrollState.animateScrollTo(if (focus.postStop == PostPageStop.POSTER) 0 else scrollState.maxValue)
        }
        opened = true
    }

    SocialPanel(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .scrollEdgeFade(scrollState)
                .verticalScroll(scrollState)
                .padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(if (short) Dimens.spacingSm else Dimens.spacingMd)
        ) {
            val user = event.user
            PosterLine(
                user = user,
                createdAt = event.createdAt,
                avatarSize = Dimens.avatarSm,
                focused = postFocused && focus.postStop == PostPageStop.POSTER,
                onClick = user?.profileId?.let { { onViewProfile(it) } }
            )
            if (doodle != null) {
                PostDoodle(data = doodle, modifier = Modifier.fillMaxWidth())
            }
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                    if (!short) {
                        PostCover(
                            event = event,
                            coverHeight = if (doodle != null) ComponentDefaults.Social.feedCoverHeightDp.dp else ComponentDefaults.Social.postCoverHeightDp.dp
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                        Text(
                            text = title,
                            style = if (doodle != null || short) type.row.copy(fontWeight = FontWeight.Bold) else type.screenTitle,
                            color = theme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        event.game?.platform?.let { platform ->
                            Text(text = platform, style = type.fact, color = theme.textFaint, maxLines = 1)
                        }
                        lines.rating?.let { RatingStars(it) }
                    }
                }
            }
            Text(text = lines.label, style = type.fact, color = theme.textFaint, maxLines = 1)
            if (lines.main != null && lines.main != title) {
                Text(text = lines.main, style = type.row.copy(fontWeight = FontWeight.Bold), color = theme.textPrimary)
            }
            val body = lines.body ?: lines.fact?.takeIf { it != title }
            if (body != null) {
                Text(
                    text = parseInlineMarkdown(text = body, linkColor = theme.accentInk),
                    style = type.body,
                    color = theme.textSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                LikeControl(
                    liked = event.isLikedByMe,
                    count = event.likeCount,
                    focused = postFocused && focus.postStop == PostPageStop.LIKE,
                    onClick = onLike
                )
                Text(
                    text = stringResource(R.string.social_post_comment_count, event.commentCount),
                    style = type.fact,
                    color = theme.textFaint,
                    maxLines = 1
                )
            }
            Box(modifier = Modifier.fillMaxWidth().height(Dimens.borderThin).background(theme.hairlineLow))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                if (uiState.localPlayMinutes > 0) {
                    Text(text = stringResource(R.string.social_post_your_play_time), style = type.body, color = theme.textFaint, maxLines = 1)
                    Text(
                        text = playTimeText(uiState.localPlayMinutes),
                        style = type.fact,
                        color = theme.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Box(modifier = Modifier.weight(1f))
                }
                if (uiState.localGameId != null) {
                    ActionButton(
                        label = stringResource(R.string.social_post_view_game),
                        icon = Icons.Default.SportsEsports,
                        glyph = InputButton.X,
                        focused = postFocused && focus.postStop == PostPageStop.VIEW_GAME,
                        onClick = onViewGame
                    )
                }
            }
        }
    }
}

@Composable
private fun LikeControl(liked: Boolean, count: Int, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Button, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = null,
            tint = if (focused) theme.accent else if (liked) theme.textPrimary else theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Text(
            text = stringResource(if (liked) R.string.social_post_unlike else R.string.social_post_like),
            style = LocalArgosyType.current.body.copy(fontWeight = FontWeight.Bold),
            color = if (focused || liked) theme.textPrimary else theme.textSecondary,
            maxLines = 1
        )
        Text(text = count.toString(), style = LocalArgosyType.current.fact, color = theme.textFaint, maxLines = 1)
        InputGlyph(button = InputButton.Y)
    }
}

@Composable
private fun CommentsColumn(
    uiState: FeedEventDetailUiState,
    modifier: Modifier,
    commentFocusRequester: FocusRequester,
    systemKeyboardActive: Boolean,
    onSystemKeyboardFocus: (Boolean) -> Unit,
    onCommentTextChange: (String) -> Unit,
    onSubmitComment: () -> Unit,
    onAddComment: () -> Unit,
    onViewProfile: (String) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val comments = uiState.comments
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val focus = uiState.focus

    LaunchedEffect(focus.commentIndex, focus.onComments, uiState.commentKeyboardOpen) {
        when {
            !focus.onComments -> Unit
            focus.commentIndex <= 0 -> listState.scrollToItem(0)
            else -> listState.scrollToItemCentered(focus.commentIndex.coerceAtMost(comments.size), animate = !reduced)
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        SocialHeader(title = stringResource(R.string.social_post_header_comments), count = comments.size.toString())
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).scrollEdgeFade(listState),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            contentPadding = PaddingValues(bottom = Dimens.spacingXl)
        ) {
            itemsIndexed(comments, key = { _, comment -> comment.id }) { index, comment ->
                val user = comment.user
                SocialPanel(
                    modifier = Modifier.fillMaxWidth(),
                    focused = focus.onComments && !uiState.commentKeyboardOpen && index == focus.commentIndex,
                    onClick = user?.profileId?.let { { onViewProfile(it) } }
                ) {
                    Row(modifier = Modifier.padding(Dimens.spacingMd), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                        if (user != null) {
                            UserAvatar(user = user, size = Dimens.avatarXs)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs / 2)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                                Text(
                                    text = user?.displayName.orEmpty(),
                                    style = type.body.copy(fontWeight = FontWeight.Bold),
                                    color = theme.textPrimary,
                                    maxLines = 1
                                )
                                Text(
                                    text = formatRelativeTime(LocalContext.current, comment.createdAt),
                                    style = type.fact,
                                    color = theme.textFaint,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = parseInlineMarkdown(text = comment.content, linkColor = theme.accentInk),
                                style = type.body,
                                color = theme.textSecondary
                            )
                        }
                    }
                }
            }
            item(key = "add_comment") {
                if (uiState.commentKeyboardOpen || systemKeyboardActive || uiState.commentText.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                        ControllerKeyboardTapTarget(onTap = onAddComment, modifier = Modifier.weight(1f)) {
                            ArgosyTextField(
                                value = uiState.commentText,
                                onValueChange = onCommentTextChange,
                                focused = uiState.onAddComment,
                                placeholder = stringResource(R.string.social_eventdetail_comment_input_placeholder),
                                singleLine = false,
                                maxLines = COMMENT_INPUT_MAX_LINES,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { onSubmitComment() }),
                                focusRequester = commentFocusRequester,
                                onFocusChanged = { onSystemKeyboardFocus(it.isFocused) }
                            )
                        }
                        IconActionButton(
                            icon = Icons.Default.Send,
                            contentDescription = stringResource(R.string.social_eventdetail_comment_send_desc),
                            onClick = onSubmitComment,
                            focused = uiState.commentKeyboardOpen && uiState.commentText.isNotBlank(),
                            enabled = uiState.commentText.isNotBlank()
                        )
                    }
                } else {
                    SocialPanel(modifier = Modifier.fillMaxWidth(), focused = uiState.onAddComment, onClick = onAddComment) {
                        Row(
                            modifier = Modifier.padding(Dimens.spacingMd),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = theme.textPrimary, modifier = Modifier.size(Dimens.iconMd))
                            Text(
                                text = stringResource(R.string.social_post_add_comment),
                                style = type.body.copy(fontWeight = FontWeight.Bold),
                                color = theme.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
