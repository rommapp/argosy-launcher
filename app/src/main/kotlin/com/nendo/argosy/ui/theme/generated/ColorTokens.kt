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
            val caution = Color(0xFFF2B45C)
        }
        object Light {
            val progress = Color(0xFF189C76)
            val caution = Color(0xFF8A4B00)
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
        object Retro {
            val shadow = Color(0xFF000000)
            val ink = Color(0xFF0B0A1C)
            val well = Color(0xFF05040A)
            val empty = Color(0xFF322C44)
            val white = Color(0xFFFFFFFF)
            val signal = Color(0xFFFFD23C)
            val signalLight = Color(0xFFFFF3B0)
            val signalInk = Color(0xFF1A1200)
            val good = Color(0xFF6BE05A)
            val low = Color(0xFFFF5D7E)
            val card = Color(0xFF262133)
            val cardWell = Color(0xFF120F1B)
            val paper = Color(0xFFFFFFFF)
            val paperLow = Color(0xFFCFCBDC)
            val paperInk = Color(0xFF1A1524)
            val paperSeries = Color(0xFF6B6280)
            val strip = Color(0xB808060E)
            val dimmed = Color(0x5908060E)
            val cast = Color(0x8C000000)
            val track = Color(0xB3000000)
            val tag = Color(0xFF2C9A30)
            val shipHull = Color(0xFFB87A3C)
            val hint = Color(0xFFE9E4F2)
        }
        object RetroAccent {
            val ringLow = Color(0xFF4FB7F0)
            val ring = Color(0xFF7FD6FF)
            val ringHigh = Color(0xFFC8F2FF)
            val fill = Color(0xFF1D5FAE)
            val deep = Color(0xFF0B2A4A)
            val well = Color(0xFF0E2F5C)
            val button = Color(0xFF2F76C8)
            val chip = Color(0xFF8B9BE0)
            val chipInk = Color(0xFF141D58)
            val quiet = Color(0xFFCDD5FB)
        }
        object RetroLook {
            val ground = Color(0xFF0B0A14)
            val raised = Color(0xFF2A3478)
            val overlay = Color(0xFF3A4590)
            val line = Color(0xFF5A6CC8)
            val frame = Color(0xFF8B9BE0)
            val soft = Color(0xFFC3CCF4)
            val faint = Color(0xFF8B9BE0)
            val off = Color(0xFF6474C4)
            val alert = Color(0xFF8E1C2C)
            val signalAlt = Color(0xFF7FE0FF)
            val info = Color(0xFF7FD6FF)
        }
        object RetroInkLight {
            val text = Color(0xFF1A1524)
            val signal = Color(0xFF8A3C00)
            val signalAlt = Color(0xFF174A78)
            val good = Color(0xFF17641A)
            val low = Color(0xFFA8123A)
            val info = Color(0xFF174A78)
            val alert = Color(0xFFF4A3B2)
            val card = Color(0xFFDAD6E6)
            val cardWell = Color(0xFFBEB9CE)
            val shadow = Color(0x331A1524)
            val strip = Color(0xB8F4F2FA)
            val track = Color(0xB3F4F2FA)
            val dimmed = Color(0x59F4F2FA)
        }
        object RetroSkinGenesis {
            val bright = Color(0xFF5C5C62)
            val shell = Color(0xFF26262A)
            val low = Color(0xFF131316)
            val ink = Color(0xFF060607)
            val stripe = Color(0xFFD3202E)
            val ground = Color(0xFF0C0809)
            val pattern = Color(0xFF2E0D12)
            val patternHigh = Color(0xFF431319)
        }
        object RetroSkinSuper {
            val bright = Color(0xFFF4F2FA)
            val shell = Color(0xFFCFCBDC)
            val low = Color(0xFF9B95B0)
            val ink = Color(0xFF4B4560)
            val ground = Color(0xFF120E22)
            val pattern = Color(0xFF2C2358)
            val patternHigh = Color(0xFF3B2F74)
        }
        object RetroSkinPlain {
            val bright = Color(0xFF8A8698)
            val shell = Color(0xFF4A4756)
            val low = Color(0xFF2C2A36)
            val ink = Color(0xFF0B0A10)
            val ground = Color(0xFF0B0A14)
            val pattern = Color(0xFF1B1930)
            val patternHigh = Color(0xFF262342)
        }
        object RetroSkinNes {
            val bright = Color(0xFFF6F3EE)
            val shell = Color(0xFFCFCAC2)
            val low = Color(0xFF98918A)
            val ink = Color(0xFF35302D)
            val ground = Color(0xFF150C0C)
            val pattern = Color(0xFF3A1716)
            val patternHigh = Color(0xFF51201C)
        }
        object RetroSkinN64 {
            val bright = Color(0xFF8C93A0)
            val shell = Color(0xFF555C6A)
            val low = Color(0xFF363B47)
            val ink = Color(0xFF171A21)
            val ground = Color(0xFF0A1418)
            val pattern = Color(0xFF12323A)
            val patternHigh = Color(0xFF1B4650)
        }
        object RetroSkinGamecube {
            val bright = Color(0xFFA99CF0)
            val shell = Color(0xFF6A5CC4)
            val low = Color(0xFF46399A)
            val ink = Color(0xFF221A56)
            val ground = Color(0xFF0D0A28)
            val pattern = Color(0xFF231C5E)
            val patternHigh = Color(0xFF312880)
        }
        object RetroSkinPsx {
            val bright = Color(0xFFF2F3F4)
            val shell = Color(0xFFC4C7CB)
            val low = Color(0xFF8B9097)
            val ink = Color(0xFF33373D)
            val ground = Color(0xFF0C1016)
            val pattern = Color(0xFF1E2C3C)
            val patternHigh = Color(0xFF2A3E54)
        }
        object RetroSkinPs2 {
            val bright = Color(0xFF6C7484)
            val shell = Color(0xFF343A48)
            val low = Color(0xFF20242E)
            val ink = Color(0xFF0A0C12)
            val ground = Color(0xFF070A16)
            val pattern = Color(0xFF141E44)
            val patternHigh = Color(0xFF1D2A5E)
        }
        object RetroSkinGba {
            val bright = Color(0xFFC9BFFF)
            val shell = Color(0xFF8D7FE0)
            val low = Color(0xFF5D4FB0)
            val ink = Color(0xFF271F58)
            val ground = Color(0xFF100C2A)
            val pattern = Color(0xFF292058)
            val patternHigh = Color(0xFF382D78)
        }
        object RetroSkinGb {
            val bright = Color(0xFFF0EDE2)
            val shell = Color(0xFFC9C5B6)
            val low = Color(0xFF938F80)
            val ink = Color(0xFF3C3A30)
            val ground = Color(0xFF10140A)
            val pattern = Color(0xFF26321A)
            val patternHigh = Color(0xFF344524)
        }
        object RetroSkinGbc {
            val bright = Color(0xFF9FF0E2)
            val shell = Color(0xFF3FB8A8)
            val low = Color(0xFF22857A)
            val ink = Color(0xFF0C3A36)
            val ground = Color(0xFF051A1A)
            val pattern = Color(0xFF0D3C3A)
            val patternHigh = Color(0xFF145450)
        }
        object RetroSkinNds {
            val bright = Color(0xFFFFFFFF)
            val shell = Color(0xFFDCDFE4)
            val low = Color(0xFFA2A8B2)
            val ink = Color(0xFF3F454F)
            val ground = Color(0xFF12141A)
            val pattern = Color(0xFF2B303C)
            val patternHigh = Color(0xFF3A4152)
        }
        object RetroSkinWii {
            val bright = Color(0xFFFFFFFF)
            val shell = Color(0xFFE4EBEE)
            val low = Color(0xFFAEBBC2)
            val ink = Color(0xFF55656E)
            val ground = Color(0xFF0A1A22)
            val pattern = Color(0xFF16404F)
            val patternHigh = Color(0xFF1F5668)
        }
        object RetroSkinDreamcast {
            val bright = Color(0xFFFFFFFF)
            val shell = Color(0xFFE2E2E0)
            val low = Color(0xFFABABA8)
            val ink = Color(0xFF50504E)
            val ground = Color(0xFF1A1008)
            val pattern = Color(0xFF432810)
            val patternHigh = Color(0xFF5E3816)
        }
        object RetroSkinArcade {
            val bright = Color(0xFF6D6A80)
            val shell = Color(0xFF3A374A)
            val low = Color(0xFF24222F)
            val ink = Color(0xFF0C0B11)
            val ground = Color(0xFF0A0612)
            val pattern = Color(0xFF34104A)
            val patternHigh = Color(0xFF4B1868)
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
