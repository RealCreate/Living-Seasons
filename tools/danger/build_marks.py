#!/usr/bin/env python3
"""Paints the scales of mobs with the mark of a dragon: grey scales and white light between them, which the game tints.

They go over the mob's own skin, whatever it is. Mobs with a texture of 64 by 32 get their own, or the scales would be squashed.
Run it from anywhere: python3 tools/danger/build_marks.py
"""
import pathlib
import random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/dragon_mark"
# One scale, 4 by 3 pixels, light where it bends out. 0 is the gap where the light comes through.
SCALE = [[0, 225, 205, 0], [225, 190, 165, 130], [0, 150, 120, 0]]


def smooth(seed, step):
    """Soft noise from 0 to 1."""
    rng = random.Random(seed)
    grid = [[rng.random() for _ in range(64 // step + 2)] for _ in range(64 // step + 2)]

    def at(x, y):
        i, j, u, v = x // step, y // step, (x % step) / step, (y % step) / step
        return (grid[j][i] * (1 - u) + grid[j][i + 1] * u) * (1 - v) + (grid[j + 1][i] * (1 - u) + grid[j + 1][i + 1] * u) * v
    return at


def paint(height, suffix):
    scales, glow = Image.new("RGBA", (64, height)), Image.new("RGBA", (64, height))
    where, shade = smooth(5, 6), random.Random(8)
    for y in range(height):
        for x in range(64):
            # Scales grow in patches, and skin stays between them.
            if where(x, y) < 0.44:
                continue
            row = y // 3
            grey = SCALE[y % 3][(x + 2 * (row % 2)) % 4]
            if grey:
                g = max(0, min(255, grey + shade.randint(-12, 12)))
                scales.putpixel((x, y), (g, g, g, 255))
            else:
                glow.putpixel((x, y), (255, 255, 255, 235))
    # The face stays free, with eyes that burn.
    for y in range(8, 16):
        for x in range(8, 16):
            if y > 10:
                scales.putpixel((x, y), (0, 0, 0, 0))
                glow.putpixel((x, y), (0, 0, 0, 0))
    for x in (9, 10, 13, 14):
        glow.putpixel((x, 12), (255, 255, 255, 255))
    scales.save(OUT / f"scales{suffix}.png")
    glow.save(OUT / f"glow{suffix}.png")


OUT.mkdir(parents=True, exist_ok=True)
paint(64, "")
paint(32, "_flat")
horn = Image.new("RGBA", (8, 8))
for y in range(8):
    for x in range(8):
        g = 235 - 45 * (y % 3 == 2) - 8 * x
        horn.putpixel((x, y), (g, g, g, 255))
horn.save(OUT / "horn.png")
