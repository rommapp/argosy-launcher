package com.nendo.argosy.hardware

import com.nendo.argosy.util.PServerExecutor

/**
 * The AYN and Retroid fan mode and custom duty, held in system settings the OEM fan service reads.
 */
object AynFanSettings {
    const val MODE_SETTLE_MS = 100L
    private const val SETTING_FAN_MODE = "fan_mode"
    private const val SETTING_FAN_SPEED = "fan_speed"

    fun mode(): Int = PServerExecutor.getSystemSetting(SETTING_FAN_MODE, 0)

    fun setMode(value: Int): Boolean = PServerExecutor.setSystemSetting(SETTING_FAN_MODE, value)

    fun duty(): Int = PServerExecutor.getSystemSetting(SETTING_FAN_SPEED, FanController.SPORT_DUTY)

    fun setDuty(duty: Int): Boolean = PServerExecutor.setSystemSetting(SETTING_FAN_SPEED, duty)
}
