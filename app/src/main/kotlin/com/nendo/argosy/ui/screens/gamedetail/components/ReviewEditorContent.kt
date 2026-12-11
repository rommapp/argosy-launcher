package com.nendo.argosy.ui.screens.gamedetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.social.GameReview
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyConfirmModal
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.screens.gamedetail.ReviewEditorSection
import com.nendo.argosy.ui.screens.gamedetail.ReviewEditorState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The review editor's body, drawn the same on the single screen and on the dual-screen upper
 * display. Focus is a section index the caller owns; the only Compose focus here is the text
 * field's, raised when [ReviewEditorState.keyboardRequest] changes.
 */
@Composable
fun ReviewEditorContent(
    state: ReviewEditorState,
    onSectionFocus: (ReviewEditorSection) -> Unit,
    onVerdictSelect: (Boolean) -> Unit,
    onVisibilitySelect: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDeletePrompt: () -> Unit,
    onDeleteConfirm: () -> Unit,
    onDiscardConfirm: () -> Unit,
    onConfirmDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val bodyFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.keyboardRequest) {
        if (state.keyboardRequest > 0) bodyFocusRequester.requestFocus()
    }

    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            EditorHeader(state = state)

            Spacer(modifier = Modifier.height(Dimens.spacingMd))

            SegmentedPreference(
                title = stringResource(R.string.reviews_editor_verdict_label),
                options = listOf(
                    stringResource(R.string.reviews_editor_verdict_up),
                    stringResource(R.string.reviews_editor_verdict_down)
                ),
                selectedIndex = if (state.recommended) 0 else 1,
                isFocused = state.section == ReviewEditorSection.VERDICT,
                onSelect = { index ->
                    onSectionFocus(ReviewEditorSection.VERDICT)
                    onVerdictSelect(index == 0)
                }
            )

            Spacer(modifier = Modifier.height(Dimens.spacingXs))

            SegmentedPreference(
                title = stringResource(R.string.reviews_editor_visibility_label),
                options = listOf(
                    stringResource(R.string.reviews_editor_visibility_friends),
                    stringResource(R.string.reviews_editor_visibility_public)
                ),
                selectedIndex = if (state.visibility == GameReview.VISIBILITY_PUBLIC) 1 else 0,
                isFocused = state.section == ReviewEditorSection.VISIBILITY,
                onSelect = { index ->
                    onSectionFocus(ReviewEditorSection.VISIBILITY)
                    onVisibilitySelect(if (index == 1) GameReview.VISIBILITY_PUBLIC else GameReview.VISIBILITY_FRIENDS)
                }
            )

            Spacer(modifier = Modifier.height(Dimens.spacingMd))

            BodyField(
                body = state.body,
                isFocused = state.section == ReviewEditorSection.BODY,
                enabled = !state.isSubmitting,
                focusRequester = bodyFocusRequester,
                onBodyChange = onBodyChange,
                onTap = {
                    onSectionFocus(ReviewEditorSection.BODY)
                    bodyFocusRequester.requestFocus()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            Spacer(modifier = Modifier.height(Dimens.spacingXs))

            RuneCounter(runesLeft = state.runesLeft, modifier = Modifier.align(Alignment.End))

            Spacer(modifier = Modifier.height(Dimens.spacingMd))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.isEditing) {
                    ActionButton(
                        label = stringResource(R.string.reviews_editor_delete),
                        onClick = onDeletePrompt,
                        icon = Icons.Default.Delete,
                        focused = state.section == ReviewEditorSection.DELETE,
                        accentColor = theme.statusCritical,
                        enabled = !state.isSubmitting
                    )
                }
                ActionButton(
                    label = stringResource(
                        when {
                            state.isSubmitting -> R.string.reviews_editor_submitting
                            state.isEditing -> R.string.reviews_editor_submit_update
                            else -> R.string.reviews_editor_submit
                        }
                    ),
                    onClick = onSubmit,
                    icon = Icons.AutoMirrored.Filled.Send,
                    focused = state.section == ReviewEditorSection.SUBMIT,
                    primary = true,
                    enabled = state.canSubmit
                )
            }
        }

        if (state.showDiscardConfirm) {
            ArgosyConfirmModal(
                title = stringResource(R.string.reviews_editor_discard_title),
                message = stringResource(R.string.reviews_editor_discard_message),
                confirmLabel = stringResource(R.string.reviews_editor_discard_action),
                onConfirm = onDiscardConfirm,
                onDismiss = onConfirmDismiss,
                focusedIndex = state.confirmFocusIndex,
                destructive = true
            )
        }

        if (state.showDeleteConfirm) {
            ArgosyConfirmModal(
                title = stringResource(R.string.reviews_editor_delete_title),
                message = stringResource(R.string.reviews_editor_delete_message),
                confirmLabel = stringResource(R.string.reviews_editor_delete_action),
                onConfirm = onDeleteConfirm,
                onDismiss = onConfirmDismiss,
                focusedIndex = state.confirmFocusIndex,
                destructive = true
            )
        }
    }
}

/**
 * The bar only carries what the focused control does not already show: the horizontal adjust
 * on a two-way choice, the keyboard on the text box, and the two buttons that work from
 * anywhere in the editor. Nothing is listed while a confirmation is up.
 */
@Composable
fun reviewEditorFooterHints(state: ReviewEditorState): List<Pair<InputButton, String>> {
    if (state.hasConfirm) return emptyList()
    val adjust = stringResource(R.string.reviews_editor_footer_adjust)
    val type = stringResource(R.string.reviews_editor_footer_type)
    val select = stringResource(R.string.reviews_editor_footer_select)
    val submit = stringResource(R.string.reviews_editor_footer_submit)
    val delete = stringResource(R.string.reviews_editor_footer_delete)
    val back = stringResource(R.string.reviews_editor_footer_back)
    return buildList {
        when (state.section) {
            ReviewEditorSection.VERDICT,
            ReviewEditorSection.VISIBILITY -> add(InputButton.DPAD_HORIZONTAL to adjust)
            ReviewEditorSection.BODY -> add(InputButton.A to type)
            ReviewEditorSection.SUBMIT,
            ReviewEditorSection.DELETE -> add(InputButton.A to select)
        }
        add(InputButton.START to submit)
        if (state.isEditing) add(InputButton.Y to delete)
        add(InputButton.B to back)
    }
}

@Composable
private fun EditorHeader(state: ReviewEditorState) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Box(
            modifier = Modifier
                .size(width = Dimens.storageGameCoverWidth, height = Dimens.storageGameCoverHeight)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .background(theme.surfaceRaised)
        ) {
            if (state.coverPath != null) {
                AsyncImage(
                    model = rememberFileImageModel(state.coverPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    if (state.isEditing) R.string.reviews_editor_title_edit else R.string.reviews_editor_title
                ),
                style = type.caption,
                color = theme.accentInk
            )
            Text(
                text = state.gameTitle,
                style = type.sectionTitle,
                color = theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (state.platformName.isNotBlank()) {
                Text(
                    text = state.platformName,
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BodyField(
    body: String,
    isFocused: Boolean,
    enabled: Boolean,
    focusRequester: FocusRequester,
    onBodyChange: (String) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Box(
        modifier = modifier
            .background(pageCardFill(), shape)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onTap)
            .padding(Dimens.spacingMd)
    ) {
        if (body.isEmpty()) {
            Text(
                text = stringResource(R.string.reviews_editor_body_placeholder),
                style = type.body,
                color = theme.textFaint
            )
        }
        BasicTextField(
            value = body,
            onValueChange = onBodyChange,
            enabled = enabled,
            textStyle = type.body.copy(color = theme.textPrimary),
            cursorBrush = SolidColor(theme.accent),
            singleLine = false,
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
        )
    }
}

@Composable
private fun RuneCounter(runesLeft: Int, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val text = if (runesLeft >= 0) {
        pluralStringResource(R.plurals.reviews_editor_chars_left, runesLeft, runesLeft)
    } else {
        pluralStringResource(R.plurals.reviews_editor_chars_over, -runesLeft, -runesLeft)
    }
    Text(
        text = text,
        style = LocalArgosyType.current.caption,
        color = if (runesLeft >= 0) theme.textSecondary else theme.statusCritical,
        modifier = modifier
    )
}
