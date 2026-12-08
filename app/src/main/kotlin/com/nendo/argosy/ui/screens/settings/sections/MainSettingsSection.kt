package com.nendo.argosy.ui.screens.settings.sections

import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.resolve
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.EmulatorState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SocialAuthStatus
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.SectionHeader
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchResultsList
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchRow
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.util.formatClockDateTime

internal data class MainSettingsLayoutState(val performanceProfilesAvailable: Boolean) {
    companion object {
        fun from(state: SettingsUiState) = MainSettingsLayoutState(
            performanceProfilesAvailable = state.performanceProfiles.available
        )
    }
}

internal sealed class MainSettingsItem(
    val key: String,
    val icon: ImageVector,
    @StringRes val titleRes: Int,
    val section: String,
    val visibleWhen: (MainSettingsLayoutState) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this !is Header

    class Header(key: String, section: String, @StringRes titleRes: Int) :
        MainSettingsItem(key, Icons.Default.Info, titleRes, section)

    data object Search :
        MainSettingsItem("search", Icons.Default.Search, R.string.settings_search_row_title, "search")

    data object ManagedInstallers : MainSettingsItem(
        "managedInstallers",
        Icons.Default.Download,
        R.string.settings_main_installers_title,
        "system"
    )

    data object Theme :
        MainSettingsItem("theme", Icons.Default.Palette, R.string.settings_main_theme_title, "launcher")
    data object Interface : MainSettingsItem(
        "interface",
        Icons.Default.Dashboard,
        R.string.settings_main_interface_title,
        "launcher"
    )
    data object Navigation : MainSettingsItem(
        "navigation",
        Icons.Default.TouchApp,
        R.string.settings_main_navigation_title,
        "launcher"
    )
    data object Audio :
        MainSettingsItem("audio", Icons.Default.GraphicEq, R.string.settings_main_audio_title, "launcher")
    data object Displays : MainSettingsItem(
        "displays",
        Icons.Default.Devices,
        R.string.settings_main_displays_title,
        "launcher"
    )

    data object BuiltinEmulator : MainSettingsItem(
        "builtin_emulator",
        Icons.Default.Build,
        R.string.settings_main_builtin_emulator_title,
        "gameplay"
    )
    data object Saves :
        MainSettingsItem("saves", Icons.Default.Save, R.string.settings_main_saves_title, "gameplay")
    data object RetroAchievements : MainSettingsItem(
        "retroAchievements",
        Icons.Default.EmojiEvents,
        R.string.settings_main_retroachievements_title,
        "gameplay"
    )
    data object Bios :
        MainSettingsItem("bios", Icons.Default.Memory, R.string.settings_main_bios_title, "gameplay")
    data object Drivers : MainSettingsItem(
        "drivers",
        Icons.Default.DeveloperBoard,
        R.string.settings_main_drivers_title,
        "gameplay"
    )
    data object PerformanceProfiles : MainSettingsItem(
        "performanceProfiles",
        Icons.Default.Speed,
        R.string.settings_main_performance_profiles_title,
        "gameplay",
        visibleWhen = { it.performanceProfilesAvailable }
    )

    data object Platforms : MainSettingsItem(
        "platforms",
        Icons.Default.Gamepad,
        R.string.settings_main_platforms_title,
        "library"
    )
    data object Storage :
        MainSettingsItem("storage", Icons.Default.Storage, R.string.settings_main_storage_title, "library")
    data object PlayTime : MainSettingsItem(
        "playTime",
        Icons.Default.Timer,
        R.string.settings_main_play_time_title,
        "library"
    )

    data object NetworkBluetooth : MainSettingsItem(
        "networkBluetooth",
        Icons.Default.Wifi,
        R.string.settings_main_network_title,
        "connections"
    )
    data object RomM :
        MainSettingsItem("romm", Icons.Default.Dns, R.string.settings_main_romm_title, "connections")
    data object MetadataProviders : MainSettingsItem(
        "metadataProviders",
        Icons.Default.Category,
        R.string.settings_main_metadata_title,
        "connections"
    )
    data object Steam : MainSettingsItem(
        "steam",
        Icons.Default.CloudQueue,
        R.string.settings_main_steam_title,
        "connections"
    )
    data object Jellyfin : MainSettingsItem(
        "jellyfin",
        Icons.Default.Movie,
        R.string.settings_main_jellyfin_title,
        "connections"
    )
    data object Navidrome : MainSettingsItem(
        "navidrome",
        Icons.Default.LibraryMusic,
        R.string.settings_navidrome_main_title,
        "connections"
    )
    data object Social :
        MainSettingsItem("social", Icons.Default.Group, R.string.settings_main_social_title, "connections")

    data object Permissions : MainSettingsItem(
        "permissions",
        Icons.Default.Security,
        R.string.settings_main_permissions_title,
        "system"
    )
    data object DeviceSettings : MainSettingsItem(
        "device",
        Icons.Default.PhoneAndroid,
        R.string.settings_main_device_title,
        "system"
    )
    data object About :
        MainSettingsItem("about", Icons.Default.Info, R.string.settings_main_about_title, "system")

    companion object {
        val ALL: List<MainSettingsItem>
            get() = listOf(
                Search,
                Header("launcherHeader", "launcher", R.string.settings_main_section_launcher),
                Theme, Interface, Navigation, Audio, Displays,
                Header("gameplayHeader", "gameplay", R.string.settings_main_section_gameplay),
                BuiltinEmulator, Saves, RetroAchievements, Bios, Drivers, PerformanceProfiles,
                Header("libraryHeader", "library", R.string.settings_main_section_library),
                Platforms, Storage, PlayTime,
                Header("connectionsHeader", "connections", R.string.settings_main_section_connections),
                NetworkBluetooth, RomM, MetadataProviders, Steam, Jellyfin, Navidrome, Social,
                Header("systemHeader", "system", R.string.settings_main_section_system),
                Permissions, ManagedInstallers, DeviceSettings, About
            )
    }
}

private val mainSettingsLayout = SettingsLayout<MainSettingsItem, MainSettingsLayoutState>(
    allItems = MainSettingsItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section }
)

internal fun mainSettingsMaxFocusIndex(state: SettingsUiState): Int =
    mainSettingsLayout.maxFocusIndex(MainSettingsLayoutState.from(state))

internal fun mainSettingsItemAtFocusIndex(index: Int, state: SettingsUiState): MainSettingsItem? =
    mainSettingsLayout.itemAtFocusIndex(index, MainSettingsLayoutState.from(state))

internal fun mainSettingsFocusCarriedOver(previous: SettingsUiState, updated: SettingsUiState): Int {
    val focused = mainSettingsItemAtFocusIndex(previous.focusedIndex, previous)
    val carried = focused?.let { mainSettingsLayout.focusIndexOf(it, MainSettingsLayoutState.from(updated)) }
    return carried?.takeIf { it >= 0 }
        ?: previous.focusedIndex.coerceIn(0, mainSettingsMaxFocusIndex(updated))
}

internal fun mainSettingsSections(state: SettingsUiState) =
    mainSettingsLayout.buildSections(MainSettingsLayoutState.from(state))


@Composable
fun MainSettingsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val layoutState = MainSettingsLayoutState.from(uiState)

    val visibleItems = remember(layoutState) { mainSettingsLayout.visibleItems(layoutState) }

    fun isFocused(item: MainSettingsItem): Boolean =
        uiState.focusedIndex == mainSettingsLayout.focusIndexOf(item, layoutState)

    fun getSubtitle(item: MainSettingsItem): String = when (item) {
        is MainSettingsItem.Header, MainSettingsItem.Search -> ""
        MainSettingsItem.ManagedInstallers ->
            context.getString(R.string.settings_main_installers_subtitle)
        MainSettingsItem.DeviceSettings -> context.getString(R.string.settings_main_device_subtitle)
        MainSettingsItem.NetworkBluetooth -> context.getString(R.string.settings_main_network_subtitle)
        MainSettingsItem.RomM -> when (uiState.server.connectionStatus) {
            ConnectionStatus.NOT_CONFIGURED ->
                context.getString(R.string.settings_main_romm_subtitle_unconfigured)
            ConnectionStatus.CHECKING -> context.getString(R.string.settings_main_romm_subtitle_checking)
            ConnectionStatus.OFFLINE -> context.getString(R.string.settings_main_romm_subtitle_offline)
            ConnectionStatus.ONLINE -> {
                uiState.server.lastRommSync?.let { instant ->
                    context.getString(
                        R.string.settings_main_romm_subtitle_last_sync,
                        formatClockDateTime(context, instant.toEpochMilli())
                    )
                } ?: context.getString(R.string.settings_main_romm_subtitle_never_synced)
            }
        }
        MainSettingsItem.MetadataProviders -> context.getString(R.string.settings_main_metadata_subtitle)
        MainSettingsItem.Saves -> if (uiState.syncSettings.saveSyncEnabled) {
            context.getString(R.string.settings_main_saves_subtitle_on)
        } else {
            context.getString(R.string.settings_main_saves_subtitle_off)
        }
        MainSettingsItem.RetroAchievements -> if (uiState.retroAchievements.isLoggedIn) {
            context.getString(
                R.string.settings_main_retroachievements_subtitle_logged_in,
                uiState.retroAchievements.username
            )
        } else {
            context.getString(R.string.settings_main_retroachievements_subtitle_logged_out)
        }
        MainSettingsItem.Storage -> if (uiState.storage.downloadedGamesCount > 0) {
            context.resources.getQuantityString(
                R.plurals.settings_main_storage_subtitle_on_device,
                uiState.storage.downloadedGamesCount,
                uiState.storage.downloadedGamesCount
            )
        } else {
            context.getString(R.string.settings_main_storage_subtitle_empty)
        }
        MainSettingsItem.PlayTime -> context.getString(R.string.settings_main_play_time_subtitle)
        MainSettingsItem.Theme -> context.getString(R.string.settings_main_theme_subtitle)
        MainSettingsItem.Interface -> context.getString(R.string.settings_main_interface_subtitle)
        MainSettingsItem.Navigation -> context.getString(R.string.settings_main_navigation_subtitle)
        MainSettingsItem.Audio -> context.getString(R.string.settings_main_audio_subtitle)
        MainSettingsItem.Displays -> context.getString(R.string.settings_main_displays_subtitle)
        MainSettingsItem.Platforms -> context.resources.getQuantityString(
            R.plurals.settings_main_platforms_subtitle,
            uiState.emulators.platforms.size,
            uiState.emulators.platforms.size
        )
        MainSettingsItem.BuiltinEmulator -> if (uiState.emulators.builtinLibretroEnabled) {
            context.getString(R.string.settings_main_builtin_emulator_subtitle_on)
        } else {
            context.getString(R.string.settings_main_builtin_emulator_subtitle_off)
        }
        MainSettingsItem.Bios -> uiState.bios.summaryText.resolve(context)
        MainSettingsItem.Drivers -> uiState.drivers.summary.resolve(context)
        MainSettingsItem.PerformanceProfiles -> if (uiState.performanceProfiles.tuningEnabled) {
            context.getString(R.string.settings_main_performance_profiles_subtitle_on)
        } else {
            context.getString(R.string.settings_main_performance_profiles_subtitle_off)
        }
        MainSettingsItem.Steam -> if (uiState.steam.username != null) {
            uiState.steam.username
        } else {
            context.getString(R.string.settings_main_steam_subtitle_signed_out)
        }
        MainSettingsItem.Jellyfin -> when {
            !uiState.jellyfin.hasServer ->
                context.getString(R.string.settings_main_jellyfin_subtitle_unconfigured)
            uiState.jellyfin.isSignedIn -> uiState.jellyfin.userName.takeIf { it.isNotBlank() }
                ?.let { context.getString(R.string.settings_main_jellyfin_subtitle_signed_in_as, it) }
                ?: context.getString(R.string.settings_main_jellyfin_subtitle_signed_in)
            else -> context.getString(R.string.settings_main_jellyfin_subtitle_signed_out)
        }
        MainSettingsItem.Navidrome -> when {
            !uiState.navidrome.hasServer ->
                context.getString(R.string.settings_navidrome_main_subtitle_unconfigured)
            uiState.navidrome.isSignedIn ->
                context.getString(R.string.settings_navidrome_main_subtitle_signed_in_as, uiState.navidrome.userName)
            else -> context.getString(R.string.settings_navidrome_main_subtitle_signed_out)
        }
        MainSettingsItem.Social -> when (uiState.social.authStatus) {
            SocialAuthStatus.CONNECTED -> context.getString(
                R.string.settings_main_social_subtitle_linked,
                uiState.social.displayName ?: uiState.social.username
            )
            SocialAuthStatus.CONNECTING -> context.getString(R.string.settings_main_social_subtitle_connecting)
            else -> context.getString(R.string.settings_main_social_subtitle_unlinked)
        }
        MainSettingsItem.Permissions -> if (uiState.permissions.allGranted) {
            context.getString(R.string.settings_main_permissions_subtitle_all)
        } else {
            context.getString(
                R.string.settings_main_permissions_subtitle_partial,
                uiState.permissions.grantedCount,
                uiState.permissions.totalCount
            )
        }
        MainSettingsItem.About -> context.getString(R.string.settings_main_about_subtitle, uiState.appVersion)
    }

    fun handleClick(item: MainSettingsItem) {
        if (item !is MainSettingsItem.Header) {
            viewModel.setFocusIndex(mainSettingsLayout.focusIndexOf(item, layoutState))
        }
        when (item) {
            is MainSettingsItem.Header -> Unit
            MainSettingsItem.Search -> viewModel.openSettingsSearch()
            MainSettingsItem.ManagedInstallers ->
                viewModel.navigateToSection(SettingsSection.MANAGED_INSTALLERS)
            MainSettingsItem.DeviceSettings -> context.startActivity(Intent(Settings.ACTION_SETTINGS))
            MainSettingsItem.NetworkBluetooth -> viewModel.navigateToSection(SettingsSection.NETWORK_BLUETOOTH)
            MainSettingsItem.RomM -> viewModel.navigateToSection(SettingsSection.ROMM)
            MainSettingsItem.MetadataProviders -> viewModel.navigateToSection(SettingsSection.METADATA_PROVIDERS)
            MainSettingsItem.Saves -> viewModel.navigateToSection(SettingsSection.SAVES)
            MainSettingsItem.RetroAchievements -> viewModel.navigateToSection(SettingsSection.RETRO_ACHIEVEMENTS)
            MainSettingsItem.Storage -> viewModel.navigateToSection(SettingsSection.STORAGE)
            MainSettingsItem.PlayTime -> viewModel.navigateToSection(SettingsSection.PLAY_TIME)
            MainSettingsItem.Theme -> viewModel.navigateToSection(SettingsSection.THEME)
            MainSettingsItem.Interface -> viewModel.navigateToSection(SettingsSection.INTERFACE)
            MainSettingsItem.Navigation -> viewModel.navigateToSection(SettingsSection.NAVIGATION)
            MainSettingsItem.Audio -> viewModel.navigateToSection(SettingsSection.AUDIO)
            MainSettingsItem.Displays -> viewModel.navigateToSection(SettingsSection.DISPLAYS)
            MainSettingsItem.Platforms -> viewModel.navigateToSection(SettingsSection.PLATFORMS)
            MainSettingsItem.BuiltinEmulator -> viewModel.navigateToSection(SettingsSection.BUILTIN_EMULATOR)
            MainSettingsItem.Bios -> viewModel.navigateToSection(SettingsSection.BIOS)
            MainSettingsItem.Drivers -> viewModel.navigateToSection(SettingsSection.DRIVERS)
            MainSettingsItem.PerformanceProfiles -> viewModel.navigateToSection(SettingsSection.PERFORMANCE_PROFILES)
            MainSettingsItem.Steam -> viewModel.navigateToSection(SettingsSection.STEAM_SETTINGS)
            MainSettingsItem.Jellyfin -> viewModel.navigateToSection(SettingsSection.JELLYFIN)
            MainSettingsItem.Navidrome -> viewModel.navigateToSection(SettingsSection.NAVIDROME)
            MainSettingsItem.Social -> viewModel.navigateToSection(SettingsSection.SOCIAL)
            MainSettingsItem.Permissions -> viewModel.navigateToSection(SettingsSection.PERMISSIONS)
            MainSettingsItem.About -> viewModel.navigateToSection(SettingsSection.ABOUT)
        }
    }

    val search = uiState.settingsSearch
    ControllerKeyboardSession(
        open = search.keyboardOpen,
        label = stringResource(R.string.settings_search_keyboard_label),
        text = search.query,
        onTextChange = { viewModel.updateSettingsSearchQuery(it) },
        onSubmit = { viewModel.closeSettingsSearchKeyboard() },
        onClose = { viewModel.closeSettingsSearchKeyboard() },
        submitLabel = stringResource(R.string.settings_search_keyboard_submit)
    )

    if (search.isActive) {
        SettingsSearchResultsList(
            search = search,
            focusedIndex = uiState.focusedIndex,
            listState = listState,
            onSearchTap = { viewModel.openSettingsSearch() },
            onResultTap = { viewModel.openSettingsSearchResult(it) }
        )
        return
    }

    FocusedScroll(
        listState = listState,
        focusedIndex = mainSettingsLayout.focusToListIndex(uiState.focusedIndex, layoutState),
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        items(visibleItems, key = { it.key }) { item ->
            when (item) {
                is MainSettingsItem.Header -> {
                    if (item.key != "launcherHeader") {
                        Spacer(modifier = Modifier.height(Dimens.spacingSm))
                    }
                    SectionHeader(stringResource(item.titleRes))
                }
                MainSettingsItem.Search -> SettingsSearchRow(
                    query = search.query,
                    isFocused = isFocused(item),
                    onClick = { handleClick(item) }
                )
                else -> NavigationPreference(
                    icon = item.icon,
                    title = stringResource(item.titleRes),
                    subtitle = getSubtitle(item),
                    isFocused = isFocused(item),
                    onClick = { handleClick(item) },
                    badge = updatesBadge(item, uiState.emulators)
                )
            }
        }
    }
}

@Composable
private fun updatesBadge(item: MainSettingsItem, emulators: EmulatorState): String? {
    val (pluralRes, count) = when (item) {
        MainSettingsItem.Platforms ->
            R.plurals.settings_main_platforms_updates_badge to emulators.outdatedEmulatorCount
        MainSettingsItem.BuiltinEmulator ->
            R.plurals.settings_main_builtin_updates_badge to emulators.coreUpdatesAvailable
        else -> return null
    }
    return if (count > 0) pluralStringResource(pluralRes, count, count) else null
}
