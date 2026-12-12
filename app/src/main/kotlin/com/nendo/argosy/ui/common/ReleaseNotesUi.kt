package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.ReleaseHighlight
import com.nendo.argosy.domain.model.ReleaseOffer
import com.nendo.argosy.ui.screens.settings.SettingsSection

@get:StringRes
val ReleaseHighlight.labelRes: Int
    get() = when (this) {
        ReleaseHighlight.REDESIGN -> R.string.ui_changelog_highlight_redesign
        ReleaseHighlight.GAME_BUTTONS -> R.string.ui_changelog_highlight_game_buttons
        ReleaseHighlight.BUTTON_ICONS -> R.string.ui_changelog_highlight_button_icons
        ReleaseHighlight.CONTROLS_PAGE -> R.string.ui_changelog_highlight_controls_page
    }

@get:StringRes
val ReleaseOffer.labelRes: Int
    get() = when (this) {
        ReleaseOffer.SEE_CONTROLS -> R.string.ui_changelog_offer_see_controls
    }

val ReleaseOffer.settingsSection: SettingsSection
    get() = when (this) {
        ReleaseOffer.SEE_CONTROLS -> SettingsSection.CONTROLS
    }
