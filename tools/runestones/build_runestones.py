#!/usr/bin/env python3
"""Builds everything about the runestones that is not code: shapes, textures, runes, particles, recipes, loot and names.

Run from anywhere: python3 tools/runestones/build_runestones.py   (needs Pillow and numpy)
All of it is drawn here from code. Each stone is a stack of boxes (SHAPES), and every face of every box gets its own piece of a
texture, painted by where it is in space, so that wear, moss, creepers and snow run on around corners.
Positions of the glowing runes must match RunestoneRenderer.java, box sizes RuneKind.java.
"""
import json
import zlib
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = ROOT / "assets/livingseasons"
DATA = ROOT / "data/livingseasons"

# --- Shapes: (from, to), in sixteenths of a block, from the ground up. ---


def slab(width, y0, y1):
    a = 8 - width / 2
    return (a, y0, a), (16 - a, y1, 16 - a)


def crown(width, y0, rim, middle, corner, thick=2):
    """A ring with a point on every corner and in the middle of every side."""
    a, b = 8 - width // 2, 8 + width // 2
    out = [((a, y0, a), (b, rim, a + thick)), ((a, y0, b - thick), (b, rim, b)),
           ((a, y0, a + thick), (a + thick, rim, b - thick)), ((b - thick, y0, a + thick), (b, rim, b - thick))]
    for x in (a, b - thick):
        for z in (a, b - thick):
            out.append(((x, rim, z), (x + thick, corner, z + thick)))
    m = 8 - thick // 2 if thick % 2 == 0 else 6.5
    for s in (a, b - thick):
        out.append(((m, rim, s), (m + thick, middle, s + thick)))
        out.append(((s, rim, m), (s + thick, middle, m + thick)))
    return out


def columns(width, y0, y1, thick):
    a, b = 8 - width // 2, 8 + width // 2
    return [((x, y0, z), (x + thick, y1, z + thick)) for x in (a, b - thick) for z in (a, b - thick)]


SHAPES = {
    "runestone": [slab(16, 0, 3), slab(14, 3, 4), slab(12, 4, 9), slab(10, 9, 10), slab(8, 10, 19), slab(10, 19, 20), slab(12, 20, 25),
                  slab(14, 25, 27)] + crown(12, 27, 29, 31, 32),
    "great_runestone": [slab(22, 0, 3), slab(18, 3, 6), slab(16, 6, 7), slab(14, 7, 12), slab(12, 12, 13), slab(8, 13, 32)] + columns(12, 13, 32, 2)
                       + [slab(12, 32, 33), slab(14, 33, 38), slab(18, 38, 40)] + crown(16, 40, 43, 46, 48),
    "wayshrine": [slab(12, 0, 2), slab(10, 2, 4), slab(6, 4, 10), slab(10, 10, 12)] + columns(8, 12, 18, 2)
                 + [slab(12, 18, 20), slab(8, 20, 22), slab(4, 22, 24), slab(2, 24, 26)],
}
HEIGHT = {"runestone": 2, "great_runestone": 3, "wayshrine": 2}
SHEET = {"runestone": 128, "great_runestone": 128, "wayshrine": 128}

# Bands of small runes: kind -> (width of the drum, lowest row, how many runes, gap).
BANDS = {"runestone": ((12, 5, 3, 1), (12, 21, 3, 1)), "great_runestone": ((14, 8, 3, 2), (14, 34, 3, 2)), "wayshrine": ()}
# Runes one above the other on the narrow middle: (width, lowest row).
SINGLES = {"runestone": (), "great_runestone": ((8, 14), (8, 28)), "wayshrine": ((6, 5),)}
# Where the sign of the season sits: (width, lowest row).
SIGIL = {"runestone": (8, 11), "great_runestone": (8, 19), "wayshrine": None}

# --- Stones: dark to light, what grows or lies on them, what breaks off, what they are made from. ---

STONES = {
    "stone": (((62, 62, 66), (86, 87, 90), (108, 109, 111), (128, 129, 129), (147, 148, 146), (170, 171, 167)), None, "minecraft:block/stone", "minecraft:stone_bricks"),
    "mossy": (((54, 58, 52), (76, 81, 72), (98, 103, 92), (118, 123, 110), (138, 142, 127), (162, 166, 149)), "moss", "minecraft:block/mossy_cobblestone", "minecraft:mossy_stone_bricks"),
    "frosted": (((68, 84, 104), (94, 112, 134), (120, 139, 160), (146, 165, 184), (174, 192, 208), (208, 222, 233)), "frost", "minecraft:block/packed_ice", "minecraft:packed_ice"),
    "sandstone": (((138, 108, 64), (168, 137, 86), (194, 164, 108), (214, 186, 130), (229, 205, 152), (242, 224, 180)), "dust", "minecraft:block/sandstone_top", "minecraft:cut_sandstone"),
    "red_sandstone": (((104, 48, 18), (134, 66, 24), (162, 84, 32), (184, 100, 42), (204, 120, 58), (224, 146, 84)), "dust", "minecraft:block/red_sandstone_top", "minecraft:cut_red_sandstone"),
    "deepslate": (((34, 34, 40), (50, 50, 57), (66, 66, 74), (83, 83, 91), (102, 102, 110), (128, 128, 137)), None, "minecraft:block/deepslate", "minecraft:deepslate_bricks"),
    "blackstone": (((20, 16, 22), (34, 28, 36), (48, 41, 50), (62, 54, 64), (79, 70, 82), (104, 92, 106)), "gilt", "minecraft:block/blackstone", "minecraft:polished_blackstone_bricks"),
    "basalt": (((44, 44, 50), (60, 60, 67), (76, 77, 84), (94, 95, 101), (114, 115, 120), (142, 143, 146)), "ember", "minecraft:block/basalt_top", "minecraft:polished_basalt"),
    "crimson": (((34, 14, 18), (52, 22, 27), (70, 31, 36), (88, 42, 47), (108, 56, 60), (134, 76, 78)), "crimson", "minecraft:block/nether_bricks", "minecraft:red_nether_bricks"),
    "warped": (((18, 26, 32), (28, 40, 47), (39, 55, 62), (51, 71, 78), (67, 90, 96), (92, 118, 122)), "warped", "minecraft:block/warped_wart_block", "minecraft:warped_planks"),
    "end_stone": (((140, 134, 92), (168, 164, 116), (192, 189, 138), (211, 209, 158), (226, 226, 178), (241, 242, 204)), None, "minecraft:block/end_stone", "minecraft:end_stone_bricks"),
    "purpur": (((92, 58, 92), (122, 82, 122), (148, 106, 148), (170, 128, 170), (190, 150, 190), (214, 180, 214)), "chorus", "minecraft:block/purpur_block", "minecraft:purpur_block"),
}
STONE_NAMES = {"stone": "", "mossy": "Mossy ", "frosted": "Frosted ", "sandstone": "Sandstone ", "red_sandstone": "Red Sandstone ", "deepslate": "Deepslate ",
               "blackstone": "Blackstone ", "end_stone": "End Stone ", "basalt": "Basalt ", "crimson": "Crimson ", "warped": "Warped ", "purpur": "Purpur "}
KIND_NAMES = {"runestone": "Runestone", "great_runestone": "Great Runestone", "wayshrine": "Wayshrine"}

# --- Runes. Our own signs, not a real alphabet. ---

RUNES = [g.split("/") for g in (
    "#.#/##./#.#", "##./#.#/#..", ".#./###/#.#", "#.#/.#./.#.", "#../##./#.#", "###/.#./#.#", "#.#/###/..#", ".##/#../.##", "#.#/.#./#.#", "##./.#./.##", "#.#/#.#/.#.", ".#./#.#/###")]
SIGILS = [g.split("/") for g in (
    ".......|##...##|###.###|.##.##.|..###..|...#...|...#...", "#..#..#|.#...#.|..###..|#.###.#|..###..|.#...#.|#..#..#",
    "...#...|..###..|.##.##.|##.#.##|.#.#.#.|..###..|...#...", "#..#..#|.#.#.#.|..###..|###.###|..###..|.#.#.#.|#..#..#")]
SIGILS = [g[0].split("|") for g in SIGILS]


def strip(kind, band):
    width, _, count, gap = BANDS[kind][band]
    out = np.zeros((3, width), bool)
    x = (width - (count * 3 + (count - 1) * gap)) // 2
    first = {"runestone": 0, "great_runestone": 6}[kind] + band * 3
    for i in range(count):
        out[:, x:x + 3] = [[c == "#" for c in row] for row in RUNES[(first + i) % len(RUNES)]]
        x += 3 + gap
    return out


# --- Noise that depends only on the place, so that neighbouring faces fit together. ---


def rand(x, y, z, seed):
    return zlib.crc32(np.array([x, y, z, seed], np.int32).tobytes()) / 2 ** 32


def noise(p, scale, seed):
    q = [v / scale for v in p]
    i = [int(np.floor(v)) for v in q]
    f = [v - n for v, n in zip(q, i)]
    f = [v * v * (3 - 2 * v) for v in f]
    out = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                w = (f[0] if a else 1 - f[0]) * (f[1] if b else 1 - f[1]) * (f[2] if c else 1 - f[2])
                out += w * rand(i[0] + a, i[1] + b, i[2] + c, seed)
    return out


# --- Faces ---

FACES = ("north", "east", "south", "west", "up", "down")


def face_size(lo, hi, face):
    w, h, d = (int(round(b - a)) for a, b in zip(lo, hi))
    return (w, d) if face in ("up", "down") else (d, h) if face in ("east", "west") else (w, h)


def place(lo, hi, face, u, v):
    """Where the middle of a texel is in space, with v going down."""
    if face == "up":
        return lo[0] + u + .5, hi[1], lo[2] + v + .5
    if face == "down":
        return lo[0] + u + .5, lo[1], hi[2] - v - .5
    y = hi[1] - v - .5
    return {"north": (hi[0] - u - .5, y, lo[2]), "south": (lo[0] + u + .5, y, hi[2]),
            "east": (hi[0], y, hi[2] - u - .5), "west": (lo[0], y, lo[2] + u + .5)}[face]


def covered(shape, index, face, p):
    """Is this texel hidden behind another box?"""
    n = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}[face]
    q = [a + b * .25 for a, b in zip(p, n)]
    return any(i != index and all(l < c < h for l, c, h in zip(lo, q, hi)) for i, (lo, hi) in enumerate(shape))


def split(shape):
    """Boxes cut where one block ends and the next begins."""
    out = []
    for i, (lo, hi) in enumerate(shape):
        y = lo[1]
        while y < hi[1]:
            top = min(hi[1], (y // 16 + 1) * 16)
            out.append((i, (lo[0], y, lo[2]), (hi[0], top, hi[2])))
            y = top
    return out


def layout(kind):
    """Gives every visible face a place on the sheet: list of (box, whole lo, whole hi, face, part lo, part hi, x, y, w, h)."""
    shape = SHAPES[kind]
    items = []
    for i, lo, hi in split(shape):
        for face in FACES:
            w, h = face_size(lo, hi, face)
            if (face == "up" and hi[1] != shape[i][1][1]) or (face == "down" and (lo[1] != shape[i][0][1])):
                continue
            if all(covered(shape, i, face, place(lo, hi, face, u, v)) for u in range(w) for v in range(h)):
                continue
            items.append([i, face, lo, hi, w, h])
    items.sort(key=lambda it: (-it[5], -it[4]))
    size, x, y, row, out = SHEET[kind], 0, 0, 0, []
    for i, face, lo, hi, w, h in items:
        if x + w > size:
            x, y, row = 0, y + row, 0
        out.append((i, face, lo, hi, x, y, w, h))
        x, row = x + w, max(row, h)
        assert y + row <= size, (kind, "sheet too small")
    return out


def carved(kind):
    """Which spots of a side carry a rune, as {(half width, row, column from the left)}."""
    out = set()
    for b, (width, y, _, _) in enumerate(BANDS[kind]):
        s = strip(kind, b)
        out |= {(width // 2, y + 2 - r, c) for r in range(3) for c in range(width) if s[r, c]}
    for n, (width, y) in enumerate(SINGLES[kind]):
        g = RUNES[(n * 5 + 2) % len(RUNES)]
        left = width // 2 - 1.5
        out |= {(width // 2, y + 2 - r, int(left) + c) for r in range(3) for c in range(3) if g[r][c] == "#"}
    return out


def paint_stone(kind, stone, faces):
    tones, growth, _, _ = STONES[stone]
    seed = zlib.crc32((stone + kind).encode()) % 1000
    shape, size = SHAPES[kind], SHEET[kind]
    im = np.zeros((size, size, 4), np.uint8)
    im[:] = (*tones[2], 255)
    runes = carved(kind)
    top = max(hi[1] for _, hi in shape)
    for i, face, lo, hi, x0, y0, w, h in faces:
        wlo, whi = shape[i]
        for v in range(h):
            for u in range(w):
                p = place(lo, hi, face, u, v)
                t = 2.55 + (noise(p, 3.2, seed) - .5) * 2.3 + (rand(*(int(np.floor(c)) for c in p), seed + 1) - .5) * .8
                if face == "up":
                    t += .75
                    if u in (0, w - 1) or v in (0, h - 1):
                        t += .5
                elif face == "down":
                    t -= 1.5
                else:
                    tall = whi[1] - wlo[1]
                    if p[1] > whi[1] - 1:
                        t += 1.15
                    elif p[1] < wlo[1] + 1 and tall > 1:
                        t -= 1.05
                    if tall > 2 and w > 3:
                        t += .5 if u == 0 else -.6 if u == w - 1 else 0
                    # Under a ledge lies its shadow.
                    if covered(shape, i, "up", (p[0], whi[1], p[2])) or p[1] < whi[1] - 1:
                        n = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[face]
                        for reach in (1, 2):
                            q = (p[0] + n[0] * .6, p[1] + reach, p[2] + n[1] * .6)
                            if any(all(a < c < b for a, c, b in zip(l, q, g)) for l, g in shape):
                                t -= 1.1 if reach == 1 else .5
                                break
                    # The narrow middle is worn smooth around the sign of the season, in a shallow round hollow.
                    if SIGIL[kind] and w == 8 and SIGIL[kind][1] - 1 <= p[1] <= SIGIL[kind][1] + 8:
                        r = np.hypot(u - 3.5, p[1] - SIGIL[kind][1] - 3.5)
                        t += -.95 if r < 3.9 else .35
                # Chips and cracks.
                if rand(int(p[0]), int(p[1]), int(p[2]), seed + 7) > .985:
                    t -= 1.4
                if face not in ("up", "down") and (w // 2, int(np.floor(p[1])), u) in runes and whi[0] - wlo[0] == w:
                    t = .2
                col = np.array(tones[int(np.clip(round(t), 0, 5))], float)
                if growth and t != .2:
                    col = grow(growth, col, p, face, shape, i, top, seed)
                im[y0 + v, x0 + u] = (*np.clip(col, 0, 255).astype(int), 255)
    return Image.fromarray(im)


MOSS = ((52, 74, 30), (70, 96, 38), (89, 118, 46), (112, 140, 58))
ICE = ((186, 208, 226), (214, 230, 241), (236, 245, 250), (250, 253, 255))


def shade(tones, p, seed):
    return tones[int(rand(*(int(np.floor(c)) for c in p), seed) * len(tones))]


def ledge(p, face, shape, i):
    """How far below the upper edge of its box a spot is, 0 on top."""
    return 0 if face == "up" else 99 if face == "down" else shape[i][1][1] - p[1]


def drips(p, face, shape, i, seed, least, most):
    """Things that lie on ledges and hang over their edge by a different length everywhere."""
    d = ledge(p, face, shape, i)
    return d < least + (most - least) * rand(int(np.floor(p[0])), i, int(np.floor(p[2])), seed)


def grow(growth, col, p, face, shape, i, top, seed):
    n = noise(p, 4.2, seed + 3)
    if growth == "moss":
        low = max(0, 1 - p[1] / 11)
        if (n > .4 and drips(p, face, shape, i, seed + 4, .2, 2.6)) or n + low * .45 > .82:
            return np.array(shade(MOSS, p, seed + 5), float)
    elif growth == "frost":
        if n > .38 and drips(p, face, shape, i, seed + 4, .2, 1.8) or n > .8:
            return np.array(shade(ICE[:3], p, seed + 5), float)
    elif growth == "dust":
        low = max(0, 1 - p[1] / 6)
        if face != "down" and n * .5 + low * .6 > .72:
            return col + 14
        # Layers, as in a real bed of sandstone.
        if face not in ("up", "down") and int(p[1]) % 5 == 2 and n > .35:
            return col * .9
    elif growth == "gilt":
        if n > .72 and rand(int(p[0]), int(p[1]), int(p[2]), seed + 6) > .55:
            return np.array(((196, 140, 38), (236, 190, 74), (142, 92, 22))[int(p[0] + p[1] + p[2]) % 3], float)
    elif growth == "ember":
        # Glowing seams, brightest near the ground.
        if abs(noise(p, 4.6, seed + 6) - .5) < .035 + max(0, .03 - p[1] * .002) and face != "down":
            return np.array(shade(((224, 92, 24), (250, 148, 42), (170, 52, 16)), p, seed + 5), float)
    elif growth in NYLIUM:
        if (n > .36 and drips(p, face, shape, i, seed + 4, .2, 2.2)) or n > .82:
            return np.array(shade(NYLIUM[growth], p, seed + 5), float)
    elif growth == "chorus":
        if n > .7 and rand(int(p[0]), int(p[1]), int(p[2]), seed + 6) > .5:
            return np.array(shade(((236, 214, 236), (92, 58, 92), (124, 74, 130)), p, seed + 5), float)
    return col


NYLIUM = {"crimson": ((104, 14, 20), (134, 22, 28), (166, 34, 36), (190, 58, 48)), "warped": ((18, 92, 88), (24, 120, 112), (34, 148, 134), (64, 180, 160))}

IVY = {
    "green": ((38, 72, 28), (52, 94, 34), (70, 118, 42), (92, 142, 54)),
    "bloom": ((58, 104, 38), (78, 132, 48), (102, 158, 60), (130, 184, 78)),
    "leaves": ((74, 18, 26), (104, 24, 30), (134, 32, 34), (164, 48, 38)),
}
STEM = (74, 54, 34)
BLOSSOM = ((255, 246, 250), (250, 196, 218), (238, 140, 184), (255, 226, 120))


def paint_dress(kind, dress, faces):
    """What the season puts on a stone: a creeper that greens, blooms and turns red, or snow."""
    shape, size = SHAPES[kind], SHEET[kind]
    im = np.zeros((size, size, 4), np.uint8)
    top = max(hi[1] for _, hi in shape)
    # The creeper climbs around the stone in three strands.
    strands = ((.6, .13, 1.0, 5), (2.9, -.11, .8, 9), (4.7, .09, .55, 13))
    for i, face, lo, hi, x0, y0, w, h in faces:
        for v in range(h):
            for u in range(w):
                p = place(lo, hi, face, u, v)
                cell = tuple(int(np.floor(c)) for c in p)
                r = rand(*cell, 77)
                if dress == "snow":
                    if face == "down" or (face != "up" and not drips(p, face, shape, i, 31, .0, 2.4)):
                        continue
                    if face == "up" and noise(p, 3, 32) < .16:
                        continue
                    im[y0 + v, x0 + u] = (*ICE[3 if face == "up" and r > .25 else 1 + int(r * 2.99)], 255)
                    continue
                if face == "down":
                    continue
                angle = np.arctan2(p[2] - 8, p[0] - 8)
                best = 9
                for start, twist, reach, seed in strands:
                    if p[1] > top * reach:
                        continue
                    want = start + p[1] * twist + np.sin(p[1] * .5 + seed) * .22
                    gap = abs((angle - want + np.pi) % (2 * np.pi) - np.pi) * max(4, np.hypot(p[0] - 8, p[2] - 8))
                    best = min(best, gap + p[1] / (top * reach) * .9)
                near = noise(p, 2.2, 41)
                thick = 2.5 if face != "up" else 1.8
                if best < .5 and r > .25:
                    col = STEM if r > .72 else IVY[dress][0]
                elif best + near * 1.6 < thick:
                    col = shade(IVY[dress], p, 42)
                    if dress == "bloom" and r > .74:
                        col = BLOSSOM[int(rand(*cell, 78) * 3.4)]
                elif dress == "leaves" and face == "up" and near > .52 and p[1] < 8:
                    col = shade(IVY[dress][1:], p, 43)
                elif dress == "bloom" and face == "up" and near > .66 and p[1] < 8:
                    col = BLOSSOM[int(r * 3.4)]
                else:
                    continue
                im[y0 + v, x0 + u] = (*col, 255)
    return Image.fromarray(im)


# --- Models ---


def num(v):
    return int(v) if float(v).is_integer() else round(float(v), 4)


def elements(kind, faces, part=None, texture="#stone", swell=0.0, image=None, scale=1.0, lift=0.0):
    """The boxes of one block of a stone, or of all of it when part is None. Empty pieces of an image are left out."""
    k = 16 / SHEET[kind]
    boxes = {}
    for i, face, lo, hi, x, y, w, h in faces:
        if part is not None and int(lo[1] // 16) != part:
            continue
        if image is not None and not image[y:y + h, x:x + w, 3].any():
            continue
        entry = {"uv": [num(x * k), num(y * k), num((x + w) * k), num((y + h) * k)], "texture": texture}
        if face == "down" and lo[1] == 0 and part == 0:
            entry["cullface"] = "down"
        boxes.setdefault((lo, hi), {})[face] = entry
    out = []
    for (lo, hi), f in boxes.items():
        base = 0 if part is None else part * 16
        a = [lo[0] - swell, lo[1] - base - (swell if lo[1] else 0), lo[2] - swell]
        b = [hi[0] + swell, hi[1] - base + swell, hi[2] + swell]
        if part is None:
            a, b = ([8 + (c[0] - 8) * scale, c[1] * scale + lift, 8 + (c[2] - 8) * scale] for c in (a, b))
        out.append({"from": [num(c) for c in a], "to": [num(c) for c in b], "faces": f})
    return out


def glow_planes(kind, scale):
    """The runes of the item model: flat, bright and tinted by the season."""
    planes = []

    def add(half, y, w, h, u, v):
        uv = [u / 8, v / 8, (u + w) / 8, (v + h) / 8]
        d = half + .06
        a, b = 8 - w / 2, 8 + w / 2
        for face, lo, hi in (("north", (a, y, 8 - d), (b, y + h, 8 - d)), ("south", (a, y, 8 + d), (b, y + h, 8 + d)),
                             ("west", (8 - d, y, a), (8 - d, y + h, b)), ("east", (8 + d, y, a), (8 + d, y + h, b))):
            lo, hi = ([num(8 + (c[0] - 8) * scale), num(c[1] * scale), num(8 + (c[2] - 8) * scale)] for c in (lo, hi))
            for tone, (tx, ty) in enumerate(TONES):
                planes.append({"from": lo, "to": hi, "light_emission": 15, "shade_direction_override": "up",
                               "faces": {face: {"uv": [uv[0] + tx / 8, uv[1] + ty / 8, uv[2] + tx / 8, uv[3] + ty / 8], "texture": "#glow", "tintindex": tone}}})

    for b, (width, y, _, _) in enumerate(BANDS[kind]):
        add(width / 2, y, width, 3, *BAND_AT[kind][b])
    for n, (width, y) in enumerate(SINGLES[kind]):
        add(width / 2, y, 3, 3, *SINGLE_AT[kind][n])
    if SIGIL[kind]:
        add(SIGIL[kind][0] / 2, SIGIL[kind][1], 7, 7, 32, 0)
    return planes


BAND_AT = {"runestone": ((0, 8), (0, 12)), "great_runestone": ((16, 8), (16, 12)), "wayshrine": ()}
SINGLE_AT = {"runestone": (), "great_runestone": ((0, 16), (4, 16)), "wayshrine": ((0, 16),)}


# Where the deep, the main and the light pixels of the glow lie on the sheet. The game tints each part in its own color.
TONES = ((0, 0), (64, 0), (0, 64))


def tone(x, y, row, rows):
    """0 deep, 1 main or 2 light: like worked gold, lit from above, with glints and dents."""
    k = 1 - row / max(1, rows - 1) + (rand(x, y, 0, 77) - .5) * 1.1
    return 2 if k > .85 else 0 if k < .25 else 1


def glow_sheet():
    """glow.png, 128x128: signs of the seasons, bands of runes, a soft light, and the crystal, in white, split by TONES."""
    im = np.zeros((128, 128, 4), np.uint8)

    def dot(x, y, t):
        tx, ty = TONES[t]
        im[y + ty, x + tx] = 255

    def stamp(mask, x, y):
        for r, row in enumerate(mask):
            for c, on in enumerate(row):
                if on:
                    dot(x + c, y + r, tone(x + c, y + r, r, len(mask)))

    for i, s in enumerate(SIGILS):
        stamp([[c == "#" for c in row] for row in s], i * 8, 0)
    ring = ("..###..", ".#...#.", "#..#..#", "#.###.#", "#..#..#", ".#...#.", "..###..")
    stamp([[c == "#" for c in row] for row in ring], 32, 0)
    for kind, spots in BAND_AT.items():
        for b, (x, y) in enumerate(spots):
            stamp(strip(kind, b), x, y)
    for n in range(2):
        stamp([[c == "#" for c in row] for row in RUNES[(n * 5 + 2) % len(RUNES)]], n * 4, 16)
    # Single runes that circle a great runestone.
    for n in range(8):
        stamp([[c == "#" for c in row] for row in RUNES[n]], n * 4, 20)
    # A soft light in steps, 16x16 at 48, 48.
    yy, xx = np.mgrid[0:16, 0:16] - 7.5
    a = np.clip(1 - np.hypot(xx, yy) / 8, 0, 1) ** 1.6
    im[48:64, 48:64, :3] = 255
    im[48:64, 48:64, 3] = np.round(a * 10) / 10 * 255
    # The crystal, 4x4 at 44, 0, with a light edge and a deep one.
    for y, row in enumerate(("2212", "2110", "1121", "2100")):
        for x, t in enumerate(row):
            dot(44 + x, y, int(t))
    return Image.fromarray(im)


def outlined(mask):
    """A sign with a faint light around it, for particles."""
    h, w = len(mask) + 2, len(mask[0]) + 2
    im = np.zeros((8, 8, 4), np.uint8)
    im[:, :, :3] = 255
    ox, oy = (8 - w) // 2 + 1, (8 - h) // 2 + 1
    on = {(oy + r, ox + c) for r, row in enumerate(mask) for c, ch in enumerate(row) if ch == "#"}
    for y in range(8):
        for x in range(8):
            if (y, x) in on:
                im[y, x, 3] = 255
            elif any((y + a, x + b) in on for a, b in ((0, 1), (1, 0), (0, -1), (-1, 0))):
                im[y, x, 3] = 60
    return Image.fromarray(im)


def tablet():
    """The rune tablet, a small slab of stone with a sign and four gems, one for each season."""
    art = """
................
...oooooooooo...
..ollllllllldo..
..olmmmmmmmmdo..
..olgmmmmmmsdo..
..olmmmrrmmmdo..
..olmmrmmrmmdo..
..olmrmrrmrmdo..
..olmrmrrmrmdo..
..olmmrmmrmmdo..
..olmmmrrmmmdo..
..olfmmmmmmwdo..
..olmmmmmmmmdo..
..oddddddddddo..
...oooooooooo...
................""".split()
    colors = {"o": (38, 40, 48), "l": (150, 154, 160), "m": (104, 108, 116), "d": (70, 73, 82), "r": (190, 246, 255),
              "g": (124, 240, 128), "s": (255, 216, 74), "f": (255, 138, 60), "w": (143, 216, 255)}
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(art):
        for x, c in enumerate(row):
            if c != ".":
                k = rand(x, y, 0, 5) * 14 - 7 if c in "lmd" else 0
                im.putpixel((x, y), (*(int(v + k) for v in colors[c]), 255))
    return im


TEXT = {
    "item.livingseasons.rune_tablet": "Rune Tablet",
    "item.livingseasons.rune_tablet.tip": "Travel to your runestones from anywhere",
    **{f"livingseasons.runes.{k}": v for k, v in {
        "woken": "The runestone wakes", "none": "You have not woken any runestones yet", "gone": "That runestone is gone", "resting": "The tablet has to rest",
        "far": "Too far for this stone", "poor": "You need more levels", "moved": "You moved, the runes fade", "hurt": "You were hurt, the runes fade",
        "blocked": "There is no room to stand there", "map": "Runestones", "pick": "Pick a stone", "only": "Wake more stones", "here": "You are here", "blocks": "%s blocks",
        "free": "Free", "level": "%s level", "levels": "%s levels", "travel": "Travel", "travel_level": "Travel, %s level", "travel_levels": "Travel, %s levels",
        "closer": "Closer", "further": "Further away", "name": "Name this stone", "back": "Previous page", "next": "Next page",
        "overworld": "Overworld", "the_nether": "Nether", "the_end": "End"}.items()}}


# --- Files ---


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n" if "models/block" in str(path) else json.dumps(data, indent=2) + "\n")


def save(im, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def name(kind, stone):
    return kind if stone == "stone" else f"{stone}_{kind}"


def recipe(kind, stone, brick):
    if kind == "runestone":
        return {"key": {"S": brick, "A": "minecraft:amethyst_shard", "P": "minecraft:ender_pearl", "O": "minecraft:obsidian"}, "pattern": ["SAS", "SPS", "OSO"]}
    if kind == "wayshrine":
        return {"key": {"S": brick, "A": "minecraft:amethyst_shard", "L": "minecraft:lantern"}, "pattern": [" S ", "ALA", "SSS"]}
    return {"key": {"S": brick, "A": "minecraft:amethyst_block", "D": "minecraft:diamond", "E": "minecraft:ender_eye", "R": f"livingseasons:{name('runestone', stone)}"},
            "pattern": ["DED", "ARA", "SSS"]}


def unlock(result, item):
    return {"parent": "minecraft:recipes/root", "criteria": {
        "has_part": {"conditions": {"items": [{"items": item}]}, "trigger": "minecraft:inventory_changed"},
        "has_the_recipe": {"conditions": {"recipes": result}, "trigger": "minecraft:recipe_unlocked"}},
        "requirements": [["has_the_recipe", "has_part"]], "rewards": {"recipes": [result]}}


def main():
    names, tags = {}, []
    save(glow_sheet(), ASSETS / "textures/block/runestone/glow.png")
    for kind in SHAPES:
        faces = layout(kind)
        parts = range(HEIGHT[kind])
        print(kind, len(faces), "faces, sheet used to row", max(f[5] + f[7] for f in faces))
        for part in parts:
            write(ASSETS / f"models/block/runestone/shape/{kind}_{part}.json", {"parent": "minecraft:block/block", "ambientocclusion": False, "elements": elements(kind, faces, part)})
        for dress in ("bloom", "green", "leaves", "snow"):
            im = paint_dress(kind, dress, faces)
            save(im, ASSETS / f"textures/block/runestone/{kind}_{dress}.png")
            for part in parts:
                write(ASSETS / f"models/block/runestone/shape/{kind}_{part}_{dress}.json", {
                    "ambientocclusion": False, "textures": {"dress": f"livingseasons:block/runestone/{kind}_{dress}", "particle": f"livingseasons:block/runestone/{kind}_{dress}"},
                    "elements": elements(kind, faces, part, "#dress", .12, np.array(im))})
        tall = max(hi[1] for _, hi in SHAPES[kind])
        wide = max(hi[0] - lo[0] for lo, hi in SHAPES[kind])
        scale = min(1.0, 30 / tall)
        gui = min(.95, 15.4 / (tall * scale * .87 + wide * scale * .5))
        write(ASSETS / f"models/block/runestone/shape/{kind}_item.json", {
            "parent": "minecraft:block/block", "textures": {"glow": "livingseasons:block/runestone/glow"},
            "elements": elements(kind, faces, None, scale=scale) + glow_planes(kind, scale),
            "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, num((8 - tall * scale / 2) * gui * .87), 0], "scale": [num(gui)] * 3},
                        "ground": {"translation": [0, 2, 0], "scale": [.3] * 3},
                        "fixed": {"translation": [0, num((8 - tall * scale / 2) * .45), 0], "scale": [.45] * 3},
                        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 0], "scale": [.32] * 3},
                        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [.34] * 3},
                        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -1, 0], "scale": [.34] * 3}}})
        for stone, (_, _, debris, brick) in STONES.items():
            n = name(kind, stone)
            save(paint_stone(kind, stone, faces), ASSETS / f"textures/block/runestone/{n}.png")
            textures = {"stone": f"livingseasons:block/runestone/{n}", "particle": debris}
            for part in parts:
                write(ASSETS / f"models/block/runestone/{n}_{part}.json",
                      {"parent": f"livingseasons:block/runestone/shape/{kind}_{part}", "textures": textures})
            write(ASSETS / f"models/item/{n}.json", {"parent": f"livingseasons:block/runestone/shape/{kind}_item", "textures": textures})
            write(ASSETS / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{n}", "tints": [{"type": "livingseasons:season", "tone": t} for t in range(3)]}})
            multipart = [{"when": {"part": str(p)}, "apply": {"model": f"livingseasons:block/runestone/{n}_{p}"}} for p in parts]
            multipart += [{"when": {"part": str(p), "dress": d}, "apply": {"model": f"livingseasons:block/runestone/shape/{kind}_{p}_{d}"}} for p in parts for d in ("bloom", "green", "leaves", "snow")]
            write(ASSETS / f"blockstates/{n}.json", {"multipart": multipart})
            full = f"livingseasons:{n}"
            tags.append(full)
            names[f"block.livingseasons.{n}"] = STONE_NAMES[stone] + KIND_NAMES[kind]
            write(DATA / f"recipe/{n}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "group": f"livingseasons:{kind}", **recipe(kind, stone, brick), "result": {"id": full}})
            write(DATA / f"advancement/recipes/{n}.json", unlock(full, {"runestone": "minecraft:ender_pearl", "wayshrine": "minecraft:amethyst_shard", "great_runestone": f"livingseasons:{name('runestone', stone)}"}[kind]))
            write(DATA / f"loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"condition": {"type": "minecraft:survives_explosion"}, "entries": [
                {"type": "minecraft:item", "condition": {"type": "minecraft:match_block", "blocks": full, "state": {"part": "0"}}, "name": full}], "rolls": 1}],
                "random_sequence": f"livingseasons:blocks/{n}"})
    write(DATA / "tags/block/runestones.json", {"values": tags})
    write(DATA / "tags/item/runestones.json", {"values": tags})
    pickaxe = ROOT / "data/minecraft/tags/block/mineable/pickaxe.json"
    values = [v for v in json.loads(pickaxe.read_text())["values"] if v != "#livingseasons:runestones"]
    write(pickaxe, {"values": values + ["#livingseasons:runestones"]})

    save(tablet(), ASSETS / "textures/item/rune_tablet.png")
    write(ASSETS / "models/item/rune_tablet.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "livingseasons:item/rune_tablet"}})
    write(ASSETS / "items/rune_tablet.json", {"model": {"type": "minecraft:model", "model": "livingseasons:item/rune_tablet"}})
    write(DATA / "recipe/rune_tablet.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "key": {
        "A": "minecraft:amethyst_shard", "E": "minecraft:ender_eye", "S": "minecraft:smooth_stone", "G": "minecraft:gold_ingot"},
        "pattern": ["GAG", "SES", "GAG"], "result": {"id": "livingseasons:rune_tablet"}})
    write(DATA / "advancement/recipes/rune_tablet.json", unlock("livingseasons:rune_tablet", "minecraft:ender_eye"))

    for i, g in enumerate(RUNES):
        save(outlined(g), ASSETS / f"textures/particle/rune_{i}.png")
    write(ASSETS / "particles/rune.json", {"textures": [f"livingseasons:rune_{i}" for i in range(len(RUNES))]})
    mote = np.zeros((8, 8, 4), np.uint8)
    mote[:, :, :3] = 255
    for (y, x), a in {(3, 3): 255, (3, 4): 255, (4, 3): 255, (4, 4): 255}.items():
        mote[y, x, 3] = a
    for y, x in ((2, 3), (2, 4), (5, 3), (5, 4), (3, 2), (4, 2), (3, 5), (4, 5)):
        mote[y, x, 3] = 90
    save(Image.fromarray(mote), ASSETS / "textures/particle/rune_mote.png")
    write(ASSETS / "particles/rune_mote.json", {"textures": ["livingseasons:rune_mote"]})

    lang = ASSETS / "lang/en_us.json"
    text = json.loads(lang.read_text())
    text.update(names)
    text.update(TEXT)
    lang.write_text(json.dumps(text, indent=2, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
