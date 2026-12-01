package com.nendo.argosy.data.preferences

import com.nendo.argosy.core.notification.NoticePreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeCornerTest {

    @Test
    fun `every corner reads back from its stored token`() {
        NoticeCorner.entries.forEach { assertEquals(it, NoticeCorner.fromToken(it.token)) }
    }

    @Test
    fun `a missing or unknown token reads as bottom end`() {
        assertEquals(NoticeCorner.BOTTOM_END, NoticeCorner.fromToken(null))
        assertEquals(NoticeCorner.BOTTOM_END, NoticeCorner.fromToken("middle"))
    }

    @Test
    fun `stored tokens stay the literal values a backup carries`() {
        assertEquals(
            listOf("top_start", "top_end", "bottom_start", "bottom_end"),
            NoticeCorner.entries.map { it.token }
        )
    }

    @Test
    fun `notice preferences carry the chosen corner`() {
        val prefs = AppPreferences(noticeCorner = NoticeCorner.BOTTOM_START)

        assertEquals(NoticeCorner.BOTTOM_START, NoticePreferences.from(prefs).corner)
    }
}
