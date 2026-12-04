package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.platform.PlatformDefinitions
import java.io.File

/**
 * A recompiler app that imports a Switch-family dump into a `.nup` build and plays from it:
 * Peanuts Native for Switch 1 application ids (`01...`), Banana Native for Switch 2 (`04...`).
 * A game counts as built only while [emulatorId] is the emulator it resolves to.
 */
enum class NativeBuildApp(
    val platformSlug: String,
    val emulatorId: String,
    val packageName: String,
    private val titleIdPrefix: String
) {
    PEANUTS(PeanutsNative.PLATFORM_SLUG, PeanutsNative.EMULATOR_ID, PeanutsNative.PACKAGE, "01"),
    BANANA(BananaNative.PLATFORM_SLUG, BananaNative.EMULATOR_ID, BananaNative.PACKAGE, "04");

    val displayName: String get() = EmulatorRegistry.getById(emulatorId)?.displayName ?: emulatorId

    /**
     * The uppercase application id [titleId] belongs to when it is one of this app's titles, or
     * null. A patch or add-on content id maps to its application.
     */
    fun applicationId(titleId: String): String? =
        SwitchTitleIds.baseApplicationId(titleId.trim().uppercase())
            .uppercase()
            .takeIf { it.length == TITLE_ID_LENGTH && it.startsWith(titleIdPrefix) }

    companion object {
        private const val TITLE_ID_LENGTH = 16

        fun forPlatform(platformSlug: String): NativeBuildApp? {
            val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
            return entries.firstOrNull { it.platformSlug == canonical }
        }

        fun forTitleId(titleId: String): NativeBuildApp? = entries.firstOrNull { it.applicationId(titleId) != null }

        fun forEmulatorId(emulatorId: String?): NativeBuildApp? = entries.firstOrNull { it.emulatorId == emulatorId }

        fun isSwitchFamily(platformSlug: String): Boolean = forPlatform(platformSlug) != null
    }
}

private const val NATIVE_BUILD_EXTENSION = "nup"

private val SWITCH_DUMP_EXTENSIONS = setOf("nsp", "xci", "nsz", "xcz")

fun isNativeBuildFile(file: File): Boolean = file.extension.equals(NATIVE_BUILD_EXTENSION, ignoreCase = true)

fun isSwitchDumpFile(file: File): Boolean = file.extension.lowercase() in SWITCH_DUMP_EXTENSIONS

/**
 * Whether a game has an original dump that can go while it keeps playing from its build: it is
 * flagged playable in its native app and its own file is a dump, not the `.nup`.
 */
fun hasRemovableOriginal(playableInNativeApp: Boolean, localPath: String?): Boolean {
    if (!playableInNativeApp || localPath == null) return false
    return isSwitchDumpFile(File(localPath))
}
