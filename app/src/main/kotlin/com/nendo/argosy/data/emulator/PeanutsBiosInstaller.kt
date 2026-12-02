package com.nendo.argosy.data.emulator

import android.content.Context
import android.content.pm.PackageManager
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class PeanutsBiosResult { READY, PICK_FIRMWARE, PICK_KEYS_AND_FIRMWARE, NOT_INSTALLED, FAILED }

/**
 * Puts the Switch prod.keys where Peanuts Native reads them, its private files/keys/prod.keys.
 * Only a root route reaches that folder. Peanuts takes its firmware fonts solely from a firmware
 * the user picks in its own settings, so a result short of [PeanutsBiosResult.READY] names what
 * is left for the user to pick there.
 */
@Singleton
class PeanutsBiosInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun install(prodKeysPath: String): PeanutsBiosResult {
        val uid = try {
            context.packageManager.getApplicationInfo(PeanutsNative.PACKAGE, 0).uid
        } catch (_: PackageManager.NameNotFoundException) {
            return PeanutsBiosResult.NOT_INSTALLED
        }
        if (!RootShell.isAvailable) return PeanutsBiosResult.PICK_KEYS_AND_FIRMWARE
        val result = RootShell.run(context, keysScript(prodKeysPath, uid))
        val outcome = outcomeOf(result?.exitCode, result?.output.orEmpty())
        Logger.info(TAG, "Peanuts keys | result=$outcome exit=${result?.exitCode}")
        return outcome
    }

    companion object {
        private const val TAG = "PeanutsBiosInstaller"
        internal const val FONTS_PRESENT = "PEANUTS_FONTS_PRESENT"
        private const val APP_DATA = "/data/user/0/${PeanutsNative.PACKAGE}/files"

        internal fun keysScript(prodKeysPath: String, uid: Int): String {
            val keysDir = "$APP_DATA/keys"
            val target = "$keysDir/prod.keys"
            return listOf(
                "set -e",
                "mkdir -p ${RootShell.quote(keysDir)}",
                "cp ${RootShell.quote(prodKeysPath)} ${RootShell.quote(target)}",
                "chown $uid:$uid ${RootShell.quote(APP_DATA)} ${RootShell.quote(keysDir)} ${RootShell.quote(target)}",
                "chmod 700 ${RootShell.quote(keysDir)}",
                "chmod 600 ${RootShell.quote(target)}",
                "restorecon ${RootShell.quote(APP_DATA)}",
                "restorecon -R ${RootShell.quote(keysDir)}",
                "if [ -f ${RootShell.quote("$APP_DATA/firmware/fonts/standard.ttf")} ]; then echo $FONTS_PRESENT; fi"
            ).joinToString("\n")
        }

        internal fun outcomeOf(exitCode: Int?, output: List<String>): PeanutsBiosResult = when {
            exitCode != 0 -> PeanutsBiosResult.FAILED
            output.any { it.trim() == FONTS_PRESENT } -> PeanutsBiosResult.READY
            else -> PeanutsBiosResult.PICK_FIRMWARE
        }
    }
}
