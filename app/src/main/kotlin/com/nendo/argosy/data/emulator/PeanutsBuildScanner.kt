package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.isPeanutsBuildFile
import java.io.File

/**
 * Finds the Switch 1 games Peanuts has built: every `.nup` under the given roots, keyed by the
 * application id [readTitleId] reads from inside the file. A file name never decides the id.
 */
class PeanutsBuildScanner(private val readTitleId: (File) -> String?) {

    fun scan(roots: List<File>): Set<String> = roots
        .asSequence()
        .filter { it.isDirectory }
        .flatMap { root ->
            root.walkTopDown()
                .maxDepth(MAX_DEPTH)
                .filter { it.isFile && isPeanutsBuildFile(it) }
        }
        .mapNotNull { nup -> readTitleId(nup)?.let(::switchOneApplicationId) }
        .toSet()

    companion object {
        private const val MAX_DEPTH = 4
        private const val TITLE_ID_LENGTH = 16
        private const val SWITCH_ONE_PREFIX = "01"

        fun roots(switchRomRoots: List<File>, buildFolder: String?): List<File> =
            (switchRomRoots + listOfNotNull(buildFolder?.takeIf { it.isNotBlank() }?.let(::File)))
                .distinctBy { it.absolutePath }

        /**
         * The uppercase application id [titleId] belongs to when it is a Switch 1 title, or null.
         * A Switch 2 id (`04...`) is null.
         */
        fun switchOneApplicationId(titleId: String): String? =
            SwitchTitleIds.baseApplicationId(titleId.trim().uppercase())
                .uppercase()
                .takeIf { it.length == TITLE_ID_LENGTH && it.startsWith(SWITCH_ONE_PREFIX) }
    }
}
