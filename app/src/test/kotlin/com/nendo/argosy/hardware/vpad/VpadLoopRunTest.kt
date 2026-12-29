package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Runs the loop script with a stand-in for the daemon that exits as [Run] says, on a clock the
 * stand-in moves.
 */
class VpadLoopRunTest {

    @get:Rule
    val temp = TemporaryFolder()

    private data class Run(val seconds: Int, val exit: Int)

    private val dir by lazy { temp.newFolder("vpad") }
    private val starts: Int get() = File(dir, "starts").takeIf { it.exists() }?.readLines()?.size ?: 0
    private val state: String get() = File(dir, VpadFiles.LOOP_STATE).readText().trim()

    private fun run(vararg runs: Run) {
        val uptime = File(temp.root, "uptime").apply { writeText("1000.00 0\n") }
        File(dir, "plan").writeText(runs.joinToString("") { "${it.seconds} ${it.exit}\n" })
        val daemon = File(dir, "daemon").apply {
            writeText(
                """
                #!/bin/bash
                echo x >> "$dir/starts"
                read -r seconds code <<< "$(sed -n "$(wc -l < "$dir/starts" | tr -d ' ')p" "$dir/plan")"
                echo "$((${'$'}(cut -d. -f1 "$uptime") + seconds)).00 0" > "$uptime.new" && mv "$uptime.new" "$uptime"
                exit "${'$'}{code:-0}"
                """.trimIndent() + "\n"
            )
            setExecutable(true)
        }
        val apk = File(dir, "base.apk").apply { writeText("") }
        File(dir, VpadFiles.LAUNCH_ENV).writeText("${VpadRestart.apkLine(apk.path)}\nLIB='${apk.path}'\nAPP_PROCESS='${daemon.path}'\n")
        val script = VpadLoopScript.render(dir.path, "test.package", 1, dir.path, File(dir, "muted").path)
            .replace(VpadLoopScript.noWakeConfig(), ":")
            .replace(VpadFiles.OWNER_DIR, File(temp.root, "owner").path)
            .replace(VpadLoopScript.UPTIME, uptime.path)
            .replace("-t \$wait_s", "-t 1")
        val file = File(dir, VpadFiles.LOOP_SCRIPT).apply { writeText(script) }
        val loop = ProcessBuilder("bash", file.path).redirectErrorStream(true).redirectOutput(File(dir, "output")).start()
        val hasEnded = loop.waitFor(40, TimeUnit.SECONDS)
        loop.destroyForcibly()
        assertTrue("the loop still ran after $starts starts: ${File(dir, "output").readText().takeLast(500)}", hasEnded)
    }

    private fun restart(after: Int) = Run(after, VpadFiles.EXIT_UPDATED)

    @Test
    fun `turning the pads on and off quickly never stops the helper`() {
        run(*Array(6) { Run(seconds = 1, VpadFiles.EXIT_RESTART) }, Run(seconds = 1, VpadFiles.EXIT_STOPPED))
        assertEquals(7, starts)
        assertEquals(VpadState.STOPPED, state)
    }

    @Test
    fun `exits from before a reboot don't count`() {
        File(dir, VpadFiles.BREAKER).writeText("5000 5010\n")
        run(Run(seconds = 1, VpadFiles.EXIT_FAILED), Run(seconds = 1, VpadFiles.EXIT_FAILED), Run(seconds = 1, VpadFiles.EXIT_STOPPED))
        assertEquals(3, starts)
        assertEquals(VpadState.STOPPED, state)
    }

    @Test
    fun `a daemon that keeps asking for a restart right away is stopped`() {
        run(*Array(20) { restart(after = 1) })
        assertEquals(3, starts)
        assertEquals(VpadState.FAILED, state)
    }

    @Test
    fun `a single restart, right after a start or later, carries on`() {
        run(restart(after = 1), restart(after = 600), Run(seconds = 600, VpadFiles.EXIT_STOPPED))
        assertEquals(3, starts)
        assertEquals(VpadState.STOPPED, state)
    }

    @Test
    fun `any number of restarts by a daemon that had been running carry on`() {
        run(*Array(5) { restart(after = VpadLoopScript.QUICK_RESTART_SECONDS) }, Run(seconds = 1, VpadFiles.EXIT_STOPPED))
        assertEquals(6, starts)
        assertEquals(VpadState.STOPPED, state)
    }

    @Test
    fun `quick restarts and failures count together`() {
        run(restart(after = 1), Run(seconds = 1, VpadFiles.EXIT_FAILED), restart(after = 1), Run(seconds = 1, VpadFiles.EXIT_STOPPED))
        assertEquals(3, starts)
        assertEquals(VpadState.FAILED, state)
    }
}
