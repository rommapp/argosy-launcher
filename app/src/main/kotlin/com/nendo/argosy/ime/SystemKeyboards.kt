package com.nendo.argosy.ime

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class ArgosyKeyboardStatus { UNAVAILABLE, OFF, ENABLED, ACTIVE }

@Singleton
class SystemKeyboards @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val argosyKeyboard = ComponentName(context, ArgosyKeyboardService::class.java)

    fun isEnabled(packageName: String): Boolean =
        inputMethods()?.enabledInputMethodList?.any { it.packageName == packageName } == true

    fun isActive(packageName: String): Boolean = activeKeyboard()?.packageName == packageName

    fun openSettings() {
        context.startActivity(
            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun showPicker() {
        inputMethods()?.showInputMethodPicker()
    }

    fun argosyKeyboardStatus(): ArgosyKeyboardStatus = when {
        !isArgosyKeyboardOffered() -> ArgosyKeyboardStatus.UNAVAILABLE
        activeKeyboard() == argosyKeyboard -> ArgosyKeyboardStatus.ACTIVE
        inputMethods()?.enabledInputMethodList?.any { it.component == argosyKeyboard } == true ->
            ArgosyKeyboardStatus.ENABLED
        else -> ArgosyKeyboardStatus.OFF
    }

    /**
     * Turns on and selects the Argosy keyboard through root. False when no root route exists or
     * the commands fail, and the player goes through Android's settings instead.
     */
    fun selectArgosyKeyboardWithRoot(): Boolean {
        if (!RootShell.isAvailable) return false
        val id = RootShell.quote(argosyKeyboard.flattenToShortString())
        return RootShell.run(context, "ime enable $id && ime set $id")?.succeeded == true
    }

    /**
     * Offers the Argosy keyboard to Android only while Argosy is the default Home app.
     */
    fun syncWithHome() {
        setArgosyKeyboardOffered(SecondaryHomeComponent.isDefaultHome(context))
    }

    fun setArgosyKeyboardOffered(offered: Boolean) {
        val state = if (offered) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        if (context.packageManager.getComponentEnabledSetting(argosyKeyboard) == state) return
        context.packageManager.setComponentEnabledSetting(argosyKeyboard, state, PackageManager.DONT_KILL_APP)
    }

    private fun isArgosyKeyboardOffered(): Boolean =
        context.packageManager.getComponentEnabledSetting(argosyKeyboard) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    private fun activeKeyboard(): ComponentName? =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let(ComponentName::unflattenFromString)

    private fun inputMethods(): InputMethodManager? =
        context.getSystemService(InputMethodManager::class.java)
}
