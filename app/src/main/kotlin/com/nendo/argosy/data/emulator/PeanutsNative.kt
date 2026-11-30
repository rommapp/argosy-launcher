package com.nendo.argosy.data.emulator

object PeanutsNative {
    const val EMULATOR_ID = "peanuts"
    const val PACKAGE = "dev.nxnative.android.peanuts"
    const val LAUNCH_ACTIVITY = "dev.peanuts.launch.LaunchActivity"
    const val EXTRA_TITLE_ID = "title_id"
    const val PLATFORM_SLUG = "switch"
}

/**
 * The explicit launch Peanuts resolves against its own library: [LaunchConfig.Peanuts.activityClass]
 * in [EmulatorDef.packageName], carrying the application id [titleId] belongs to. Null when
 * [emulator] does not launch by title id or [titleId] is blank.
 */
fun peanutsLaunchCommand(emulator: EmulatorDef, titleId: String?): EffectiveLaunchCommand? {
    val config = emulator.launchConfig as? LaunchConfig.Peanuts ?: return null
    val applicationId = titleId?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { SwitchTitleIds.baseApplicationId(it).uppercase() }
        ?: return null
    return EffectiveLaunchCommand(
        action = emulator.launchAction,
        packageName = emulator.packageName,
        activityClass = config.activityClass,
        categories = emptyList(),
        extras = listOf(ResolvedExtra.StringExtra(config.titleIdExtra, applicationId)),
        intentFlags = config.defaultIntentFlags(emulator)
    )
}
