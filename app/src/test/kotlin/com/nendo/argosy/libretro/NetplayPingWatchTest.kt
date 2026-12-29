package com.nendo.argosy.libretro

import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.libretro.ui.NetplayQualityLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.TestTimeSource

class NetplayPingWatchTest {

    private val time = TestTimeSource()
    private val watch = NetplayPingWatch(time)

    private fun noticesFor(vararg pings: Int?) = pings.toList().mapNotNull {
        time += NetplayPingWatch.PAUSE
        watch.onPing(it)
    }

    @Test
    fun `the average covers the last three seconds and is gone with the connection`() {
        noticesFor(400, 20, 20, 20, 20, 20, 80)
        assertEquals(30, watch.averageMs)
        noticesFor(null)
        assertNull(watch.averageMs)
    }

    @Test
    fun `a change is told once it held for two seconds, and one that passes isn't`() {
        watch.startAt(20)
        assertEquals(emptyList<Any>(), noticesFor(20, 170, 170, 170, 20, 170, 170, 170, 170))
        val told = noticesFor(170, 170, 170, 170)
        assertEquals(listOf(NotificationText.Res(NetplayQualityLabel.Poor.labelRes)), told.map { it.body })
        assertEquals(1, noticesFor(20, 20, 20, 20, 20, 20).size)
    }
}
