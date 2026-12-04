package com.nendo.argosy.data.emulator

object PeanutsNative {
    const val EMULATOR_ID = "peanuts"
    const val PACKAGE = "dev.nxnative.android.peanuts"
    const val LAUNCH_ACTIVITY = "dev.peanuts.launch.LaunchActivity"
    const val EXTRA_TITLE_ID = "title_id"
    const val EXTRA_GAME = "game"
    const val PLATFORM_SLUG = "switch"
    const val APP_PACKS_DIR = "files/packs"
    const val BUILD_FOLDER_PACK_DIR = "pack"
    const val DIRECT_LOAD_INDEX = "direct/nsp-direct.tsv"
}

/**
 * Where Peanuts Native writes the index of a "Load NSP / XCI directly" build: beside the dump at
 * [dumpPath], and under `<buildFolder>/<applicationId>` when a build folder is set.
 */
fun peanutsDirectLoadFiles(dumpPath: String?, buildFolder: String?, applicationId: String): List<String> =
    listOfNotNull(
        dumpPath?.let { java.io.File(it).parent }?.let { "$it/${PeanutsNative.DIRECT_LOAD_INDEX}" },
        buildFolder?.takeIf { it.isNotBlank() }
            ?.let { "${it.trimEnd('/')}/$applicationId/${PeanutsNative.DIRECT_LOAD_INDEX}" }
    )

fun peanutsApplicationId(titleId: String?): String? =
    titleId?.trim()?.takeIf { it.isNotEmpty() }?.let { SwitchTitleIds.baseApplicationId(it).uppercase() }

/**
 * The folders Peanuts Native writes a title's built pack to: its app storage on
 * [externalStorageRoot], and `<buildFolder>/<applicationId>/pack` when a build folder is set.
 */
fun peanutsPackDirs(externalStorageRoot: String, buildFolder: String?, applicationId: String): List<String> =
    listOfNotNull(
        "${externalStorageRoot.trimEnd('/')}/Android/data/${PeanutsNative.PACKAGE}/${PeanutsNative.APP_PACKS_DIR}/$applicationId",
        buildFolder?.takeIf { it.isNotBlank() }
            ?.let { "${it.trimEnd('/')}/$applicationId/${PeanutsNative.BUILD_FOLDER_PACK_DIR}" }
    )

/**
 * The explicit launch Peanuts resolves against its own library: [LaunchConfig.Peanuts.activityClass]
 * in [EmulatorDef.packageName], carrying the absolute file [gamePath] when given and the application
 * id [titleId] belongs to when not. Null when [emulator] does not launch through Peanuts or neither
 * is given.
 */
fun peanutsLaunchCommand(emulator: EmulatorDef, titleId: String?, gamePath: String? = null): EffectiveLaunchCommand? {
    val config = emulator.launchConfig as? LaunchConfig.Peanuts ?: return null
    val extra = gamePath?.let { ResolvedExtra.StringExtra(config.gameExtra, it) }
        ?: peanutsApplicationId(titleId)?.let { ResolvedExtra.StringExtra(config.titleIdExtra, it) }
        ?: return null
    return EffectiveLaunchCommand(
        action = emulator.launchAction,
        packageName = emulator.packageName,
        activityClass = config.activityClass,
        categories = emptyList(),
        extras = listOf(extra),
        intentFlags = config.defaultIntentFlags(emulator)
    )
}
