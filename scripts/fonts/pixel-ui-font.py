"""Makes the Jersey 10 the normal screens use while the 16-bit look is on.

Usage: python3 scripts/fonts/pixel-ui-font.py <Jersey10-Regular.ttf> <out.ttf>

The letters are untouched. The em becomes 11 font pixels tall and the line 15, so the font takes the
same sizes as the app's other fonts, and a letter it lacks falls back to a system letter of the same
height.
"""

import struct
import sys

PIXEL = 75
EM = 11 * PIXEL
ASCENT = 12 * PIXEL
DESCENT = 3 * PIXEL


def table_offsets(font):
    count = struct.unpack_from(">H", font, 4)[0]
    entries = (struct.unpack_from(">4sIII", font, 12 + 16 * index) for index in range(count))
    return {tag.decode(): offset for tag, _, offset, _ in entries}


def main(source, target):
    with open(source, "rb") as file:
        font = bytearray(file.read())
    at = table_offsets(font)
    struct.pack_into(">H", font, at["head"] + 18, EM)
    struct.pack_into(">hhh", font, at["hhea"] + 4, ASCENT, -DESCENT, 0)
    struct.pack_into(">hhhHH", font, at["OS/2"] + 68, ASCENT, -DESCENT, 0, ASCENT, DESCENT)
    with open(target, "wb") as file:
        file.write(font)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
