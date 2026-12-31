"""Makes the fonts the 16-bit look draws Chinese, Japanese, Cyrillic, Greek and Hindi letters with.

Usage: python3 scripts/fonts/pixel-fallback-fonts.py <fusion12 dir> <fusion8 dir> <devanagari.ttf> <out dir>

Needs fonttools. The two folders hold the unpacked proportional TTF releases of Fusion Pixel at 12 and
8 pixels, https://github.com/TakWolf/fusion-pixel-font. The Hindi letters are Devanagari Pixel,
https://github.com/shankarsivarajan/DevanagariPixel.

The pictures are untouched. Each em becomes 11 or 8 font pixels tall, so at one text size a pixel is
as big as in the font these stand behind. The base file has every letter in its Japanese form, and the
two Chinese files only the letters that look different there.
"""

import os
import sys

from fontTools import subset
from fontTools.ttLib import TTFont

SYMBOLS = [
    (0x370, 0x4FF), (0x2010, 0x2027), (0x2030, 0x205E), (0x20A0, 0x20BF), (0x2100, 0x2BFF),
    (0x3000, 0x30FF), (0x31F0, 0x31FF), (0xFF00, 0xFFEF),
]
HAN = (0x4E00, 0x9FFF)
CHARSETS = ("shift_jis", "gb2312", "big5")
SIZES = {
    "large": {"em": 11, "ascent": 12, "descent": 3, "unit": 100},
    "small": {"em": 8, "ascent": 8, "descent": 0, "unit": 100},
}
HINDI_UNIT = 128


def encodes(letter, charset):
    try:
        letter.encode(charset)
        return True
    except UnicodeEncodeError:
        return False


def wanted_letters():
    letters = {code for first, last in SYMBOLS for code in range(first, last + 1)}
    letters |= {code for code in range(HAN[0], HAN[1] + 1) if any(encodes(chr(code), name) for name in CHARSETS)}
    return letters


def picture(font, code):
    name = font.getBestCmap()[code]
    glyph = font["glyf"][name]
    outline = list(glyph.coordinates) if glyph.numberOfContours > 0 else None
    return outline, font["hmtx"][name]


def cut(font, letters, features):
    options = subset.Options()
    options.layout_features = features
    options.name_IDs = [0, 13, 14]
    options.notdef_outline = False
    options.hinting = False
    options.glyph_names = False
    options.drop_tables += ["vhea", "vmtx"]
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=letters)
    subsetter.subset(font)


def fit(font, size, unit, family):
    ascent, descent = size["ascent"] * unit, size["descent"] * unit
    font["head"].unitsPerEm = size["em"] * unit
    font["hhea"].ascent, font["hhea"].descent, font["hhea"].lineGap = ascent, -descent, 0
    metrics = font["OS/2"]
    metrics.sTypoAscender, metrics.sTypoDescender, metrics.sTypoLineGap = ascent, -descent, 0
    metrics.usWinAscent, metrics.usWinDescent = ascent, descent
    for name_id, text in ((1, family), (2, "Regular"), (4, family), (6, family.replace(" ", ""))):
        font["name"].setName(text, name_id, 3, 1, 0x409)


def main(large, small, hindi, target):
    letters = wanted_letters()
    for name, folder, pixels in (("large", large, 12), ("small", small, 8)):
        def source(language):
            return TTFont(os.path.join(folder, f"fusion-pixel-{pixels}px-proportional-{language}.ttf"))

        base = source("ja")
        known = letters & set(base.getBestCmap())
        for language in ("zh_hans", "zh_hant"):
            font = source(language)
            changed = {code for code in known if picture(font, code) != picture(base, code)}
            cut(font, changed, [])
            fit(font, SIZES[name], SIZES[name]["unit"], f"Argosy Pixel {language} {name}")
            font.save(os.path.join(target, f"pixel_{language}_{name}.ttf"))
        cut(base, known, [])
        fit(base, SIZES[name], SIZES[name]["unit"], f"Argosy Pixel World {name}")
        base.save(os.path.join(target, f"pixel_world_{name}.ttf"))

        font = TTFont(hindi)
        fit(font, SIZES[name], HINDI_UNIT, f"Argosy Pixel Hindi {name}")
        font.save(os.path.join(target, f"pixel_hindi_{name}.ttf"))


if __name__ == "__main__":
    if len(sys.argv) != 5:
        sys.exit(__doc__)
    main(*sys.argv[1:])
