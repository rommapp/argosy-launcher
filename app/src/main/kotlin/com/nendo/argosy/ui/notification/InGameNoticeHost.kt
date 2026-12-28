package com.nendo.argosy.ui.notification

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.core.notification.MilestoneNoticeReports
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.ResolvedNotice
import com.nendo.argosy.core.notification.resolve
import com.nendo.argosy.core.notification.severity
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.common.overlayPanelOpenHere
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.notification.milestones.MilestoneBand
import com.nendo.argosy.ui.notification.milestones.isNarrowForMilestones
import com.nendo.argosy.ui.notification.milestones.runMilestoneHold
import com.nendo.argosy.ui.notification.milestones.timeline
import com.nendo.argosy.ui.theme.ArgosyDarkTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.delay

/**
 * [key] replaces a queued or visible notice with the same key. [durationMs] counts from the
 * latest show and only while no panel covers the notice; null keeps it until a same-key notice
 * replaces it. [bodyGlyph] draws in place of [NOTICE_GLYPH_MARKER] in the body. [milestones] takes
 * the place of everything else.
 */
data class InGameNotice(
    val severity: NotificationSeverity,
    val title: NotificationText,
    val body: NotificationText? = null,
    val durationMs: Long? = severity.defaultInGameDuration().ms,
    val key: String? = null,
    val icon: NoticeBandArt? = null,
    val accent: Color? = null,
    val badge: NotificationText? = null,
    val bodyGlyph: InputButton? = null,
    val milestones: MilestoneNotice? = null
)

fun ResolvedNotice.asInGameNotice(): InGameNotice = InGameNotice(
    severity = type.severity(),
    title = NotificationText.Raw(title),
    body = body?.let { NotificationText.Raw(it) },
    durationMs = duration.ms,
    key = key,
    icon = images.takeIf { it.isNotEmpty() }?.let { NoticeBandArt.Images(it, imageTotal) },
    accent = accentColor?.let { Color(it) },
    milestones = milestones
)

fun NotificationSeverity.defaultInGameDuration(): NotificationDuration = when (this) {
    NotificationSeverity.INFO, NotificationSeverity.SUCCESS -> NotificationDuration.SHORT
    NotificationSeverity.WARNING, NotificationSeverity.PROGRESS -> NotificationDuration.MEDIUM
    NotificationSeverity.ERROR -> NotificationDuration.LONG
}

data class InGameNoticeEntry(val id: Long, val revision: Int, val notice: InGameNotice)

/**
 * FIFO queue of in-game notices, shown one at a time by [InGameNoticeOverlay]. The callback
 * passed to [show] runs once that notice has left the screen; a keyed replacement takes over the
 * callback of the notice it replaces.
 */
class InGameNoticeHost {
    private val lock = Any()
    private var nextId = 0L
    private var pending: List<InGameNoticeEntry> = emptyList()
    private val callbacks = HashMap<Long, () -> Unit>()

    var current by mutableStateOf<InGameNoticeEntry?>(null)
        private set

    fun show(notice: InGameNotice, onDismissed: () -> Unit = {}) {
        synchronized(lock) {
            val key = notice.key
            val visible = current
            if (key != null && visible != null && visible.notice.key == key) {
                callbacks[visible.id] = onDismissed
                current = visible.copy(revision = visible.revision + 1, notice = notice)
                return
            }
            val queuedIndex = if (key == null) -1 else pending.indexOfFirst { it.notice.key == key }
            if (queuedIndex >= 0) {
                val queued = pending[queuedIndex]
                callbacks[queued.id] = onDismissed
                pending = pending.toMutableList().also { it[queuedIndex] = queued.copy(notice = notice) }
                return
            }
            val entry = InGameNoticeEntry(id = nextId++, revision = 0, notice = notice)
            callbacks[entry.id] = onDismissed
            if (visible == null) current = entry else pending = pending + entry
        }
    }

    fun finish(id: Long) {
        val callback = synchronized(lock) {
            if (current?.id != id) return
            current = pending.firstOrNull()
            pending = pending.drop(1)
            callbacks.remove(id)
        }
        callback?.invoke()
    }
}

private const val AFTER_ACHIEVEMENT_MS = 800L

/**
 * Draws the notices of [host] over the game. While [achievementShowing], a milestone notice comes
 * in after the achievement's card and stays clear of it. A milestone notice ends when the game
 * leaves the screen.
 */
@Composable
fun InGameNoticeOverlay(
    host: InGameNoticeHost,
    corner: NoticeCorner,
    modifier: Modifier = Modifier,
    isSecondaryDisplay: Boolean = false,
    achievementShowing: Boolean = false
) {
    val entry = host.current ?: return
    val gated = rememberUpdatedState(overlayPanelOpenHere())
    var frame by remember { mutableStateOf(NoticeHoldFrame.Hidden) }
    val milestones = entry.notice.milestones

    ArgosyDarkTheme(isSecondaryDisplay = isSecondaryDisplay) {
        val isNarrow = isNarrowForMilestones()
        val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val leftWithMilestones = milestones != null && !lifecycleState.isAtLeast(Lifecycle.State.STARTED)
        LaunchedEffect(entry.id, entry.revision, leftWithMilestones) {
            if (milestones != null && leftWithMilestones) {
                MilestoneNoticeReports.ended(milestones.id, named = 0)
                host.finish(entry.id)
                return@LaunchedEffect
            }
            val gate = snapshotFlow { gated.value }
            if (milestones != null) {
                if (achievementShowing) delay(AFTER_ACHIEVEMENT_MS)
                runMilestoneHold(milestones, milestones.timeline(inGame = true, isNarrow), gate, onFrame = { frame = it })
            } else {
                runNoticeHold(entry.notice.durationMs, gate, onFrame = { frame = it })
            }
            frame = NoticeHoldFrame.Expired
            delay(NOTICE_BAND_EXIT_MS)
            host.finish(entry.id)
        }
        if (milestones != null) {
            val clearsAchievement = remember(entry.id) { achievementShowing && corner.isTop }
            MilestoneBand(
                notice = milestones,
                frame = frame,
                corner = corner,
                inGame = true,
                modifier = modifier.padding(
                    top = if (clearsAchievement) ComponentDefaults.Milestone.belowAchievementDp.dp else 0.dp
                )
            )
            return@ArgosyDarkTheme
        }
        val notice = entry.notice
        key(entry.id) {
            NoticeBand(
                visible = frame.visible,
                corner = corner,
                text = NoticeBandText(
                    title = notice.title.resolve(),
                    subtitle = notice.body?.resolve(),
                    subtitleGlyph = notice.bodyGlyph
                ),
                art = notice.icon ?: notice.severity.fallbackArt(),
                accent = notice.accent ?: notice.severity.accentColor(),
                bar = notice.durationMs?.let { frame.holdBar(it, entry.revision) } ?: NoticeBandBar.None,
                badge = notice.badge?.resolve(),
                modifier = modifier
            )
        }
    }
}
