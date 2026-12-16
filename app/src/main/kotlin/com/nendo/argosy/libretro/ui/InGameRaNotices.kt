package com.nendo.argosy.libretro.ui

data class AchievementUnlock(
    val id: Long,
    val title: String,
    val description: String?,
    val points: Int,
    val badgeUrl: String?,
    val isHardcore: Boolean
)
