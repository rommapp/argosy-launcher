package com.nendo.argosy.libretro

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.entity.CoreInputMode
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.NotificationSeverity
import com.swordfish.libretrodroid.GLRetroView

class HotkeyDispatcher(
    private val saveStateManager: SaveStateManager,
    private val videoSettings: VideoSettingsManager,
    private val hotkeyManager: HotkeyManager,
    private val getRetroView: () -> GLRetroView,
    private val showNotice: (InGameNotice) -> Unit,
    private val isHardcoreMode: () -> Boolean,
    private val canSerialize: () -> Boolean,
    private val isNetplayInSession: () -> Boolean,
    private val getNetplayRole: () -> NetplayMenuRole?,
    private val onShowMenu: () -> Unit,
    private val onFastForwardChanged: (Boolean) -> Unit,
    private val onRewindChanged: (Boolean) -> Unit,
    private val onResetGame: () -> Unit,
    private val onAutoSaveState: () -> Unit,
    private val onCycleCoreOption: (String, Int, List<String>) -> Unit,
    private val onSendCoreInput: (Int, CoreInputMode) -> Unit,
    private val onQuit: () -> Unit,
    private val onSpeedrunSplit: () -> Unit,
    private val onSpeedrunUndoSplit: () -> Unit,
    private val onSpeedrunSkipSplit: () -> Unit,
    private val onSpeedrunToggleTimer: () -> Unit,
    private val onSpeedrunResetTimer: () -> Unit,
    private val onStepSunLevel: (Int) -> Unit,
    private val onRecenterGyroAim: () -> Unit,
    private val runOffMain: (() -> Unit) -> Unit
) {
    fun dispatch(config: HotkeyManager.HotkeyConfig): Boolean {
        when (config.action) {
            HotkeyAction.IN_GAME_MENU -> {
                onShowMenu()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.QUICK_SAVE -> {
                if (isNetplayInSession() && getNetplayRole() != NetplayMenuRole.Host) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_quicksave_netplay_title,
                        R.string.ingame_hotkey_quicksave_netplay_body
                    )
                } else if (isHardcoreMode()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_quicksave_hardcore_title,
                        R.string.ingame_hotkey_quicksave_hardcore_body
                    )
                } else if (!canSerialize()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_quicksave_unsupported_title,
                        R.string.ingame_hotkey_quicksave_unsupported_body
                    )
                } else {
                    val rv = getRetroView()
                    val bitmap = try { rv.captureRawFrame() } catch (_: Exception) { null }
                    runOffMain {
                        if (canSerialize() && quickSave(rv, bitmap)) {
                            notify(NotificationSeverity.SUCCESS, R.string.ingame_hotkey_quicksave_success_title)
                        } else {
                            notify(NotificationSeverity.ERROR, R.string.ingame_hotkey_quicksave_failure_title)
                        }
                    }
                }
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.QUICK_LOAD -> {
                if (isNetplayInSession()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_quickload_netplay_title,
                        R.string.ingame_hotkey_quickload_netplay_body
                    )
                } else if (isHardcoreMode()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_quickload_hardcore_title,
                        R.string.ingame_hotkey_quickload_hardcore_body
                    )
                } else if (!canSerialize()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_quickload_unsupported_title,
                        R.string.ingame_hotkey_quickload_unsupported_body
                    )
                } else {
                    if (saveStateManager.performQuickLoad(getRetroView())) {
                        notify(NotificationSeverity.SUCCESS, R.string.ingame_hotkey_quickload_success_title)
                    } else {
                        notify(NotificationSeverity.ERROR, R.string.ingame_hotkey_quickload_failure_title)
                    }
                }
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.FAST_FORWARD -> {
                if (isNetplayInSession()) return true
                onFastForwardChanged(true)
                return true
            }
            HotkeyAction.REWIND -> {
                if (isNetplayInSession()) return true
                if (isHardcoreMode()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_rewind_hardcore_title,
                        R.string.ingame_hotkey_rewind_hardcore_body
                    )
                    return true
                }
                if (videoSettings.rewindEnabled) {
                    onRewindChanged(true)
                }
                return true
            }
            HotkeyAction.QUICK_SUSPEND -> {
                onAutoSaveState()
                saveStateManager.saveSram(getRetroView())
                onQuit()
                return true
            }
            HotkeyAction.RESET_GAME -> {
                if (isNetplayInSession()) {
                    notify(
                        NotificationSeverity.WARNING,
                        R.string.ingame_hotkey_reset_netplay_title,
                        R.string.ingame_hotkey_reset_netplay_body
                    )
                    return true
                }
                onResetGame()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.CYCLE_CORE_OPTION -> {
                val key = config.coreOptionKey ?: return true
                onCycleCoreOption(key, config.coreOptionDirection, config.coreOptionValues)
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SEND_CORE_INPUT -> {
                val retropadId = config.coreInputRetropadId ?: return true
                onSendCoreInput(retropadId, config.coreInputMode)
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SPEEDRUN_SPLIT -> {
                onSpeedrunSplit()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SPEEDRUN_UNDO_SPLIT -> {
                onSpeedrunUndoSplit()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SPEEDRUN_SKIP_SPLIT -> {
                onSpeedrunSkipSplit()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SPEEDRUN_TOGGLE_TIMER -> {
                onSpeedrunToggleTimer()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SPEEDRUN_RESET_TIMER -> {
                onSpeedrunResetTimer()
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SUN_BRIGHTER -> {
                onStepSunLevel(1)
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.SUN_DIMMER -> {
                onStepSunLevel(-1)
                hotkeyManager.clearState()
                return true
            }
            HotkeyAction.RECENTER_GYRO_AIM -> {
                onRecenterGyroAim()
                hotkeyManager.clearState()
                return true
            }
        }
    }

    private fun quickSave(rv: GLRetroView, bitmap: Bitmap?): Boolean {
        val stateData = try { rv.serializeState() } catch (_: Exception) { null } ?: return false
        return saveStateManager.performQuickSave(stateData, bitmap, saveStateManager.saveMemoryOf(rv))
    }

    private fun notify(severity: NotificationSeverity, @StringRes title: Int, @StringRes body: Int? = null) {
        showNotice(
            InGameNotice(
                severity = severity,
                title = NotificationText.Res(title),
                body = body?.let { NotificationText.Res(it) }
            )
        )
    }
}
