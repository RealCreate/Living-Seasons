#!/usr/bin/env python3
"""Paints how a mob with the mark of a dragon turns: burnt skin, and light that breaks out of it, which the game tints.

There are six steps. In the first only the feet are burnt, and it fades out above them. With every step it climbs, until the
whole mob is covered. For that this has to know which part of a texture is how high on the body, so each shape has its own.
Run it from anywhere: python3 tools/danger/build_marks.py
"""
import math
import pathlib
import random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/dragon_mark"
FINE = 2  # pixels for each pixel of the mob's own texture
STEPS = 6
FADE = 0.3

# For each shape: the height of its texture, how tall it is, and its boxes: where they are in the texture, their size, and how high their top is.
SHAPES = {
    "zombie": (64, 32, [(0, 0, 8, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 4, 12, 4, 24), (32, 48, 4, 12, 4, 24), (0, 16, 4, 12, 4, 12), (16, 48, 4, 12, 4, 12)]),
    "piglin": (64, 32, [(0, 0, 10, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 4, 12, 4, 24), (32, 48, 4, 12, 4, 24), (0, 16, 4, 12, 4, 12), (16, 48, 4, 12, 4, 12)]),
    "skeleton": (32, 32, [(0, 0, 8, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 2, 12, 2, 24), (0, 16, 2, 12, 2, 12)]),
    "enderman": (32, 50, [(0, 0, 8, 8, 8, 50), (32, 16, 8, 12, 4, 42), (56, 0, 2, 30, 2, 36)]),
    # The legs of a spider lie flat: they burn from their tips to the body.
    "spider": (32, 20, [(32, 4, 8, 8, 8, 19), (0, 0, 6, 6, 6, 17), (0, 12, 10, 8, 12, 20), (18, 0, 16, 2, 2, None)]),
}


def heights(shape):
    """How high each pixel of a texture is on the body, from 0 to 1."""
    height, tall, boxes = SHAPES[shape]
    out = {}
    for u, v, w, h, d, top in boxes:
        for y in range(d + h):
            for x in range(2 * (w + d)):
                if y < d and not d <= x < d + 2 * w:
                    continue
                if top is None:
                    along = x - d if x < d + w else (x - d - w if y < d else 2 * (w + d) - 1 - x)
                    if y >= d and x < d:
                        along = 0
                    elif y >= d and d + w <= x < 2 * d + w:
                        along = w
                    out[(u + x, v + y)] = 0.5 * max(0, min(w, along)) / w
                elif y < d:
                    out[(u + x, v + y)] = (top if x < d + w else top - h) / tall
                else:
                    out[(u + x, v + y)] = (top - (y - d) - 0.5) / tall
    return height, out


def paint(shape):
    height, high = heights(shape)
    w, h = 64 * FINE, height * FINE
    rng = random.Random(21)
    # Cracks run where two of these places are equally far. The third number says how early a crack opens there.
    places = [(rng.random() * w, rng.random() * h, rng.random()) for _ in range(w * h // 80)]
    pictures = {(name, i): Image.new("RGBA", (w, h)) for name in ("burnt", "core", "halo") for i in range(STEPS)}
    for y in range(h):
        for x in range(w):
            up = high.get((x // FINE, y // FINE))
            if up is None:
                continue
            mx, my = x // FINE, y // FINE
            face = shape != "spider" and 8 <= mx < 16 and 8 <= my < 16
            (a, sa), (b, sb) = sorted((math.hypot(x - px, y - py), s) for px, py, s in places)[:2]
            gap, early, grain = b - a, (sa + sb) / 2, rng.random()
            for i in range(STEPS):
                reach = 0.22 + (1 + FADE - 0.22) * i / (STEPS - 1)
                there = max(0, min(1, (reach - up) / FADE))
                if there == 0:
                    continue
                pictures["burnt", i].putpixel((x, y), (16, 12, 22, int((75 if face else 165) * min(1, there * 1.3) * (0.85 + 0.15 * grain))))
                if face and 10 <= my < 15 or early < 0.55 * (1 - there) + 0.12:
                    continue
                width = 0.35 + 0.65 * there  # thin at the top, wide at the feet
                if gap < 0.95 * width:
                    pictures["core", i].putpixel((x, y), (255, 255, 255, 255))
                if gap < 2.5 * width:
                    pictures["halo", i].putpixel((x, y), (255, 255, 255, int(235 * there * (1 - gap / (2.5 * width)) ** 0.7)))
    if shape != "spider" and shape != "enderman":
        # At the end the eyes burn too.
        for i in range(STEPS - 2, STEPS):
            for eye in (9, 13):
                for x in range(eye * FINE, (eye + 2) * FINE):
                    for y in range(12 * FINE, 13 * FINE):
                        pictures["core", i].putpixel((x, y), (255, 255, 255, 255))
    for (name, i), picture in pictures.items():
        picture.save(OUT / f"{shape}_{name}_{i}.png")


OUT.mkdir(parents=True, exist_ok=True)
for old in OUT.glob("*.png"):
    old.unlink()
for each in SHAPES:
    paint(each)
