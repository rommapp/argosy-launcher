package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Security
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Scrim
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

@Composable
fun PermissionRequiredModal(
    isVisible: Boolean,
    onGrantPermission: () -> Unit,
    onDisableSync: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isVisible) return

    ModalPresenceEffect()
    val isDarkTheme = LocalArgosyTheme.current.isDark
    val overlayColor = if (isDarkTheme) Color.Black.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.5f)

    val title = stringResource(R.string.gamedetail_permission_storage_title)
    val description = stringResource(R.string.gamedetail_permission_storage_message)
    val buttonText = stringResource(R.string.gamedetail_permission_storage_confirm)

    Scrim(
        color = overlayColor,
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(Dimens.radiusContainer),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = Dimens.elevationLg,
            modifier = Modifier
                .padding(Dimens.spacingLg)
                .fillMaxWidth(0.85f)
        ) {
            Column(
                modifier = Modifier.padding(Dimens.spacingLg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(Dimens.iconXl)
                )

                Spacer(modifier = Modifier.height(Dimens.spacingMd))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(Dimens.spacingSm))

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(Dimens.spacingLg))

                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ActionButton(
                        label = buttonText,
                        onClick = onGrantPermission,
                        icon = Icons.Default.Security,
                        primary = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ActionButton(
                        label = stringResource(R.string.gamedetail_permission_disable_sync),
                        onClick = onDisableSync,
                        icon = Icons.Default.CloudOff,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ActionButton(
                        label = stringResource(R.string.gamedetail_permission_cancel),
                        onClick = onDismiss,
                        icon = Icons.Default.Close,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
