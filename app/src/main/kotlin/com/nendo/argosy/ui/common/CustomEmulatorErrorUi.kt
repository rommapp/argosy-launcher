package com.nendo.argosy.ui.common

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.emulator.definitions.CreateTemplateFailure
import com.nendo.argosy.data.emulator.definitions.CreateTemplateOutcome
import com.nendo.argosy.data.emulator.definitions.DefinitionErrorCode
import com.nendo.argosy.data.emulator.definitions.DefinitionLoadError

fun DefinitionLoadError.toDisplayText(): DisplayText = when (code) {
    DefinitionErrorCode.UNREADABLE_DIRECTORY ->
        DisplayText.Res(R.string.settings_custom_emulator_err_unreadable_dir, listOf(fileName))
    DefinitionErrorCode.UNREADABLE_FILE ->
        DisplayText.Res(R.string.settings_custom_emulator_err_unreadable_file, listOf(fileName))
    DefinitionErrorCode.INVALID_JSON ->
        DisplayText.Res(R.string.settings_custom_emulator_err_invalid_json, listOf(fileName))
    DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_schema_version,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_STRUCTURE ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_structure,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_ID ->
        DisplayText.Res(R.string.settings_custom_emulator_err_invalid_id, listOf(fileName))
    DefinitionErrorCode.INVALID_DISPLAY_NAME ->
        DisplayText.Res(R.string.settings_custom_emulator_err_display_name, listOf(fileName))
    DefinitionErrorCode.INVALID_PLATFORMS ->
        DisplayText.Res(R.string.settings_custom_emulator_err_platforms, listOf(fileName))
    DefinitionErrorCode.UNKNOWN_PLATFORM ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_unknown_platform,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_PACKAGE_NAME ->
        DisplayText.Res(R.string.settings_custom_emulator_err_package_name, listOf(fileName))
    DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_builtin_conflict,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_LAUNCH ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_launch,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_SAVES ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_saves,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_STATES ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_states,
            listOf(fileName, detail.orEmpty())
        )
    DefinitionErrorCode.INVALID_RELEASE_SOURCE ->
        DisplayText.Res(
            R.string.settings_custom_emulator_err_release_source,
            listOf(fileName, detail.orEmpty())
        )
}

fun CreateTemplateOutcome.Failure.toNotificationText(): NotificationText = when (reason) {
    CreateTemplateFailure.CANNOT_CREATE_DIR ->
        NotificationText.Res(R.string.settings_app_picker_profile_err_create_dir, listOf(detail))
    CreateTemplateFailure.CANNOT_WRITE_FILE ->
        NotificationText.Res(R.string.settings_app_picker_profile_err_write_file, listOf(detail))
    CreateTemplateFailure.BUILTIN_PACKAGE_CONFLICT ->
        NotificationText.Res(R.string.settings_app_picker_profile_err_builtin_conflict, listOf(detail))
    CreateTemplateFailure.VALIDATION_FAILED ->
        NotificationText.Res(R.string.settings_app_picker_profile_err_validation, listOf(detail))
}
