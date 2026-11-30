package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.ra.RAHardcorePolicy
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.theme.ALauncherColors
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

sealed class PlayOptionAction {
    data object Resume : PlayOptionAction()
    data object ResumeNoSync : PlayOptionAction()
    data object NewCasual : PlayOptionAction()
    data object NewHardcore : PlayOptionAction()
    data object ResumeHardcore : PlayOptionAction()
}

/** The grouped sections play options are laid out under, with their display headers. */
enum class PlayOptionSection(@StringRes val labelRes: Int) {
    Continue(R.string.gamedetail_play_options_section_continue),
    NewGame(R.string.gamedetail_play_options_section_new_game)
}

/**
 * A single play-options row: the action it fires plus everything needed to render it. The ordered
 * list from [buildPlayOptions] is the single source of truth for row order, visibility, and focus
 * index -- both [PlayOptionsModal] (rendering) and PlayOptionsDelegate (focus/confirm) walk it, so
 * the two cannot drift out of lock-step.
 */
data class PlayOptionItem(
    val action: PlayOptionAction,
    val section: PlayOptionSection,
    val icon: ImageVector,
    @StringRes val labelRes: Int,
    @StringRes val subtextRes: Int? = null,
    val iconTint: Color? = null,
    val isEnabled: Boolean = true
)

/**
 * Builds the visible play options in display order. Visibility conditions live here only; callers
 * must not re-derive them. [canSkipSync] gates the "play without syncing" row; [hardcoreAvailable]
 * is the already-resolved answer to whether hardcore applies at all. The Continue "Hardcore" row
 * loads the latest hardcore save if present, else continues the active casual save in a hardcore
 * session.
 */
fun buildPlayOptions(
    hasSaves: Boolean,
    hasHardcoreSave: Boolean,
    hasRASupport: Boolean,
    hardcoreAvailable: Boolean,
    isOnline: Boolean,
    canSkipSync: Boolean,
    statesAvailable: Boolean = true
): List<PlayOptionItem> = buildList {
    val showHardcoreOptions = hardcoreAvailable
    val hasContinueSection = hasSaves || hasHardcoreSave

    if (hasSaves) {
        add(
            PlayOptionItem(
                action = PlayOptionAction.Resume,
                section = PlayOptionSection.Continue,
                icon = Icons.Default.PlayArrow,
                labelRes = R.string.gamedetail_play_options_resume_latest
            )
        )
    }
    if (hasSaves && canSkipSync) {
        add(
            PlayOptionItem(
                action = PlayOptionAction.ResumeNoSync,
                section = PlayOptionSection.Continue,
                icon = Icons.Default.PlayArrow,
                labelRes = R.string.gamedetail_play_options_resume_no_sync,
                subtextRes = R.string.gamedetail_play_options_resume_no_sync_subtext
            )
        )
    }
    if (hasContinueSection && showHardcoreOptions) {
        add(
            PlayOptionItem(
                action = PlayOptionAction.ResumeHardcore,
                section = PlayOptionSection.Continue,
                icon = Icons.Default.EmojiEvents,
                labelRes = R.string.gamedetail_play_options_resume_hardcore,
                subtextRes = if (hasHardcoreSave) {
                    null
                } else {
                    R.string.gamedetail_play_options_resume_hardcore_subtext
                },
                iconTint = ALauncherColors.StarGold
            )
        )
    }

    add(
        PlayOptionItem(
            action = PlayOptionAction.NewCasual,
            section = PlayOptionSection.NewGame,
            icon = Icons.Default.SportsEsports,
            labelRes = R.string.gamedetail_play_options_new_casual,
            subtextRes = when {
                !hasRASupport -> null
                statesAvailable -> R.string.gamedetail_play_options_new_casual_subtext_states
                else -> R.string.gamedetail_play_options_new_casual_subtext_cheats
            }
        )
    )
    if (showHardcoreOptions) {
        add(
            PlayOptionItem(
                action = PlayOptionAction.NewHardcore,
                section = PlayOptionSection.NewGame,
                icon = Icons.Default.EmojiEvents,
                labelRes = R.string.gamedetail_play_options_new_hardcore,
                subtextRes = if (isOnline) {
                    R.string.gamedetail_play_options_new_hardcore_subtext_online
                } else {
                    R.string.gamedetail_play_options_new_hardcore_subtext_offline
                },
                iconTint = if (isOnline) ALauncherColors.StarGold else null,
                isEnabled = isOnline
            )
        )
    }
}

/**
 * The notice shown under the play options while RetroAchievements does not accept hardcore
 * unlocks from Argosy, or null when no hardcore row is offered or hardcore is accepted.
 */
@StringRes
fun playOptionsHardcoreNoticeRes(
    items: List<PlayOptionItem>,
    hardcoreAccepted: Boolean = RAHardcorePolicy.ACCEPTS_ARGOSY_HARDCORE
): Int? {
    val offersHardcore = items.any {
        it.action == PlayOptionAction.NewHardcore || it.action == PlayOptionAction.ResumeHardcore
    }
    return R.string.gamedetail_play_options_hardcore_softcore_notice.takeIf { offersHardcore && !hardcoreAccepted }
}

@Composable
fun PlayOptionsModal(
    focusIndex: Int,
    hasSaves: Boolean,
    hasHardcoreSave: Boolean,
    hasRASupport: Boolean,
    hardcoreAvailable: Boolean,
    isOnline: Boolean,
    canSkipSync: Boolean = false,
    statesAvailable: Boolean = true,
    onAction: (PlayOptionAction) -> Unit,
    onDismiss: () -> Unit
) {
    val items = buildPlayOptions(
        hasSaves = hasSaves,
        hasHardcoreSave = hasHardcoreSave,
        hasRASupport = hasRASupport,
        hardcoreAvailable = hardcoreAvailable,
        isOnline = isOnline,
        canSkipSync = canSkipSync,
        statesAvailable = statesAvailable
    )
    val hardcoreNoticeRes = playOptionsHardcoreNoticeRes(items)

    Modal(
        title = stringResource(R.string.gamedetail_play_options_title),
        onDismiss = onDismiss
    ) {
        var lastSection: PlayOptionSection? = null
        items.forEachIndexed { index, item ->
            if (item.section != lastSection) {
                if (lastSection != null) Spacer(Modifier.height(Dimens.spacingMd))
                SectionLabel(stringResource(item.section.labelRes))
                Spacer(Modifier.height(Dimens.spacingXs))
                lastSection = item.section
            }
            PlayOptionRow(
                icon = item.icon,
                iconTint = item.iconTint,
                label = stringResource(item.labelRes),
                subtext = item.subtextRes?.let { stringResource(it) },
                isFocused = focusIndex == index,
                isEnabled = item.isEnabled,
                onClick = { onAction(item.action) }
            )
        }
        if (hardcoreNoticeRes != null) {
            Spacer(Modifier.height(Dimens.spacingMd))
            Text(
                text = stringResource(hardcoreNoticeRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.spacingXs)
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = Dimens.spacingXs)
    )
}

@Composable
private fun PlayOptionRow(
    icon: ImageVector,
    label: String,
    subtext: String? = null,
    iconTint: Color? = null,
    isFocused: Boolean = false,
    isEnabled: Boolean = true,
    onClick: () -> Unit
) {
    val disabledAlpha = 0.38f
    val contentColor = when {
        !isEnabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = disabledAlpha)
        isFocused -> lerp(LocalArgosyTheme.current.focusAccent, Color.White, 0.45f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtextColor = when {
        !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = disabledAlpha)
        isFocused -> lerp(LocalArgosyTheme.current.focusAccent, Color.White, 0.45f).copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val backgroundColor = when {
        !isEnabled -> Color.Transparent
        isFocused -> LocalArgosyTheme.current.focusAccent.copy(alpha = 0.15f)
        else -> Color.Transparent
    }
    val effectiveIconTint = when {
        !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = disabledAlpha)
        else -> iconTint ?: contentColor
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusMd))
            .background(backgroundColor)
            .then(if (isEnabled) Modifier.clickableNoFocus(onClick = onClick) else Modifier)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectiveIconTint,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
            if (subtext != null) {
                Text(
                    text = subtext,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtextColor
                )
            }
        }
    }
}
