package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.libretro.linkplay.LinkPlayLauncher
import com.nendo.argosy.ui.screens.common.GameStartRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Opens a link match for a game, where the server knows such rooms.
 */
class LinkPlayDelegate @Inject constructor(
    private val launcher: LinkPlayLauncher,
    private val router: GameStartRouter,
    private val social: ArgosSocialService,
    private val notifications: NotificationManager
) {
    suspend fun isOfferedFor(gameId: Long): Boolean = social.netplayStatus.value?.canLinkConsoles == true && launcher.canLink(gameId)

    fun open(gameId: Long, scope: CoroutineScope) {
        scope.launch {
            when (val prepared = launcher.prepare(gameId)) {
                is LinkPlayLauncher.Prepared.Ready -> router.start(gameId, prepared.intent)
                LinkPlayLauncher.Prepared.OtherEmulator -> refuse(R.string.link_play_refused_builtin)
                LinkPlayLauncher.Prepared.Failed -> refuse(R.string.link_play_ended_start)
                LinkPlayLauncher.Prepared.Cancelled -> Unit
            }
        }
    }

    private fun refuse(reason: Int) {
        notifications.show(
            title = NotificationText.Res(R.string.link_play_option_label),
            subtitle = NotificationText.Res(reason),
            type = NotificationType.ERROR
        )
    }
}
