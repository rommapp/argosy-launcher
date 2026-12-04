package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.data.repository.HomeGridPageRepository
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridPageSettings
import com.nendo.argosy.ui.components.PageChooserState
import com.nendo.argosy.ui.components.toBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class GridDefaultBackdropController(
    private val scope: CoroutineScope,
    private val pageRepository: HomeGridPageRepository?,
    private val ownerUserId: suspend () -> Long?,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit
) {

    fun shareFrom(chooser: PageChooserState) {
        val current = read()
        val section = chooser.sectionStart
        val own = if (section != null) current.sectionSettings[section] else current.pageSettings[chooser.page]
        if (own == null || own.backgroundKind == PageBackgroundKind.NONE) return
        write { it.copy(defaultBackdrop = own.toBackdrop()) }
        scope.launch {
            val owner = ownerUserId()
            if (section != null) {
                pageRepository?.copySectionBackdropToDefault(owner, section)
            } else {
                pageRepository?.copyPageBackdropToDefault(owner, chooser.page)
            }
        }
    }

    fun clear() {
        write { it.copy(defaultBackdrop = null) }
        scope.launch { pageRepository?.clearDefaultBackdrop(ownerUserId()) }
    }

    /**
     * Applies [transform]'s blur and dim to the shared backdrop when the page or section holding the
     * cursor shows it. Answers false, changing nothing, when that page or section shows its own.
     */
    fun setLookIfShown(transform: (GridPageSettings) -> GridPageSettings): Boolean {
        val current = read()
        val shared = current.defaultBackdrop ?: return false
        if (!current.followsDefaultBackdrop) return false
        val updated = transform(current.currentPageSettings)
        val next = shared.copy(blurPercent = updated.blurPercent, dimPercent = updated.dimPercent)
        write { it.copy(defaultBackdrop = next) }
        scope.launch { pageRepository?.setDefaultBackdropLook(ownerUserId(), next.blurPercent, next.dimPercent) }
        return true
    }
}
