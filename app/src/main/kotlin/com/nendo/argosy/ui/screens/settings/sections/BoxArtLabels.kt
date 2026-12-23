package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtCornerRadius
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.GlassBorderTint
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.data.preferences.SystemIconPosition

@get:StringRes
internal val BoxArtCornerRadius.optionRes: Int
    get() = when (this) {
        BoxArtCornerRadius.NONE -> R.string.settings_box_art_corner_radius_none
        BoxArtCornerRadius.SMALL -> R.string.settings_box_art_corner_radius_small
        BoxArtCornerRadius.MEDIUM -> R.string.settings_box_art_corner_radius_medium
        BoxArtCornerRadius.LARGE -> R.string.settings_box_art_corner_radius_large
        BoxArtCornerRadius.EXTRA_LARGE -> R.string.settings_box_art_corner_radius_xl
    }

@get:StringRes
internal val BoxArtBorderThickness.optionRes: Int
    get() = when (this) {
        BoxArtBorderThickness.NONE -> R.string.settings_box_art_border_thickness_none
        BoxArtBorderThickness.THIN -> R.string.settings_box_art_border_thickness_thin
        BoxArtBorderThickness.MEDIUM -> R.string.settings_box_art_border_thickness_medium
        BoxArtBorderThickness.THICK -> R.string.settings_box_art_border_thickness_thick
    }

@get:StringRes
internal val BoxArtBorderStyle.optionRes: Int
    get() = when (this) {
        BoxArtBorderStyle.SOLID -> R.string.settings_box_art_border_style_solid
        BoxArtBorderStyle.GLASS -> R.string.settings_box_art_border_style_glass
        BoxArtBorderStyle.GRADIENT -> R.string.settings_box_art_border_style_gradient
    }

@get:StringRes
internal val GlassBorderTint.optionRes: Int
    get() = when (this) {
        GlassBorderTint.OFF -> R.string.settings_box_art_glass_tint_off
        GlassBorderTint.TINT_5 -> R.string.settings_box_art_glass_tint_5
        GlassBorderTint.TINT_10 -> R.string.settings_box_art_glass_tint_10
        GlassBorderTint.TINT_15 -> R.string.settings_box_art_glass_tint_15
        GlassBorderTint.TINT_20 -> R.string.settings_box_art_glass_tint_20
        GlassBorderTint.TINT_25 -> R.string.settings_box_art_glass_tint_25
    }

@get:StringRes
internal val BoxArtGlowStrength.optionRes: Int
    get() = when (this) {
        BoxArtGlowStrength.OFF -> R.string.settings_box_art_glow_strength_off
        BoxArtGlowStrength.LOW -> R.string.settings_box_art_glow_strength_low
        BoxArtGlowStrength.MEDIUM -> R.string.settings_box_art_glow_strength_medium
        BoxArtGlowStrength.HIGH -> R.string.settings_box_art_glow_strength_high
        BoxArtGlowStrength.SHADOW_SMALL -> R.string.settings_box_art_glow_strength_shadow_small
        BoxArtGlowStrength.SHADOW_LARGE -> R.string.settings_box_art_glow_strength_shadow_large
    }

@get:StringRes
internal val SystemIconPosition.optionRes: Int
    get() = when (this) {
        SystemIconPosition.OFF -> R.string.settings_box_art_icon_position_off
        SystemIconPosition.TOP_LEFT -> R.string.settings_box_art_icon_position_top_left
        SystemIconPosition.TOP_RIGHT -> R.string.settings_box_art_icon_position_top_right
        SystemIconPosition.BOTTOM_LEFT -> R.string.settings_box_art_icon_position_bottom_left
        SystemIconPosition.BOTTOM_RIGHT -> R.string.settings_box_art_icon_position_bottom_right
    }

@get:StringRes
internal val SystemIconPadding.optionRes: Int
    get() = when (this) {
        SystemIconPadding.SMALL -> R.string.settings_box_art_icon_padding_small
        SystemIconPadding.MEDIUM -> R.string.settings_box_art_icon_padding_medium
        SystemIconPadding.LARGE -> R.string.settings_box_art_icon_padding_large
    }

@get:StringRes
internal val PlatformIndicatorStyle.optionRes: Int
    get() = when (this) {
        PlatformIndicatorStyle.OFF -> R.string.settings_box_art_indicator_style_off
        PlatformIndicatorStyle.TAB -> R.string.settings_box_art_indicator_style_tab
        PlatformIndicatorStyle.SPINE -> R.string.settings_box_art_indicator_style_spine
    }

@get:StringRes
internal val PlatformIndicatorContent.optionRes: Int
    get() = when (this) {
        PlatformIndicatorContent.NAME -> R.string.settings_box_art_indicator_content_name
        PlatformIndicatorContent.ICON -> R.string.settings_box_art_indicator_content_icon
        PlatformIndicatorContent.NAME_AND_ICON -> R.string.settings_box_art_indicator_content_both
    }

@get:StringRes
internal val BoxArtOuterEffect.optionRes: Int
    get() = when (this) {
        BoxArtOuterEffect.OFF -> R.string.settings_box_art_outer_effect_off
        BoxArtOuterEffect.GLOW -> R.string.settings_box_art_outer_effect_glow
        BoxArtOuterEffect.SHADOW -> R.string.settings_box_art_outer_effect_shadow
        BoxArtOuterEffect.SHINE -> R.string.settings_box_art_outer_effect_shine
    }

@get:StringRes
internal val BoxArtOuterEffectThickness.optionRes: Int
    get() = when (this) {
        BoxArtOuterEffectThickness.THIN -> R.string.settings_box_art_outer_thickness_thin
        BoxArtOuterEffectThickness.MEDIUM -> R.string.settings_box_art_outer_thickness_medium
        BoxArtOuterEffectThickness.THICK -> R.string.settings_box_art_outer_thickness_thick
    }

@get:StringRes
internal val BoxArtInnerEffect.optionRes: Int
    get() = when (this) {
        BoxArtInnerEffect.OFF -> R.string.settings_box_art_inner_effect_off
        BoxArtInnerEffect.GLOW -> R.string.settings_box_art_inner_effect_glow
        BoxArtInnerEffect.SHADOW -> R.string.settings_box_art_inner_effect_shadow
        BoxArtInnerEffect.GLASS -> R.string.settings_box_art_inner_effect_glass
        BoxArtInnerEffect.SHINE -> R.string.settings_box_art_inner_effect_shine
    }

@get:StringRes
internal val BoxArtInnerEffectThickness.optionRes: Int
    get() = when (this) {
        BoxArtInnerEffectThickness.THIN -> R.string.settings_box_art_inner_thickness_thin
        BoxArtInnerEffectThickness.MEDIUM -> R.string.settings_box_art_inner_thickness_medium
        BoxArtInnerEffectThickness.THICK -> R.string.settings_box_art_inner_thickness_thick
    }
