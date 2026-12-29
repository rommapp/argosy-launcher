package com.nendo.argosy.libretro

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.libretro.ui.NetplayQualityInfo
import com.nendo.argosy.libretro.ui.NetplayQualityLabel
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.NotificationSeverity
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Follows a partner's ping, one [onPing] every [PAUSE]: its average for the corner display, and
 * when to tell the player that the connection became better or worse.
 */
class NetplayPingWatch(private val time: TimeSource = TimeSource.Monotonic) {
    private val recent = ArrayDeque<Int>()
    private var told: NetplayQualityLabel? = null
    private var next: NetplayQualityLabel? = null
    private var nextSince: TimeMark? = null

    val averageMs: Int? get() = recent.takeIf { it.isNotEmpty() }?.average()?.toInt()

    /**
     * Begins with what the player was told on connecting, null for nothing.
     */
    fun startAt(pingMs: Int?) {
        told = pingMs?.let(NetplayQualityInfo::labelForRttMs)
    }

    /**
     * Takes the latest ping, null when there is none, and returns the notice that is due now.
     */
    fun onPing(pingMs: Int?): InGameNotice? {
        if (pingMs == null) {
            recent.clear()
            next = null
            return null
        }
        recent += pingMs
        if (recent.size > AVERAGED) recent.removeFirst()
        val label = NetplayQualityInfo.labelForRttMs(pingMs)
        if (label == told) {
            next = null
            return null
        }
        if (label != next) {
            next = label
            nextSince = time.markNow()
            return null
        }
        if (nextSince?.let { it.elapsedNow() >= STEADY_FOR } != true) return null
        told = label
        return qualityNotice(pingMs, label)
    }

    private fun qualityNotice(pingMs: Int, label: NetplayQualityLabel) = InGameNotice(
        severity = when (label) {
            NetplayQualityLabel.Excellent, NetplayQualityLabel.Good -> NotificationSeverity.SUCCESS
            NetplayQualityLabel.Fair, NetplayQualityLabel.Poor -> NotificationSeverity.WARNING
            NetplayQualityLabel.Bad -> NotificationSeverity.ERROR
        },
        title = NotificationText.Res(R.string.ingame_netplay_notice_quality_title, listOf(pingMs)),
        body = NotificationText.Res(label.labelRes),
        key = QUALITY_NOTICE_KEY
    )

    companion object {
        val PAUSE = 500.milliseconds
        private val STEADY_FOR = 2.seconds
        private const val AVERAGED = 6
        private const val QUALITY_NOTICE_KEY = "netplay-quality"
    }
}

internal fun netplayJoinedNotice(pingMs: Int?, name: NotificationText) = InGameNotice(
    severity = NotificationSeverity.SUCCESS,
    title = pingMs?.let { NotificationText.Res(R.string.ingame_netplay_notice_joined_ping_title, listOf(it)) }
        ?: NotificationText.Res(R.string.ingame_netplay_notice_joined_title),
    body = name
)
