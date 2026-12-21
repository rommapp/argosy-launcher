package com.nendo.argosy.data.emulator.background

import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ProcessExitDumpTest {

    private val dump = """
        ACTIVITY MANAGER PROCESS EXIT INFO (dumpsys activity exit-info)
          package: org.vita3k.emulator
            Historical Process Exit for uid=10234
                ApplicationExitInfo #0:
                  timestamp=2026-12-22 07:10:00.500 pid=4100 realUid=10234 packageUid=10234 definingUid=10234 user=0
                  process=org.vita3k.emulator reason=10 (USER REQUESTED) subreason=21 (FORCE STOP) status=0
                  importance=100 pss=0.00 rss=0.00 description=stop org.vita3k.emulator due to from pid 28697 state=empty trace=null
                ApplicationExitInfo #1:
                  timestamp=2026-12-20 10:06:17.367 pid=3900 realUid=10234 packageUid=10234 definingUid=10234 user=0
                  process=org.vita3k.emulator:service reason=1 (EXIT_SELF) subreason=0 (UNKNOWN) status=0
                  importance=100 pss=65MB rss=196MB description=null state=empty trace=null
    """.trimIndent().lines()

    @Test
    fun `each exit is read with its time, process, reason and description`() {
        val records = ProcessExitDump.parse(dump, ZoneOffset.UTC)
        assertEquals(2, records.size)
        assertEquals(
            ProcessExitRecord(
                timestampMillis = LocalDateTime.of(2026, 12, 22, 7, 10, 0, 500_000_000).toInstant(ZoneOffset.UTC).toEpochMilli(),
                process = "org.vita3k.emulator",
                reason = ApplicationExitInfo.REASON_USER_REQUESTED,
                description = "stop org.vita3k.emulator due to from pid 28697"
            ),
            records[0]
        )
        assertEquals("org.vita3k.emulator:service", records[1].process)
        assertNull(records[1].description)
    }

    @Test
    fun `the killer pid comes from a force-stop description`() {
        assertEquals(28697, ProcessExitDump.killerPid("stop org.vita3k.emulator due to from pid 28697"))
        assertNull(ProcessExitDump.killerPid("stop org.vita3k.emulator due to installPackageLI"))
        assertNull(ProcessExitDump.killerPid(null))
    }

    @Test
    fun `a force-stop counts only when a vendor cleaner asked for it`() {
        val stop = ApplicationExitInfo.REASON_USER_REQUESTED
        assertEquals(GameExitCause.VENDOR_CLEANER, ProcessExitDump.cause(stop, "com.odin.gameassistant"))
        assertEquals(GameExitCause.VENDOR_CLEANER, ProcessExitDump.cause(stop, "com.rp.gameassistant"))
        assertEquals(GameExitCause.VENDOR_CLEANER, ProcessExitDump.cause(stop, "com.odin.settings"))
        assertNull(ProcessExitDump.cause(stop, "com.nendo.argosy"))
        assertNull(ProcessExitDump.cause(stop, "com.android.settings"))
        assertNull(ProcessExitDump.cause(stop, null))
    }

    @Test
    fun `memory and freezer kills are the system, crashes are crashes, a clean exit is nothing`() {
        assertEquals(GameExitCause.SYSTEM, ProcessExitDump.cause(ApplicationExitInfo.REASON_LOW_MEMORY, null))
        assertEquals(GameExitCause.SYSTEM, ProcessExitDump.cause(ApplicationExitInfo.REASON_FREEZER, null))
        assertEquals(GameExitCause.CRASH, ProcessExitDump.cause(ApplicationExitInfo.REASON_CRASH_NATIVE, null))
        assertNull(ProcessExitDump.cause(ApplicationExitInfo.REASON_EXIT_SELF, null))
        assertNull(ProcessExitDump.cause(ApplicationExitInfo.REASON_PACKAGE_UPDATED, null))
    }
}
