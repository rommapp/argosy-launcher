package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.config.ConfigRead
import com.nendo.argosy.data.emulator.config.ConfigRootRunner
import com.nendo.argosy.data.emulator.config.ConfigRootScripts
import com.nendo.argosy.data.storage.AndroidDataMirror
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import kotlinx.coroutines.delay
import java.io.File

internal enum class DirResult { READY, PARENT_MISSING, FAILED }

internal interface BindingFiles {
    suspend fun stop(packageName: String): Boolean
    fun read(path: String): ConfigRead
    fun list(dir: String, suffixes: Set<String>): List<String>?
    fun ensureDir(dir: String): DirResult
    fun replace(path: String, bytes: ByteArray): Boolean
    fun create(path: String, bytes: ByteArray, mode: String): Boolean
    fun delete(path: String): Boolean
}

internal class RootBindingFiles(
    private val root: ConfigRootRunner,
    private val workDir: File,
    private val pause: suspend (Long) -> Unit = { delay(it) }
) : BindingFiles {

    override suspend fun stop(packageName: String): Boolean {
        repeat(STOP_CHECKS) { attempt ->
            if (attempt > 0) pause(STOP_RETRY_MS)
            val result = root.run(ConfigRootScripts.stop(packageName)) ?: return false
            if (result.output.all { it.isBlank() }) return true
        }
        return false
    }

    override fun read(path: String): ConfigRead = ConfigRootScripts.read(root, lower(path), workDir)

    override fun list(dir: String, suffixes: Set<String>): List<String>? {
        val lowered = AndroidDataMirror.lowerOf(dir)
        val result = root.run(BindingRootScripts.list(lowered ?: dir, suffixes)) ?: return null
        if (result.exitCode == ConfigRootScripts.EXIT_MISSING) return emptyList()
        if (!result.succeeded) return null
        val found = result.output.map { it.trim() }.filter { it.isNotEmpty() }
        return if (lowered == null) found else found.map { AndroidDataMirror.upperOf(it) }
    }

    override fun ensureDir(dir: String): DirResult {
        val result = root.run(BindingRootScripts.ensureDir(lower(dir)))
        return when {
            result?.succeeded == true -> DirResult.READY
            result?.exitCode == ConfigRootScripts.EXIT_MISSING -> DirResult.PARENT_MISSING
            else -> DirResult.FAILED
        }
    }

    override fun replace(path: String, bytes: ByteArray): Boolean =
        staged(bytes) { staging -> root.run(ConfigRootScripts.replace(lower(path), staging))?.succeeded == true }

    override fun create(path: String, bytes: ByteArray, mode: String): Boolean =
        staged(bytes) { staging -> root.run(BindingRootScripts.create(lower(path), staging, mode))?.succeeded == true }

    override fun delete(path: String): Boolean = root.run(BindingRootScripts.delete(lower(path)))?.succeeded == true

    private fun staged(bytes: ByteArray, write: (String) -> Boolean): Boolean {
        workDir.mkdirs()
        workDir.setExecutable(true, false)
        val staging = File(workDir, "$WRITE_PREFIX${System.nanoTime()}")
        return try {
            staging.writeBytes(bytes)
            staging.setReadable(true, false)
            write(staging.absolutePath)
        } catch (e: Exception) {
            Logger.warn(TAG, "staging write failed: ${e.message}")
            false
        } finally {
            staging.delete()
        }
    }

    private fun lower(path: String): String = AndroidDataMirror.lowerOf(path) ?: path

    private companion object {
        const val TAG = "BindingFiles"
        const val STOP_CHECKS = 5
        const val STOP_RETRY_MS = 300L
        const val WRITE_PREFIX = "bind-"
    }
}

internal object BindingRootScripts {
    private const val TEMP_SUFFIX = ".argosy-tmp"

    fun list(dir: String, suffixes: Set<String>): String {
        val d = RootShell.quote(dir)
        val names = suffixes.joinToString(" -o ") { "-name ${RootShell.quote("*$it")}" }
        return "[ -d $d ] || exit ${ConfigRootScripts.EXIT_MISSING}\n" +
            "find $d -type f \\( $names \\) || exit 4\n"
    }

    fun ensureDir(dir: String): String {
        val d = RootShell.quote(dir)
        val p = RootShell.quote(dir.substringBeforeLast('/'))
        return "[ -d $d ] && exit 0\n" +
            "[ -d $p ] || exit ${ConfigRootScripts.EXIT_MISSING}\n" +
            "own=\$(stat -c %u:%g $p) && mode=\$(stat -c %a $p) && ctx=\$(stat -c %C $p) || exit 4\n" +
            "mkdir $d || exit 5\n" +
            "chown \"\$own\" $d && chmod \"\$mode\" $d && chcon \"\$ctx\" $d || { rmdir $d; exit 6; }\n"
    }

    fun create(target: String, staging: String, mode: String): String {
        val t = RootShell.quote(target)
        val s = RootShell.quote(staging)
        val p = RootShell.quote(target.substringBeforeLast('/'))
        val n = RootShell.quote(target + TEMP_SUFFIX)
        val m = RootShell.quote(mode)
        return "[ -d $p ] || exit ${ConfigRootScripts.EXIT_MISSING}\n" +
            "[ -e $t ] && exit 9\n" +
            "own=\$(stat -c %u:%g $p) && ctx=\$(stat -c %C $p) || exit 4\n" +
            "cat $s > $n || { rm -f $n; exit 5; }\n" +
            "chown \"\$own\" $n && chmod $m $n && chcon \"\$ctx\" $n || { rm -f $n; exit 6; }\n" +
            "mv -f $n $t || { rm -f $n; exit 8; }\n"
    }

    fun delete(target: String): String = "rm -f ${RootShell.quote(target)}\n"
}
