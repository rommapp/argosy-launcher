package com.nendo.argosy.ui.screens.apps

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.coil.AppIconData
import com.nendo.argosy.ui.components.AppMenuItemRow
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.liftedReorderHints
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.HeaderActionButton
import com.nendo.argosy.ui.primitives.HeaderActionsRow
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rememberTitleWidth
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.launch

@Composable
fun AppsScreen(
    onBack: () -> Unit,
    onDrawerToggle: () -> Unit,
    viewModel: AppsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is AppsEvent.Launch -> {
                    try {
                        if (event.options != null) {
                            context.startActivity(event.intent, event.options)
                        } else {
                            context.startActivity(event.intent)
                        }
                    } catch (error: Exception) {
                        Log.e("AppsScreen", "Failed to launch ${event.intent.component}", error)
                        Toast.makeText(context, R.string.library_apps_launch_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                is AppsEvent.OpenAppInfo -> {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${event.packageName}")
                    }
                    context.startActivity(intent)
                }
                is AppsEvent.RequestUninstall -> {
                    val intent = Intent(Intent.ACTION_DELETE).apply {
                        data = Uri.parse("package:${event.packageName}")
                    }
                    context.startActivity(intent)
                }
            }
        }
    }

    val showsGamesHeader = uiState.gameCount > 0 || uiState.isReorderMode
    val showsAppsHeader = uiState.apps.size > uiState.gameCount || uiState.isReorderMode
    val reduced = reducedMotion()
    LaunchedEffect(uiState.focusedIndex, uiState.gameCount, showsGamesHeader, showsAppsHeader) {
        if (uiState.apps.isNotEmpty()) {
            isProgrammaticScroll = true
            scope.launch {
                gridState.animateScrollToItemCentered(
                    appsGridItemIndex(
                        index = uiState.focusedIndex.coerceIn(0, uiState.apps.lastIndex),
                        gameCount = uiState.gameCount,
                        showsGamesHeader = showsGamesHeader,
                        showsAppsHeader = showsAppsHeader
                    ),
                    reduced
                )
                isProgrammaticScroll = false
            }
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .collect { isScrolling ->
                if (isScrolling && !isProgrammaticScroll) {
                    viewModel.enterTouchMode()
                }
            }
    }

    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration.screenWidthDp) {
        viewModel.updateScreenWidth(configuration.screenWidthDp)
    }

    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onDrawerToggle) {
        viewModel.createInputHandler(
            onDrawerToggle = onDrawerToggle,
            onBack = onBack
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_APPS)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_APPS)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AppsHeader(uiState = uiState, onPress = viewModel::pressHeaderButton)

        when {
            uiState.isLoading && uiState.apps.isEmpty() -> CenteredBody {
                BusyIndicator(modifier = Modifier.size(Dimens.spacingXxl))
            }
            uiState.apps.isEmpty() -> CenteredBody {
                Text(
                    text = stringResource(R.string.library_apps_empty),
                    style = LocalArgosyType.current.body,
                    color = LocalArgosyTheme.current.textSecondary
                )
            }
            else -> AppsGrid(
                uiState = uiState,
                gridState = gridState,
                showsGamesHeader = showsGamesHeader,
                showsAppsHeader = showsAppsHeader,
                onTap = viewModel::handleAppTap,
                onLongPress = viewModel::handleAppLongPress,
                modifier = Modifier.weight(1f)
            )
        }

        AppsHints(uiState = uiState, viewModel = viewModel)
        NavBarClearanceSpacer()
    }

    val menuApp = uiState.focusedApp
    if (uiState.showContextMenu && menuApp != null) {
        Modal(title = menuApp.label, onDismiss = viewModel::dismissContextMenu) {
            uiState.contextMenuItems.forEachIndexed { index, row ->
                AppMenuItemRow(
                    row = row,
                    isFocused = index == uiState.contextMenuFocusIndex,
                    isOnHome = menuApp.isOnHome,
                    isOnSecondaryHome = menuApp.isOnSecondaryHome,
                    onClick = { viewModel.selectContextMenuItem(index) }
                )
            }
        }
    }

    uiState.systemPicker?.let { picker ->
        SystemAppsModal(
            picker = picker,
            onToggle = viewModel::toggleSystemApp,
            onDismiss = viewModel::dismissSystemApps
        )
    }
}

@Composable
private fun AppsHeader(uiState: AppsUiState, onPress: (AppsHeaderButton) -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    if (uiState.isReorderMode) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacingLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = stringResource(R.string.library_apps_title_reorder),
                style = type.screenTitle,
                color = theme.textPrimary
            )
            InputGlyph(button = InputButton.A)
            Text(
                text = stringResource(R.string.library_apps_reorder_hint),
                style = type.body,
                color = theme.textSecondary
            )
        }
        return
    }
    val title = stringResource(R.string.library_apps_title)
    HeaderActionsRow(
        titleWidth = rememberTitleWidth(title),
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingLg),
        actions = { labelled ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                HeaderActionButton(
                    label = stringResource(R.string.library_apps_header_system_apps),
                    icon = Icons.Default.Android,
                    labelled = labelled,
                    onClick = { onPress(AppsHeaderButton.SYSTEM_APPS) },
                    focused = uiState.headerFocus == AppsHeaderButton.SYSTEM_APPS
                )
                HeaderActionButton(
                    label = stringResource(R.string.library_apps_hint_reorder),
                    icon = Icons.Default.SwapVert,
                    labelled = labelled,
                    onClick = { onPress(AppsHeaderButton.REORDER) },
                    focused = uiState.headerFocus == AppsHeaderButton.REORDER,
                    enabled = uiState.apps.isNotEmpty()
                )
            }
        }
    ) {
        Text(text = title, style = type.screenTitle, color = theme.textPrimary, maxLines = 1)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CenteredBody(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun AppsGrid(
    uiState: AppsUiState,
    gridState: LazyGridState,
    showsGamesHeader: Boolean,
    showsAppsHeader: Boolean,
    onTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val apps = uiState.apps
    val gameCount = uiState.gameCount
    val showFocus = uiState.headerFocus == null && (!uiState.isTouchMode || uiState.hasSelectedApp)
    LazyVerticalGrid(
        columns = GridCells.Fixed(uiState.columnsCount),
        state = gridState,
        contentPadding = PaddingValues(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        modifier = modifier
    ) {
        if (showsGamesHeader) {
            item(key = GAMES_HEADER_KEY, span = { GridItemSpan(maxLineSpan) }) {
                AppsGroupHeader(title = stringResource(R.string.library_apps_group_games), count = gameCount)
            }
        }
        items(count = gameCount, key = { apps[it].packageName }) { index ->
            AppCard(
                app = apps[index],
                isFocused = index == uiState.focusedIndex && showFocus,
                onClick = { onTap(index) },
                onLongClick = { onLongPress(index) },
                modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
            )
        }
        if (showsAppsHeader) {
            item(key = APPS_HEADER_KEY, span = { GridItemSpan(maxLineSpan) }) {
                AppsGroupHeader(
                    title = stringResource(R.string.library_apps_group_apps),
                    count = apps.size - gameCount
                )
            }
        }
        items(count = apps.size - gameCount, key = { apps[gameCount + it].packageName }) { offset ->
            val index = gameCount + offset
            AppCard(
                app = apps[index],
                isFocused = index == uiState.focusedIndex && showFocus,
                onClick = { onTap(index) },
                onLongClick = { onLongPress(index) },
                modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
            )
        }
    }
}

@Composable
private fun AppsGroupHeader(title: String, count: Int) {
    GroupHeader(title = title, modifier = Modifier.padding(top = Dimens.spacingSm)) {
        Text(
            text = count.toString(),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textFaint
        )
    }
}

@Composable
private fun AppsHints(uiState: AppsUiState, viewModel: AppsViewModel) {
    val focusedApp = uiState.focusedApp
    val hints = when {
        uiState.isReorderMode -> liftedReorderHints(
            move = stringResource(R.string.library_apps_hint_move),
            cancel = stringResource(R.string.library_apps_hint_cancel),
            moveButton = InputButton.DPAD
        )
        focusedApp != null && uiState.headerFocus == null -> listOf(
            InputButton.Y to stringResource(
                if (focusedApp.isOnHome) {
                    R.string.library_apps_hint_remove_from_home
                } else {
                    R.string.library_apps_hint_add_to_home
                }
            )
        )
        else -> emptyList()
    }
    FooterHints(
        hints = hints,
        forced = uiState.isReorderMode,
        onHintClick = { button ->
            when {
                uiState.isReorderMode && button == InputButton.A -> viewModel.saveReorderAndExit()
                uiState.isReorderMode && button == InputButton.B -> viewModel.cancelReorderAndExit()
                button == InputButton.Y -> viewModel.toggleFocusedAppOnHome()
                else -> Unit
            }
        }
    )
}

@Composable
private fun SystemAppsModal(
    picker: SystemAppsPicker,
    onToggle: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(picker.focusIndex) {
        if (picker.focusIndex in picker.apps.indices) {
            listState.animateScrollToItemCentered(picker.focusIndex, reduced)
        }
    }
    Modal(title = stringResource(R.string.library_apps_system_title), onDismiss = onDismiss) {
        if (picker.apps.isEmpty()) {
            Text(
                text = stringResource(R.string.library_apps_system_empty),
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary,
                modifier = Modifier.padding(Dimens.spacingMd)
            )
            return@Modal
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false)) {
            items(count = picker.apps.size, key = { picker.apps[it].packageName }) { index ->
                val entry = picker.apps[index]
                OptionItem(
                    label = entry.label,
                    labelMaxLines = 1,
                    isFocused = index == picker.focusIndex,
                    isSelected = entry.isListed,
                    leading = {
                        AsyncImage(
                            model = AppIconData(entry.packageName),
                            contentDescription = null,
                            modifier = Modifier
                                .size(Dimens.iconLg)
                                .clip(RoundedCornerShape(Dimens.radiusSmall))
                        )
                    },
                    onClick = { onToggle(index) }
                )
            }
        }
    }
}

@Composable
private fun AppCard(
    app: AppUi,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Column(
        modifier = modifier
            .height(ComponentDefaults.AppsGrid.tileHeightDp.dp)
            .clip(shape)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Dimens.spacingSm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterVertically)
    ) {
        SubcomposeAsyncImage(
            model = AppIconData(app.packageName),
            contentDescription = null,
            modifier = Modifier.size(ComponentDefaults.AppsGrid.iconSizeDp.dp),
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(theme.surfaceRaised, RoundedCornerShape(Dimens.radiusControl)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.label.take(1).uppercase(),
                        style = type.sectionTitle,
                        color = theme.textSecondary
                    )
                }
            }
        )
        Text(
            text = app.label,
            style = type.body.copy(fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal),
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val GAMES_HEADER_KEY = "apps-header-games"
private const val APPS_HEADER_KEY = "apps-header-apps"
