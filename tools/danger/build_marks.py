#!/usr/bin/env python3
"""Paints the scales of mobs with the mark of a dragon: grey scales, and white light that breaks out around them. The game tints both.

They go over the mob's own skin, whatever it is. Mobs with a texture of 64 by 32 get their own, or the scales would be squashed.
Run it from anywhere: python3 tools/danger/build_marks.py
"""
import pathlib
import random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/dragon_mark"
FINE = 2  # pixels for each pixel of the mob's own texture
# One scale, round at the bottom, light at the top where it bends out. The rows of scales overlap by half a scale.
SCALE = ["abba", "bccb", "cddc", ".ee."]
GREY = {"a": 175, "b": 250, "c": 205, "d": 150, "e": 95}


def smooth(seed, step):
    """Soft noise from 0 to 1."""
    rng = random.Random(seed)
    grid = [[rng.random() for _ in range(40)] for _ in range(40)]

    def at(x, y):
        i, j, u, v = int(x // step), int(y // step), (x % step) / step, (y % step) / step
        u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
        return (grid[j][i] * (1 - u) + grid[j][i + 1] * u) * (1 - v) + (grid[j + 1][i] * (1 - u) + grid[j + 1][i + 1] * u) * v
    return at


def bare(x, y):
    """The face, and the hat over the head, which would hide it. In pixels of the mob's own texture."""
    return 8 <= x < 16 and 9 <= y < 16 or x >= 32 and y < 16


def paint(height, suffix):
    size = (64 * FINE, height * FINE)
    scales, glow = Image.new("RGBA", size), Image.new("RGBA", size)
    where, shade = smooth(11, 7 * FINE), random.Random(8)
    covered = set()
    for row in range(size[1] // 3 + 1):
        for col in range(-1, size[0] // 4 + 1):
            left, top, tone = col * 4 + 2 * (row % 2), row * 3, shade.randint(-22, 14)
            cx, cy = left + 2, top + 1
            if not (0 <= cx < size[0] and cy < size[1]) or bare(cx / FINE, cy / FINE) or where(cx, cy) < 0.5:
                continue
            for dy, line in enumerate(SCALE):
                for dx, c in enumerate(line):
                    x, y = left + dx, top + dy
                    if c != "." and 0 <= x < size[0] and y < size[1] and not bare(x / FINE, y / FINE):
                        g = max(0, min(255, GREY[c] + tone))
                        scales.putpixel((x, y), (g, g, g, 255))
                        covered.add((x, y))
    for y in range(size[1]):
        for x in range(size[0]):
            # Light along the edge of every patch, and in a crack here and there within.
            near = any((x + dx, y + dy) in covered for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if (x, y) not in covered and near and not bare(x / FINE, y / FINE):
                glow.putpixel((x, y), (255, 255, 255, 230))
            elif (x, y) in covered and scales.getpixel((x, y))[0] < 90 and where(x, y) > 0.62:
                glow.putpixel((x, y), (255, 255, 255, 170))
    # Eyes that burn.
    for eye in (9, 13):
        for x in range(eye * FINE, (eye + 2) * FINE):
            for y in range(12 * FINE, 13 * FINE):
                glow.putpixel((x, y), (255, 255, 255, 255))
    scales.save(OUT / f"scales{suffix}.png")
    glow.save(OUT / f"glow{suffix}.png")


OUT.mkdir(parents=True, exist_ok=True)
paint(64, "")
paint(32, "_flat")
horn = Image.new("RGBA", (8, 8))
for y in range(8):
    for x in range(8):
        g = 240 - 70 * (y % 4 == 3) - 25 * (y % 4 == 2) - 10 * abs(x - 3)
        horn.putpixel((x, y), (g, g, g, 255))
horn.save(OUT / "horn.png")
