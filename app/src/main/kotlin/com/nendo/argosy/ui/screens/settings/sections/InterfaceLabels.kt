package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.AppLanguage
import com.nendo.argosy.data.preferences.FilePickerMode
import com.nendo.argosy.data.preferences.LockScreenStyle
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ui.components.PowerUse

@StringRes
internal fun languageLabelRes(language: AppLanguage): Int = when (language) {
    AppLanguage.SYSTEM -> R.string.settings_main_language_system_default
    AppLanguage.ENGLISH -> R.string.settings_main_language_name_en
    AppLanguage.FRENCH -> R.string.settings_main_language_name_fr
    AppLanguage.SPANISH -> R.string.settings_main_language_name_es
    AppLanguage.GERMAN -> R.string.settings_main_language_name_de
    AppLanguage.CHINESE_SIMPLIFIED -> R.string.settings_main_language_name_zh_hans
    AppLanguage.CHINESE_TRADITIONAL -> R.string.settings_main_language_name_zh_hant
    AppLanguage.RUSSIAN -> R.string.settings_main_language_name_ru
    AppLanguage.HINDI -> R.string.settings_main_language_name_hi
    AppLanguage.PORTUGUESE_BRAZIL -> R.string.settings_main_language_name_pt_br
}

@StringRes
internal fun screenOrientationLabelRes(mode: ScreenOrientationMode): Int = when (mode) {
    ScreenOrientationMode.AUTO -> R.string.settings_interface_screen_orientation_auto
    ScreenOrientationMode.LANDSCAPE -> R.string.settings_interface_screen_orientation_landscape
    ScreenOrientationMode.PORTRAIT -> R.string.settings_interface_screen_orientation_portrait
}

@StringRes
internal fun filePickerLabelRes(mode: FilePickerMode): Int = when (mode) {
    FilePickerMode.BUILT_IN -> R.string.settings_interface_file_picker_builtin
    FilePickerMode.SYSTEM -> R.string.settings_interface_file_picker_system
}

@StringRes
internal fun lockScreenStyleLabelRes(style: LockScreenStyle): Int = when (style) {
    LockScreenStyle.STILL_MOSAIC -> R.string.settings_interface_lock_screen_style_still_mosaic
    LockScreenStyle.MOSAIC -> R.string.settings_interface_lock_screen_style_mosaic
    LockScreenStyle.GAME_HALL -> R.string.settings_interface_lock_screen_style_game_hall
}

@StringRes
internal fun lockScreenStyleCostRes(style: LockScreenStyle): Int = when (style) {
    LockScreenStyle.STILL_MOSAIC -> R.string.settings_interface_lock_screen_style_still_mosaic_cost
    LockScreenStyle.MOSAIC -> R.string.settings_interface_lock_screen_style_mosaic_cost
    LockScreenStyle.GAME_HALL -> R.string.settings_interface_lock_screen_style_game_hall_cost
}

internal fun lockScreenStylePower(style: LockScreenStyle): PowerUse = when (style) {
    LockScreenStyle.STILL_MOSAIC -> PowerUse.LOW
    LockScreenStyle.MOSAIC -> PowerUse.MEDIUM
    LockScreenStyle.GAME_HALL -> PowerUse.HIGH
}

@StringRes
internal fun noticeCornerLabelRes(corner: NoticeCorner): Int = when (corner) {
    NoticeCorner.TOP_START -> R.string.settings_interface_notice_corner_top_start
    NoticeCorner.TOP_END -> R.string.settings_interface_notice_corner_top_end
    NoticeCorner.BOTTOM_START -> R.string.settings_interface_notice_corner_bottom_start
    NoticeCorner.BOTTOM_END -> R.string.settings_interface_notice_corner_bottom_end
}

@StringRes
internal fun systemKeyboardSizeLabelRes(size: SystemKeyboardSize): Int = when (size) {
    SystemKeyboardSize.COMFORT -> R.string.settings_interface_keyboard_size_comfort
    SystemKeyboardSize.HALF_SCREEN -> R.string.settings_interface_keyboard_size_half_screen
    SystemKeyboardSize.FULL_SCREEN -> R.string.settings_interface_keyboard_size_full_screen
}

@StringRes
internal fun argosyKeyboardValueRes(status: ArgosyKeyboardStatus): Int = when (status) {
    ArgosyKeyboardStatus.ACTIVE -> R.string.settings_interface_argosy_keyboard_active_value
    ArgosyKeyboardStatus.ENABLED -> R.string.settings_interface_argosy_keyboard_enabled_value
    ArgosyKeyboardStatus.OFF, ArgosyKeyboardStatus.UNAVAILABLE -> R.string.settings_interface_argosy_keyboard_off_value
}

@StringRes
internal fun argosyKeyboardSubtitleRes(status: ArgosyKeyboardStatus): Int = when (status) {
    ArgosyKeyboardStatus.ACTIVE -> R.string.settings_interface_argosy_keyboard_active_subtitle
    ArgosyKeyboardStatus.ENABLED -> R.string.settings_interface_argosy_keyboard_enabled_subtitle
    ArgosyKeyboardStatus.OFF, ArgosyKeyboardStatus.UNAVAILABLE -> R.string.settings_interface_argosy_keyboard_off_subtitle
}
