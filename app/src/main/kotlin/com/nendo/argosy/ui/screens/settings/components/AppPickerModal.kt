package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import coil.compose.SubcomposeAsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.definitions.CustomEmulatorRepository
import com.nendo.argosy.data.platform.LaunchableApp
import com.nendo.argosy.ui.coil.AppIconData
import com.nendo.argosy.ui.components.ArgosyCheckState
import com.nendo.argosy.ui.components.ArgosyCheckbox
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.screens.settings.AppPickerModalState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
fun AppPickerModal(
    state: AppPickerModalState,
    onToggleCreateProfile: () -> Unit = {},
    onItemTap: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppPickerModal(
        title = stringResource(R.string.settings_app_picker_title, state.platformName),
        intro = stringResource(R.string.settings_app_picker_intro),
        apps = state.apps,
        focusIndex = state.focusIndex,
        showCreateProfileToggle = true,
        createCustomProfile = state.createCustomProfile,
        onToggleCreateProfile = onToggleCreateProfile,
        onItemTap = onItemTap,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
fun AppPickerModal(
    title: String,
    intro: String,
    apps: List<LaunchableApp>,
    focusIndex: Int,
    showCreateProfileToggle: Boolean = false,
    createCustomProfile: Boolean = false,
    onToggleCreateProfile: () -> Unit = {},
    onItemTap: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val appFocusOffset = if (showCreateProfileToggle) 1 else 0

    LaunchedEffect(focusIndex, appFocusOffset) {
        val listIndex = focusIndex - appFocusOffset
        if (apps.isNotEmpty() && listIndex >= 0) {
            listState.animateScrollToItemCentered(listIndex.coerceIn(0, apps.size - 1), reduced)
        }
    }

    Modal(
        centered = true,
        title = title,
        subtitle = intro,
        baseWidth = Dimens.modalWidthXl,
        onDismiss = onDismiss
    ) {
        if (showCreateProfileToggle) {
            OptionItem(
                label = stringResource(R.string.settings_app_picker_create_profile_title),
                subtext = stringResource(
                    R.string.settings_app_picker_create_profile_subtitle,
                    CustomEmulatorRepository.RELATIVE_DIR
                ),
                isFocused = focusIndex == 0,
                leading = {
                    ArgosyCheckbox(
                        state = if (createCustomProfile) ArgosyCheckState.CHECKED else ArgosyCheckState.UNCHECKED
                    )
                },
                onClick = onToggleCreateProfile
            )
        }

        if (apps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacingXl),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.settings_app_picker_empty),
                    style = type.body,
                    color = theme.textSecondary
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                items(
                    count = apps.size,
                    key = { idx -> apps[idx].packageName }
                ) { index ->
                    val app = apps[index]
                    val rowFocusIndex = index + appFocusOffset
                    OptionItem(
                        label = app.displayName,
                        subtext = app.packageName,
                        isFocused = rowFocusIndex == focusIndex,
                        leading = { AppIcon(app = app, modifier = Modifier.size(Dimens.iconLg)) },
                        onClick = {
                            onItemTap(rowFocusIndex)
                            onConfirm()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: LaunchableApp, modifier: Modifier = Modifier) {
    SubcomposeAsyncImage(
        model = AppIconData(app.packageName),
        contentDescription = app.displayName,
        modifier = modifier,
        error = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(Dimens.radiusSmall))
                    .background(LocalArgosyTheme.current.surfaceSunken)
            )
        }
    )
}
