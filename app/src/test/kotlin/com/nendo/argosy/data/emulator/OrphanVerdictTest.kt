package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.ProcessUptime
import org.junit.Assert.assertEquals
import org.junit.Test

class OrphanVerdictTest {
    private val inside = ProcessUptime.VERDICT_GRACE_MS - 1
    private val after = ProcessUptime.VERDICT_GRACE_MS

    @Test
    fun `an emulator seen on screen resumes inside and after the grace`() {
        assertEquals(OrphanVerdict.RESUME, orphanVerdict(onScreen = true, msSinceProcessStart = 0L))
        assertEquals(OrphanVerdict.RESUME, orphanVerdict(onScreen = true, msSinceProcessStart = after))
    }

    @Test
    fun `no usage answer resumes inside and after the grace`() {
        assertEquals(OrphanVerdict.RESUME, orphanVerdict(onScreen = null, msSinceProcessStart = 0L))
        assertEquals(OrphanVerdict.RESUME, orphanVerdict(onScreen = null, msSinceProcessStart = after))
    }

    @Test
    fun `an emulator reported gone inside the grace is checked again`() {
        assertEquals(OrphanVerdict.RECHECK, orphanVerdict(onScreen = false, msSinceProcessStart = 0L))
        assertEquals(OrphanVerdict.RECHECK, orphanVerdict(onScreen = false, msSinceProcessStart = inside))
    }

    @Test
    fun `an emulator reported gone once the grace has passed ends the session`() {
        assertEquals(OrphanVerdict.END, orphanVerdict(onScreen = false, msSinceProcessStart = after))
        assertEquals(OrphanVerdict.END, orphanVerdict(onScreen = false, msSinceProcessStart = after * 10))
    }
}
