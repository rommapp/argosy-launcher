package com.nendo.argosy.libretro

import android.util.Log
import java.io.File

internal object SetAsideFiles {
    private const val TAG = "SetAsideFiles"
    private const val SUFFIX = ".argosy-aside"

    fun move(file: File): File? {
        val aside = unusedNameFor(file)
        val moved = file.renameTo(aside)
        Log.d(TAG, "Set aside | path=${file.absolutePath} to=${aside.name} moved=$moved")
        return aside.takeIf { moved }
    }

    fun moveAll(files: Collection<File>): Boolean {
        val moved = mutableListOf<Pair<File, File>>()
        for (file in files.filter { it.isFile }.distinctBy { it.absolutePath }) {
            val aside = move(file)
            if (aside == null) {
                Log.w(TAG, "Could not set ${file.absolutePath} aside, leaving all ${files.size} files in place")
                moved.forEach { (original, copy) -> putBack(copy, original) }
                return false
            }
            moved += file to aside
        }
        return true
    }

    fun keepCopy(file: File): Boolean {
        val content = runCatching { file.readBytes() }.getOrNull() ?: return false
        val copies = file.parentFile?.listFiles().orEmpty().filter { it.name.startsWith("${file.name}.") && it.name.endsWith(SUFFIX) }
        if (copies.any { it.length() == content.size.toLong() && it.readBytes().contentEquals(content) }) return true
        val aside = unusedNameFor(file)
        return runCatching { aside.writeBytes(content) }
            .onFailure {
                Log.e(TAG, "Could not copy ${file.absolutePath} aside", it)
                aside.delete()
            }.isSuccess
    }

    fun namedAfter(baseName: String, folder: File): List<File> = folder.walkTopDown()
        .filter { it.isFile && (it.name.startsWith("$baseName.") || it.name.startsWith("${baseName}_")) }
        .filterNot { it.name.endsWith(SUFFIX) }
        .toList()

    private fun putBack(copy: File, original: File) {
        if (!copy.renameTo(original)) Log.e(TAG, "Could not put ${copy.absolutePath} back, the copy is kept")
    }

    private fun unusedNameFor(file: File): File =
        generateSequence(System.currentTimeMillis()) { it + 1 }
            .map { File(file.parentFile, "${file.name}.$it$SUFFIX") }
            .first { !it.exists() }
}
