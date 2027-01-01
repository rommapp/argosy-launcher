package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.ScreensaverGames
import com.nendo.argosy.domain.model.ScreensaverSettings
import com.nendo.argosy.domain.model.ScreensaverStyle
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.ScreensaverCollection
import com.nendo.argosy.ui.screens.settings.delegates.ScreensaverPageState
import com.nendo.argosy.ui.screens.settings.delegates.ScreensaverPlatform
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.isInPixels
import com.nendo.argosy.ui.screensaver.ScreensaverPicture
import com.nendo.argosy.ui.screensaver.ScreensaverStage
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val SECONDS_PER_MINUTE = 60
private const val WIDE = 16f / 9f

private fun <T> screensaverChoice(
    key: String,
    labelRes: Int,
    options: (ScreensaverPageState) -> List<T>,
    optionLabel: (Context, T) -> String,
    current: (ScreensaverPageState) -> T,
    change: ScreensaverSettings.(T) -> ScreensaverSettings,
    visibleWhen: (SettingsUiState) -> Boolean = { true }
) = SettingsRow.ListChoice(
    key = key,
    labelRes = labelRes,
    options = { options(it.screensaver) },
    optionLabel = optionLabel,
    current = { current(it.screensaver) },
    step = { vm, delta ->
        val page = vm.uiState.value.screensaver
        val all = options(page)
        val next = all[(all.indexOf(current(page)).coerceAtLeast(0) + delta).mod(all.size)]
        vm.changeScreensaver { change(next) }
    },
    select = { vm, option -> vm.changeScreensaver { change(option) } },
    visibleWhen = visibleWhen
)

private fun screensaverToggle(
    key: String,
    labelRes: Int,
    isOn: (ScreensaverSettings) -> Boolean,
    change: ScreensaverSettings.(Boolean) -> ScreensaverSettings
) = SettingsRow.Toggle(
    key = key,
    labelRes = labelRes,
    isOn = { isOn(it.screensaver.settings) },
    change = { vm, on -> vm.changeScreensaver { change(on) } },
    visibleWhen = { !it.isInPixels }
)

private fun minutesLabel(context: Context, minutes: Int): String =
    context.resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)

private fun startLabel(context: Context, minutes: Int): String =
    if (minutes == ScreensaverSettings.OFF) context.getString(R.string.screensaver_start_off) else minutesLabel(context, minutes)

private fun sleepLabel(context: Context, minutes: Int): String =
    if (minutes == ScreensaverSettings.NEVER) context.getString(R.string.screensaver_sleep_never) else minutesLabel(context, minutes)

private fun paceLabel(context: Context, seconds: Int): String =
    if (seconds >= SECONDS_PER_MINUTE) {
        minutesLabel(context, seconds / SECONDS_PER_MINUTE)
    } else {
        context.resources.getQuantityString(R.plurals.screensaver_seconds, seconds, seconds)
    }

private fun styleLabel(context: Context, style: ScreensaverStyle): String = context.getString(
    when (style) {
        ScreensaverStyle.FAN_ART -> R.string.screensaver_style_fan_art
        ScreensaverStyle.BOX_ART -> R.string.screensaver_style_box_art
    }
)

private fun gamesLabel(context: Context, games: ScreensaverGames): String = context.getString(
    when (games) {
        ScreensaverGames.ALL -> R.string.screensaver_games_all
        ScreensaverGames.DOWNLOADED -> R.string.screensaver_games_downloaded
        ScreensaverGames.FAVORITES -> R.string.screensaver_games_favorites
        ScreensaverGames.RECENT -> R.string.screensaver_games_recent
    }
)

private fun collectionLabel(context: Context, collection: ScreensaverCollection): String =
    if (collection.id == null) context.getString(R.string.screensaver_collection_none) else collection.name

private fun togglePlatform(vm: SettingsViewModel, platform: ScreensaverPlatform) = vm.changeScreensaver {
    copy(platformSlugs = if (platform.slug in platformSlugs) platformSlugs - platform.slug else platformSlugs + platform.slug)
}

internal val screensaverSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "screensaverTiming",
            titleRes = null,
            items = listOf(
                screensaverChoice(
                    key = "screensaverStartAfter",
                    labelRes = R.string.screensaver_start_after,
                    options = { ScreensaverSettings.START_AFTER },
                    optionLabel = ::startLabel,
                    current = { it.settings.startAfterMinutes },
                    change = { copy(startAfterMinutes = it) }
                ),
                screensaverChoice(
                    key = "screensaverSleepAfter",
                    labelRes = R.string.screensaver_sleep_after,
                    options = { ScreensaverSettings.SLEEP_AFTER },
                    optionLabel = ::sleepLabel,
                    current = { it.settings.sleepAfterMinutes },
                    change = { copy(sleepAfterMinutes = it) }
                ),
                SettingsRow.Action(
                    key = "screensaverStartNow",
                    labelRes = R.string.screensaver_start_now,
                    perform = { ScreensaverStage.startNow() },
                    icon = Icons.Default.PlayArrow
                )
            )
        ),
        SettingsGroup(
            key = "screensaverLook",
            titleRes = R.string.screensaver_header_look,
            items = listOf(
                screensaverChoice(
                    key = "screensaverStyle",
                    labelRes = R.string.screensaver_style,
                    options = { ScreensaverStyle.entries },
                    optionLabel = ::styleLabel,
                    current = { it.settings.style },
                    change = { copy(style = it) },
                    visibleWhen = { !it.isInPixels }
                ),
                screensaverChoice(
                    key = "screensaverPace",
                    labelRes = R.string.screensaver_pace,
                    options = { ScreensaverSettings.SECONDS_PER_GAME },
                    optionLabel = ::paceLabel,
                    current = { it.settings.secondsPerGame },
                    change = { copy(secondsPerGame = it) }
                ),
                screensaverToggle("screensaverTitle", R.string.screensaver_show_title, { it.showsTitle }) { copy(showsTitle = it) },
                screensaverToggle("screensaverClock", R.string.screensaver_show_clock, { it.showsClock }) { copy(showsClock = it) }
            )
        ),
        SettingsGroup(
            key = "screensaverGames",
            titleRes = R.string.screensaver_header_games,
            items = listOf(
                screensaverChoice(
                    key = "screensaverGamesShown",
                    labelRes = R.string.screensaver_games,
                    options = { ScreensaverGames.entries },
                    optionLabel = ::gamesLabel,
                    current = { it.settings.games },
                    change = { copy(games = it) }
                ),
                SettingsRow.CheckList(
                    key = "screensaverPlatforms",
                    labelRes = R.string.screensaver_platforms,
                    options = { it.screensaver.platforms },
                    optionLabel = { _, platform -> platform.name },
                    isOn = { state, platform -> platform.slug in state.screensaver.settings.platformSlugs },
                    toggle = ::togglePlatform,
                    summary = { context, state ->
                        val chosen = state.screensaver.settings.platformSlugs
                        val only = state.screensaver.platforms.singleOrNull { it.slug in chosen }
                        when {
                            chosen.isEmpty() -> context.getString(R.string.screensaver_platforms_all)
                            only != null -> only.name
                            else -> context.resources.getQuantityString(R.plurals.screensaver_platforms_chosen, chosen.size, chosen.size)
                        }
                    }
                ),
                screensaverChoice(
                    key = "screensaverCollection",
                    labelRes = R.string.screensaver_collection,
                    options = { it.collections },
                    optionLabel = ::collectionLabel,
                    current = { it.collection },
                    change = { copy(collectionId = it.id) }
                ),
                SettingsItem.Display(key = "screensaverMatches", content = { Matches(it.screensaver.matches) })
            )
        )
    )
)

@Composable
fun ScreensaverSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    LaunchedEffect(viewModel) { viewModel.screensaverDelegate.runPage() }
    Column(Modifier.fillMaxSize().padding(Dimens.spacingMd), verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        Preview(uiState.screensaver)
        SettingsSectionPane(screensaverSettings, uiState, viewModel, Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
private fun Preview(state: ScreensaverPageState) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .height(ComponentDefaults.Screensaver.previewHeightDp.dp)
                .aspectRatio(WIDE, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(Dimens.radiusControl))
                .background(LocalArgosyTheme.current.surfaceSunken),
            contentAlignment = Alignment.Center
        ) {
            val scene = state.scene
            if (scene != null) {
                if (PixelLook.isOn) ScreensaverPicture(scene) else AtScreenScale { ScreensaverPicture(scene) }
            } else if (state.matches == 0) {
                Text(
                    text = stringResource(R.string.screensaver_preview_empty),
                    style = LocalArgosyType.current.body,
                    color = LocalArgosyTheme.current.textSecondary
                )
            }
        }
    }
}

@Composable
private fun AtScreenScale(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = maxWidth.value / ComponentDefaults.Screensaver.previewCanvasWidthDp
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
    }
}

@Composable
private fun Matches(matches: Int?) {
    if (matches == null) return
    Text(
        text = pluralStringResource(R.plurals.screensaver_matches, matches, matches),
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary
    )
}
