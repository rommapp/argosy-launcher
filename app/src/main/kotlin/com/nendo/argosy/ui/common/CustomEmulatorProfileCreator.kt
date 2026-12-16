package com.nendo.argosy.ui.common

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.emulator.definitions.CreateTemplateOutcome
import com.nendo.argosy.data.emulator.definitions.CustomEmulatorRepository
import com.nendo.argosy.data.platform.LaunchableApp
import javax.inject.Inject

/**
 * The "Save as a custom emulator" step shared by every app picker: writes the profile, tells the
 * player where it went, and returns the installed emulator it describes, or null when the profile
 * was refused.
 */
class CustomEmulatorProfileCreator @Inject constructor(
    private val repository: CustomEmulatorRepository,
    private val emulatorDetector: EmulatorDetector,
    private val notificationManager: NotificationManager
) {
    suspend fun create(platformSlug: String, app: LaunchableApp): InstalledEmulator? =
        when (val outcome = repository.createTemplate(platformSlug, app.packageName, app.displayName)) {
            is CreateTemplateOutcome.Success -> {
                notificationManager.show(
                    title = NotificationText.Res(
                        if (outcome.alreadyExisted) {
                            R.string.settings_app_picker_profile_exists_title
                        } else {
                            R.string.settings_app_picker_profile_created_title
                        }
                    ),
                    subtitle = NotificationText.Res(
                        R.string.settings_app_picker_profile_saved_subtitle,
                        listOf(outcome.relativePath)
                    ),
                    type = NotificationType.SUCCESS,
                    duration = NotificationDuration.LONG
                )
                emulatorDetector.detectEmulators()
                    .firstOrNull { it.def.packageName == outcome.emulatorDef.packageName }
            }
            is CreateTemplateOutcome.Failure -> {
                notificationManager.show(
                    title = NotificationText.Res(R.string.settings_app_picker_profile_error_title),
                    subtitle = outcome.toNotificationText(),
                    type = NotificationType.ERROR,
                    duration = NotificationDuration.LONG
                )
                null
            }
        }
}
