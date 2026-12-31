#!/usr/bin/env python3
"""Makes the 16-bit look's menu sounds, app/src/main/res/raw/blip_*.ogg, from the notes below.

Usage: pixel-blips.py

Needs ffmpeg on the PATH."""

import array
import math
import pathlib
import subprocess
import sys
import tempfile
import wave

RATE = 44100
PEAK = 0.32
ATTACK = 0.002
OUT = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/raw"


def square(phase, duty=0.5):
    return 1.0 if phase % 1 < duty else -1.0


def pulse(phase):
    return square(phase, 0.25)


def triangle(phase):
    return 4 * abs(phase % 1 - 0.5) - 1


# Each note: when it starts, how long it lasts, its pitch, the pitch it slides to, its shape, its level.
SOUNDS = {
    "blip_move": [(0, 0.035, 740, 740, square, 0.55)],
    "blip_ok": [(0, 0.055, 660, 660, square, 0.8), (0.055, 0.1, 990, 990, square, 0.8)],
    "blip_back": [(0, 0.09, 520, 260, square, 0.7)],
    "blip_open": [(0, 0.14, 300, 760, triangle, 1.2)],
    "blip_close": [(0, 0.12, 700, 280, triangle, 1.2)],
    "blip_bump": [(0, 0.06, 130, 110, square, 0.9)],
    "blip_page": [(0, 0.1, 420, 840, pulse, 0.65)],
    "blip_switch": [(0, 0.03, 880, 880, pulse, 0.6), (0.03, 0.04, 1175, 1175, pulse, 0.6)],
    "blip_coin": [(0, 0.06, 988, 988, square, 0.7), (0.06, 0.26, 1319, 1319, square, 0.7)],
    "blip_drop": [(0, 0.07, 660, 660, pulse, 0.7), (0.07, 0.12, 440, 330, pulse, 0.7)],
    "blip_fetch": [(0, 0.06, 392, 392, pulse, 0.7), (0.06, 0.06, 523, 523, pulse, 0.7), (0.12, 0.1, 659, 659, pulse, 0.7)],
    "blip_got_it": [
        (0, 0.08, 523, 523, square, 0.7),
        (0.08, 0.08, 659, 659, square, 0.7),
        (0.16, 0.08, 784, 784, square, 0.7),
        (0.24, 0.3, 1047, 1047, square, 0.7),
        (0.24, 0.3, 523, 523, triangle, 0.6),
    ],
    "blip_start": [
        (0, 0.09, 392, 392, square, 0.7),
        (0.09, 0.09, 587, 587, square, 0.7),
        (0.18, 0.09, 784, 784, square, 0.7),
        (0.27, 0.28, 1175, 1175, square, 0.7),
        (0, 0.55, 98, 196, triangle, 0.8),
    ],
}


def add_note(samples, note):
    start, length, pitch, end_pitch, shape, level = note
    first = int(start * RATE)
    count = int(length * RATE)
    phase = 0.0
    for index in range(count):
        share = index / count
        phase += pitch * (end_pitch / pitch) ** share / RATE
        rise = min(1.0, index / (ATTACK * RATE))
        samples[first + index] += shape(phase) * level * rise * (1 - share) ** 1.2


def rendered(notes):
    length = max(start + duration for start, duration, *_ in notes)
    samples = [0.0] * (int(length * RATE) + RATE // 50)
    for note in notes:
        add_note(samples, note)
    top = max(max(abs(value) for value in samples), 1.0)
    return array.array("h", (int(math.copysign(min(abs(value) / top, 1.0), value) * PEAK * 32767) for value in samples))


def main():
    with tempfile.TemporaryDirectory() as folder:
        for name, notes in SOUNDS.items():
            source = pathlib.Path(folder) / f"{name}.wav"
            with wave.open(str(source), "wb") as file:
                file.setnchannels(1)
                file.setsampwidth(2)
                file.setframerate(RATE)
                file.writeframes(rendered(notes).tobytes())
            command = ["ffmpeg", "-v", "error", "-y", "-i", str(source), "-c:a", "libvorbis", "-q:a", "4"]
            subprocess.run([*command, "-map_metadata", "-1", "-bitexact", str(OUT / f"{name}.ogg")], check=True)
            print(name)


if __name__ == "__main__":
    sys.exit(main())
