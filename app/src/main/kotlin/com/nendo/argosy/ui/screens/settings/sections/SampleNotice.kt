package com.nendo.argosy.ui.screens.settings.sections

import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NoticeRoute
import com.nendo.argosy.core.notification.Notification
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import kotlinx.coroutines.launch

private const val SAMPLE_NOTICE_KEY = "sample_notice"

internal fun SettingsViewModel.showSampleNotice() {
    viewModelScope.launch {
        val cover = gameRepository.getRecentlyPlayedWithCovers(limit = 1).firstOrNull()?.let { gameRepository.coverPath(it.id) }
        notificationManager.dismissByKey(SAMPLE_NOTICE_KEY)
        notificationManager.deliver(
            Notification(
                key = SAMPLE_NOTICE_KEY,
                title = NotificationText.Res(R.string.settings_retro_notices_sample_title),
                subtitle = NotificationText.Res(R.string.settings_retro_notices_sample_subtitle),
                images = NoticeImage.coverOf(cover),
                duration = NotificationDuration.MEDIUM
            ),
            NoticeRoute.IN_APP
        )
    }
}
