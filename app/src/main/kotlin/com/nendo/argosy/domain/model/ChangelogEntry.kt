package com.nendo.argosy.domain.model

/**
 * The What's New popup of one release. [version] covers its patch releases and betas, so "3.6"
 * matches 3.6.0-beta.4 and 3.6.2. [offer] is a button the player may ignore; [requiredActions]
 * keep the popup open until one is taken.
 */
data class ChangelogEntry(
    val version: String,
    val highlights: List<ReleaseHighlight>,
    val requiredActions: List<RequiredAction> = emptyList(),
    val requiresActiveSteamAccount: Boolean = false,
    val offer: ReleaseOffer? = null
)

enum class ReleaseHighlight {
    REDESIGN,
    GAME_BUTTONS,
    BUTTON_ICONS,
    CONTROLS_PAGE
}

enum class ReleaseOffer {
    SEE_CONTROLS
}

sealed class RequiredAction(
    val actionKey: String? = null
) {
    data object ReloginRomM : RequiredAction("rommConfig")
    data object ResyncLibrary : RequiredAction("syncLibrary")
    data object ClearCache : RequiredAction()
}
