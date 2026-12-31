package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.R
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.remote.romm.RomMCoverResource
import com.nendo.argosy.domain.model.HomeLayoutKind
import kotlin.math.roundToInt

private const val FOCUS_STEPS = 10

/**
 * A picture being placed for the Columns Home. [focusStep] runs from the picture's left edge to its
 * right, with 0 in the middle.
 */
data class ArtFraming(val candidate: ArtCandidate, val focusStep: Int = 0) {
    val focusX: Float get() = focusStep / FOCUS_STEPS.toFloat()

    fun moved(steps: Int): ArtFraming = copy(focusStep = (focusStep + steps).coerceIn(-FOCUS_STEPS, FOCUS_STEPS))

    fun movedTo(focusX: Float): ArtFraming =
        copy(focusStep = (focusX * FOCUS_STEPS).roundToInt().coerceIn(-FOCUS_STEPS, FOCUS_STEPS))
}

fun pickableArtSlots(preferences: UserPreferences?): List<ArtSlot> =
    if (preferences?.display?.homeLayout?.selected == HomeLayoutKind.COLUMNS) {
        PICKABLE_ART_SLOTS + ArtSlot.COLUMNS
    } else {
        PICKABLE_ART_SLOTS
    }

/**
 * [candidates] behind the choices only Columns has: letting Argosy decide, and the title card when
 * [coverPath] is a file it can be drawn from.
 */
fun withColumnsTiles(coverPath: String?, candidates: List<ArtCandidate>): List<ArtCandidate> =
    listOfNotNull(
        ArtCandidate(source = "revert:${ArtSlot.COLUMNS.name}", isRevert = true),
        ArtCandidate(source = "titlecard", titleCardCover = coverPath).takeIf { coverPath?.startsWith("/") == true }
    ) + candidates.distinctBy { it.source }

fun List<RomMCoverResource>.toArtCandidates(): List<ArtCandidate> = mapNotNull { resource ->
    resource.url?.let { url ->
        ArtCandidate(
            source = url,
            thumbUrl = resource.thumb,
            width = resource.width,
            height = resource.height,
            originRes = R.string.gamedetail_art_picker_origin_steamgriddb
        )
    }
}
