package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nendo.argosy.ui.primitives.BusyIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import coil.compose.AsyncImage
import com.nendo.argosy.data.netplay.CoreSubState
import com.nendo.argosy.data.netplay.JoinCandidate
import com.nendo.argosy.data.netplay.JoinVariant
import com.nendo.argosy.data.netplay.NetplayJoinFailure
import com.nendo.argosy.data.netplay.NetplayJoinState
import com.nendo.argosy.data.netplay.VerifySubState
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun NetplayJoinModal(
    state: NetplayJoinState,
    onDismiss: () -> Unit,
    onConfirmPeople: (always: Boolean) -> Unit,
    onPickOwnGame: (Long) -> Unit
) {
    ArgosyConfirmModalHost(
        visible = state is NetplayJoinState.AskingAboutPeople,
        title = stringResource(R.string.ui_netplay_join_people_title),
        message = stringResource(R.string.ui_netplay_join_people_message),
        confirmLabel = stringResource(R.string.ui_netplay_join_people_confirm),
        onConfirm = { onConfirmPeople(false) },
        onDismiss = onDismiss,
        neutralLabel = stringResource(R.string.ui_netplay_join_people_always),
        onNeutral = { onConfirmPeople(true) }
    )
    if (state is NetplayJoinState.Idle ||
        state is NetplayJoinState.AskingAboutPeople ||
        state is NetplayJoinState.Cancelled ||
        state is NetplayJoinState.LaunchReady
    ) return

    val hostName = state.hostName()
    val gameTitle = state.gameTitle() ?: stringResource(R.string.ui_netplay_join_unknown_game)

    Modal(
        title = "",
        baseWidth = 420.dp,
        onDismiss = onDismiss,
        titleContent = {
            Text(
                text = stringResource(
                    if (state is NetplayJoinState.Failed) {
                        R.string.ui_netplay_join_failed_heading
                    } else {
                        R.string.ui_netplay_join_heading
                    },
                    hostName ?: stringResource(R.string.ui_netplay_join_unknown_host)
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = gameTitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    ) {
        CurrentStateContent(state, onPickOwnGame)
    }
}

private fun NetplayJoinState.hostName(): String? = when (this) {
    is NetplayJoinState.MatchingCore -> friend.displayName
    is NetplayJoinState.VerifyingGame -> friend.displayName
    is NetplayJoinState.JoiningSession -> friend.displayName
    is NetplayJoinState.Failed -> friend.displayName
    else -> null
}

private val NetplayJoinFailure.textRes: Int
    @StringRes get() = when (this) {
        NetplayJoinFailure.CORE_DOWNLOAD -> R.string.ui_netplay_join_error_core_download
        NetplayJoinFailure.CORE_UNSUPPORTED -> R.string.ui_netplay_join_error_core_unsupported
        NetplayJoinFailure.CORE_VERSION -> R.string.ui_netplay_join_error_core_version
        NetplayJoinFailure.GAME_NOT_FOUND -> R.string.ui_netplay_join_error_game_not_found
        NetplayJoinFailure.GAME_NOT_DOWNLOADABLE -> R.string.ui_netplay_join_error_not_downloadable
        NetplayJoinFailure.GAME_DOWNLOAD -> R.string.ui_netplay_join_error_game_download
        NetplayJoinFailure.OTHER_EMULATOR -> R.string.link_play_refused_builtin
        NetplayJoinFailure.LAUNCH -> R.string.ui_netplay_join_error_launch
    }

private fun NetplayJoinState.gameTitle(): String? = when (this) {
    is NetplayJoinState.MatchingCore -> session.gameTitle
    is NetplayJoinState.VerifyingGame -> session.gameTitle
    is NetplayJoinState.JoiningSession -> session.gameTitle
    is NetplayJoinState.Failed -> session.gameTitle
    else -> null
}

@Composable
private fun CurrentStateContent(state: NetplayJoinState, onPick: (Long) -> Unit) {
    when (state) {
        is NetplayJoinState.MatchingCore -> MatchingCoreContent(state.sub)
        is NetplayJoinState.VerifyingGame -> VerifyingGameContent(state.sub, onPick)
        is NetplayJoinState.JoiningSession ->
            StatusLine(stringResource(R.string.ui_netplay_join_status_joining))
        is NetplayJoinState.Failed -> Text(
            text = stringResource(state.failure.textRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        else -> Unit
    }
}

@Composable
private fun MatchingCoreContent(sub: CoreSubState) {
    when (sub) {
        CoreSubState.Resolving ->
            StatusLine(stringResource(R.string.ui_netplay_join_status_matching_core))
        is CoreSubState.Downloading -> {
            StatusLine(stringResource(R.string.ui_netplay_join_status_downloading_core))
            Spacer(Modifier.height(Dimens.spacingSm))
            ArgosyProgressBar(progress = sub.pct.coerceIn(0f, 1f))
        }
        is CoreSubState.Ready ->
            StatusLine(stringResource(R.string.ui_netplay_join_status_core_ready))
    }
}

@Composable
private fun VerifyingGameContent(sub: VerifySubState, onPick: (Long) -> Unit) {
    when (sub) {
        VerifySubState.Probing ->
            StatusLine(stringResource(R.string.ui_netplay_join_status_verifying))
        is VerifySubState.Confirmed ->
            StatusLine(stringResource(R.string.ui_netplay_join_status_verified))
        is VerifySubState.AmbiguousCandidates -> CandidatePicker(sub, onPick)
        is VerifySubState.HashMismatchVariants -> VariantPicker(sub)
    }
}

@Composable
private fun StatusLine(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        BusyIndicator(
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CandidatePicker(sub: VerifySubState.AmbiguousCandidates, onPick: (Long) -> Unit) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = sub.focusIndex)
    val downloading = sub.selectedGameId != null && sub.downloadProgress != null

    val label = when {
        sub.isOwnGame -> stringResource(R.string.link_play_own_game_title)
        sub.candidates.size == 1 && !sub.candidates[0].isInstalled ->
            stringResource(R.string.ui_netplay_join_candidates_single_missing)
        sub.candidates.size == 1 ->
            stringResource(R.string.ui_netplay_join_candidates_single_failed)
        sub.candidates.none { it.isInstalled } ->
            stringResource(R.string.ui_netplay_join_candidates_none_installed)
        else -> stringResource(R.string.ui_netplay_join_candidates_multiple)
    }
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Dimens.spacingSm))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(sub.candidates, key = { _, c -> c.gameId }) { index, candidate ->
                val isSelected = candidate.gameId == sub.selectedGameId
                val isFocused = index == sub.focusIndex
                val dimmed = downloading && !isSelected
                val progress = if (isSelected) sub.downloadProgress else null
                CandidateRow(
                    candidate = candidate,
                    isFocused = isFocused,
                    dimmed = dimmed,
                    progress = progress,
                    modifier = Modifier.clickableNoFocus(enabled = sub.isOwnGame && sub.selectedGameId == null) { onPick(candidate.gameId) }
                )
            }
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: JoinCandidate,
    isFocused: Boolean,
    dimmed: Boolean,
    progress: Float?,
    modifier: Modifier = Modifier
) {
    val alpha by animateFloatAsState(if (dimmed) 0.4f else 1f, label = "candidateAlpha")
    val focusAccent = LocalArgosyTheme.current.accent
    val containerColor = if (isFocused) {
        focusAccent.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val titleColor = if (isFocused) {
        LocalArgosyTheme.current.focusLabel
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val metaColor = if (isFocused) {
        LocalArgosyTheme.current.focusLabel.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(containerColor)
            .alpha(alpha)
            .padding(Dimens.spacingSm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverThumb(candidate.coverPath)
            Spacer(Modifier.width(Dimens.spacingSm))
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = titleColor,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = candidate.platformSlug,
                        style = MaterialTheme.typography.bodySmall,
                        color = metaColor
                    )
                    Text(
                        text = if (candidate.isInstalled) {
                            stringResource(R.string.ui_netplay_join_candidate_installed)
                        } else {
                            stringResource(R.string.ui_netplay_join_candidate_not_installed)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (candidate.isInstalled) MaterialTheme.colorScheme.primary else metaColor
                    )
                }
            }
        }
        if (progress != null) {
            Spacer(Modifier.height(Dimens.spacingXs))
            ArgosyProgressBar(progress = progress.coerceIn(0f, 1f))
        }
    }
}

@Composable
private fun CoverThumb(coverPath: String?) {
    val size = 48.dp
    Box(
        modifier = Modifier
            .size(width = size * 0.75f, height = size)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (!coverPath.isNullOrEmpty()) {
            AsyncImage(
                model = coverPath,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun VariantPicker(sub: VerifySubState.HashMismatchVariants) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = sub.focusIndex)

    Column {
        Text(
            text = stringResource(R.string.ui_netplay_join_variants_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Dimens.spacingSm))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(sub.variants, key = { _, v -> v.fileId }) { index, variant ->
                VariantRow(
                    variant = variant,
                    isFocused = index == sub.focusIndex,
                    isTrying = variant.fileId == sub.tryingFileId
                )
            }
        }
    }
}

@Composable
private fun VariantRow(variant: JoinVariant, isFocused: Boolean, isTrying: Boolean) {
    val focusAccent = LocalArgosyTheme.current.accent
    val containerColor = if (isFocused) {
        focusAccent.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val titleColor = if (isFocused) {
        LocalArgosyTheme.current.focusLabel
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val metaColor = if (isFocused) {
        LocalArgosyTheme.current.focusLabel.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(containerColor)
            .padding(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = variant.fileName,
                style = MaterialTheme.typography.bodyMedium,
                color = titleColor
            )
            if (!variant.category.isNullOrEmpty()) {
                Text(
                    text = variant.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = metaColor
                )
            }
        }
        if (isTrying) {
            BusyIndicator(
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
