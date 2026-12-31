package com.nendo.argosy.ui.retro

import androidx.annotation.FontRes
import com.nendo.argosy.R

/**
 * A pixel font at the only size it is sharp at. [nativeSize] is the em size that makes one font
 * pixel one grid pixel, [baseline] the grid pixels from the top of a line to its baseline, and
 * [plainSize] the em size at which the system font is about as tall.
 */
enum class PixelFont(
    @FontRes val res: Int,
    val nativeSize: Float,
    val plainSize: Float,
    val baseline: Int,
    private val letters: List<IntRange>
) {
    BODY(R.font.pixel_body, 56f / 3f, 13f, 12, BODY_LETTERS),
    TITLE(R.font.pixel_title, 8f, 10f, 8, TITLE_LETTERS),
    HEADLINE(R.font.pixel_title, 16f, 18f, 16, TITLE_LETTERS),
    LABEL(R.font.pixel_label, 8f, 9f, 7, LABEL_LETTERS);

    /**
     * Whether the font itself has every letter of [text].
     */
    fun canDraw(text: String): Boolean =
        text.all { letter -> letter.code in ASCII || letters.any { letter.code in it } }
}

private val ASCII = 0x20..0x7E

private val PUNCTUATION = listOf(
    0x2013..0x2014, 0x2018..0x201A, 0x201C..0x201E, 0x2022..0x2022, 0x2026..0x2026, 0x2122..0x2122
)

private val BODY_LETTERS = PUNCTUATION + listOf(
    0xA0..0xA3, 0xA5..0xA5, 0xA7..0xAB, 0xAE..0xB0, 0xB4..0xB4, 0xB6..0xB8, 0xBA..0xBB, 0xBF..0xDE,
    0xE0..0x107, 0x10A..0x113, 0x116..0x11B, 0x11E..0x123, 0x12E..0x133, 0x139..0x13E, 0x141..0x148,
    0x150..0x15B, 0x15E..0x161, 0x164..0x165, 0x16A..0x17E, 0x218..0x21B
)

private val TITLE_LETTERS = PUNCTUATION + listOf(
    0xA0..0xDE, 0xE0..0x148, 0x14A..0x161, 0x164..0x17F, 0x21A..0x21B, 0x384..0x38A, 0x38E..0x3A1,
    0x3A3..0x3CE, 0x400..0x45F
)

private val LABEL_LETTERS = PUNCTUATION + listOf(0xA0..0xDE, 0xE0..0xFF, 0x152..0x153, 0x160..0x161, 0x178..0x178, 0x17D..0x17E)
