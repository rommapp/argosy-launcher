package com.nendo.argosy.data.emulator

import java.io.File

/**
 * Finds the native builds Peanuts Native (Switch 1) and Banana Native (Switch 2) have made: every
 * `.nup` under the given roots, keyed by the application id [readApplicationId] reads from inside
 * the file. A file name never decides the id.
 */
class PeanutsBuildScanner(private val readApplicationId: (File) -> String?) {

    fun scan(roots: List<File>): Map<String, List<File>> = roots
        .asSequence()
        .filter { it.isDirectory }
        .flatMap { root ->
            root.walkTopDown()
                .maxDepth(MAX_DEPTH)
                .filter { it.isFile && isNativeBuildFile(it) }
        }
        .distinctBy { it.absolutePath }
        .mapNotNull { nup -> readApplicationId(nup)?.let(::nativeApplicationId)?.let { it to nup } }
        .groupBy({ it.first }, { it.second })

    companion object {
        private const val MAX_DEPTH = 4

        fun roots(romRoots: List<File>, buildFolder: String?): List<File> =
            (romRoots + listOfNotNull(buildFolder?.takeIf { it.isNotBlank() }?.let(::File)))
                .distinctBy { it.absolutePath }

        /**
         * The uppercase application id [titleId] belongs to when a native app plays it, or null.
         */
        fun nativeApplicationId(titleId: String): String? =
            NativeBuildApp.forTitleId(titleId)?.applicationId(titleId)
    }
}
