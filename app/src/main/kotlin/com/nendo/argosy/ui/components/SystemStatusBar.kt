package com.nendo.argosy.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.R
import androidx.compose.foundation.border
import com.nendo.argosy.ui.common.LocalHighlightedRunningGame
import com.nendo.argosy.ui.common.LocalOpenRunningGames
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.common.RunningGamesUi
import com.nendo.argosy.ui.common.reservesOverlayChrome
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.components.nowplaying.NowPlayingPillSegment
import com.nendo.argosy.ui.primitives.pixelBattery
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.BatteryThresholds
import com.nendo.argosy.hardware.toBatterySample
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.loopingFloat
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.TypographyTokens
import com.nendo.argosy.util.formatClockTime
import kotlinx.coroutines.delay

data class BatteryState(
    val level: Int = 100,
    val isCharging: Boolean = false
)

private fun Intent.toBatteryState(): BatteryState? =
    toBatterySample()?.let { BatteryState(level = it.level, isCharging = it.charging) }

@Composable
fun rememberBatteryState(): State<BatteryState> {
    val context = LocalContext.current
    val batteryState = remember {
        val current = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        mutableStateOf(current?.toBatteryState() ?: BatteryState())
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                intent.toBatteryState()?.let { batteryState.value = it }
            }
        }

        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.toBatteryState()
            ?.let { batteryState.value = it }

        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    return batteryState
}

/**
 * Whether artwork is still being fetched, for the status bar to show without every surface that
 * draws one having to be told. The bar appears on both displays and in the drawer; a parameter
 * would mean each caller remembering to pass it, which is how the companion screen ends up missing
 * what the main one shows.
 */
val LocalArtworkScraping = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Opens Now Playing from the status bar's now-playing segment. Each surface's host provides it;
 * null hides the segment, which a host does while its control screen already shows Now Playing.
 */
val LocalOpenNowPlaying = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

data class StatusBarItems(
    val clock: Boolean = true,
    val battery: Boolean = true,
    val network: Boolean = false,
    val compact: Boolean = false
) {
    /**
     * These items on a screen [widthUnits] wide, compact where the full bar would crowd the title.
     */
    fun fitting(widthUnits: Int): StatusBarItems =
        if (widthUnits < ComponentDefaults.FrostedSurface.statusFullMinWidthDp) copy(compact = true) else this
}

enum class NetworkLink { OFFLINE, WIFI, ETHERNET, CELLULAR }

/**
 * What the device is online through. [link] is null when a VPN carries the connection without
 * saying what is under it.
 */
data class NetworkStatus(val link: NetworkLink?, val isVpn: Boolean = false) {
    companion object {
        val OFFLINE = NetworkStatus(NetworkLink.OFFLINE)
    }
}

@Composable
fun rememberNetworkStatus(): State<NetworkStatus> {
    val context = LocalContext.current
    val status = remember { mutableStateOf(NetworkStatus.OFFLINE) }

    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                status.value = caps.toNetworkStatus()
            }

            override fun onLost(network: Network) {
                status.value = NetworkStatus.OFFLINE
            }
        }
        status.value = manager
            ?.let { it.getNetworkCapabilities(it.activeNetwork) }
            .toNetworkStatus()
        manager?.registerDefaultNetworkCallback(callback)

        onDispose { manager?.unregisterNetworkCallback(callback) }
    }

    return status
}

internal fun NetworkCapabilities?.toNetworkStatus(): NetworkStatus {
    if (this == null) return NetworkStatus.OFFLINE
    val isVpn = hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    if (!isVpn && !hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return NetworkStatus.OFFLINE
    val link = when {
        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkLink.ETHERNET
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkLink.WIFI
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkLink.CELLULAR
        else -> NetworkLink.OFFLINE.takeUnless { isVpn }
    }
    return NetworkStatus(link, isVpn)
}

val LocalStatusBarItems = androidx.compose.runtime.compositionLocalOf { StatusBarItems() }

val LocalTransientHomeStatusVisible = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Whether an app-level drawer (the main drawer or the quick settings panel) is open over the
 * screen. A screen's own status pill fades out while it holds; those drawers carry their own.
 */
val LocalStatusPillCovered = androidx.compose.runtime.compositionLocalOf { false }

fun statusBarItemsOf(prefs: com.nendo.argosy.data.preferences.UserPreferences) = StatusBarItems(
    clock = prefs.statusBar.showClock,
    battery = prefs.statusBar.showBattery,
    network = prefs.statusBar.showNetwork,
    compact = prefs.statusBar.compact
)

/**
 * Provides [LocalStatusBarItems] from [preferences] for a surface that renders outside ArgosyApp,
 * so its status bar follows the Interface toggles as they change.
 */
/**
 * Provides [LocalArtworkScraping] from the image cache's [progress] to [content]. Every surface
 * that draws a [SystemStatusBar] outside `ArgosyApp` wraps it in this, or its caching icon never
 * shows.
 */
@Composable
fun ProvideArtworkScraping(
    progress: kotlinx.coroutines.flow.StateFlow<com.nendo.argosy.data.cache.ImageCacheProgress>?,
    content: @Composable () -> Unit
) {
    val scraping = if (progress == null) {
        false
    } else {
        val state = progress.collectAsState()
        val processing by remember(state) { androidx.compose.runtime.derivedStateOf { state.value.isProcessing } }
        processing
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalArtworkScraping provides scraping, content = content)
}

@Composable
fun ProvideStatusBarItems(
    preferences: kotlinx.coroutines.flow.Flow<com.nendo.argosy.data.preferences.UserPreferences>,
    content: @Composable () -> Unit
) {
    val prefs by preferences.collectAsState(initial = null)
    val items = prefs?.let(::statusBarItemsOf) ?: StatusBarItems()
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusBarItems provides items, content = content)
}

@Composable
fun SystemStatusBar(
    modifier: Modifier = Modifier,
    contentColor: Color = Color.Unspecified,
    scrim: Boolean = true,
    allowWrap: Boolean = false,
    showsRunningSlots: Boolean = true,
    reservesCorners: Set<NoticeCorner> = emptySet(),
    showsNowPlayingLabel: Boolean = true
) {
    val isScrapingArtwork = LocalArtworkScraping.current
    val items = LocalStatusBarItems.current
    val shown = if (allowWrap) items else items.fitting(LocalConfiguration.current.screenWidthDp)
    if (!hasStatusBarContent(shown, isScrapingArtwork)) return
    val effectiveColor = if (contentColor == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurface
    } else {
        contentColor
    }
    val currentTime = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val batteryState by rememberBatteryState()

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
            currentTime.longValue = System.currentTimeMillis()
        }
    }

    val statusModifier = modifier
        .reservesOverlayChrome(reservesCorners)
        .then(if (scrim) Modifier.heightIn(min = frostedVisualChromeHeight).frostedSurface() else Modifier)
        .padding(
            horizontal = if (scrim) {
                ComponentDefaults.FrostedSurface.statusPaddingHorizontalDp.dp
            } else ComponentDefaults.OverlayLegibility.scrimPaddingHorizDp.dp,
            vertical = if (scrim) Dimens.spacingSm else ComponentDefaults.OverlayLegibility.scrimPaddingVertDp.dp
        )
    val openNowPlaying = LocalOpenNowPlaying.current
    val stacked = allowWrap && (shown.network || shown.battery)
    val smallFontSize = ComponentDefaults.FrostedSurface.chromeFontSizeSp.sp *
        ComponentDefaults.FrostedSurface.statusBatteryFontSizeRatio
    val content: @Composable (Modifier) -> Unit = { segmentModifier ->
        if (openNowPlaying != null) {
            NowPlayingPillSegment(
                onOpen = openNowPlaying,
                textColor = effectiveColor,
                textStyle = chromeTextStyle(
                    MaterialTheme.typography.titleMedium,
                    TypographyTokens.titleMedium,
                    smallFontSize
                ),
                modifier = segmentModifier,
                showsLabel = showsNowPlayingLabel && !shown.compact,
                glyphSize = if (stacked) Dimens.iconXs else Dimens.iconSm
            )
        }

        if (isScrapingArtwork) {
            ArtworkScrapeIndicator(color = effectiveColor)
        }

        if (shown.clock) {
            Text(
                text = formatClockTime(LocalContext.current, currentTime.longValue),
                style = chromeTextStyle(
                    MaterialTheme.typography.titleMedium,
                    TypographyTokens.titleMedium,
                    if (stacked) smallFontSize else ComponentDefaults.FrostedSurface.statusClockFontSizeSp.sp
                ),
                color = effectiveColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

    }
    val running = LocalRunningGames.current.takeIf { showsRunningSlots } ?: RunningGamesUi()
    val indicators: @Composable (Modifier) -> Unit = { itemModifier ->
        if (shown.network || shown.battery || running.isAnyRunning) {
            Row(
                modifier = itemModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                if (running.isAnyRunning) {
                    RunningSlotStrip(running = running, onOpen = LocalOpenRunningGames.current)
                }
                if (shown.network) {
                    NetworkIndicator(color = effectiveColor)
                }
                if (shown.battery) {
                    BatteryIndicator(
                        level = batteryState.level,
                        isCharging = batteryState.isCharging,
                        color = effectiveColor,
                        showsPercent = !shown.compact
                    )
                }
            }
        }
    }
    if (stacked) {
        Column(
            modifier = statusModifier,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            if (shown.clock || isScrapingArtwork) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    content(Modifier.weight(1f, fill = false))
                }
            }
            indicators(Modifier)
        }
    } else {
        Row(
            modifier = statusModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            content(Modifier.weight(1f, fill = false))
            indicators(Modifier)
        }
    }
}

internal fun hasStatusBarContent(items: StatusBarItems, scrapingArtwork: Boolean): Boolean =
    items.clock || items.battery || items.network || scrapingArtwork

@Composable
private fun RunningSlotStrip(running: RunningGamesUi, onOpen: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val strip = ComponentDefaults.RunningStrip
    val unitShape = RoundedCornerShape(strip.unitRadiusDp.dp)
    val unitGap = strip.unitGapDp.dp
    val loaded = theme.accent.copy(alpha = strip.loadedAlpha)
    val external = theme.textPrimary.copy(alpha = strip.externalAlpha)
    val description = stringResource(R.string.ui_status_bar_running_desc)
    val highlighted = LocalHighlightedRunningGame.current
    val ring = theme.textPrimary.takeIf { highlighted != null }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .clickableNoFocus(onClick = onOpen)
            .semantics { contentDescription = description }
            .padding(horizontal = Dimens.spacingXs, vertical = Dimens.borderMedium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(unitGap)
    ) {
        running.slotUnits.forEach { unit ->
            val picked = unit.gameId != null && unit.gameId == highlighted
            StripUnit(
                width = strip.unitWidthDp.dp * unit.weight + unitGap * (unit.weight - 1),
                color = if (picked) theme.accent else loaded,
                shape = unitShape,
                closingBase = theme.surfaceOverlay.takeIf { unit.isClosing },
                ring = ring.takeIf { picked }
            )
        }
        repeat(running.freeUnits) {
            StripUnit(width = strip.unitWidthDp.dp, color = theme.surfaceOverlay, shape = unitShape)
        }
        running.outsidePoolUnits.forEachIndexed { index, unit ->
            if (index == 0 && (running.slotUnits.isNotEmpty() || running.freeUnits > 0)) {
                Spacer(modifier = Modifier.width(strip.externalGapDp.dp - unitGap))
            }
            val picked = unit.gameId != null && unit.gameId == highlighted
            StripUnit(
                width = strip.unitWidthDp.dp,
                color = if (picked) theme.textPrimary else external,
                shape = unitShape,
                closingBase = theme.surfaceOverlay.takeIf { unit.isClosing },
                ring = ring.takeIf { picked }
            )
        }
    }
}

@Composable
internal fun StripUnit(
    width: Dp,
    color: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    closingBase: Color? = null,
    ring: Color? = null
) {
    Box(
        modifier = modifier
            .width(width)
            .height(ComponentDefaults.RunningStrip.unitHeightDp.dp)
            .then(if (ring != null) Modifier.border(Dimens.borderThin, ring, shape) else Modifier)
            .clip(shape)
            .then(
                if (closingBase == null) {
                    Modifier.background(color)
                } else {
                    Modifier.background(closingBase).drawBehind { drawClosingStripes(color) }
                }
            )
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawClosingStripes(color: Color) {
    val stripe = ComponentDefaults.RunningStrip.closingStripeDp.dp.toPx()
    val period = stripe * 2
    var start = -size.height
    while (start < size.width) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(start, size.height)
            lineTo(start + stripe, size.height)
            lineTo(start + stripe + size.height, 0f)
            lineTo(start + size.height, 0f)
            close()
        }
        drawPath(path, color)
        start += period
    }
}

/**
 * Says that artwork is still being fetched, without saying what. It pulses so it reads as work in
 * progress rather than a warning; the detail lives in Settings > Sync for anyone who wants it.
 */
@Composable
private fun ArtworkScrapeIndicator(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "artworkScrape")
    val alpha = transition.loopingFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.pulseMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "artworkScrapeAlpha",
        stillValue = 1f
    )
    Icon(
        imageVector = Icons.Outlined.Image,
        contentDescription = null,
        tint = color,
        modifier = modifier
            .size(Dimens.iconSm)
            .graphicsLayer { this.alpha = alpha.value }
    )
}

@Composable
private fun NetworkIndicator(color: Color, modifier: Modifier = Modifier) {
    val status by rememberNetworkStatus()
    val linkIcon = when (status.link) {
        NetworkLink.OFFLINE -> Icons.Outlined.WifiOff
        NetworkLink.WIFI -> Icons.Outlined.Wifi
        NetworkLink.ETHERNET -> Icons.Outlined.SettingsEthernet
        NetworkLink.CELLULAR -> Icons.Outlined.SignalCellularAlt
        null -> null
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        listOfNotNull(linkIcon, Icons.Outlined.VpnKey.takeIf { status.isVpn }).forEach { icon ->
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(Dimens.iconSm))
        }
    }
}

@Composable
private fun BatteryIndicator(
    level: Int,
    isCharging: Boolean,
    color: Color,
    showsPercent: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        BatteryIcon(
            level = level,
            isCharging = isCharging,
            color = color,
            modifier = Modifier.size(width = Dimens.iconMd, height = Dimens.batteryIconHeight)
        )
        if (showsPercent) {
            Text(
                text = "$level%",
                style = chromeTextStyle(
                    MaterialTheme.typography.titleMedium,
                    TypographyTokens.titleMedium,
                    ComponentDefaults.FrostedSurface.chromeFontSizeSp.sp *
                        ComponentDefaults.FrostedSurface.statusBatteryFontSizeRatio
                ),
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun BatteryIcon(
    level: Int,
    isCharging: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val fillColor = when {
        isCharging -> ColorTokens.Domain.Battery.charging
        level <= BatteryThresholds.LOW_PERCENT -> ColorTokens.Domain.Battery.low
        else -> color
    }

    Canvas(modifier = modifier) {
        if (com.nendo.argosy.ui.theme.PixelLook.isOn) {
            pixelBattery(level / 100f, outline = color, fill = fillColor)
            return@Canvas
        }
        val bodyWidth = size.width - 4.dp.toPx()
        val bodyHeight = size.height
        val cornerRadius = 2.dp.toPx()
        val strokeWidth = 1.5f.dp.toPx()
        val padding = strokeWidth
        val terminalWidth = ComponentDefaults.BatteryIndicator.terminalWidthDp.dp.toPx()

        drawRoundRect(
            color = color,
            topLeft = Offset(0f, 0f),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = strokeWidth)
        )

        drawRect(
            color = color,
            topLeft = Offset(bodyWidth, bodyHeight * 0.3f),
            size = Size(terminalWidth, bodyHeight * 0.4f)
        )

        val fillWidth = ((bodyWidth - padding * 2) * (level / 100f)).coerceAtLeast(0f)
        if (fillWidth > 0) {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(padding, padding),
                size = Size(fillWidth, bodyHeight - padding * 2),
                cornerRadius = CornerRadius(cornerRadius / 2, cornerRadius / 2)
            )
        }

        if (isCharging) {
            val centerX = bodyWidth / 2
            val centerY = bodyHeight / 2
            val boltSize = bodyHeight * 0.6f

            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(centerX + boltSize * 0.1f, centerY - boltSize * 0.4f)
                lineTo(centerX - boltSize * 0.2f, centerY)
                lineTo(centerX + boltSize * 0.05f, centerY)
                lineTo(centerX - boltSize * 0.1f, centerY + boltSize * 0.4f)
                lineTo(centerX + boltSize * 0.2f, centerY)
                lineTo(centerX - boltSize * 0.05f, centerY)
                close()
            }
            drawPath(path, Color.White)
        }
    }
}
