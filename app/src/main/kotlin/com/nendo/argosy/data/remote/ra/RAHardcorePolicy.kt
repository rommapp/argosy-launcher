package com.nendo.argosy.data.remote.ra

object RAHardcorePolicy {
    /**
     * Whether RetroAchievements accepts hardcore unlocks from Argosy. While false, a hardcore
     * session keeps every on-device hardcore rule but reports itself to RetroAchievements as
     * softcore (h=0 on startsession and awardachievement), and every place hardcore is chosen
     * shows a notice saying so.
     */
    const val ACCEPTS_ARGOSY_HARDCORE = false
}
