package com.nendo.argosy.ui.screens.settings.sections

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.friends.messageRes
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.SocialAuthStatus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.isShortScreen

private const val SOCIAL_LINK_HOST = "argosy.dev"

@Composable
fun SocialSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val social = uiState.social

    if (social.authStatus == SocialAuthStatus.CONNECTED) {
        SettingsSectionPane(socialSettings, uiState, viewModel)
    } else {
        val listState = rememberLazyListState()
        val reduced = reducedMotion()

        LaunchedEffect(uiState.focusedIndex) {
            if (uiState.focusedIndex == 0) {
                listState.animateScrollToItemCentered(0, reduced)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.spacingMd),
            contentPadding = PaddingValues(top = Dimens.spacingMd, bottom = Dimens.spacingXxl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            when (social.authStatus) {
                SocialAuthStatus.NOT_LINKED -> {
                    item {
                        NotLinkedContent(
                            isFocused = uiState.focusedIndex == 0,
                            onStartAuth = { viewModel.startSocialAuth() }
                        )
                    }
                }
                SocialAuthStatus.CONNECTING -> {
                    item { ConnectingContent() }
                }
                SocialAuthStatus.AWAITING_AUTH -> {
                    item {
                        AwaitingAuthContent(
                            qrUrl = social.qrUrl,
                            loginCode = social.loginCode,
                            isFocused = uiState.focusedIndex == 0,
                            onCancel = { viewModel.cancelSocialAuth() }
                        )
                    }
                }
                SocialAuthStatus.ERROR -> {
                    item {
                        ErrorContent(
                            message = social.failure?.let { stringResource(it.messageRes) }
                                ?: social.errorMessage
                                ?: stringResource(R.string.settings_social_error_generic),
                            isFocused = uiState.focusedIndex == 0,
                            onRetry = { viewModel.startSocialAuth() }
                        )
                    }
                }
                else -> {}
            }
        }
    }
}

@Composable
private fun NotLinkedContent(
    isFocused: Boolean,
    onStartAuth: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(rowRestFill())
            .padding(Dimens.spacingLg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.settings_social_not_linked_title),
            style = type.sectionTitle,
            color = theme.textPrimary
        )

        Spacer(modifier = Modifier.height(Dimens.spacingMd))

        Text(
            text = stringResource(R.string.settings_social_not_linked_message),
            style = type.body,
            color = theme.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Dimens.spacingLg))

        ActionButton(
            label = stringResource(R.string.settings_social_not_linked_action),
            icon = Icons.AutoMirrored.Filled.Login,
            onClick = onStartAuth,
            focused = isFocused,
            primary = true
        )
    }
}

@Composable
private fun ConnectingContent() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingXl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BusyIndicator(modifier = Modifier.size(Dimens.iconXl))

        Spacer(modifier = Modifier.height(Dimens.spacingMd))

        Text(
            text = stringResource(R.string.settings_social_connecting),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textPrimary
        )
    }
}

@Composable
private fun AwaitingAuthContent(
    qrUrl: String?,
    loginCode: String?,
    isFocused: Boolean,
    onCancel: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(rowRestFill())
            .padding(Dimens.spacingLg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(if (isShortScreen()) 0.6f else 0.3f),
            contentAlignment = Alignment.Center
        ) {
            if (qrUrl != null) {
                QrCodeImage(
                    url = qrUrl,
                    modifier = Modifier.size(160.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(0.7f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = stringResource(R.string.settings_social_qr_title),
                style = type.sectionTitle,
                color = theme.textPrimary,
                textAlign = TextAlign.Center
            )

            if (loginCode != null) {
                Spacer(modifier = Modifier.height(Dimens.spacingSm))

                Text(
                    text = buildAnnotatedString {
                        append(stringResource(R.string.settings_social_qr_visit_prefix))
                        append(" ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(SOCIAL_LINK_HOST)
                        }
                        append(" ")
                        append(stringResource(R.string.settings_social_qr_visit_suffix))
                    },
                    style = type.body,
                    color = theme.textSecondary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = loginCode,
                    style = type.screenTitle,
                    color = theme.accentInk,
                    letterSpacing = 2.sp
                )
            }

            Spacer(modifier = Modifier.height(Dimens.spacingSm))

            ActionButton(
                label = stringResource(R.string.settings_social_qr_cancel),
                icon = Icons.Default.Close,
                onClick = onCancel,
                focused = isFocused
            )
        }
    }
}

@Composable
private fun ErrorContent(
    message: String,
    isFocused: Boolean,
    onRetry: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(rowRestFill())
            .padding(Dimens.spacingLg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.settings_social_error_title),
            style = type.sectionTitle,
            color = theme.statusCritical
        )

        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        Text(
            text = message,
            style = type.body,
            color = theme.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Dimens.spacingMd))

        ActionButton(
            label = stringResource(R.string.settings_social_error_retry),
            icon = Icons.Default.Refresh,
            onClick = onRetry,
            focused = isFocused,
            primary = true
        )
    }
}

@Composable
private fun QrCodeImage(
    url: String,
    modifier: Modifier = Modifier
) {
    val qrBitmap = remember(url) {
        generateQrCode(url, 512)
    }

    if (qrBitmap != null) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
                .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            Image(
                bitmap = qrBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.settings_social_qr_image_description),
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun generateQrCode(content: String, size: Int): Bitmap? {
    return try {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )

        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size, hints)

        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)

        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = if (bitMatrix[x, y]) {
                    android.graphics.Color.BLACK
                } else {
                    android.graphics.Color.WHITE
                }
            }
        }

        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    } catch (e: Exception) {
        null
    }
}
