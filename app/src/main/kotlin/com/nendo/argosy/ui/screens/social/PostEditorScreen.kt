package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Send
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.friends.UserAvatar
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.TextFieldSurface
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.util.clickableNoFocus

private const val BODY_MIN_LINES = 4

@Composable
fun PostEditorScreen(
    onBack: () -> Unit,
    onPosted: () -> Unit,
    onNavigateToDoodle: (gameId: Int?, gameTitle: String?, gameCoverPath: String?, doodleData: String?) -> Unit,
    initialDoodleData: String? = null,
    initialDoodleSize: Int? = null,
    initialDoodleGameId: Int? = null,
    initialDoodleGameTitle: String? = null,
    initialDoodleGameCoverPath: String? = null,
    viewModel: PostEditorViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val bodyFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(initialDoodleData, initialDoodleSize) {
        when {
            initialDoodleData == null -> Unit
            initialDoodleData.isEmpty() -> viewModel.removeDoodle()
            initialDoodleSize != null -> viewModel.attachDoodle(initialDoodleData, initialDoodleSize)
        }
    }

    LaunchedEffect(initialDoodleGameId, initialDoodleGameTitle) {
        if (initialDoodleGameId != null || initialDoodleGameTitle != null) {
            viewModel.setLinkedGame(initialDoodleGameId, initialDoodleGameTitle, initialDoodleGameCoverPath)
        }
    }

    val openDoodle = {
        val state = viewModel.uiState.value
        onNavigateToDoodle(state.linkedGameId, state.linkedGameTitle, state.linkedGameCoverPath, state.doodleData)
    }
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(viewModel, onBack, onNavigateToDoodle) {
        PostEditorInputHandler(
            viewModel = viewModel,
            onNavigateBack = onBack,
            onNavigateToDoodle = openDoodle
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = "post_editor")
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = "post_editor")
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.bodyKeyboardOpen) {
        if (uiState.bodyKeyboardOpen) focusManager.clearFocus()
    }

    ControllerKeyboardSession(
        open = uiState.bodyKeyboardOpen,
        label = stringResource(R.string.social_posteditor_body_keyboard_label),
        text = uiState.body,
        onTextChange = viewModel::setBody,
        onSubmit = viewModel::closeBodyKeyboard,
        onClose = viewModel::closeBodyKeyboard,
        submitLabel = stringResource(R.string.social_posteditor_body_keyboard_submit),
        placeholder = stringResource(R.string.social_posteditor_body_placeholder),
        maxLength = POST_BODY_MAX_LENGTH,
        multiLine = true,
        onSystemKeyboard = {
            viewModel.closeBodyKeyboard()
            bodyFocusRequester.requestFocus()
            keyboardController?.show()
        }
    )

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is PostEditorEvent.Posted -> onPosted()
                is PostEditorEvent.Error -> {}
            }
        }
    }

    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.Social
    val section = uiState.currentSection

    val short = isShortScreen()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val artWidth = when {
            short || maxWidth < tokens.paneMinWidthDp.dp -> tokens.createArtShortWidthDp.dp
            maxWidth >= tokens.wideMinWidthDp.dp -> tokens.createArtWidthDp.dp
            else -> tokens.createArtNarrowWidthDp.dp
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = tokens.edgeInsetDp.dp,
                    end = tokens.edgeInsetDp.dp,
                    top = tokens.topInsetDp.dp,
                    bottom = withNavBarClearance(Dimens.spacingMd)
                ),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                IconActionButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.social_posteditor_footer_back),
                    onClick = { inputHandler.onBack() }
                )
                Text(text = stringResource(R.string.social_posteditor_screen_title), style = type.screenTitle, color = theme.textPrimary)
            }

            SocialPanel(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Row(modifier = Modifier.fillMaxSize()) {
                    ArtSide(gradient = null, modifier = Modifier.width(artWidth).fillMaxHeight()) {
                        DoodleTarget(
                            doodleData = uiState.doodleData,
                            focused = section == PostEditorSection.DOODLE,
                            onClick = {
                                viewModel.focusSection(PostEditorSection.DOODLE)
                                openDoodle()
                            }
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(if (short) Dimens.spacingMd else Dimens.spacingLg),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                    ) {
                        if (!short) AuthorLine(author = uiState.author, bodyLength = uiState.body.length)
                        ControllerKeyboardTapTarget(
                            onTap = viewModel::openBodyKeyboard,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            ArgosyTextField(
                                value = uiState.body,
                                onValueChange = viewModel::setBody,
                                focused = section == PostEditorSection.BODY,
                                placeholder = stringResource(R.string.social_posteditor_body_placeholder),
                                singleLine = false,
                                minLines = if (short) 1 else BODY_MIN_LINES,
                                surface = TextFieldSurface.Sunken,
                                focusRequester = bodyFocusRequester,
                                onFocusChanged = { if (it.isFocused) viewModel.closeBodyKeyboard() }
                            )
                        }
                        GameTile(
                            title = uiState.linkedGameTitle,
                            coverPath = uiState.linkedGameCoverPath,
                            playMinutes = uiState.linkedGamePlayMinutes,
                            focused = section == PostEditorSection.GAME,
                            onClick = {
                                viewModel.focusSection(PostEditorSection.GAME)
                                viewModel.showGamePicker()
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                if (uiState.showVisibility) {
                    Text(
                        text = stringResource(R.string.social_posteditor_visibility_label),
                        style = type.body.copy(fontWeight = FontWeight.Bold),
                        color = theme.textPrimary,
                        maxLines = 1
                    )
                    val visibilityFocused = section == PostEditorSection.VISIBILITY
                    ChoiceChip(
                        label = stringResource(R.string.social_posteditor_visibility_public),
                        selected = uiState.isPublic,
                        focused = visibilityFocused && uiState.isPublic,
                        onClick = { if (!uiState.isPublic) viewModel.togglePublic() }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.social_posteditor_visibility_friends_only),
                        selected = !uiState.isPublic,
                        focused = visibilityFocused && !uiState.isPublic,
                        onClick = { if (uiState.isPublic) viewModel.togglePublic() }
                    )
                }
                Text(
                    text = stringResource(
                        if (uiState.showVisibility && uiState.isPublic) R.string.social_posteditor_visibility_public_desc
                        else R.string.social_posteditor_visibility_friends_desc
                    ),
                    style = type.fact,
                    color = theme.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ActionButton(
                    label = stringResource(R.string.social_posteditor_footer_discard),
                    icon = Icons.Default.Delete,
                    focused = section == PostEditorSection.DISCARD,
                    onClick = { inputHandler.discard() }
                )
                ActionButton(
                    label = stringResource(R.string.social_posteditor_footer_post),
                    icon = Icons.Default.Send,
                    glyph = InputButton.START,
                    primary = true,
                    enabled = uiState.canPost,
                    focused = section == PostEditorSection.POST,
                    onClick = { if (uiState.canPost) viewModel.showPostConfirm() }
                )
            }
        }
    }

    if (uiState.showPostConfirm) {
        PostConfirmDialog(
            isPosting = uiState.isPosting,
            focusIndex = uiState.postConfirmFocusIndex,
            isPublic = uiState.isPublic,
            hasGame = uiState.linkedGameId != null,
            onPost = { viewModel.post() },
            onCancel = { viewModel.hidePostConfirm() }
        )
    }

    if (uiState.showDiscardDialog) {
        DiscardPostDialog(
            focusIndex = uiState.discardFocusIndex,
            onDiscard = {
                viewModel.hideDiscardDialog()
                onBack()
            },
            onCancel = { viewModel.hideDiscardDialog() }
        )
    }

    if (uiState.showGamePicker) {
        GamePickerModal(
            title = stringResource(R.string.social_postgamepicker_modal_title),
            placeholder = stringResource(R.string.social_postgamepicker_search_placeholder),
            query = uiState.gamePickerQuery,
            results = uiState.gamePickerResults,
            focusIndex = uiState.gamePickerFocusIndex,
            searchFocused = uiState.gamePickerSearchFocused,
            keyboardOpen = uiState.gamePickerKeyboardOpen,
            onQueryChange = viewModel::updateGamePickerQuery,
            onOpenKeyboard = viewModel::openGamePickerKeyboard,
            onCloseKeyboard = viewModel::closeGamePickerKeyboard,
            onSelectIndex = { index ->
                viewModel.focusGamePickerList()
                viewModel.moveGamePickerFocus(index)
                viewModel.selectGame()
            },
            onDismiss = viewModel::hideGamePicker,
            clearLabel = stringResource(R.string.social_postgamepicker_no_game)
        )
    }
}

@Composable
private fun AuthorLine(author: SocialUser?, bodyLength: Int) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        if (author != null) {
            UserAvatar(user = author, size = Dimens.avatarMd)
        }
        Text(
            text = author?.displayName.orEmpty(),
            style = type.row.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.social_posteditor_body_counter, bodyLength, POST_BODY_MAX_LENGTH),
            style = type.fact,
            color = theme.textFaint,
            maxLines = 1
        )
    }
}

@Composable
private fun DoodleTarget(doodleData: String?, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    Box(
        modifier = Modifier
            .padding(if (isShortScreen()) Dimens.spacingMd else Dimens.spacingLg)
            .fillMaxWidth()
            .aspectRatio(1f)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Ring, shape = shape)
            .clip(shape)
            .background(theme.surfaceSunken)
            .clickableNoFocus(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (doodleData != null) {
            PostDoodle(data = doodleData, modifier = Modifier.fillMaxSize())
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                Icon(Icons.Default.Add, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(Dimens.iconLg))
                Text(
                    text = stringResource(R.string.social_posteditor_doodle_add_label),
                    style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textSecondary
                )
            }
        }
    }
}

@Composable
private fun GameTile(title: String?, coverPath: String?, playMinutes: Int, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val short = isShortScreen()
    val coverHeight = with(ComponentDefaults.Social) { if (short) gameTileCoverShortHeightDp else gameTileCoverHeightDp }.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(with(ComponentDefaults.Social) { if (short) gameTileShortHeightDp else gameTileHeightDp }.dp)
            .background(theme.surfaceSunken, shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(if (short) Dimens.spacingSm else Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (short) Dimens.spacingSm else Dimens.spacingMd)
    ) {
        if (title != null) {
            GameCover(thumb = null, path = coverPath, modifier = Modifier.height(coverHeight), contentDescription = title)
        } else {
            Box(
                modifier = Modifier
                    .height(coverHeight)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(Dimens.radiusSmall))
                    .background(theme.surfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = theme.textFaint, modifier = Modifier.size(Dimens.iconMd))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(
                text = title ?: stringResource(R.string.social_posteditor_game_link_label),
                style = if (short) type.row else type.sectionTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (title != null && playMinutes > 0 && !short) {
                Text(text = stringResource(R.string.social_posteditor_your_play_time), style = type.fact, color = theme.textFaint, maxLines = 1)
                Text(text = playTimeText(playMinutes), style = type.row, color = theme.textPrimary, maxLines = 1)
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(Dimens.iconMd))
    }
}

@Composable
private fun PostConfirmDialog(
    isPosting: Boolean,
    focusIndex: Int,
    isPublic: Boolean,
    hasGame: Boolean,
    onPost: () -> Unit,
    onCancel: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Modal(title = stringResource(R.string.social_postconfirm_modal_title)) {
        if (isPosting) {
            Row(
                modifier = Modifier.padding(vertical = Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                BusyIndicator(modifier = Modifier.size(Dimens.iconMd))
                Text(text = stringResource(R.string.social_postconfirm_posting), style = type.body, color = theme.textPrimary)
            }
        } else {
            Text(
                text = stringResource(
                    if (hasGame && isPublic) R.string.social_postconfirm_visibility_public
                    else R.string.social_postconfirm_visibility_friends
                ),
                style = type.body,
                color = theme.textSecondary,
                modifier = Modifier.padding(bottom = Dimens.spacingSm)
            )
            OptionItem(
                icon = Icons.Default.Send,
                label = stringResource(R.string.social_postconfirm_option_post),
                isFocused = focusIndex == 0,
                onClick = onPost
            )
            OptionItem(
                icon = Icons.Default.Close,
                label = stringResource(R.string.social_postconfirm_option_cancel),
                isFocused = focusIndex == 1,
                onClick = onCancel
            )
        }
    }
}

@Composable
private fun DiscardPostDialog(
    focusIndex: Int,
    onDiscard: () -> Unit,
    onCancel: () -> Unit
) {
    Modal(title = stringResource(R.string.social_discardpost_modal_title)) {
        Text(
            text = stringResource(R.string.social_discardpost_body),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.padding(bottom = Dimens.spacingSm)
        )
        OptionItem(
            icon = Icons.Default.Delete,
            label = stringResource(R.string.social_discardpost_option_discard),
            isFocused = focusIndex == 0,
            isDangerous = true,
            onClick = onDiscard
        )
        OptionItem(
            icon = Icons.Default.Edit,
            label = stringResource(R.string.social_discardpost_option_keep_editing),
            isFocused = focusIndex == 1,
            onClick = onCancel
        )
    }
}

internal class PostEditorInputHandler(
    private val viewModel: PostEditorViewModel,
    private val onNavigateBack: () -> Unit,
    private val onNavigateToDoodle: () -> Unit
) : InputHandler {

    private fun vertical(delta: Int): InputResult {
        val state = viewModel.uiState.value
        when {
            state.showGamePicker && delta > 0 && state.gamePickerSearchFocused -> viewModel.focusGamePickerList()
            state.showGamePicker && delta < 0 && !state.gamePickerSearchFocused && state.gamePickerFocusIndex == 0 ->
                viewModel.focusGamePickerSearch()
            state.showGamePicker -> if (!state.gamePickerSearchFocused) viewModel.moveGamePickerFocus(delta)
            state.showPostConfirm -> viewModel.movePostConfirmFocus(delta)
            state.showDiscardDialog -> viewModel.moveDiscardFocus(delta)
            else -> viewModel.moveSection(if (delta < 0) NavDirection.UP else NavDirection.DOWN)
        }
        return InputResult.HANDLED
    }

    private fun horizontal(direction: NavDirection): InputResult {
        if (!viewModel.uiState.value.anyModal) viewModel.moveSection(direction)
        return InputResult.HANDLED
    }

    override fun onUp(): InputResult = vertical(-1)

    override fun onDown(): InputResult = vertical(1)

    override fun onLeft(): InputResult = horizontal(NavDirection.LEFT)

    override fun onRight(): InputResult = horizontal(NavDirection.RIGHT)

    fun discard() {
        if (viewModel.uiState.value.hasContent) viewModel.showDiscardDialog() else onNavigateBack()
    }

    override fun onConfirm(): InputResult {
        val state = viewModel.uiState.value
        when {
            state.showGamePicker ->
                if (state.gamePickerSearchFocused) viewModel.openGamePickerKeyboard() else viewModel.selectGame()
            state.showPostConfirm -> if (state.postConfirmFocusIndex == 0) viewModel.post() else viewModel.hidePostConfirm()
            state.showDiscardDialog -> {
                val discard = state.discardFocusIndex == 0
                viewModel.hideDiscardDialog()
                if (discard) onNavigateBack()
            }
            else -> when (state.currentSection) {
                PostEditorSection.BODY -> viewModel.openBodyKeyboard()
                PostEditorSection.GAME -> viewModel.showGamePicker()
                PostEditorSection.VISIBILITY -> viewModel.togglePublic()
                PostEditorSection.DOODLE -> onNavigateToDoodle()
                PostEditorSection.DISCARD -> discard()
                PostEditorSection.POST -> if (state.canPost) viewModel.showPostConfirm()
            }
        }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        val state = viewModel.uiState.value
        when {
            state.showGamePicker -> viewModel.hideGamePicker()
            state.showPostConfirm -> viewModel.hidePostConfirm()
            state.showDiscardDialog -> viewModel.hideDiscardDialog()
            else -> discard()
        }
        return InputResult.HANDLED
    }

    override fun onMenu(): InputResult {
        val state = viewModel.uiState.value
        if (!state.anyModal && state.canPost) viewModel.showPostConfirm()
        return InputResult.HANDLED
    }

    override fun onSelect(): InputResult = if (viewModel.uiState.value.anyModal) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onSecondaryAction(): InputResult = if (viewModel.uiState.value.anyModal) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onContextMenu(): InputResult = if (viewModel.uiState.value.anyModal) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onPrevSection(): InputResult = vertical(-1)

    override fun onNextSection(): InputResult = vertical(1)
}
