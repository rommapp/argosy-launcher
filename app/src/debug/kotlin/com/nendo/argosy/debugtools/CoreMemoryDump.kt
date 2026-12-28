package com.nendo.argosy.debugtools

import java.io.File
import java.io.RandomAccessFile

/**
 * Writes the writable memory of every loaded copy of the library named [library] to [folder], one
 * file per mapped range, with what the ranges were in `<name>.maps`.
 */
internal class CoreMemoryDump(private val library: String, private val folder: File) {

    private class Range(val start: Long, val end: Long, val isWritable: Boolean, val path: String)

    fun write(name: String) {
        folder.mkdirs()
        val ranges = File("/proc/self/maps").readLines().map { line ->
            val parts = line.split(Regex("\\s+"), limit = 6)
            val (start, end) = parts[0].split('-').map { it.toLong(16) }
            Range(start, end, parts[1].startsWith("rw"), parts.getOrElse(5) { "" })
        }
        var lastEnd = 0L
        val wanted = ranges.filter { range ->
            val belongs = range.path.endsWith(library) || range.start == lastEnd && (range.path.isEmpty() || ".bss" in range.path)
            if (belongs) lastEnd = range.end
            belongs
        }
        File(folder, "$name.maps").writeText(wanted.joinToString("\n") { "%x-%x %b %s".format(it.start, it.end, it.isWritable, it.path) })
        RandomAccessFile("/proc/self/mem", "r").use { memory ->
            wanted.filter(Range::isWritable).forEachIndexed { index, range ->
                val bytes = ByteArray((range.end - range.start).toInt())
                memory.seek(range.start)
                memory.readFully(bytes)
                File(folder, "$name-$index.mem").writeBytes(bytes)
            }
        }
    }
}
