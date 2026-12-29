#!/usr/bin/env python3
"""Draws the End's blocks and items and writes their models, drops, recipes, tags and names.

Everything here is our own drawing, made from numbers. Needs Pillow and numpy. Run it from anywhere, it takes a second.
The creatures' skins are drawn by build_creatures.py, next to this file.
"""
import json
import zlib
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/livingseasons"
DATA = ROOT / "src/main/resources/data"
NS = "livingseasons"
MC = "minecraft"


# ---------------------------------------------------------------- drawing

def rng(name):
    return np.random.default_rng(zlib.crc32(name.encode()))


def hexes(*colors):
    return np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in colors], float)


def cloud(r, size, cells):
    """Soft noise from 0 to 1 that meets itself at the edges."""
    g = r.random((cells, cells))
    at = (np.arange(size) + 0.5) * cells / size - 0.5
    lo = np.floor(at).astype(int)
    f = at - lo
    a, b = lo % cells, (lo + 1) % cells
    top = g[a][:, a] * (1 - f) + g[a][:, b] * f
    low = g[b][:, a] * (1 - f) + g[b][:, b] * f
    return top * (1 - f[:, None]) + low * f[:, None]


def ramp(v, colors):
    """Turns values from 0 to 1 into the given colors, without in-between shades."""
    c = hexes(*colors)
    return c[np.clip((v * len(c)).astype(int), 0, len(c) - 1)]


def spread(v):
    """Evens the values out, so every color of a ramp gets the same share."""
    return np.argsort(np.argsort(v.ravel())).reshape(v.shape) / v.size


def save(name, rgb, alpha=None, folder="block"):
    h, w = rgb.shape[:2]
    out = np.zeros((h, w, 4), np.uint8)
    out[..., :3] = np.clip(rgb, 0, 255)
    out[..., 3] = 255 if alpha is None else np.clip(alpha, 0, 255)
    out[out[..., 3] == 0] = 0
    path = ASSETS / "textures" / folder / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(out).save(path)


VOID = ("171226", "1e1832", "261f3e", "2f274b", "3a315a")


def rock(name, colors, strokes=9):
    r = rng(name)
    v = spread(0.6 * cloud(r, 16, 4) + 0.4 * r.random((16, 16)))
    for _ in range(strokes):
        x, y, n = r.integers(0, 16), r.integers(0, 16), r.integers(3, 7)
        for i in range(n):
            v[y % 16, (x + i) % 16] = 0.95
            v[(y + 1) % 16, (x + i) % 16] = 0.05
    save(name, ramp(v, colors))


def bricks(name, colors):
    r = rng(name)
    v = 0.35 + 0.3 * r.random((16, 16))
    for row in range(4):
        y = row * 4
        shift = 0 if row % 2 else 4
        for k in range(2):
            v[y:y + 4, (np.arange(8) + k * 8 + shift) % 16] += r.random() * 0.25
        v[y] += 0.2
        v[y + 3] = 0.02
        v[y:y + 4, shift] = 0.02
        v[y:y + 4, (shift + 8) % 16] = 0.02
    save(name, ramp(np.clip(v, 0, 0.99), colors))


def rune(name, colors, glow):
    r = rng(name)
    v = 0.3 + 0.25 * r.random((16, 16))
    v[0] = v[:, 0] = 0.9
    v[15] = v[:, 15] = 0.05
    img = ramp(v, colors)
    lit = np.zeros((16, 16))
    for x, y in [(7, 3), (8, 3), (7, 12), (8, 12), (3, 7), (3, 8), (12, 7), (12, 8), (5, 5), (10, 5), (5, 10), (10, 10), (6, 4), (9, 4), (4, 6), (11, 6), (4, 9), (11, 9), (6, 11), (9, 11)]:
        lit[y, x] = 1
    for x, y in [(7, 7), (8, 7), (7, 8), (8, 8)]:
        lit[y, x] = 2
    for x, y in [(6, 7), (9, 8), (7, 6), (8, 9)]:
        lit[y, x] = 3
    g = hexes(*glow)
    for k in (1, 2, 3):
        img[lit == k] = g[k - 1]
    save(name, img)
    over = np.zeros((16, 16, 3))
    for k in (1, 2, 3):
        over[lit == k] = g[k - 1]
    save(name + "_glow", over, (lit > 0) * 255)


def turf(name, colors, sparks=()):
    r = rng(name)
    v = spread(0.55 * cloud(r, 16, 5) + 0.45 * r.random((16, 16)))
    img = ramp(v, colors)
    sp = hexes(*sparks) if sparks else []
    for i in range(7 if sparks else 0):
        img[r.integers(0, 16), r.integers(0, 16)] = sp[i % len(sp)]
    save(name, img)
    # The fringe that hangs over the sides.
    depth = np.clip(3 + np.round(2.4 * (cloud(r, 16, 7)[0] - 0.5) * 2 + r.integers(0, 2, 16)), 2, 6).astype(int)
    v = np.clip(spread(r.random((16, 16))) + 0.12, 0, 0.99)
    side = ramp(v, colors)
    a = np.zeros((16, 16))
    for x in range(16):
        a[:depth[x], x] = 255
        side[depth[x] - 1, x] = hexes(colors[0])[0]
    save(name + "_side", side, a)


def bark(name, colors, veins=()):
    r = rng(name)
    base = cloud(r, 16, 8).mean(0)
    v = np.tile(spread(np.tile(base, (16, 1)))[0], (16, 1)) * 0.6 + 0.4 * cloud(r, 16, 5)
    for x in range(0, 16, 3):
        off = r.integers(0, 16)
        for y in range(r.integers(8, 14)):
            v[(y + off) % 16, (x + (y // 5) % 2) % 16] = 0
    img = ramp(np.clip(spread(v), 0, 0.99), colors)
    over, a = np.zeros((16, 16, 3)), np.zeros((16, 16))
    if veins:
        g = hexes(*veins)
        for _ in range(4):
            x, y = r.integers(0, 16), r.integers(0, 16)
            for i in range(r.integers(4, 8)):
                over[(y + i) % 16, x] = g[i % len(g)]
                a[(y + i) % 16, x] = 255
                x = (x + r.integers(-1, 2)) % 16
        img = np.where(a[..., None] > 0, over, img)
        save(name + "_glow", over, a)
    save(name, img)


def rings(name, bark_colors, wood):
    r = rng(name)
    y, x = np.mgrid[0:16, 0:16] - 7.5
    d = np.maximum(abs(x), abs(y)) + 0.5 * r.random((16, 16))
    img = ramp(((d * 0.62) % 1) * 0.99, wood)
    edge = np.maximum(abs(x), abs(y)) > 7
    img[edge] = ramp(r.random((16, 16)), bark_colors)[edge]
    save(name, img)


def stripped(name, wood):
    r = rng(name)
    v = np.tile(r.random(16), (16, 1)) * 0.7 + 0.3 * cloud(r, 16, 4)
    save(name, ramp(np.clip(spread(v), 0, 0.99), wood))


def planks(name, wood, dark):
    r = rng(name)
    img = np.zeros((16, 16, 3))
    for b in range(4):
        v = np.repeat(r.random((4, 4)), 4, 1) * 0.5 + 0.3 * r.random((4, 16)) + 0.2 * r.random()
        img[b * 4:b * 4 + 4] = ramp(np.clip(v, 0, 0.99), wood)
        img[b * 4 + 3] = hexes(dark)[0]
        img[b * 4:b * 4 + 3, (r.integers(2, 14) + b * 7) % 16] = hexes(dark)[0]
    save(name, img)
    return img


def door(name, board, dark, glow):
    d = hexes(dark)[0]
    g = hexes(*glow)
    for part in ("top", "bottom"):
        img = board.copy().transpose(1, 0, 2)
        a = np.full((16, 16), 255)
        img[:, 0] = img[:, 15] = d
        img[0 if part == "top" else 15] = d
        if part == "top":
            yy, xx = np.mgrid[0:16, 0:16]
            window = (abs(xx - 7.5) / 4.2 + abs(yy - 8) / 5.6) < 1
            ring = (abs(xx - 7.5) / 5.4 + abs(yy - 8) / 6.8) < 1
            img[ring] = d
            img[window] = g[0]
            img[window & ((xx + yy) % 4 == 0)] = g[1]
        else:
            img[3:5, 1:15] = d
            img[12:13, 1:15] = d
            img[1:3, 12:14] = g[1]
        save(f"{name}_door_{part}", img, a)
    img = board.copy()
    img[0] = img[15] = d
    img[:, 0] = img[:, 15] = d
    a = np.full((16, 16), 255)
    for x, y in ((3, 3), (9, 3), (3, 9), (9, 9)):
        a[y:y + 4, x:x + 4] = 0
        img[y - 1, x - 1:x + 5] = d
        img[y - 1:y + 5, x - 1] = d
    save(f"{name}_trapdoor", img, a)
    # What the door looks like in the hand.
    top = np.asarray(Image.open(ASSETS / f"textures/block/{name}_door_top.png").convert("RGB"), float)
    low = np.asarray(Image.open(ASSETS / f"textures/block/{name}_door_bottom.png").convert("RGB"), float)
    whole = np.concatenate([top, low])[::2, ::2]
    out, oa = np.zeros((16, 16, 3)), np.zeros((16, 16))
    out[:, 4:12] = whole
    oa[:, 4:12] = 255
    save(f"{name}_door", out, oa, "item")


def leaves(name, colors, glow):
    r = rng(name)
    n = 0.5 * cloud(r, 16, 6) + 0.5 * r.random((16, 16))
    v = spread(n)
    hole = v < 0.24
    img = ramp(np.clip((v - 0.2) / 0.8, 0, 0.99), colors)
    save(name, img, ~hole * 255)
    g = hexes(*glow)
    lit = v > 0.93
    over = np.zeros((16, 16, 3))
    over[lit] = g[r.integers(0, len(g), lit.sum())]
    save(name + "_glow", over, lit * 255)


def blades(name, colors, tips=(), count=9, tall=(5, 12), curl=0.25):
    """A tuft of thin leaves, with something shining at the tips."""
    r = rng(name)
    img, a = np.zeros((16, 16, 3)), np.zeros((16, 16))
    over, oa = np.zeros((16, 16, 3)), np.zeros((16, 16))
    c = hexes(*colors)
    t = hexes(*tips) if tips else None
    for i in range(count):
        x = 2.0 + 12 * (i + r.random() * 0.8) / count
        lean = (x - 8) * 0.05 + r.uniform(-curl, curl)
        n = r.integers(*tall)
        for k in range(n):
            px, py = int(np.clip(round(x), 0, 15)), 15 - k
            img[py, px] = c[min(len(c) - 1, int(len(c) * k / n))]
            a[py, px] = 255
            x += lean * (0.4 + k / n)
        if tips and i % 2 == 0:
            for dx, dy, s in ((0, 0, 1), (0, 1, 0), (-1, 0, 0), (1, 0, 0), (0, -1, 0)):
                qx, qy = px + dx, py + dy
                if 0 <= qx < 16 and 0 <= qy < 16:
                    img[qy, qx] = over[qy, qx] = t[min(s, len(t) - 1)]
                    a[qy, qx] = oa[qy, qx] = 255
    save(name, img, a)
    if tips:
        save(name + "_glow", over, oa)


def sprite(name, rows, palette, folder="item", glow=""):
    """A small picture written as text: each letter is a color, a dot is empty."""
    img, a = np.zeros((16, 16, 3)), np.zeros((16, 16))
    over, oa = np.zeros((16, 16, 3)), np.zeros((16, 16))
    top = (16 - len(rows)) // 2
    for y, row in enumerate(rows):
        left = (16 - len(row)) // 2
        for x, ch in enumerate(row):
            if ch != ".":
                img[y + top, x + left] = hexes(palette[ch])[0]
                a[y + top, x + left] = 255
                if ch in glow:
                    over[y + top, x + left] = img[y + top, x + left]
                    oa[y + top, x + left] = 255
    save(name, img, a, folder)
    if glow:
        save(name + "_glow", over, oa, folder)


def crystal(name, colors):
    r = rng(name)
    # Facets: every spot takes the shade of the closest of a few points.
    pts = r.random((9, 2)) * 16
    y, x = np.mgrid[0:16, 0:16]
    best, second, who = np.full((16, 16), 99.0), np.full((16, 16), 99.0), np.zeros((16, 16), int)
    for i, (px, py) in enumerate(pts):
        dx = np.minimum(abs(x - px), 16 - abs(x - px))
        dy = np.minimum(abs(y - py), 16 - abs(y - py))
        d = np.hypot(dx * 1.6, dy)
        nearer = d < best
        second = np.where(nearer, best, np.minimum(second, d))
        who = np.where(nearer, i, who)
        best = np.where(nearer, d, best)
    shade = r.permutation(9)[who] / 9
    v = shade * 0.75 + 0.12 * ((x + y) % 5 == 0)
    img = ramp(np.clip(v, 0, 0.8), colors)
    img[second - best < 0.9] = hexes(colors[-1])[0]
    save(name, img)


def cluster(name, colors):
    img, a = np.zeros((16, 16, 3)), np.zeros((16, 16))
    c = hexes(*colors)
    for x0, w, h, lean in ((7, 3, 14, 0.0), (3, 2, 9, -0.18), (11, 2, 10, 0.2), (5, 2, 6, -0.1), (13, 2, 5, 0.12), (1, 1, 5, -0.05)):
        for k in range(h):
            x = x0 + lean * k
            wide = w if k < h - 2 else max(1, w - 1) if k < h - 1 else 1
            for i in range(wide):
                px = int(round(x)) + i
                if 0 <= px < 16:
                    img[15 - k, px] = c[min(len(c) - 1, (1 if i == 0 else 3 if i == wide - 1 and wide > 1 else 2) + (k > h * 0.7))]
                    a[15 - k, px] = 255
    save(name, img, a)


DUSK_BARK = ("231528", "2f1c36", "3b2444", "4a2d54")
DUSK_WOOD = ("6d3f7c", "7d4a8c", "8c569b", "9c65aa")
GOLD_BARK = ("b9a88c", "cbbb9f", "dccfb4", "ece2cb")
GOLD_WOOD = ("c77f35", "d68f42", "e29f51", "edb063")
AZURE = ("1d6fa8", "2b95cc", "49bfe6", "83e2f7", "d2fbff")
ROSE = ("9c2a7d", "c43f9b", "e463b6", "f796d2", "ffe0f4")


def draw():
    rock("voidstone", VOID)
    bricks("voidstone_bricks", VOID)
    rune("chiseled_voidstone", VOID, ("a56bff", "f2dcff", "d3a6ff"))
    turf("chorus_moss", ("5a2a66", "6d3479", "82408c", "9a51a2", "b56bba"), ("e39cf0",))
    turf("starlit_turf", ("173a52", "1d4c66", "25607a", "2f758c", "42909f"), ("c9f7ff", "8fe3ff"))
    turf("amber_turf", ("9a5a1f", "b36c25", "c97f2e", "dc943b", "ecad54"), ("ffe39a",))
    bark("duskwood_log", DUSK_BARK, ("c85bd8", "f3a6ff"))
    rings("duskwood_log_top", DUSK_BARK, DUSK_WOOD)
    stripped("stripped_duskwood_log", DUSK_WOOD)
    rings("stripped_duskwood_log_top", DUSK_WOOD, DUSK_WOOD[::-1])
    board = planks("duskwood_planks", DUSK_WOOD, "4f2b5c")
    door("duskwood", board, "3d2148", ("f0a8ff", "ffe6ff"))
    bark("amberwood_log", GOLD_BARK)
    rings("amberwood_log_top", GOLD_BARK, GOLD_WOOD)
    stripped("stripped_amberwood_log", GOLD_WOOD)
    rings("stripped_amberwood_log_top", GOLD_WOOD, GOLD_WOOD[::-1])
    board = planks("amberwood_planks", GOLD_WOOD, "9b5b22")
    door("amberwood", board, "7d4718", ("ffd977", "fff6cf"))
    bark("weeping_amberwood_log", GOLD_BARK, ("ff9a1f", "ffc647", "fff0a3"))
    leaves("duskwood_leaves", ("7d2f8f", "9a3ca8", "b84fc0", "d46bd6", "ee92ea"), ("f7a8f5", "ffc4ff"))
    leaves("amberwood_leaves", ("b35c12", "cf7418", "e58d22", "f5a93a", "ffc862"), ("ffd676", "ffe58f"))
    blades("dusk_sprouts", ("4d2359", "6f3480", "9a4bab", "c06fce"), count=10, tall=(4, 9))
    blades("starlit_grass", ("17465c", "22687f", "36909f", "6cc3c4"), count=11, tall=(5, 12))
    blades("amber_fern", ("8a4d17", "b56a1f", "dc9133", "f4bd5c"), count=10, tall=(5, 11), curl=0.4)
    blades("starbloom", ("1d4c66", "2b7f92", "4fb3b8"), ("bdf3ff", "ffffff"), count=5, tall=(7, 13))
    sprite("glowcap", ["................", "................", "................", "................", "................", ".....aab........", "...abbccba......",
                       "..abcdccdcb.....", "..bcccdcccc.....", "...efffffe.aab..", ".....pq...abcdb.", ".....pq...bcccc.", ".....pq....fff..", ".....pq.....p...", "....ppq.....q...", "....pqq....pq..."],
           dict(a="b03a78", b="d9549a", c="f57ab8", d="ffd3ea", e="7b2a63", f="ffb3dc", p="cdb8d8", q="9d86ad"), "block", "abcdf")
    vine = ["......a.........", "......ab........", ".....ba.........", "....bba...b.....", "......ab.bb.....", ".......ab.......", "......bab.......", ".....bba........",
            "....bb.ab.......", ".......abb......", "......a.bb......", ".....bab........", "....bba.........", "......ab........", ".......ab.......", "......ba........"]
    p = dict(a="2a7a72", b="49b59c", c="f8ffd0", d="c9ff7a", e="8fe04a", f="ffffff")
    sprite("lumen_vines", vine, p, "block")
    fruit = [list(v) for v in vine]
    for x, y in ((3, 6), (9, 11)):
        for dx, dy, ch in ((1, 0, "d"), (2, 0, "e"), (0, 1, "d"), (1, 1, "f"), (2, 1, "d"), (3, 1, "e"), (0, 2, "e"), (1, 2, "d"), (2, 2, "d"), (3, 2, "e"), (1, 3, "e"), (2, 3, "e")):
            fruit[y + dy][x + dx] = ch
    sprite("lumen_vines_fruit", ["".join(v) for v in fruit], p, "block", "cdef")
    for name, colors in (("azure", AZURE), ("rose", ROSE)):
        crystal(name + "_crystal", colors)
        cluster(name + "_crystal_cluster", colors)
    # A vent: rings of rock around a glowing throat.
    r = rng("vent")
    y, x = np.mgrid[0:16, 0:16] - 7.5
    d = np.hypot(x, y) + 0.5 * r.random((16, 16))
    top = ramp(spread(r.random((16, 16))), ("d3d79a", "dfe2ab", "e9ecbd", "c3c78a"))
    swirl = (np.arctan2(y, x) * 3 / np.pi + d * 0.45) % 2 < 1
    top[d < 6.6] = hexes("3c5a66")[0]
    top[(d < 5.8) & swirl] = hexes("9ff5f0")[0]
    top[(d < 5.8) & ~swirl] = hexes("48b9c0")[0]
    top[d < 2] = hexes("f4ffff")[0]
    save("gale_vent_top", top)
    over = np.where((d < 5.8)[..., None], top, 0)
    save("gale_vent_top_glow", over, (d < 5.8) * 255)
    side = ramp(spread(cloud(r, 16, 5) + 0.5 * r.random((16, 16))), ("b9bd84", "c9cd94", "d9dca6", "e6e9b9"))
    for k in range(3):
        side[5 + 3 * k, 2 + k:14 - k] = hexes("7f8560")[0]
        side[6 + 3 * k, 3 + k:13 - k] = hexes("8ef0ec")[0]
    save("gale_vent_side", side)
    # A lamp: a star behind a frame.
    img = np.tile(hexes("fff2c4"), (16, 16, 1)).reshape(16, 16, 3)
    star = (abs(x) * abs(y) < 5) & (abs(x) + abs(y) < 9)
    img[~star] = ramp(r.random((16, 16)), ("8cd7ee", "a4e4f5", "bdf0fb"))[~star]
    img[(abs(x) < 1) & (abs(y) < 1)] = 255
    frame = (abs(x) > 7) | (abs(y) > 7) | ((abs(x) > 5) & (abs(y) > 5))
    img[frame] = ramp(r.random((16, 16)), ("4a2d54", "5b3967", "6d467a"))[frame]
    save("star_lamp", img)
    # The altar in the crystal sanctum.
    top = ramp(0.3 + 0.3 * r.random((16, 16)), VOID)
    top[(d > 6) & (d < 7.2)] = hexes("a56bff")[0]
    top[star & (d < 6)] = hexes("83e2f7")[0]
    top[d < 2] = hexes("e9feff")[0]
    save("star_altar_top", top)
    g = star & (d < 6) | (d > 6) & (d < 7.2) | (d < 2)
    save("star_altar_top_glow", np.where(g[..., None], top, 0), g * 255)
    side = ramp(0.2 + 0.4 * cloud(r, 16, 6), VOID)
    side[0:2] = hexes("4a3f70")[0]
    side[14:16] = hexes("4a3f70")[0]
    for i in (3, 8, 12):
        side[5:11, i] = hexes("8d58e0")[0]
        side[6:10, i] = hexes("c9a0ff")[0]
    save("star_altar_side", side)

    sprite("star_shard", ["........w...", ".......wc...", "...w..wcb...", "...cw.wcb...", "..wccwccb.w.", "...cbwcbbwc.", "...cbwcbwcb.", "....bccbccb.", ".w..bcbbcb..", "wcb.bcbcba..", ".cbbbbbba...", "..abbba.....", "....a......."],
           dict(w="ffffff", c="a9f1ff", b="4fb9e6", a="2c6fae"))
    sprite("lumen_fruit", [".....gg...", "....gG....", "...edde...", "..eddffe..", ".eddffwde.", ".edddfwde.", ".eedddfde.", ".eeddddde.", "..eeddee..", "...oeeo..."],
           dict(g="2a7a72", G="49b59c", e="6fbd35", d="a8ee5c", f="d8ff9a", w="ffffff", o="4c8f24"))
    sprite("ender_amber", ["....oooo....", "..oogggyoo..", ".oggyyyyygo.", ".ogywwyyygo.", "oggywyyvyggo", "ogyyyyvvyygo", "ogyyvyyvyyro", "oggyvvyyyyro", ".ogyyvvyygo.", ".orgyyyygro.", "..oorrrgoo..", "....oooo...."],
           dict(o="8a3f0c", g="e8871c", y="ffb636", w="fff6cf", v="6d2a9c", r="bf5f12"))
    sprite("void_charm", ["...ssssss...", "..s......s..", "..s......s..", "...s....s...", "....ssss....", "...pPPPPp...", "..pPvvvvPp..", "..pvvcwvvp..", "..pvcwwcvp..", "..pvvcwvvp..", "..pPvvvvPp..", "...pPPPPp...", "....pppp...."],
           dict(s="c9b98a", p="3b2a63", P="6c4bb0", v="1c1233", c="b58bff", w="f5ecff"))
    sprite("gale_heart", ["....aaaa....", "..aabbbbaa..", ".abbccccbba.", ".abccwwccba.", "abccw..wccba", "abcw.dd.wcba", "abcw.dd.wcba", "abccw..wccba", ".abccwwccba.", ".abbccccbba.", "..aabbbbaa..", "....aaaa...."],
           dict(a="1f5f78", b="35a0b4", c="7ae3e0", w="e6fffb", d="ffcf5a"))
    for i in range(8):
        star_compass(i)
    for name, a, b in (("skyray", "2f8fb8", "c9fbff"), ("void_stalker", "120d20", "c04bff"), ("shardling", "49bfe6", "f796d2"), ("crystal_colossus", "3a315a", "83e2f7"), ("endling", "5a3f7a", "ffc862")):
        r = rng(name)
        y, x = np.mgrid[0:16, 0:16]
        egg = ((x - 7.5) / 5.4) ** 2 + ((y - 8.6) / (6.6 + (y < 8.6) * 0.9)) ** 2 < 1
        base = np.tile(hexes(a), (16, 16, 1)).reshape(16, 16, 3) * (1.18 - 0.03 * (x + y) / 2 + 0.05)[..., None]
        spots = cloud(r, 16, 6) > 0.66
        base[spots] = hexes(b)[0]
        rim = egg & ~(np.roll(egg, 1, 0) & np.roll(egg, -1, 0) & np.roll(egg, 1, 1) & np.roll(egg, -1, 1))
        base[rim] *= 0.62
        save(name + "_spawn_egg", base, egg * 255, "item")


def star_compass(i):
    """A night sky in a worn silver-violet ring with a star shard on each side. The needle points in one of eight directions."""
    y, x = np.mgrid[0:16, 0:16] - 7
    d = np.hypot(x, y)
    r = rng("star_compass")
    img = np.zeros((16, 16, 3))
    # The sky: a band of violet and blue mist from corner to corner, darker under the upper edge of the ring.
    mist = 0.95 - np.abs(x + y * 0.8 + 0.5) / 5.5 + (cloud(r, 16, 6) - 0.5) * 0.7
    mist -= 0.35 * ((d > 3.7) & (x + y < 0))
    img[:] = ramp(np.clip(mist, 0, 0.99), ("120e28", "1a1540", "271e5c", "3a2b7c", "5239a0"))
    for sx, sy, c in ((-2, -3, "ffffff"), (3, -1, "9fdcff"), (2, 3, "ffe9b0"), (-3, 2, "a58be8")):
        img[sy + 7, sx + 7] = hexes(c)[0]
    # The ring: light falls on it from the upper left, with a few scratches.
    ring = (d > 4.9) & (d <= 6.2)
    light = 0.5 - (x + y) / 17 + (r.random((16, 16)) - 0.5) * 0.3
    img[ring] = ramp(np.clip(light, 0, 0.99), ("4d3a86", "6f57ae", "9279cf", "b9a3ea", "e6dbff"))[ring]
    edge = (d > 6.2) & (d <= 7.2)
    img[edge] = ramp(np.clip(light, 0, 0.99), ("1b1238", "2a1d54", "3d2c72"))[edge]
    # A shard on each side, set into the ring.
    shards = np.zeros((16, 16), bool)
    for dx, dy in ((0, -1), (1, 0), (0, 1), (-1, 0)):
        for out, side, c in ((7, 0, "a9f1ff"), (6, 0, "ffffff"), (6, -1, "4fb9e6"), (6, 1, "2c6fae")):
            at = 7 + dy * out + dx * side, 7 + dx * out + dy * side
            img[at] = hexes(c)[0]
            shards[at] = True
    # The needle, with a glow around its bright half.
    dx, dy = (int(round(v)) for v in (np.sin(i * np.pi / 4), -np.cos(i * np.pi / 4)))
    far = 3 if dx and dy else 4
    for k in range(1, far):
        for gx, gy in ((-dy, dx), (dy, -dx)) if not (dx and dy) else ((dx, 0), (0, dy)):
            at = 7 + dy * k + gy, 7 + dx * k + gx
            img[at] = img[at] * 0.45 + hexes("2f9fe0")[0] * 0.55
    for k in range(1 - far, far + 1):
        img[7 + dy * k, 7 + dx * k] = hexes("ffffff" if k > far - 2 else "8ff0ff" if k > 0 else "d565e6" if k > -2 else "8e3bb8")[0]
    img[7, 7] = hexes("ffd97a")[0]
    save(f"star_compass_{i}", img, (ring | edge | shards | (d <= 4.9)) * 255, "item")


# ---------------------------------------------------------------- files

names, files = {}, {}
tags = {}


def put(path, data):
    files[path] = data


def tag(kind, name, *values):
    tags.setdefault((kind, name), []).extend(v if ":" in v else f"{NS}:{v}" for v in values)


def tex(name):
    return name if ":" in name else f"{NS}:block/{name}"


def model(name, parent, **textures):
    put(ASSETS / f"models/block/{name}.json", {"parent": parent if ":" in parent else f"{MC}:block/{parent}", "textures": {k: tex(v) for k, v in textures.items()}})


def elements(name, parts, **textures):
    put(ASSETS / f"models/block/{name}.json", {"parent": f"{MC}:block/block", "textures": {k: tex(v) for k, v in textures.items()}, "elements": parts})


def cube(faces, glow=0):
    e = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#" + t, "cullface": f} for f, t in faces.items()}}
    if glow:
        e["light_emission"] = glow
    return e


SIDES = ("north", "south", "west", "east")
ALL = ("down", "up") + SIDES


def state(name, variants):
    put(ASSETS / f"blockstates/{name}.json", variants)


def simple_state(name, *models):
    ms = [{"model": f"{NS}:block/{m}"} if isinstance(m, str) else m for m in models or (name,)]
    state(name, {"variants": {"": ms[0] if len(ms) == 1 else ms}})


def item(name, m=None):
    put(ASSETS / f"items/{name}.json", {"model": {"type": f"{MC}:model", "model": m or f"{NS}:block/{name}"}})


def flat_item(name, texture=None):
    put(ASSETS / f"models/item/{name}.json", {"parent": f"{MC}:item/generated", "textures": {"layer0": texture or f"{NS}:item/{name}"}})
    item(name, f"{NS}:item/{name}")


def table(name, *pools):
    put(DATA / NS / f"loot_table/blocks/{name}.json", {"type": f"{MC}:block", "pools": list(pools), "random_sequence": f"{NS}:blocks/{name}"})


def self_pool(name, **more):
    return {"condition": {"type": f"{MC}:survives_explosion"}, "entries": [{"type": f"{MC}:item", "name": f"{NS}:{name}", **more}], "rolls": 1}


def count(low, high):
    return {"type": f"{MC}:set_count", "count": {"type": f"{MC}:uniform", "min": low, "max": high}}


def silk_or(name, other, how=f"{MC}:tool/can_silk_touch"):
    return {"entries": [{"type": f"{MC}:alternatives", "children": [{"type": f"{MC}:item", "condition": how, "name": f"{NS}:{name}"}, other]}], "rolls": 1}


def recipe(name, kind, category, result, n=1, group=None, **body):
    r = {"type": f"{MC}:{kind}", "category": category}
    if group:
        r["group"] = group
    r.update(body)
    r["result"] = {"id": f"{NS}:{result}", **({"count": n} if n > 1 else {})}
    put(DATA / NS / f"recipe/{name}.json", r)


def shaped(result, pattern, n=1, category="building", group=None, **key):
    recipe(result, "crafting_shaped", category, result, n, group, key={k: v if ":" in v else f"{NS}:{v}" for k, v in key.items()}, pattern=pattern)


def full(name, title, tool="pickaxe", drop=True):
    names[f"block.{NS}.{name}"] = title
    tag("block", f"mineable/{tool}", name)
    if drop:
        table(name, self_pool(name))


STAIR = json.loads('{"straight":"","inner_left":"_inner","inner_right":"_inner","outer_left":"_outer","outer_right":"_outer"}')


def stairs_slab(base, whole, title, material_tag=None, tool="pickaxe"):
    """Stairs and slabs of a block, turned the way the game turns its own."""
    s = base + "_stairs"
    model(s, "stairs", bottom=whole, top=whole, side=whole)
    model(s + "_inner", "inner_stairs", bottom=whole, top=whole, side=whole)
    model(s + "_outer", "outer_stairs", bottom=whole, top=whole, side=whole)
    out = {}
    turn = {"east": 0, "south": 90, "west": 180, "north": 270}
    for f, y0 in turn.items():
        for half in ("bottom", "top"):
            for shape, suffix in STAIR.items():
                y = y0
                if shape.endswith("left") and half == "bottom" or shape.endswith("right") and half == "top":
                    y += 270 if half == "bottom" else 90
                y %= 360
                v = {"model": f"{NS}:block/{s}{suffix}"}
                if half == "top":
                    v["x"] = 180
                if y:
                    v["y"] = y
                if len(v) > 1:
                    v["uvlock"] = True
                out[f"facing={f},half={half},shape={shape}"] = v
    state(s, {"variants": out})
    item(s)
    full(s, title + " Stairs", tool)
    model(base + "_slab", "slab", bottom=whole, top=whole, side=whole)
    model(base + "_slab_top", "slab_top", bottom=whole, top=whole, side=whole)
    state(base + "_slab", {"variants": {"type=bottom": {"model": f"{NS}:block/{base}_slab"}, "type=top": {"model": f"{NS}:block/{base}_slab_top"}, "type=double": {"model": f"{NS}:block/{whole}"}}})
    item(base + "_slab")
    names[f"block.{NS}.{base}_slab"] = title + " Slab"
    tag("block", f"mineable/{tool}", base + "_slab")
    table(base + "_slab", {"entries": [{"type": f"{MC}:item", "modifier": [
        {"type": f"{MC}:set_count", "condition": {"type": f"{MC}:match_block", "blocks": f"{NS}:{base}_slab", "state": {"type": "double"}}, "count": 2},
        {"type": f"{MC}:explosion_decay"}], "name": f"{NS}:{base}_slab"}], "rolls": 1})
    wood = tool == "axe"
    shaped(s, ["#  ", "## ", "###"], 4, group="wooden_stairs" if wood else None, **{"#": whole})
    shaped(base + "_slab", ["###"], 6, group="wooden_slab" if wood else None, **{"#": whole})
    for kind, end in (("stairs", s), ("slabs", base + "_slab")):
        for where in ("block", "item"):
            tag(where, ("wooden_" if wood else "") + kind, end)


def pillar(name, side, end, title, tool="axe", glow=None):
    if glow:
        for m in (name, name + "_horizontal"):
            elements(m, [cube({"down": "end", "up": "end", **{s: "side" for s in SIDES}}), cube({s: "glow" for s in SIDES}, 12)], end=end, side=side, glow=glow, particle=side)
    else:
        model(name, "cube_column", end=end, side=side)
        model(name + "_horizontal", "cube_column_horizontal", end=end, side=side)
    state(name, {"variants": {"axis=x": {"model": f"{NS}:block/{name}_horizontal", "x": 90, "y": 90}, "axis=y": {"model": f"{NS}:block/{name}"}, "axis=z": {"model": f"{NS}:block/{name}_horizontal", "x": 90}}})
    item(name)
    full(name, title, tool)


def door_state(wood):
    out = {}
    turn = {"east": 0, "south": 90, "west": 180, "north": 270}
    for f, y0 in turn.items():
        for half, part in (("lower", "bottom"), ("upper", "top")):
            for hinge in ("left", "right"):
                for is_open in (False, True):
                    y = (y0 + ((90 if hinge == "left" else 270) if is_open else 0)) % 360
                    v = {"model": f"{NS}:block/{wood}_door_{part}_{hinge}{'_open' if is_open else ''}"}
                    if y:
                        v["y"] = y
                    out[f"facing={f},half={half},hinge={hinge},open={str(is_open).lower()}"] = v
    return {"variants": out}


def trapdoor_state(wood):
    out = {}
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}
    for f, y0 in turn.items():
        for half in ("bottom", "top"):
            for is_open in (False, True):
                v = {"model": f"{NS}:block/{wood}_trapdoor_{'open' if is_open else half}"}
                y = y0
                if is_open and half == "top":
                    v["x"] = 180
                    y = (y0 + 180) % 360
                if y:
                    v["y"] = y
                out[f"facing={f},half={half},open={str(is_open).lower()}"] = v
    return {"variants": out}


def wood_set(wood, title, stem_title="Log"):
    log, planks_, tool = wood + "_log", wood + "_planks", "axe"
    glow = f"{log}_glow" if wood == "duskwood" else None
    pillar(log, log, log + "_top", f"{title} {stem_title}", glow=glow)
    pillar(wood + "_wood", log, log, f"{title} Wood", glow=glow)
    pillar(f"stripped_{log}", f"stripped_{log}", f"stripped_{log}_top", f"Stripped {title} {stem_title}")
    pillar(f"stripped_{wood}_wood", f"stripped_{log}", f"stripped_{log}", f"Stripped {title} Wood")
    logs = [log, wood + "_wood", f"stripped_{log}", f"stripped_{wood}_wood"]
    for where in ("block", "item"):
        tag(where, "logs", *logs)
        tag(where, "planks", planks_)
        tag(where, "wooden_fences", wood + "_fence")
        tag(where, "fence_gates", wood + "_fence_gate")
        tag(where, "wooden_doors", wood + "_door")
        tag(where, "wooden_trapdoors", wood + "_trapdoor")
    tag("item", f"{NS}:{wood}_logs", *logs)
    model(planks_, "cube_all", all=planks_)
    simple_state(planks_)
    item(planks_)
    full(planks_, f"{title} Planks", tool)
    recipe(planks_, "crafting_shapeless", "building", planks_, 4, "planks", ingredients=[f"#{NS}:{wood}_logs"])
    shaped(wood + "_wood", ["##", "##"], 3, group="bark", **{"#": log})
    shaped(f"stripped_{wood}_wood", ["##", "##"], 3, group="bark", **{"#": f"stripped_{log}"})
    stairs_slab(wood, planks_, title, tool="axe")
    # fence
    model(wood + "_fence_post", "fence_post", texture=planks_)
    model(wood + "_fence_side", "fence_side", texture=planks_)
    model(wood + "_fence_inventory", "fence_inventory", texture=planks_)
    state(wood + "_fence", {"multipart": [{"apply": {"model": f"{NS}:block/{wood}_fence_post"}}] + [
        {"apply": {"model": f"{NS}:block/{wood}_fence_side", "uvlock": True, **({"y": y} if y else {})}, "when": {f: "true"}} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))]})
    item(wood + "_fence", f"{NS}:block/{wood}_fence_inventory")
    full(wood + "_fence", f"{title} Fence", tool)
    shaped(wood + "_fence", ["W#W", "W#W"], 3, "misc", "wooden_fence", **{"W": planks_, "#": "minecraft:stick"})
    # gate
    for suffix in ("", "_open", "_wall", "_wall_open"):
        model(f"{wood}_fence_gate{suffix}", "template_fence_gate" + {"": "", "_open": "_open", "_wall": "_wall", "_wall_open": "_wall_open"}[suffix], texture=planks_)
    gate = {}
    for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)):
        for wall in (False, True):
            for is_open in (False, True):
                gate[f"facing={f},in_wall={str(wall).lower()},open={str(is_open).lower()}"] = {
                    "model": f"{NS}:block/{wood}_fence_gate{'_wall' if wall else ''}{'_open' if is_open else ''}", "uvlock": True, **({"y": y} if y else {})}
    state(wood + "_fence_gate", {"variants": gate})
    item(wood + "_fence_gate")
    full(wood + "_fence_gate", f"{title} Fence Gate", tool)
    shaped(wood + "_fence_gate", ["#W#", "#W#"], 1, "redstone", "wooden_fence_gate", **{"W": planks_, "#": "minecraft:stick"})
    # door and trapdoor
    for part in ("bottom", "top"):
        for hinge in ("left", "right"):
            for o in ("", "_open"):
                model(f"{wood}_door_{part}_{hinge}{o}", f"door_{part}_{hinge}{o}", bottom=f"{wood}_door_bottom", top=f"{wood}_door_top")
    state(wood + "_door", door_state(wood))
    flat_item(wood + "_door")
    names[f"block.{NS}.{wood}_door"] = f"{title} Door"
    tag("block", "mineable/axe", wood + "_door")
    table(wood + "_door", {"condition": {"type": f"{MC}:survives_explosion"}, "entries": [{"type": f"{MC}:item", "condition": {
        "type": f"{MC}:match_block", "blocks": f"{NS}:{wood}_door", "state": {"half": "lower"}}, "name": f"{NS}:{wood}_door"}], "rolls": 1})
    shaped(wood + "_door", ["##", "##", "##"], 3, "redstone", "wooden_door", **{"#": planks_})
    for part in ("bottom", "top", "open"):
        model(f"{wood}_trapdoor_{part}", f"template_orientable_trapdoor_{part}", texture=f"{wood}_trapdoor")
    state(wood + "_trapdoor", trapdoor_state(wood))
    item(wood + "_trapdoor", f"{NS}:block/{wood}_trapdoor_bottom")
    full(wood + "_trapdoor", f"{title} Trapdoor", tool)
    shaped(wood + "_trapdoor", ["###", "###"], 2, "redstone", "wooden_trapdoor", **{"#": planks_})
    # leaves
    name = wood + "_leaves"
    elements(name, [cube({f: "all" for f in ALL}), cube({f: "glow" for f in ALL}, 14)], all=name, glow=name + "_glow", particle=name)
    simple_state(name)
    item(name)
    names[f"block.{NS}.{name}"] = f"{title} Leaves"
    tag("block", "mineable/hoe", name)
    tag("block", "leaves", name)
    tag("item", "leaves", name)
    shears = {"type": f"{MC}:any_of", "terms": [f"{MC}:tool/can_shear", f"{MC}:tool/can_silk_touch"]}
    table(name, {"entries": [{"type": f"{MC}:item", "condition": shears, "name": f"{NS}:{name}"}], "rolls": 1},
          {"condition": {"type": f"{MC}:inverted", "term": shears}, "entries": [{"type": f"{MC}:item", "condition": {
              "type": f"{MC}:table_bonus", "chances": [0.03, 0.035, 0.04, 0.05, 0.12], "enchantment": f"{MC}:fortune"}, "modifier": [count(1, 2)], "name": f"{MC}:stick"}], "rolls": 1})


def cross(name, title, glow):
    if glow:
        model(name, "cross_emissive", cross=name, cross_emissive=glow)
    else:
        model(name, "cross", cross=name)
    simple_state(name)
    flat_item(name, tex(name))
    names[f"block.{NS}.{name}"] = title


def write_blocks():
    model("voidstone", "cube_all", all="voidstone")
    simple_state("voidstone", *({"model": f"{NS}:block/voidstone", **({"y": y} if y else {})} for y in (0, 90, 180, 270)))
    item("voidstone")
    full("voidstone", "Voidstone")
    model("voidstone_bricks", "cube_all", all="voidstone_bricks")
    simple_state("voidstone_bricks")
    item("voidstone_bricks")
    full("voidstone_bricks", "Voidstone Bricks")
    shaped("voidstone_bricks", ["##", "##"], 4, **{"#": "voidstone"})
    stairs_slab("voidstone_brick", "voidstone_bricks", "Voidstone Brick")
    elements("chiseled_voidstone", [cube({f: "all" for f in ALL}), cube({f: "glow" for f in ALL}, 15)], all="chiseled_voidstone", glow="chiseled_voidstone_glow", particle="voidstone_bricks")
    simple_state("chiseled_voidstone")
    item("chiseled_voidstone")
    full("chiseled_voidstone", "Chiseled Voidstone")
    shaped("chiseled_voidstone", ["#", "#"], **{"#": "voidstone_brick_slab"})

    for name, title in (("chorus_moss", "Chorus Moss"), ("starlit_turf", "Starlit Turf"), ("amber_turf", "Amber Turf")):
        elements(name, [cube({"down": "bottom", "up": "top", **{s: "bottom" for s in SIDES}}), cube({s: "side" for s in SIDES})],
                 bottom="minecraft:block/end_stone", top=name, side=name + "_side", particle=name)
        simple_state(name, *({"model": f"{NS}:block/{name}", **({"y": y} if y else {})} for y in (0, 90, 180, 270)))
        item(name)
        full(name, title, drop=False)
        table(name, silk_or(name, {"type": f"{MC}:item", "condition": {"type": f"{MC}:survives_explosion"}, "name": f"{MC}:end_stone"}))
        tag("block", f"{NS}:end_ground", name)
        # Pearls, chorus plants and the like treat it as the ground of the End.
        tag("block", f"{MC}:supports_chorus_plant", name)
        tag("block", f"{MC}:supports_chorus_flower", name)
    tag("block", f"{NS}:end_ground", "minecraft:end_stone", "voidstone")

    wood_set("duskwood", "Duskwood")
    wood_set("amberwood", "Amberwood")
    pillar("weeping_amberwood_log", "weeping_amberwood_log", "amberwood_log_top", "Weeping Amberwood Log", glow="weeping_amberwood_log_glow")
    for where in ("block", "item"):
        tag(where, "logs", "weeping_amberwood_log")
    table("weeping_amberwood_log", self_pool("ender_amber"), self_pool("amberwood_log"))

    cross("dusk_sprouts", "Dusk Sprouts", None)
    cross("starlit_grass", "Starlit Grass", None)
    cross("amber_fern", "Amber Fern", None)
    cross("starbloom", "Starbloom", "starbloom_glow")
    cross("glowcap", "Glowcap", "glowcap_glow")
    for name in ("dusk_sprouts", "starlit_grass", "amber_fern"):
        table(name, {"entries": [{"type": f"{MC}:item", "condition": {"type": f"{MC}:any_of", "terms": [f"{MC}:tool/can_shear", f"{MC}:tool/can_silk_touch"]}, "name": f"{NS}:{name}"}], "rolls": 1})
    for name in ("starbloom", "glowcap"):
        table(name, self_pool(name))
        tag("block", f"{MC}:enderman_holdable", name)
    recipe("cyan_dye_from_starbloom", "crafting_shapeless", "misc", "x", 1, "cyan_dye", ingredients=[f"{NS}:starbloom"])
    files[DATA / NS / "recipe/cyan_dye_from_starbloom.json"]["result"] = {"id": f"{MC}:cyan_dye"}
    recipe("magenta_dye_from_glowcap", "crafting_shapeless", "misc", "x", 1, "magenta_dye", ingredients=[f"{NS}:glowcap"])
    files[DATA / NS / "recipe/magenta_dye_from_glowcap.json"]["result"] = {"id": f"{MC}:magenta_dye"}

    model("lumen_vines", "cross", cross="lumen_vines")
    model("lumen_vines_fruit", "cross_emissive", cross="lumen_vines_fruit", cross_emissive="lumen_vines_fruit_glow")
    state("lumen_vines", {"variants": {"berries=false": {"model": f"{NS}:block/lumen_vines"}, "berries=true": {"model": f"{NS}:block/lumen_vines_fruit"}}})
    flat_item("lumen_vines", tex("lumen_vines"))
    names[f"block.{NS}.lumen_vines"] = "Lumen Vines"
    table("lumen_vines", {"condition": {"type": f"{MC}:match_block", "blocks": f"{NS}:lumen_vines", "state": {"berries": "true"}}, "entries": [{"type": f"{MC}:item", "name": f"{NS}:lumen_fruit"}], "rolls": 1},
          {"entries": [{"type": f"{MC}:item", "condition": {"type": f"{MC}:any_of", "terms": [f"{MC}:tool/can_shear", f"{MC}:tool/can_silk_touch"]}, "name": f"{NS}:lumen_vines"}], "rolls": 1})
    tag("block", f"{MC}:climbable", "lumen_vines")

    for c, title in (("azure", "Azure"), ("rose", "Rose")):
        name = c + "_crystal"
        elements(name, [cube({f: "all" for f in ALL}, 11)], all=name, particle=name)
        simple_state(name)
        item(name)
        full(name, f"{title} Crystal", drop=False)
        table(name, silk_or(name, {"type": f"{MC}:item", "condition": {"type": f"{MC}:random_chance", "chance": 0.25}, "name": f"{NS}:star_shard"}))
        k = name + "_cluster"
        model(k, "cross_emissive", cross=k, cross_emissive=k)
        state(k, {"variants": {f"facing={f}": {"model": f"{NS}:block/{k}", **r} for f, r in {
            "down": {"x": 180}, "east": {"x": 90, "y": 90}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "up": {}, "west": {"x": 90, "y": 270}}.items()}})
        flat_item(k, tex(k))
        full(k, f"{title} Crystal Cluster", drop=False)
        table(k, silk_or(k, {"type": f"{MC}:item", "modifier": [count(1, 3), {"type": f"{MC}:apply_bonus", "enchantment": f"{MC}:fortune", "formula": f"{MC}:uniform_bonus_count", "parameters": {"bonusMultiplier": 1}}],
                             "name": f"{NS}:star_shard"}))
        shaped(name, ["##", "##"], **{"#": k})
        tag("block", f"{MC}:crystal_sound_blocks", name)

    elements("gale_vent", [cube({"down": "side", "up": "top", **{s: "side" for s in SIDES}}), cube({"up": "glow"}, 15)], side="gale_vent_side", top="gale_vent_top", glow="gale_vent_top_glow", particle="gale_vent_side")
    simple_state("gale_vent")
    item("gale_vent")
    full("gale_vent", "Gale Vent")
    elements("star_lamp", [cube({f: "all" for f in ALL}, 15)], all="star_lamp", particle="star_lamp")
    simple_state("star_lamp")
    item("star_lamp")
    full("star_lamp", "Star Lamp")
    shaped("star_lamp", [" W ", "WSW", " W "], 4, **{"W": "duskwood_planks", "S": "star_shard"})
    elements("star_altar", [cube({"down": "side", "up": "top", **{s: "side" for s in SIDES}}), cube({"up": "glow"}, 15)], side="star_altar_side", top="star_altar_top", glow="star_altar_top_glow", particle="star_altar_side")
    simple_state("star_altar")
    item("star_altar")
    names[f"block.{NS}.star_altar"] = "Star Altar"
    tag("block", f"{MC}:dragon_immune", "star_altar")
    tag("block", f"{MC}:wither_immune", "star_altar")


def write_items():
    for name, title in (("star_shard", "Star Shard"), ("lumen_fruit", "Lumen Fruit"), ("ender_amber", "Ender Amber"), ("void_charm", "Void Charm"), ("gale_heart", "Heart of the Gale")):
        flat_item(name)
        names[f"item.{NS}.{name}"] = title
    names.update({
        f"item.{NS}.ender_amber.tip": "Weeps from the oldest trees of the End. Binds dragon scales to armor.",
        f"item.{NS}.void_charm.tip": "Carries you back to firm ground when you fall into the void. Mends with star shards.",
        f"item.{NS}.gale_heart.tip": "Use it to leap high into the air and float down.",
        f"item.{NS}.star_shard.tip": "The people of the End trade in these.",
        f"item.{NS}.star_compass": "Star Compass",
        f"item.{NS}.star_compass.tip": "Use it in the End: it points to a place that it has not shown yet.",
        f"item.{NS}.star_compass.found": "%s, %s blocks away",
        f"item.{NS}.star_compass.nothing": "The needle finds nothing new nearby",
        f"item.{NS}.star_compass.wrong": "The needle only turns in the End",
        f"entity.{NS}.skyray.tired": "The Skyray is getting tired",
        f"entity.{NS}.endling.forager": "Endling Forager",
        f"entity.{NS}.endling.dragon_keeper": "Endling Dragon Keeper",
        f"entity.{NS}.endling.crystal_carver": "Endling Crystal Carver",
        f"entity.{NS}.endling.dragonsmith": "Endling Dragonsmith",
        f"entity.{NS}.endling.elder": "Endling Elder",
        f"entity.{NS}.endling.trust": "%s more trades with this people until the elders trust you with ender amber",
        f"{NS}.world.end": "The End",
        f"{NS}.world.end.tip": "Ours: six new lands beyond the dragon's island, with villages, ruins, new creatures and rare treasure. Minecraft's: the game's own End.",
        f"{NS}.world.value.end_game": "Minecraft's",
        f"{NS}.world.value.end_ours": "Ours",
        **{f"biome.{NS}.{b}": b.replace("_", " ").title() for b in ("chorus_wilds", "starlit_meadows", "crystal_crags", "dragon_spires", "amber_grove", "drifting_isles")},
        f"block.{NS}.star_altar.offer": "The altar waits for four star shards",
        f"block.{NS}.star_altar.wakes": "The Crystal Colossus wakes",
        f"block.{NS}.star_altar.busy": "The Crystal Colossus is still awake",
    })
    for i in range(8):
        put(ASSETS / f"models/item/star_compass_{i}.json", {"parent": f"{MC}:item/generated", "textures": {"layer0": f"{NS}:item/star_compass_{i}"}})
    put(ASSETS / "items/star_compass.json", {"model": {"type": f"{MC}:range_dispatch", "property": f"{MC}:compass", "target": "lodestone", "scale": 8.0, "entries": [
        {"threshold": 0.0 if i == 0 else i - 0.5, "model": {"type": f"{MC}:model", "model": f"{NS}:item/star_compass_{i % 8}"}} for i in range(9)]}})
    for name, title in (("skyray", "Skyray"), ("void_stalker", "Void Stalker"), ("shardling", "Shardling"), ("crystal_colossus", "Crystal Colossus"), ("endling", "Endling")):
        flat_item(name + "_spawn_egg")
        names[f"entity.{NS}.{name}"] = title
        names[f"item.{NS}.{name}_spawn_egg"] = title + " Spawn Egg"
    shaped("void_charm", ["LSL", "SPS", "LAL"], 1, "equipment", L="lumen_fruit", S="star_shard", P="minecraft:ender_pearl", A="ender_amber")
    shaped("star_compass", [" S ", "SCS", " S "], 1, "equipment", S="star_shard", C="minecraft:compass")


def drops(name, *items):
    """What a creature drops: item, least, most, and how many more with Looting."""
    put(DATA / NS / f"loot_table/entities/{name}.json", {"type": f"{MC}:entity", "random_sequence": f"{NS}:entities/{name}", "pools": [
        {"rolls": 1, "entries": [{"type": f"{MC}:item", "name": i, "modifier": [count(lo, hi), {"type": f"{MC}:enchanted_count_increase", "enchantment": f"{MC}:looting",
                                                                                               "count": {"type": f"{MC}:uniform", "min": 0.0, "max": more}}]}]} for i, lo, hi, more in items]})


def write_creatures():
    drops("skyray", ("minecraft:phantom_membrane", 0, 2, 1.0))
    drops("void_stalker", ("minecraft:ender_pearl", 0, 2, 1.0), (f"{NS}:star_shard", 0, 2, 1.0))
    drops("shardling", (f"{NS}:star_shard", 0, 1, 1.0))
    drops("crystal_colossus")
    drops("endling")
    # The scales belong to the dragon armor. Without it the tag is empty and nothing falls.
    drops("nest_dragon", (f"{NS}:star_shard", 3, 8, 1.0), ("minecraft:dragon_breath", 1, 3, 1.0), ("minecraft:experience_bottle", 4, 10, 1.0))
    file = DATA / NS / "loot_table/entities/nest_dragon.json"
    files[file]["pools"].append({"rolls": 1, "condition": {"type": f"{MC}:random_chance", "chance": 0.5}, "entries": [{"type": f"{MC}:tag", "expand": False, "items": f"#{NS}:dragon_scraps"}]})
    put(DATA / NS / "tags/item/dragon_scraps.json", {"values": [{"id": f"{NS}:dragon_scale", "required": False}]})
    tag("entity_type", f"{NS}:keeps_own_strength", "crystal_colossus")


def chest(name, *pools):
    """Each pool: rolls from, rolls to, then its items as (id, weight, from, to). An item without an id is nothing."""
    def entry(i, weight, lo, hi):
        e = {"type": f"{MC}:empty"} if i is None else {"type": f"{MC}:item", "name": i if ":" in i else f"{MC}:{i}"}
        return {**e, "weight": weight, **({"modifier": count(lo, hi)} if hi > 1 else {})}
    put(DATA / NS / f"loot_table/chests/{name}.json", {"type": f"{MC}:chest", "random_sequence": f"{NS}:chests/{name}", "pools": [
        {"rolls": lo if lo == hi else {"type": f"{MC}:uniform", "min": lo, "max": hi}, "entries": [entry(*i) for i in items]} for lo, hi, *items in pools]})


def write_chests():
    shard, fruit, amber, charm, compass = (f"{NS}:{i}" for i in ("star_shard", "lumen_fruit", "ender_amber", "void_charm", "star_compass"))
    small = [("ender_pearl", 12, 1, 4), ("chorus_fruit", 10, 2, 8), (fruit, 12, 2, 5), (shard, 10, 1, 4), ("iron_ingot", 8, 3, 8), ("gold_ingot", 8, 2, 7), ("diamond", 4, 1, 3), ("obsidian", 5, 2, 6)]
    good = [("diamond", 12, 2, 6), (shard, 14, 3, 8), ("golden_apple", 6, 1, 2), ("shulker_shell", 5, 1, 2), ("ancient_debris", 4, 1, 2), ("experience_bottle", 8, 4, 12), ("diamond_chestplate", 2, 1, 1), ("diamond_sword", 3, 1, 1), ("ender_pearl", 8, 3, 8)]
    chest("end_home", (3, 5, *small))
    chest("end_shrine", (2, 4, *small), (1, 1, (None, 5, 1, 1), (compass, 1, 1, 1)))
    chest("end_smith", (3, 5, ("iron_ingot", 12, 4, 10), ("gold_ingot", 8, 3, 8), ("diamond", 7, 1, 4), (shard, 10, 2, 6), ("blaze_powder", 6, 2, 6), ("ancient_debris", 2, 1, 1)))
    chest("end_elder", (4, 6, *small), (1, 2, *good), (1, 1, (None, 3, 1, 1), (compass, 2, 1, 1)))
    # The amber lies only where something watches over it, or where the way is long.
    chest("end_observatory", (3, 5, *good), (2, 4, *small), (1, 1, (compass, 1, 1, 1)), (1, 1, (None, 1, 1, 1), (amber, 1, 1, 1)))
    chest("end_bones", (3, 5, *good), (2, 4, ("bone", 10, 4, 12), ("bone_block", 5, 1, 4), (fruit, 8, 2, 6)), (1, 1, (amber, 1, 1, 2)))
    chest("end_nest", (3, 5, *good), (1, 1, (amber, 1, 1, 3)), (1, 1, (None, 5, 1, 1), (charm, 1, 1, 1)))
    chest("end_ruins", (4, 6, *good), (1, 1, (amber, 1, 1, 2)), (1, 1, (None, 3, 1, 1), (charm, 1, 1, 1), (f"{NS}:dragon_scroll", 1, 1, 1)))
    chest("end_sanctum", (3, 5, *good), (1, 2, (shard, 1, 2, 4)))
    names.update({f"structure.{NS}.{k}": v for k, v in {
        "end_village": "Village of the End", "star_observatory": "Star Observatory", "dragon_bones": "Bones of an Ancient Dragon", "crystal_sanctum": "Crystal Sanctum",
        "dragon_nest": "Dragon Nest", "sky_ruins": "Ruined Sky Road", "wayside_shrine": "Wayside Shrine"}.items()})
    names[f"structure.{MC}.end_city"] = "End City"


def write():
    lang = ASSETS / "lang/en_us.json"
    text = json.loads(lang.read_text())
    text.update(names)
    lang.write_text(json.dumps(text, indent=2, ensure_ascii=False) + "\n")
    for (kind, name), values in tags.items():
        ns, path = name.split(":") if ":" in name else (MC, name)
        file = DATA / ns / f"tags/{kind}/{path}.json"
        old = json.loads(file.read_text()).get("values", []) if file.exists() else []
        put(file, {"replace": False, "values": old + [v for v in dict.fromkeys(values) if v not in old]})
    for path, data in files.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data, indent=2) + "\n")
    print(len(files), "files")


if __name__ == "__main__":
    draw()
    write_blocks()
    write_items()
    write_creatures()
    write_chests()
    write()
