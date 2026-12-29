// AUTO-GENERATED. DO NOT EDIT.
// Source: design-system-docs/tokens.json
// Run: node scripts/gen-tokens.mjs

@file:Suppress("unused")

package com.nendo.argosy.ui.theme.generated

import androidx.compose.ui.graphics.Color

object ColorTokens {
    object Scheme {
        object Dark {
            val primary = Color(0xFF40C6D6)
            val onAccent = Color(0xFF050507)
            val base = Color(0xFF13141A)
            val raised = Color(0xFF1C1E26)
            val overlay = Color(0xFF262834)
            val sunken = Color(0xFF050507)
            val onSurface = Color(0xFFE6E8EC)
            val outline = Color(0x1FFFFFFF)
            val outlineVariant = Color(0x0FFFFFFF)
        }
        object Light {
            val primary = Color(0xFF007C91)
            val onAccent = Color(0xFFFFFFFF)
            val base = Color(0xFFF3F4F8)
            val raised = Color(0xFFE9EBF0)
            val overlay = Color(0xFFDEE1E9)
            val sunken = Color(0xFFE4E6ED)
            val onSurface = Color(0xFF1C1B1F)
            val outline = Color(0x1F000000)
            val outlineVariant = Color(0x0F000000)
        }
        object DebugOverrides {
            object Dark {
                val primary = Color(0xFFFF7043)
            }
            object Light {
                val primary = Color(0xFFC63F17)
            }
        }
    }

    object Text {
        const val primaryAlpha = 1f
        const val secondaryAlpha = 0.85f
        const val faintAlpha = 0.7f
        const val disabledAlpha = 0.4f
    }

    object Status {
        object Dark {
            val good = Color(0xFF66BB6A)
            val warning = Color(0xFFFF7043)
            val critical = Color(0xFFF27569)
            val info = Color(0xFF5C6BC0)
        }
        object Light {
            val good = Color(0xFF388E3C)
            val warning = Color(0xFFC63F17)
            val critical = Color(0xFFE53935)
            val info = Color(0xFF26418F)
        }
    }

    object Semantic {
        object Dark {
            val progress = Color(0xFF3FD9A8)
        }
        object Light {
            val progress = Color(0xFF189C76)
        }
    }

    object Domain {
        object FrostedSurface {
            val dark = Color(0xFF1C1E26)
            val light = Color(0xFFE9EBF0)
        }
        object OverlayPanel {
            val dark = Color(0xFF06070A)
            val light = Color(0xFFF4F5F8)
        }
        object PresentationScrim {
            val dark = Color(0xFF0E1116)
            val light = Color(0xFFF6F8FB)
        }
        object ArtScrim {
            val dark = Color(0xBF050507)
            val light = Color(0xBFFBFBFD)
        }
        val legacyAccent = Color(0xFF5C6BC0)
        val ratingStar = Color(0xFFFFD700)
        val difficulty = Color(0xFFE53935)
        val trophyAmber = Color(0xFFFFB300)
        val favoriteStar = Color(0xFFFFC107)
        object StickerOutline {
            val white = Color(0xFFFFFFFF)
            val black = Color(0xFF000000)
        }
        object AchievementTier {
            val hardcore = Color(0xFFFFD700)
            val softcore = Color(0xFFCD7F32)
            val hardcoreHighlight = Color(0xFFFFF8DC)
            object HardcoreInk {
                val dark = Color(0xFFFFD700)
                val light = Color(0xFF866600)
            }
            object SoftcoreInk {
                val dark = Color(0xFFCD7F32)
                val light = Color(0xFF8B5420)
            }
        }
        object Completion {
            object Playing {
                val dark = Color(0xFF5C6BC0)
                val light = Color(0xFF26418F)
            }
            object Beaten {
                val dark = Color(0xFF66BB6A)
                val light = Color(0xFF388E3C)
            }
            object Completed {
                val dark = Color(0xFFFFB300)
                val light = Color(0xFFC77800)
            }
            object Retired {
                val dark = Color(0xFF9E9E9E)
                val light = Color(0xFF757575)
            }
            object Never {
                val dark = Color(0xFF757575)
                val light = Color(0xFF9E9E9E)
            }
        }
        object RatingTier {
            object Low {
                val dark = Color(0xFFEF6C6C)
                val light = Color(0xFFC62828)
            }
            object Mid {
                val dark = Color(0xFFFFCA5F)
                val light = Color(0xFFB26A00)
            }
            object High {
                val dark = Color(0xFF6FCF7A)
                val light = Color(0xFF2E7D32)
            }
        }
        object CompletionBar {
            object Track {
                val dark = Color(0xFF2B2D36)
                val light = Color(0xFFD5D8E0)
            }
        }
        object SocialBrand {
            val accent = Color(0xFF6366F1)
        }
        object Presence {
            object Online {
                val dark = Color(0xFF22C55E)
                val light = Color(0xFF15803D)
            }
            val away = Color(0xFFFBBF24)
            val offline = Color(0xFF6B7280)
            object Netplay {
                val dark = Color(0xFF22D3EE)
                val light = Color(0xFF0E7490)
            }
        }
        object ScreenIndicator {
            val border = Color(0xFF40C6D6)
            val fill = Color(0xFF1B343C)
            val text = Color(0xFFE6E8EC)
        }
        object Battery {
            val low = Color(0xFFE53935)
            val charging = Color(0xFF4CAF50)
        }
        object Code {
            val background = Color(0x1A888888)
        }
        object TouchControls {
            val padFace = Color(0xFFE6E6E6)
            val padEdge = Color(0xFF1A1A1A)
            val padPressed = Color(0xFF7AA8FF)
            val stickBase = Color(0x66000000)
            val stickRing = Color(0xCCCCCCCC)
            val buttonFill = Color(0xCC1A1A1A)
            val buttonEdge = Color(0xFFE6E6E6)
            val buttonPressed = Color(0xFF3A6FC8)
            val triggerButton = Color(0xFF6F4FCD)
            val editorPad = Color(0x995574B5)
            val editorDisabledFill = Color(0x55444444)
            val editorDisabledMark = Color(0xFFFF6464)
            val editorStage = Color(0xFF202020)
            val editorBackground = Color(0xFF000000)
        }
        object Chart {
            object Series1 {
                val dark = Color(0xFF3987E5)
                val light = Color(0xFF2A78D6)
            }
            object Series2 {
                val dark = Color(0xFFD95926)
                val light = Color(0xFFEB6834)
            }
            object Series3 {
                val dark = Color(0xFF199E70)
                val light = Color(0xFF1BAF7A)
            }
            object Series4 {
                val dark = Color(0xFFC98500)
                val light = Color(0xFFEDA100)
            }
            object Series5 {
                val dark = Color(0xFFD55181)
                val light = Color(0xFFE87BA4)
            }
            object Series6 {
                val dark = Color(0xFF008300)
                val light = Color(0xFF008300)
            }
            object Series7 {
                val dark = Color(0xFF9085E9)
                val light = Color(0xFF4A3AA7)
            }
            object Series8 {
                val dark = Color(0xFFE66767)
                val light = Color(0xFFE34948)
            }
        }
        object ArtChecker {
            val lightTile = Color(0xFFB4B6BE)
            val darkTile = Color(0xFF7A7C85)
        }
        object FolderAccent {
            object Rose {
                val dark = Color(0xFFF27BA0)
                val light = Color(0xFFC2185B)
            }
            object Amber {
                val dark = Color(0xFFFFC15E)
                val light = Color(0xFFB26A00)
            }
            object Lime {
                val dark = Color(0xFFA8D86A)
                val light = Color(0xFF4D7C0F)
            }
            object Sky {
                val dark = Color(0xFF6CB8F5)
                val light = Color(0xFF1565C0)
            }
            object Violet {
                val dark = Color(0xFFB39DF5)
                val light = Color(0xFF5E35B1)
            }
        }
        object NowPlaying {
            val vinyl = Color(0xFF0C0C0F)
            val vinylEdge = Color(0xFF24242C)
            val rim = Color(0x38FFFFFF)
            val groove = Color(0x12FFFFFF)
            val hubRing = Color(0x8CFFFFFF)
            val rainbowRed = Color(0xFFFF5A6E)
            val rainbowYellow = Color(0xFFFFE15A)
            val rainbowGreen = Color(0xFF5AFFA0)
            val rainbowCyan = Color(0xFF5AD8FF)
            val rainbowViolet = Color(0xFFA05AFF)
        }
    }

    val accentPresets: List<AccentPreset> = listOf(
    )
}

data class AccentPreset(val dark: Color, val light: Color)
