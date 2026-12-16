package com.nendo.argosy.ui.screens.common

import android.content.Intent
import android.net.Uri
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.repository.AppsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppShortcutActions @Inject constructor(
    private val appPreferencesRepository: AppPreferencesRepository
) {
    suspend fun isPinned(packageName: String): Boolean =
        packageName in appPreferencesRepository.preferences.first().secondaryHomeApps

    suspend fun togglePinned(packageName: String) {
        appPreferencesRepository.toggleDockPin(packageName)
    }

    fun uninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
