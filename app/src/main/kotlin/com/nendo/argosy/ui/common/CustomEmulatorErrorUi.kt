package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.emulator.definitions.CreateTemplateFailure
import com.nendo.argosy.data.emulator.definitions.CreateTemplateOutcome
import com.nendo.argosy.data.emulator.definitions.DefinitionErrorCode
import com.nendo.argosy.data.emulator.definitions.DefinitionLoadError

@get:StringRes
private val DefinitionErrorCode.labelRes: Int
    get() = when (this) {
        DefinitionErrorCode.UNREADABLE_DIRECTORY -> R.string.settings_custom_emulator_err_unreadable_dir
        DefinitionErrorCode.UNREADABLE_FILE -> R.string.settings_custom_emulator_err_unreadable_file
        DefinitionErrorCode.FILE_TOO_LARGE -> R.string.settings_custom_emulator_err_file_too_large
        DefinitionErrorCode.INVALID_JSON -> R.string.settings_custom_emulator_err_invalid_json
        DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION -> R.string.settings_custom_emulator_err_schema_version
        DefinitionErrorCode.INVALID_STRUCTURE -> R.string.settings_custom_emulator_err_structure
        DefinitionErrorCode.INVALID_ID -> R.string.settings_custom_emulator_err_invalid_id
        DefinitionErrorCode.RESERVED_ID -> R.string.settings_custom_emulator_err_reserved_id
        DefinitionErrorCode.DUPLICATE_ID -> R.string.settings_custom_emulator_err_duplicate_id
        DefinitionErrorCode.INVALID_DISPLAY_NAME -> R.string.settings_custom_emulator_err_display_name
        DefinitionErrorCode.INVALID_PLATFORMS -> R.string.settings_custom_emulator_err_platforms
        DefinitionErrorCode.UNKNOWN_PLATFORM -> R.string.settings_custom_emulator_err_unknown_platform
        DefinitionErrorCode.INVALID_PACKAGE_NAME -> R.string.settings_custom_emulator_err_package_name
        DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT -> R.string.settings_custom_emulator_err_builtin_conflict
        DefinitionErrorCode.INVALID_PACKAGE_PATTERN -> R.string.settings_custom_emulator_err_package_pattern
        DefinitionErrorCode.BUILTIN_PATTERN_CONFLICT -> R.string.settings_custom_emulator_err_pattern_conflict
        DefinitionErrorCode.INVALID_LAUNCH -> R.string.settings_custom_emulator_err_launch
        DefinitionErrorCode.INVALID_SAVES -> R.string.settings_custom_emulator_err_saves
        DefinitionErrorCode.INVALID_PATH -> R.string.settings_custom_emulator_err_path
        DefinitionErrorCode.HANDLER_NEEDS_BUILTIN -> R.string.settings_custom_emulator_err_handler_builtin
        DefinitionErrorCode.INVALID_STATES -> R.string.settings_custom_emulator_err_states
        DefinitionErrorCode.INVALID_RELEASE_SOURCE -> R.string.settings_custom_emulator_err_release_source
        DefinitionErrorCode.INVALID_TEMPLATE -> R.string.settings_custom_emulator_err_template
        DefinitionErrorCode.INVALID_BIOS -> R.string.settings_custom_emulator_err_bios
        DefinitionErrorCode.PREFERRED_NEEDS_BUILTIN -> R.string.settings_custom_emulator_err_preferred_builtin
    }

fun DefinitionLoadError.toDisplayText(): DisplayText = DisplayText.Res(
    code.labelRes,
    listOfNotNull(fileName, detail.orEmpty(), otherFileName)
)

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
