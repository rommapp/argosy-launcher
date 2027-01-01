"""Gives every digit of a pixel font the same width, so numbers and addresses line up.

Usage: python3 scripts/fonts/pixel-even-digits.py <in.ttf> <font units per pixel> <out.ttf>

Each digit takes the width of the widest one and stands in the middle of it, on a whole pixel. The
shapes are untouched. pixel_ui.ttf has 75 units per pixel and pixel_label.ttf has 125.
"""

import struct
import sys

DIGITS = range(ord("0"), ord("9") + 1)


def table_offsets(font):
    count = struct.unpack_from(">H", font, 4)[0]
    entries = (struct.unpack_from(">4sIII", font, 12 + 16 * index) for index in range(count))
    return {tag.decode(): offset for tag, _, offset, _ in entries}


def basic_letter_map(font, cmap):
    count = struct.unpack_from(">H", font, cmap + 2)[0]
    for index in range(count):
        table = cmap + struct.unpack_from(">I", font, cmap + 8 + 8 * index)[0]
        if struct.unpack_from(">H", font, table)[0] == 4:
            return table
    sys.exit("This font has no basic letter map.")


def glyph_of(font, table, letter):
    span = struct.unpack_from(">H", font, table + 6)[0]
    for at in range(0, span, 2):
        if letter > struct.unpack_from(">H", font, table + 14 + at)[0]:
            continue
        first = struct.unpack_from(">H", font, table + 16 + span + at)[0]
        shift = struct.unpack_from(">H", font, table + 16 + 2 * span + at)[0]
        place = table + 16 + 3 * span + at
        offset = struct.unpack_from(">H", font, place)[0]
        if offset == 0:
            return (letter + shift) & 0xFFFF
        return struct.unpack_from(">H", font, place + offset + 2 * (letter - first))[0]
    sys.exit(f"This font has no {chr(letter)}.")


def main(source, pixel, target):
    with open(source, "rb") as file:
        font = bytearray(file.read())
    at = table_offsets(font)
    letters = basic_letter_map(font, at["cmap"])
    places = [at["hmtx"] + 4 * glyph_of(font, letters, letter) for letter in DIGITS]
    widest = max(struct.unpack_from(">H", font, place)[0] for place in places)
    for place in places:
        width, left = struct.unpack_from(">Hh", font, place)
        pixels = (widest - width) // int(pixel) // 2
        struct.pack_into(">Hh", font, place, widest, left + pixels * int(pixel))
    with open(target, "wb") as file:
        file.write(font)


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
