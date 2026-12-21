package com.nendo.argosy.data.emulator.background

import android.app.Application
import android.app.ApplicationExitInfo
import com.nendo.argosy.util.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

enum class GameExitCause { VENDOR_CLEANER, SYSTEM, CRASH }

internal data class ProcessExitRecord(
    val timestampMillis: Long,
    val process: String,
    val reason: Int,
    val description: String?
)

internal object ProcessExitDump {

    private val HEADER = Regex("""^\s*timestamp=(\S+ \S+) pid=\d+""")
    private val PROCESS = Regex("""^\s*process=(\S+) reason=(\d+)""")
    private val DESCRIPTION = Regex("""description=(.*?) state=""")
    private val KILLER_PID = Regex("""due to from pid (\d+)""")
    private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    fun parse(lines: List<String>, zone: ZoneId): List<ProcessExitRecord> {
        val records = mutableListOf<ProcessExitRecord>()
        var timestamp: Long? = null
        var process: Pair<String, Int>? = null
        for (line in lines) {
            HEADER.find(line)?.let { match ->
                timestamp = runCatching {
                    LocalDateTime.parse(match.groupValues[1], TIMESTAMP).atZone(zone).toInstant().toEpochMilli()
                }.getOrNull()
                process = null
                return@let
            }
            PROCESS.find(line)?.let { match ->
                process = match.groupValues[1] to match.groupValues[2].toInt()
                return@let
            }
            val description = DESCRIPTION.find(line) ?: continue
            val at = timestamp ?: continue
            val (name, reason) = process ?: continue
            records += ProcessExitRecord(
                timestampMillis = at,
                process = name,
                reason = reason,
                description = description.groupValues[1].takeUnless { it == "null" }
            )
            timestamp = null
            process = null
        }
        return records
    }

    fun killerPid(description: String?): Int? =
        description?.let { KILLER_PID.find(it) }?.groupValues?.get(1)?.toIntOrNull()

    fun cause(reason: Int, killerPackage: String?): GameExitCause? = when (reason) {
        ApplicationExitInfo.REASON_USER_REQUESTED ->
            GameExitCause.VENDOR_CLEANER.takeIf { killerPackage in CleanerLists.vendorPackages }
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
        ApplicationExitInfo.REASON_FREEZER,
        ApplicationExitInfo.REASON_OTHER -> GameExitCause.SYSTEM
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_ANR -> GameExitCause.CRASH
        else -> null
    }
}

/**
 * Reads why an emulator's main process last died, through a root shell. Returns null for an
 * ordinary exit, a stop the player or Argosy asked for, a death before [sinceMillis], or a device
 * without root.
 */
@Singleton
class GameExitExplainer @Inject constructor(private val application: Application) {

    suspend fun explain(emulatorPackage: String, sinceMillis: Long): GameExitCause? = withContext(Dispatchers.IO) {
        if (!RootShell.isAvailable) return@withContext null
        val output = RootShell.run(
            application,
            "dumpsys activity exit-info ${RootShell.quote(emulatorPackage)}\necho $PS_MARKER\nps -A -o PID,RSS,ETIME,NAME"
        )?.takeIf { it.succeeded }?.output ?: return@withContext null
        val split = output.indexOf(PS_MARKER).takeIf { it >= 0 } ?: return@withContext null
        val exit = ProcessExitDump.parse(output.subList(0, split), ZoneId.systemDefault())
            .filter { it.process == emulatorPackage && it.timestampMillis >= sinceMillis }
            .maxByOrNull { it.timestampMillis }
            ?: return@withContext null
        val killer = ProcessExitDump.killerPid(exit.description)?.let { pid ->
            RunningTaskParser.parseProcesses(output.subList(split + 1, output.size))
                .entries.firstOrNull { it.value.pid == pid }?.key
        }
        ProcessExitDump.cause(exit.reason, killer)
    }

    private companion object {
        const val PS_MARKER = "--argosy-exit-ps--"
    }
}
