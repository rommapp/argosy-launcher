package com.nendo.argosy.ui.screens.common

import android.content.Intent
import android.net.Uri
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.AppsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppShortcutActions @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository
) {
    suspend fun isPinned(packageName: String): Boolean =
        packageName in preferencesRepository.preferences.first().app.secondaryHomeApps

    suspend fun togglePinned(packageName: String) {
        preferencesRepository.toggleDockPin(packageName)
    }

    fun uninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
