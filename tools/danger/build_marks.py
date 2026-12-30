#!/usr/bin/env python3
"""Paints the cracks on mobs with the mark of a dragon: burnt skin, and light that breaks out of it, which the game tints.

There are four steps, from the first cracks to cracks all over. They go over the mob's own skin, whatever it is. Mobs with a
texture of 64 by 32 get their own, or the cracks would be squashed.
Run it from anywhere: python3 tools/danger/build_marks.py
"""
import math
import pathlib
import random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/dragon_mark"
FINE = 2  # pixels for each pixel of the mob's own texture
STEPS = [0.62, 0.47, 0.3, 0.0]


def paint(height, suffix):
    w, h = 64 * FINE, height * FINE
    rng = random.Random(21)
    # Cracks run where two of these places are equally far. The third number says how early a crack opens there.
    places = [(rng.random() * w, rng.random() * h, rng.random()) for _ in range(w * h // 80)]
    burnt = Image.new("RGBA", (w, h))
    core = [Image.new("RGBA", (w, h)) for _ in STEPS]
    halo = [Image.new("RGBA", (w, h)) for _ in STEPS]
    for y in range(h):
        for x in range(w):
            mx, my = x // FINE, y // FINE
            if mx >= 32 and my < 16:
                continue  # the hat over the head, or the head of a spider with its eyes
            face = 8 <= mx < 16 and 8 <= my < 16
            (a, sa), (b, sb) = sorted((math.hypot(x - px, y - py), s) for px, py, s in places)[:2]
            gap, early = b - a, (sa + sb) / 2
            burnt.putpixel((x, y), (16, 12, 22, (70 if face else 150) + rng.randint(-12, 12)))
            if face and 10 <= my < 15:
                continue  # it keeps its eyes and mouth
            for i, least in enumerate(STEPS):
                if early < least:
                    continue
                open_by = min(1, 0.45 + (early - least) * 2.2 + 0.12 * i)  # a new crack is thin, and widens
                if gap < 0.95 * open_by:
                    core[i].putpixel((x, y), (255, 255, 255, 255))
                if gap < 2.5 * open_by:
                    halo[i].putpixel((x, y), (255, 255, 255, int(235 * (1 - gap / (2.5 * open_by)) ** 0.7)))
    for i in range(len(STEPS)):
        # Eyes that burn.
        for eye in (9, 13):
            for x in range(eye * FINE, (eye + 2) * FINE):
                for y in range(12 * FINE, 13 * FINE):
                    core[i].putpixel((x, y), (255, 255, 255, 255))
        core[i].save(OUT / f"core{suffix}_{i}.png")
        halo[i].save(OUT / f"halo{suffix}_{i}.png")
    burnt.save(OUT / f"burnt{suffix}.png")


OUT.mkdir(parents=True, exist_ok=True)
paint(64, "")
paint(32, "_flat")
