package com.nendo.argosy.domain.model

/**
 * What the feature tiles on a curated page draw from, read independently of the tile list: the
 * game the continue tile resumes, null when no continue tile is on the page, and what each
 * RetroAchievements tile shows, keyed by tile id. A RetroAchievements tile has no entry while no
 * account is signed in.
 */
data class FeatureTileContent(
    val continueGameId: Long?,
    val raSummaries: Map<Long, RaTileContent>
)
