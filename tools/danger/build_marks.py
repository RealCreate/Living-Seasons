#!/usr/bin/env python3
"""Paints how a mob with the mark of a dragon turns: cracks in its skin with burnt edges, and light in them, which the game tints.

There are six steps. In the first there are a few cracks at the feet. With every step there are more of them, and they come
higher, but the mob's own skin stays between them and its face stays free. For that this has to know which part of a texture is how high on the body, so each shape has its own.
Run it from anywhere: python3 tools/danger/build_marks.py
"""
import math
import pathlib
import random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/dragon_mark"
FINE = 2  # pixels for each pixel of the mob's own texture
STEPS = 6
# How high the cracks have come at each step, and over which part of the body they go from none to all.
REACH = (0.36, 0.5, 0.75, 1.0, 1.35, 1.8)
FADE = 0.8
FACES = {"villager": (8, 11, 16, 18), "zombie": (9, 11, 15, 16), "piglin": (9, 10, 17, 16), "skeleton": (9, 11, 15, 16), "rags": (9, 11, 15, 16), "enderman": (8, 11, 16, 14), "spider": (40, 12, 48, 19)}

# For each shape: the height of its texture, how tall it is, and its boxes: where they are in the texture, their size, and how high their top is.
SHAPES = {
    "zombie": (64, 32, [(0, 0, 8, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 4, 12, 4, 24), (32, 48, 4, 12, 4, 24), (0, 16, 4, 12, 4, 12), (16, 48, 4, 12, 4, 12)]),
    "piglin": (64, 32, [(0, 0, 10, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 4, 12, 4, 24), (32, 48, 4, 12, 4, 24), (0, 16, 4, 12, 4, 12), (16, 48, 4, 12, 4, 12)]),
    "skeleton": (32, 32, [(0, 0, 8, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 2, 12, 2, 24), (0, 16, 2, 12, 2, 12)]),
    "villager": (64, 34, [(0, 0, 8, 10, 8, 34), (16, 20, 8, 12, 6, 24), (0, 38, 8, 20, 6, 24), (44, 22, 4, 12, 4, 24), (0, 22, 4, 12, 4, 12)]),
    # What strays and bogged wear over their bones.
    "rags": (32, 32, [(0, 0, 8, 8, 8, 32), (16, 16, 8, 12, 4, 24), (40, 16, 4, 12, 4, 24), (0, 16, 4, 12, 4, 12)]),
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
                    out[(u + x, v + y)] = 0.9 * max(0, min(w, along)) / w
                elif y < d:
                    out[(u + x, v + y)] = (top if x < d + w else top - h) / tall
                else:
                    out[(u + x, v + y)] = (top - (y - d) - 0.5) / tall
    return height, out


def tear(rng, wide, long, wraps, opens, front=None):
    """Cracks that run up a side of the body and branch. For each pixel of one: how far the mob must have turned to show it."""
    def mark(x, y, when):
        if wraps:
            x %= wide
        if 0 <= x < wide and 0 <= y < long:
            opens[x, y] = min(opens.get((x, y), 9), when)

    count = max(1, round(wide / 8.5))
    order = list(range(count))
    rng.shuffle(order)
    if front:
        # The first one opens where you see it.
        first = order.index(0)
        seen = int((front[0] + front[1]) / 2 * count / wide)
        order[first], order[seen] = order[seen], order[first]
    for n in range(count):
        when = 0.04 + 0.8 * order[n] / count
        x, lean = int((n + 0.25 + 0.5 * rng.random()) * wide / count), rng.choice((-1, 1))
        next_turn, next_branch = rng.randint(1, 3), rng.randint(3, 6)
        for y in range(long - 1, -1, -1):
            mark(x, y, when)
            next_turn -= 1
            next_branch -= 1
            if next_turn <= 0:
                for _ in range(rng.choice((1, 1, 2))):
                    if not wraps and not 0 <= x + lean < wide:
                        lean = -lean
                    x += lean
                    mark(x, y, when)
                next_turn = rng.randint(1, 3)
                if rng.random() < 0.45:
                    lean = -lean
            if next_branch <= 0:
                bx, by, side, late = x, y, -lean, min(0.95, when + 0.2 + 0.4 * rng.random())
                for i in range(rng.randint(3, 7)):
                    bx += side
                    if rng.random() < 0.6:
                        by -= 1
                    mark(bx, by, late + 0.02 * i)
                next_branch = rng.randint(5, 9)


def cracks(rng, shape):
    out = {}
    for u, v, w, h, d, top in SHAPES[shape][2]:
        # The four sides are one band, so that cracks go around corners. Top and bottom are on their own.
        sides = [(u, v + d, 2 * (w + d), h, top is not None), (u + d, v, w, d, False), (u + d + w, v, w, d, False)]
        if top is None:
            sides[0:1] = [(u + d, v + d, w, h, False), (u + 2 * d + w, v + d, w, h, False)]
        for x0, y0, wide, long, wraps in sides:
            opens = {}
            if top is None:
                tear(rng, long * FINE, wide * FINE, False, opens)
                opens = {(y, x): when for (x, y), when in opens.items()}
            else:
                tear(rng, wide * FINE, long * FINE, wraps, opens, (d * FINE, (d + w) * FINE) if wraps else None)
            out.update({(x0 * FINE + x, y0 * FINE + y): when for (x, y), when in opens.items()})
    return out


def paint(shape):
    height, high = heights(shape)
    w, h = 64 * FINE, height * FINE
    opens = cracks(random.Random(5), shape)
    for i in range(STEPS):
        there = {}
        for (x, y), when in opens.items():
            up = high.get((x // FINE, y // FINE))
            if up is not None and not in_face(shape, x // FINE, y // FINE):
                turned = max(0, min(1, (REACH[i] - up) / FADE))
                if turned > when:
                    there[x, y] = turned
        core, halo, burnt = (Image.new("RGBA", (w, h)) for _ in range(3))
        for (mx, my) in high:
            for x in range(mx * FINE, (mx + 1) * FINE):
                for y in range(my * FINE, (my + 1) * FINE):
                    near, turned = min(((math.hypot(dx, dy), -there[x + dx, y + dy]) for dx in range(-2, 3) for dy in range(-2, 3) if (x + dx, y + dy) in there), default=(9, 0))
                    if near == 0:
                        core.putpixel((x, y), (255, 255, 255, 255))
                    # The skin is only burnt along the cracks, so that its own colors stay between them.
                    if near < 2.3:
                        halo.putpixel((x, y), (255, 255, 255, int(130 * (0.4 - 0.6 * turned) * (1 - near / 2.6))))
                        burnt.putpixel((x, y), (16, 12, 22, int(200 * (0.5 - 0.5 * turned) * (1 - near / 2.6))))
        if i == STEPS - 1 and shape in ("zombie", "skeleton", "rags", "piglin"):
            # At the end the eyes burn too.
            for eye in (9, 13):
                for x in range(eye * FINE, (eye + 2) * FINE):
                    for y in range(12 * FINE, 13 * FINE):
                        core.putpixel((x, y), (255, 255, 255, 255))
        for name, picture in (("burnt", burnt), ("core", core), ("halo", halo)):
            picture.save(OUT / f"{shape}_{name}_{i}.png")


def in_face(shape, x, y):
    """Eyes, nose and mouth stay as they are."""
    left, above, right, below = FACES[shape]
    return left <= x < right and above <= y < below


OUT.mkdir(parents=True, exist_ok=True)
for old in OUT.glob("*.png"):
    old.unlink()
for each in SHAPES:
    paint(each)
