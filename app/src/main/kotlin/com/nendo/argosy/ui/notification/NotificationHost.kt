package com.nendo.argosy.core.notification

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.common.overlayAlignment
import com.nendo.argosy.ui.common.overlayPanelOpenHere
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.MomentaryHint
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.notification.NoticeBand
import com.nendo.argosy.ui.notification.NoticeBandArt
import com.nendo.argosy.ui.notification.NoticeBandBar
import com.nendo.argosy.ui.notification.NoticeBandText
import com.nendo.argosy.ui.notification.NoticeHoldFrame
import com.nendo.argosy.ui.notification.NotificationSeverity
import com.nendo.argosy.ui.notification.accentColor
import com.nendo.argosy.ui.notification.bandEdgeInsets
import com.nendo.argosy.ui.notification.fallbackArt
import com.nendo.argosy.ui.notification.holdBar
import com.nendo.argosy.ui.notification.milestones.MilestoneBand
import com.nendo.argosy.ui.notification.milestones.isNarrowForMilestones
import com.nendo.argosy.ui.notification.milestones.runMilestoneHold
import com.nendo.argosy.ui.notification.milestones.timeline
import com.nendo.argosy.ui.notification.runNoticeHold
import com.nendo.argosy.ui.retro.retroBarRoom

@Composable
fun NotificationText.resolve(): String = when (this) {
    is NotificationText.Raw -> value
    is NotificationText.Res -> stringResource(id, *args.toTypedArray())
    is NotificationText.Plural -> pluralStringResource(id, count, *args.toTypedArray())
}

fun NotificationText.resolve(context: android.content.Context): String = when (this) {
    is NotificationText.Raw -> value
    is NotificationText.Res -> context.getString(id, *args.toTypedArray())
    is NotificationText.Plural -> context.resources.getQuantityString(id, count, *args.toTypedArray())
}

/**
 * The in-app notice bands, at [placement]. [criticalOnly] draws only [Notification.isCritical]
 * notices; the others expire unseen. While a panel is open on this display the bands hide, the
 * transient hold pauses and later notices queue behind it. A notice that [accepts] turns away is
 * left for another host. [onOpenMilestones] is null on a screen that takes no input.
 */
@Composable
fun NotificationHost(
    manager: NotificationManager,
    placement: OverlayPlacement,
    mutedKeys: Set<String> = emptySet(),
    criticalOnly: Boolean = false,
    onOpenMilestones: (() -> Unit)? = null,
    accepts: (Notification) -> Boolean = { true }
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    DisposableEffect(manager, started) {
        if (started) manager.onSurfaceStarted()
        onDispose { if (started) manager.onSurfaceStopped() }
    }

    val notifications by manager.notifications.collectAsState()
    val persistentAll by manager.persistentNotifications.collectAsState()
    val noticePreferences by manager.preferences.collectAsState()
    val panelOpen = overlayPanelOpenHere()
    val gated = rememberUpdatedState(panelOpen)
    val visiblePersistent = if (started && noticePreferences.enabled && !panelOpen) {
        persistentAll.filterNot { it.key in mutedKeys || (criticalOnly && !it.isCritical) || !accepts(it) }
    } else {
        emptyList()
    }
    val persistent = visiblePersistent.lastOrNull()
    val current = if (started) {
        notifications.firstOrNull { (it.key == null || it.key !in mutedKeys) && accepts(it) }
    } else {
        null
    }

    var hold by remember { mutableStateOf<Pair<String, NoticeHoldFrame>?>(null) }
    val isNarrow = isNarrowForMilestones()
    LaunchedEffect(current?.id) {
        val notification = current ?: return@LaunchedEffect
        val gate = snapshotFlow { gated.value }
        val onFrame = { frame: NoticeHoldFrame -> hold = notification.id to frame }
        val milestones = notification.milestones
        when {
            milestones == null -> runNoticeHold(notification.duration.ms, gate, onFrame)
            criticalOnly -> MilestoneNoticeReports.ended(milestones.id, named = 0)
            else -> try {
                runMilestoneHold(milestones, milestones.timeline(inGame = false, isNarrow), gate, onFrame)
            } finally {
                manager.dismiss(notification.id)
            }
        }
        manager.dismiss(notification.id)
    }
    val currentFrame = hold?.takeIf { it.first == current?.id }?.second ?: NoticeHoldFrame.Hidden

    val drawnTransient = current?.takeIf { (!criticalOnly || it.isCritical) && currentFrame.visible }
    val shownTransient = rememberLatest(drawnTransient)
    val shownPersistent = rememberLatest(persistent)

    val openMilestones = onOpenMilestones?.takeIf { drawnTransient?.milestones != null }?.let { open ->
        {
            drawnTransient?.let { manager.dismiss(it.id) }
            open()
        }
    }
    MomentaryHint(
        button = InputButton.START,
        label = stringResource(R.string.milestone_notice_hint),
        onHold = openMilestones
    )

    val corner = placement.corner
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(corner.overlayAlignment)
                .padding(retroBarRoom())
                .padding(placement.bandEdgeInsets()),
            horizontalAlignment = if (corner.isStart) Alignment.Start else Alignment.End
        ) {
            shownTransient?.let { notification ->
                val frame = hold?.takeIf { it.first == notification.id }?.second ?: NoticeHoldFrame.Expired
                val milestones = notification.milestones
                if (milestones != null) {
                    MilestoneBand(
                        notice = milestones,
                        frame = if (drawnTransient != null) frame else NoticeHoldFrame.Expired,
                        corner = corner,
                        inGame = false,
                        onClick = openMilestones
                    )
                } else {
                    TransientNotificationBand(
                        notification = notification,
                        visible = drawnTransient != null,
                        frame = frame,
                        corner = corner
                    )
                }
            }
            shownPersistent?.let { notification ->
                PersistentNotificationBand(
                    notification = notification,
                    alsoRunning = visiblePersistent.size - 1,
                    visible = persistent != null,
                    corner = corner
                )
            }
        }
    }
}

@Composable
private fun <T : Any> rememberLatest(value: T?): T? {
    val latest = remember { mutableStateOf(value) }
    SideEffect {
        if (value != null) latest.value = value
    }
    return value ?: latest.value
}

@Composable
private fun rememberPlatformIconUri(platformSlug: String?): String? {
    val context = LocalContext.current
    return remember(platformSlug) {
        platformSlug?.let { slug -> PlatformIconAssets.resolveAssetUri(context, slug) }
    }
}

@Composable
private fun TransientNotificationBand(
    notification: Notification,
    visible: Boolean,
    frame: NoticeHoldFrame,
    corner: NoticeCorner
) {
    val platformIconUri = rememberPlatformIconUri(notification.platformSlug)
    val art = when {
        notification.images.isNotEmpty() -> NoticeBandArt.Images(notification.images)
        platformIconUri != null -> NoticeBandArt.Asset(platformIconUri)
        notification.glyph == NoticeGlyph.PIN -> NoticeBandArt.Glyph(Icons.Filled.PushPin)
        else -> notification.type.severity().fallbackArt()
    }

    NoticeBand(
        visible = visible,
        corner = corner,
        text = NoticeBandText(
            title = notification.title.resolve(),
            subtitle = notification.subtitle?.resolve()
        ),
        art = art,
        accent = notification.accentColor?.let { Color(it) } ?: notification.type.severity().accentColor(),
        bar = frame.holdBar(durationMs = notification.duration.ms, restartKey = notification.id)
    )
}

@Composable
private fun PersistentNotificationBand(
    notification: Notification,
    alsoRunning: Int,
    visible: Boolean,
    corner: NoticeCorner
) {
    val platformIconUri = rememberPlatformIconUri(notification.platformSlug)

    NoticeBand(
        visible = visible,
        corner = corner,
        text = NoticeBandText(
            title = notification.title.resolve(),
            subtitle = notification.subtitle?.resolve()
        ),
        art = platformIconUri?.let { NoticeBandArt.Asset(it) } ?: NotificationSeverity.PROGRESS.fallbackArt(),
        accent = NotificationSeverity.PROGRESS.accentColor(),
        bar = notification.progress?.let { NoticeBandBar.Progress(it.fraction) } ?: NoticeBandBar.Indeterminate,
        badge = if (alsoRunning > 0) stringResource(R.string.notif_band_progress_also_running, alsoRunning) else null
    )
}

internal fun NotificationType.severity(): NotificationSeverity = when (this) {
    NotificationType.SUCCESS -> NotificationSeverity.SUCCESS
    NotificationType.INFO -> NotificationSeverity.INFO
    NotificationType.WARNING -> NotificationSeverity.WARNING
    NotificationType.ERROR -> NotificationSeverity.ERROR
}
