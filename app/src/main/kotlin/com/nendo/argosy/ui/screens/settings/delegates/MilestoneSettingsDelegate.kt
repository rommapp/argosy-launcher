package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.social.milestones.MilestoneRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

class MilestoneSettingsDelegate @Inject constructor(private val repository: MilestoneRepository) {

    /**
     * How milestone notices look, or null while the player has no milestones to be told about.
     */
    val notices: Flow<MilestoneNoticeMode?> =
        combine(repository.own, repository.noticeMode) { own, mode -> mode.takeIf { own != null } }.distinctUntilChanged()

    fun setNotices(scope: CoroutineScope, mode: MilestoneNoticeMode) {
        scope.launch { repository.setNoticeMode(mode) }
    }
}
