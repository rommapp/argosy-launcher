package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Warning
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.ChangelogEntry
import com.nendo.argosy.domain.model.ReleaseOffer
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.domain.model.RequiredAction

enum class ChangelogButton { CLOSE, OFFER }

@Composable
fun ChangelogModal(
    entry: ChangelogEntry,
    focusedButton: ChangelogButton,
    onDismiss: () -> Unit,
    onAction: (RequiredAction) -> Unit,
    onOffer: (ReleaseOffer) -> Unit
) {
    val offer = entry.offer
    val hasRequiredAction = entry.requiredActions.isNotEmpty()
    val firstAction = entry.requiredActions.firstOrNull()
    val continueHint = stringResource(R.string.ui_changelog_footer_continue)
    val actionHints = entry.requiredActions.associateWith { stringResource(it.labelRes) }

    val footerHints = buildList {
        if (!hasRequiredAction && offer == null) {
            add(InputButton.A to continueHint)
        }
        if (firstAction != null) {
            add(InputButton.X to actionHints.getValue(firstAction))
        }
    }

    Modal(centered = true,
        title = stringResource(R.string.ui_changelog_title, entry.version),
        baseWidth = Dimens.modalWidthLg,
        onDismiss = if (hasRequiredAction) null else onDismiss,
        footerHints = footerHints,
        actions = offer?.let {
            {
                ActionButton(
                    label = stringResource(R.string.ui_changelog_offer_close),
                    onClick = onDismiss,
                    focused = focusedButton == ChangelogButton.CLOSE,
                    icon = Icons.Default.Close
                )
                ActionButton(
                    label = stringResource(it.labelRes),
                    onClick = { onOffer(it) },
                    focused = focusedButton == ChangelogButton.OFFER,
                    primary = true,
                    icon = Icons.Default.SportsEsports
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            entry.highlights.forEach { highlight ->
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Circle,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = Dimens.spacingSm - Dimens.borderMedium)
                            .size(Dimens.spacingSm - Dimens.borderMedium),
                        tint = LocalArgosyTheme.current.accentInk
                    )
                    Spacer(modifier = Modifier.width(Dimens.radiusContainer))
                    Text(
                        text = stringResource(highlight.labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (hasRequiredAction) {
            Spacer(modifier = Modifier.height(Dimens.radiusContainer))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.errorContainer,
                        RoundedCornerShape(Dimens.spacingSm - Dimens.borderMedium)
                    )
                    .padding(horizontal = Dimens.spacingSm + Dimens.borderMedium, vertical = Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.spacingMd),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.width(Dimens.spacingSm))
                Text(
                    text = stringResource(
                        R.string.ui_changelog_action_required,
                        entry.requiredActions.joinToString(", ") { actionHints.getValue(it) }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}
