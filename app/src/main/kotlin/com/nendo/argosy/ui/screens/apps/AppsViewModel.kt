package com.nendo.argosy.ui.screens.apps

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.playstore.PlayStoreService
import com.nendo.argosy.data.repository.AppListFilter
import com.nendo.argosy.data.repository.AppsRepository
import com.nendo.argosy.data.repository.InstalledApp
import com.nendo.argosy.ui.components.AppContextMenuItem
import com.nendo.argosy.ui.components.AppMenuRow
import com.nendo.argosy.ui.components.ListReorder
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.util.GridUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppUi(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean = false,
    val isOnHome: Boolean = false,
    val isOnSecondaryHome: Boolean = false,
    val declaresGame: Boolean = false
)

data class SystemAppUi(val packageName: String, val label: String, val isListed: Boolean)

data class SystemAppsPicker(val apps: List<SystemAppUi>, val focusIndex: Int = 0)

enum class AppsHeaderButton { SYSTEM_APPS, REORDER }

data class AppsUiState(
    val apps: List<AppUi> = emptyList(),
    val gameCount: Int = 0,
    val focusedIndex: Int = 0,
    val headerFocus: AppsHeaderButton? = null,
    val gridDensity: GridDensity = GridDensity.NORMAL,
    val isLoading: Boolean = true,
    val showContextMenu: Boolean = false,
    val contextMenuFocusIndex: Int = 0,
    val reorder: ListReorder<AppUi>? = null,
    val reorderOriginGameCount: Int = 0,
    val systemPicker: SystemAppsPicker? = null,
    val isTouchMode: Boolean = false,
    val hasSelectedApp: Boolean = false,
    val screenWidthDp: Int = 0,
    val hasSecondaryDisplay: Boolean = false,
    val launchableScreens: List<AppMenuRow.OpenOnScreen> = emptyList()
) {
    val columnsCount: Int
        get() = GridUtils.getAppGridColumns(gridDensity, screenWidthDp)

    val isReorderMode: Boolean
        get() = reorder != null

    val focusedApp: AppUi?
        get() = apps.getOrNull(focusedIndex)

    val contextMenuItems: List<AppMenuRow>
        get() = buildList {
            add(AppMenuRow.Action(AppContextMenuItem.APP_INFO))
            if (launchableScreens.size > 1) addAll(launchableScreens)
            add(AppMenuRow.Action(AppContextMenuItem.TOGGLE_HOME))
            if (hasSecondaryDisplay) {
                add(AppMenuRow.Action(AppContextMenuItem.TOGGLE_SECONDARY_HOME))
            }
            add(AppMenuRow.Action(AppContextMenuItem.UNINSTALL))
        }
}

sealed class AppsEvent {
    data class Launch(val intent: Intent, val options: android.os.Bundle? = null) : AppsEvent()
    data class OpenAppInfo(val packageName: String) : AppsEvent()
    data class RequestUninstall(val packageName: String) : AppsEvent()
}

@HiltViewModel
class AppsViewModel @Inject constructor(
    private val appsRepository: AppsRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val soundManager: SoundFeedbackManager,
    private val gameRepository: GameRepository,
    private val playStoreService: PlayStoreService,
    private val imageCacheManager: ImageCacheManager,
    private val metadataFetcher: com.nendo.argosy.data.scanner.AndroidAppMetadataFetcher,
    private val androidGameScanner: com.nendo.argosy.data.scanner.AndroidGameScanner,
    private val displayAffinityHelper: com.nendo.argosy.util.DisplayAffinityHelper,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AppsEvent>()
    val events: SharedFlow<AppsEvent> = _events.asSharedFlow()

    private val sessionStateStore by lazy { com.nendo.argosy.data.preferences.SessionStateStore(context) }

    private var visibleSystemApps: Set<String> = emptySet()
    private var secondaryHomeApps: List<String> = emptyList()
    private var systemInventory: List<InstalledApp> = emptyList()

    init {
        _uiState.update { it.copy(hasSecondaryDisplay = displayAffinityHelper.hasSecondaryDisplay) }
        observePackageChanges()
        observePreferences()
    }

    private fun observePackageChanges() {
        viewModelScope.launch {
            appsRepository.packageChanges.collect {
                loadApps()
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                secondaryHomeApps = prefs.app.secondaryHomeApps
                _uiState.update { state ->
                    state.copy(
                        gridDensity = prefs.display.gridDensity,
                        apps = state.apps.map { app ->
                            app.copy(isOnSecondaryHome = app.packageName in secondaryHomeApps)
                        }
                    )
                }
            }
        }
    }

    private fun loadApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val prefs = appPreferencesRepository.preferences.first()
            visibleSystemApps = prefs.visibleSystemApps
            val allApps = appsRepository.getInstalledApps(includeSystemApps = true)
            systemInventory = allApps.filter { it.isSystemApp }

            val homePackages = gameRepository.getBySource(GameSource.ANDROID_APP)
                .mapNotNull { it.packageName }
                .toSet()

            val listed = allApps.filter { app -> AppListFilter.isListed(app, visibleSystemApps) }
            val (games, others) = AppListFilter.ordered(listed, prefs.appOrder).partition { app ->
                isInGamesGroup(app.packageName, app.declaresGameCategory, prefs.gameApps, prefs.nonGameApps)
            }
            val apps = (games + others).map { app ->
                app.toUi(
                    isOnHome = app.packageName in homePackages,
                    isOnSecondaryHome = app.packageName in secondaryHomeApps
                )
            }

            _uiState.update { state ->
                val keptPackage = state.focusedApp?.packageName
                val kept = apps.indexOfFirst { it.packageName == keptPackage }
                state.copy(
                    apps = apps,
                    gameCount = games.size,
                    isLoading = false,
                    focusedIndex = if (kept >= 0) kept else state.focusedIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0)),
                    headerFocus = state.headerFocus ?: AppsHeaderButton.SYSTEM_APPS.takeIf { apps.isEmpty() },
                    reorder = null,
                    systemPicker = state.systemPicker?.let { picker ->
                        val entries = systemEntries()
                        picker.copy(
                            apps = entries,
                            focusIndex = picker.focusIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
                        )
                    }
                )
            }
        }
    }

    private fun systemEntries(): List<SystemAppUi> = systemInventory.map { app ->
        SystemAppUi(app.packageName, app.label, isListed = app.packageName in visibleSystemApps)
    }

    fun openSystemApps() {
        _uiState.update { it.copy(systemPicker = SystemAppsPicker(systemEntries())) }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun dismissSystemApps() {
        _uiState.update { it.copy(systemPicker = null) }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    private fun moveSystemAppsFocus(delta: Int) {
        _uiState.update { state ->
            val picker = state.systemPicker ?: return@update state
            if (picker.apps.isEmpty()) return@update state
            state.copy(systemPicker = picker.copy(focusIndex = (picker.focusIndex + delta).mod(picker.apps.size)))
        }
    }

    fun toggleSystemApp(index: Int) {
        val entry = _uiState.value.systemPicker?.apps?.getOrNull(index) ?: return
        viewModelScope.launch {
            val listed = if (entry.isListed) visibleSystemApps - entry.packageName else visibleSystemApps + entry.packageName
            appPreferencesRepository.setVisibleSystemApps(listed)
            visibleSystemApps = listed
            _uiState.update { state ->
                state.copy(systemPicker = state.systemPicker?.copy(apps = systemEntries(), focusIndex = index))
            }
            loadApps()
        }
    }

    fun launchAppAt(index: Int) {
        val app = _uiState.value.apps.getOrNull(index) ?: return
        launchApp(app.packageName)
    }

    fun showContextMenuAt(index: Int) {
        val apps = _uiState.value.apps
        if (index < 0 || index >= apps.size) return
        _uiState.update {
            it.copy(
                focusedIndex = index,
                headerFocus = null,
                showContextMenu = true,
                contextMenuFocusIndex = 0,
                launchableScreens = launchableScreens()
            )
        }
        showScreenBadges()
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun showContextMenu() {
        if (_uiState.value.focusedApp == null) return
        _uiState.update {
            it.copy(
                showContextMenu = true,
                contextMenuFocusIndex = 0,
                launchableScreens = launchableScreens()
            )
        }
        showScreenBadges()
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun dismissContextMenu() {
        _uiState.update { it.copy(showContextMenu = false, contextMenuFocusIndex = 0) }
        DualScreenManagerHolder.instance?.hideScreenNumbers()
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    private fun launchableScreens(): List<AppMenuRow.OpenOnScreen> =
        DualScreenManagerHolder.instance
            ?.focusableDisplays()
            ?.map { screen -> AppMenuRow.OpenOnScreen(screen.displayId, screen.number, screen.key) }
            .orEmpty()

    private fun showScreenBadges() {
        if (_uiState.value.launchableScreens.size <= 1) return
        DualScreenManagerHolder.instance
            ?.showScreenNumbers(com.nendo.argosy.hardware.DisplayBadgeSize.SMALL)
    }

    fun selectContextMenuItem(index: Int) {
        _uiState.update { it.copy(contextMenuFocusIndex = index) }
        confirmContextMenuSelection()
    }

    fun moveContextMenuFocus(delta: Int) {
        _uiState.update { state ->
            val maxIndex = state.contextMenuItems.size - 1
            val newIndex = (state.contextMenuFocusIndex + delta).coerceIn(0, maxIndex)
            state.copy(contextMenuFocusIndex = newIndex)
        }
    }

    fun confirmContextMenuSelection() {
        val state = _uiState.value
        val app = state.focusedApp ?: return
        val item = state.contextMenuItems.getOrNull(state.contextMenuFocusIndex) ?: return

        if (item is AppMenuRow.OpenOnScreen) {
            launchApp(app.packageName, pinnedScreenKey = item.screenKey)
            dismissContextMenu()
            return
        }
        when ((item as AppMenuRow.Action).item) {
            AppContextMenuItem.APP_INFO -> {
                viewModelScope.launch {
                    _events.emit(AppsEvent.OpenAppInfo(app.packageName))
                }
            }
            AppContextMenuItem.TOGGLE_HOME -> {
                toggleHomeStatus(app.packageName, app.label, app.isOnHome)
            }
            AppContextMenuItem.TOGGLE_SECONDARY_HOME -> {
                toggleSecondaryHomeStatus(app.packageName)
            }
            AppContextMenuItem.UNINSTALL -> {
                viewModelScope.launch {
                    _events.emit(AppsEvent.RequestUninstall(app.packageName))
                }
            }
            AppContextMenuItem.REORDER -> Unit
        }
        dismissContextMenu()
    }

    private fun toggleHomeStatus(packageName: String, label: String, isCurrentlyOnHome: Boolean) {
        viewModelScope.launch {
            val existing = gameRepository.getByPackageName(packageName)

            if (isCurrentlyOnHome) {
                existing?.let { game ->
                    if (game.rommId != null) {
                        gameRepository.update(game.copy(
                            packageName = null,
                            source = GameSource.ROMM_REMOTE
                        ))
                    } else {
                        gameRepository.delete(game)
                    }
                }
            } else {
                val gameId: Long
                if (existing != null) {
                    gameId = existing.id
                } else {
                    androidGameScanner.ensureAndroidPlatformExists()
                    val sortTitle = label.lowercase()
                        .removePrefix("the ")
                        .removePrefix("a ")
                        .removePrefix("an ")
                        .trim()
                    val game = GameEntity(
                        platformId = LocalPlatformIds.ANDROID,
                        platformSlug = "android",
                        title = label,
                        sortTitle = sortTitle,
                        localPath = null,
                        rommId = null,
                        igdbId = null,
                        source = GameSource.ANDROID_APP,
                        packageName = packageName
                    )
                    gameId = gameRepository.insert(game)
                }
                fetchMetadataForApp(gameId, packageName)
            }
            androidGameScanner.refreshGameCount()

            soundManager.play(if (isCurrentlyOnHome) SoundType.UNFAVORITE else SoundType.FAVORITE)
            loadApps()
        }
    }

    private fun toggleSecondaryHomeStatus(packageName: String) {
        viewModelScope.launch {
            val pinned = appPreferencesRepository.toggleDockPin(packageName)
            soundManager.play(if (pinned) SoundType.FAVORITE else SoundType.UNFAVORITE)
        }
    }

    private suspend fun fetchMetadataForApp(gameId: Long, packageName: String) =
        metadataFetcher.fetch(gameId, packageName)

    fun toggleFocusedAppOnHome() {
        val state = _uiState.value
        if (state.showContextMenu || state.isReorderMode || state.systemPicker != null) return
        val app = state.focusedApp ?: return
        toggleHomeStatus(app.packageName, app.label, app.isOnHome)
    }

    fun enterReorderMode() {
        _uiState.update { state ->
            if (state.isReorderMode) return@update state
            val reorder = ListReorder.lift(state.apps, state.focusedIndex) ?: return@update state
            state.copy(reorder = reorder, reorderOriginGameCount = state.gameCount, headerFocus = null)
        }
    }

    fun saveReorderAndExit() {
        var committed: AppsUiState? = null
        _uiState.update { state ->
            val reorder = state.reorder ?: return@update state
            val changed = reorder.changedOrder(state.apps) != null || state.gameCount != state.reorderOriginGameCount
            committed = state.takeIf { changed }
            state.copy(reorder = null)
        }
        val saved = committed ?: return
        val overrides = groupOverrides(saved.apps, saved.gameCount)
        viewModelScope.launch {
            appPreferencesRepository.setAppArrangement(
                order = saved.apps.map { it.packageName },
                gameApps = overrides.gameApps,
                nonGameApps = overrides.nonGameApps
            )
        }
    }

    fun cancelReorderAndExit() {
        _uiState.update { state ->
            val reorder = state.reorder ?: return@update state
            state.copy(
                reorder = null,
                apps = reorder.backup,
                gameCount = state.reorderOriginGameCount,
                focusedIndex = reorder.originIndex
            )
        }
    }

    fun moveAppInReorderMode(direction: FocusDirection) {
        _uiState.update { state ->
            val reorder = state.reorder ?: return@update state
            val move = appsReorderStep(
                heldIndex = state.focusedIndex,
                direction = direction,
                gameCount = state.gameCount,
                total = state.apps.size,
                columns = state.columnsCount
            ) ?: return@update state
            val step = reorder.moveTo(state.apps, move.toIndex)
            state.copy(
                apps = step.items,
                reorder = step.reorder,
                focusedIndex = step.reorder.heldIndex,
                gameCount = move.gameCount
            )
        }
    }

    private fun moveFocus(direction: FocusDirection): Boolean {
        var moved = false
        _uiState.update { state ->
            val target = appsGridStep(
                index = state.focusedIndex,
                direction = direction,
                gameCount = state.gameCount,
                total = state.apps.size,
                columns = state.columnsCount
            )
            moved = target != null
            if (target == null) state else state.copy(focusedIndex = target, isTouchMode = false)
        }
        return moved
    }

    private fun moveHeaderFocus(delta: Int): Boolean {
        val current = _uiState.value.headerFocus ?: return false
        val target = AppsHeaderButton.entries.getOrNull(current.ordinal + delta) ?: return false
        _uiState.update { it.copy(headerFocus = target) }
        return true
    }

    fun pressHeaderButton(button: AppsHeaderButton) {
        when (button) {
            AppsHeaderButton.SYSTEM_APPS -> openSystemApps()
            AppsHeaderButton.REORDER -> enterReorderMode()
        }
    }

    fun enterTouchMode() {
        _uiState.update { it.copy(isTouchMode = true, hasSelectedApp = false) }
    }

    fun updateScreenWidth(widthDp: Int) {
        if (_uiState.value.screenWidthDp != widthDp) {
            _uiState.update { it.copy(screenWidthDp = widthDp) }
        }
    }

    fun handleAppTap(index: Int) {
        val state = _uiState.value
        if (index < 0 || index >= state.apps.size) return

        if (state.isReorderMode) {
            _uiState.update { current ->
                val reorder = current.reorder ?: return@update current
                val step = reorder.moveTo(current.apps, index)
                val joinsGames = index < current.gameCount
                val wasInGames = reorder.heldIndex < current.gameCount
                val gameCount = current.gameCount + when {
                    joinsGames && !wasInGames -> 1
                    !joinsGames && wasInGames -> -1
                    else -> 0
                }
                current.copy(
                    apps = step.items,
                    reorder = step.reorder,
                    focusedIndex = step.reorder.heldIndex,
                    gameCount = gameCount
                )
            }
            return
        }

        _uiState.update { it.copy(focusedIndex = index, headerFocus = null, hasSelectedApp = true, isTouchMode = true) }
        launchAppAt(index)
    }

    fun handleAppLongPress(index: Int) {
        val state = _uiState.value
        if (index < 0 || index >= state.apps.size) return
        if (state.isReorderMode) return

        if (index != state.focusedIndex || state.headerFocus != null) {
            _uiState.update {
                it.copy(focusedIndex = index, headerFocus = null, hasSelectedApp = true, isTouchMode = true)
            }
        }
        showContextMenu()
    }

    private fun launchApp(
        packageName: String,
        pinnedScreenKey: String? = null
    ) {
        val intent = appsRepository.getLaunchIntent(packageName) ?: return
        viewModelScope.launch {
            if (pinnedScreenKey != null) {
                appPreferencesRepository.setAppDisplayTarget(packageName, pinnedScreenKey)
            }
            val prefs = preferencesRepository.preferences.first()
            val options = displayAffinityHelper.getAppLaunchOptions(
                preferredScreenKey = pinnedScreenKey ?: prefs.app.appDisplayTargets[packageName],
                rolesSwapped = sessionStateStore.isRolesSwapped(),
                occupiedDisplayId = DualScreenManagerHolder.instance?.emulatorDisplayId,
                defaultTarget = prefs.display.appsDisplayTarget
            )
            _events.emit(AppsEvent.Launch(intent, options))
        }
    }

    private fun InstalledApp.toUi(
        isOnHome: Boolean = false,
        isOnSecondaryHome: Boolean = false
    ) = AppUi(
        packageName = packageName,
        label = label,
        isSystemApp = isSystemApp,
        isOnHome = isOnHome,
        isOnSecondaryHome = isOnSecondaryHome,
        declaresGame = declaresGameCategory
    )

    fun createInputHandler(
        onDrawerToggle: () -> Unit,
        onBack: () -> Unit
    ): InputHandler = object : InputHandler {
        private fun vertical(direction: FocusDirection): InputResult {
            val state = _uiState.value
            val delta = if (direction == FocusDirection.UP) -1 else 1
            when {
                state.systemPicker != null -> moveSystemAppsFocus(delta)
                state.showContextMenu -> moveContextMenuFocus(delta)
                state.isReorderMode -> moveAppInReorderMode(direction)
                state.headerFocus != null -> {
                    if (direction == FocusDirection.DOWN && state.apps.isNotEmpty()) {
                        _uiState.update { it.copy(headerFocus = null) }
                    }
                }
                !moveFocus(direction) && direction == FocusDirection.UP ->
                    _uiState.update { it.copy(headerFocus = AppsHeaderButton.REORDER) }
            }
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = vertical(FocusDirection.UP)

        override fun onDown(): InputResult = vertical(FocusDirection.DOWN)

        override fun onLeft(): InputResult {
            val state = _uiState.value
            return when {
                state.systemPicker != null || state.showContextMenu -> InputResult.HANDLED
                state.isReorderMode -> {
                    moveAppInReorderMode(FocusDirection.LEFT)
                    InputResult.HANDLED
                }
                state.headerFocus != null ->
                    if (moveHeaderFocus(-1)) InputResult.HANDLED else InputResult.UNHANDLED
                moveFocus(FocusDirection.LEFT) -> InputResult.HANDLED
                else -> InputResult.UNHANDLED
            }
        }

        override fun onRight(): InputResult {
            val state = _uiState.value
            when {
                state.systemPicker != null || state.showContextMenu -> Unit
                state.isReorderMode -> moveAppInReorderMode(FocusDirection.RIGHT)
                state.headerFocus != null -> moveHeaderFocus(1)
                else -> moveFocus(FocusDirection.RIGHT)
            }
            return InputResult.HANDLED
        }

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            val picker = state.systemPicker
            val header = state.headerFocus
            when {
                picker != null -> toggleSystemApp(picker.focusIndex)
                state.showContextMenu -> confirmContextMenuSelection()
                state.isReorderMode -> saveReorderAndExit()
                header != null -> pressHeaderButton(header)
                else -> state.focusedApp?.let { launchApp(it.packageName) }
            }
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            val state = _uiState.value
            when {
                state.systemPicker != null -> dismissSystemApps()
                state.showContextMenu -> dismissContextMenu()
                state.isReorderMode -> cancelReorderAndExit()
                else -> onBack()
            }
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult {
            val state = _uiState.value
            if (state.systemPicker != null) return InputResult.HANDLED
            if (state.showContextMenu) {
                dismissContextMenu()
                return InputResult.UNHANDLED
            }
            onDrawerToggle()
            return InputResult.HANDLED
        }

        private val blocked: Boolean
            get() = _uiState.value.let { it.isReorderMode || it.showContextMenu || it.systemPicker != null }

        override fun onSelect(): InputResult {
            if (blocked) return InputResult.HANDLED
            if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) return InputResult.UNHANDLED
            if (_uiState.value.headerFocus != null) return InputResult.HANDLED
            showContextMenu()
            return InputResult.HANDLED
        }

        override fun onLongSelect(): InputResult =
            if (blocked) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onLongConfirm(): InputResult {
            if (blocked || _uiState.value.headerFocus != null) return InputResult.HANDLED
            showContextMenu()
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            if (_uiState.value.headerFocus == null) toggleFocusedAppOnHome()
            return InputResult.HANDLED
        }

        override fun onContextMenu(): InputResult = InputResult.HANDLED

        override fun onPrevSection(): InputResult = if (blocked) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onNextSection(): InputResult = if (blocked) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onPrevTrigger(): InputResult = if (blocked) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onNextTrigger(): InputResult = if (blocked) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onLeftStickClick(): InputResult = if (blocked) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onRightStickClick(): InputResult = if (blocked) InputResult.HANDLED else InputResult.UNHANDLED
    }
}

enum class FocusDirection {
    UP, DOWN, LEFT, RIGHT
}
