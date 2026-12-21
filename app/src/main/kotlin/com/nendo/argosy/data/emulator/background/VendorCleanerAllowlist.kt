package com.nendo.argosy.data.emulator.background

import android.app.Application
import android.content.pm.PackageManager
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

internal data class CleanerList(
    val key: String,
    val vendorPackages: Set<String>,
    val presenceKey: String? = null
)

internal data class CleanerListEdit(val next: List<String>, val ledger: Set<String>) {
    fun changes(current: List<String>): Boolean = next != current
}

internal object CleanerLists {

    val ALL = listOf(
        CleanerList(
            key = "app_whiteList",
            vendorPackages = setOf("com.odin.gameassistant", "com.rp.gameassistant")
        ),
        CleanerList(
            key = "auto_clean_ignored_packages",
            vendorPackages = setOf("com.odin.settings", "com.rp.settings"),
            presenceKey = "auto_clean_processes"
        )
    )

    val vendorPackages: Set<String> = ALL.flatMapTo(mutableSetOf()) { it.vendorPackages }

    fun parse(raw: String?): List<String> =
        raw?.trim()?.takeUnless { it.isEmpty() || it == UNSET }
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()
            .orEmpty()

    fun plan(current: List<String>, self: String, keep: Set<String>, ledger: Set<String>): CleanerListEdit {
        val dropped = ledger - keep
        val base = current.filterNot { it in dropped }
        val added = (listOf(self) + keep.sorted()).filterNot { it in base }.distinct()
        val nextLedger = (ledger.intersect(keep) + added) - self
        return CleanerListEdit(next = base + added, ledger = nextLedger)
    }

    fun unlisted(packageName: String, body: String): String {
        val entry = RootShell.quote(packageName)
        val keys = ALL.map { it.key }
        val strip = keys.mapIndexed { index, key ->
            "s$index=\$(settings get system $key)\n" +
                "case \",\$s$index,\" in *,$entry,*) settings put system $key " +
                "\"\$(echo \"\$s$index\" | tr ',' '\\n' | grep -vxF $entry | tr '\\n' ',' | sed 's/,\$//')\";; esac\n"
        }
        val restore = keys.mapIndexed { index, key ->
            "case \",\$s$index,\" in *,$entry,*) settings put system $key \"\$s$index\";; esac\n"
        }
        return strip.joinToString("") + body + "\n" + restore.joinToString("")
    }

    const val UNSET = "null"
}

/**
 * Keeps Argosy and the emulators holding its games on the lists vendor app cleaners skip, so the
 * AYN and Retroid Game Assistant and the Thor's standby clean-up do not force-stop them. Entries
 * Argosy adds are recorded and removed once their game is gone; entries it found are never touched.
 */
@Singleton
class VendorCleanerAllowlist @Inject constructor(private val application: Application) {

    private val mutex = Mutex()
    private val ledgerFile: File get() = File(application.filesDir, LEDGER_FILE)

    suspend fun protect(packages: Set<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!RootShell.isAvailable) return@withLock
            val lists = CleanerLists.ALL.filter { list -> list.vendorPackages.any(::isInstalled) }
            if (lists.isEmpty()) return@withLock
            val values = read(lists) ?: return@withLock
            val self = application.packageName
            val keep = packages - self
            val ledger = readLedger()
            val nextLedger = ledger.toMutableMap()
            for (list in lists) {
                if (list.presenceKey != null && values[list.presenceKey] == null) continue
                val current = CleanerLists.parse(values[list.key])
                val edit = CleanerLists.plan(current, self, keep, ledger[list.key].orEmpty())
                if (!edit.changes(current) || write(list.key, edit.next)) nextLedger[list.key] = edit.ledger
            }
            if (nextLedger != ledger) writeLedger(nextLedger)
        }
    }

    private fun isInstalled(packageName: String): Boolean = try {
        application.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun read(lists: List<CleanerList>): Map<String, String?>? {
        val keys = lists.flatMap { listOfNotNull(it.key, it.presenceKey) }.distinct()
        val script = keys.joinToString("\n") { "echo \"$it=\$(settings get system $it)\"" }
        val result = RootShell.run(application, script)?.takeIf { it.succeeded } ?: run {
            Logger.warn(TAG, "could not read the vendor cleaner lists")
            return null
        }
        return result.output.mapNotNull { line ->
            val key = line.substringBefore('=', "").takeIf { it in keys } ?: return@mapNotNull null
            key to line.substringAfter('=').trim().takeUnless { it == CleanerLists.UNSET }
        }.toMap()
    }

    private fun write(key: String, entries: List<String>): Boolean {
        val joined = RootShell.quote(entries.joinToString(","))
        val result = RootShell.run(application, "settings put system $key $joined\nsettings get system $key")
        val confirmed = result?.succeeded == true &&
            CleanerLists.parse(result.output.lastOrNull()) == entries
        if (!confirmed) Logger.warn(TAG, "$key did not take the new list")
        return confirmed
    }

    private fun readLedger(): Map<String, Set<String>> =
        ledgerFile.takeIf { it.exists() }?.readLines().orEmpty()
            .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 } }
            .groupBy({ it[0] }, { it[1] })
            .mapValues { it.value.toSet() }

    private fun writeLedger(ledger: Map<String, Set<String>>) {
        ledgerFile.writeText(ledger.flatMap { (key, entries) -> entries.map { "$key\t$it" } }.joinToString("\n"))
    }

    private companion object {
        const val TAG = "VendorCleanerAllowlist"
        const val LEDGER_FILE = "vendor_cleaner_ledger"
    }
}
