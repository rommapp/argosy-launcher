package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.PlatformEntity

/**
 * One system as the library lists it: [platform] is the row that stands for it, carrying the game
 * count of every row in [memberIds].
 */
data class PlatformSystem(
    val platform: PlatformEntity,
    val memberIds: List<Long>
)
