#!/usr/bin/env python3
"""Makes the elder dragon: its shape (assets/livingseasons/dragon/elder.json) and its textures.

Run from anywhere: python3 tools/dragon/build_elder.py [--look folder]
Needs Pillow and numpy. Everything is drawn by this file; there is no other source for the pictures.

It has the skeleton of the other dragons (build_dragon.py), so that it walks and flies like them, with a longer neck and
tail, a second pair of wings and a ring of crystals behind the head. It is drawn at three times their size, so its
textures have three pixels to a unit of the model: in the world they come out as fine as the pixels of blocks.

There are five textures. The plain one, what always glows (gold, stars, eyes and the seven crystals), and three
white ones for the shimmer. The game gives each of those three a color of its own and moves the colors round, and since
every place on the dragon lies between two of the three, the colors flow over it from the head to the tail.
With --look it also draws a few views of it, to judge the shape without starting the game.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import build_dragon as bd
from build_dragon import BONES, bone, box, pair

FINE = 3
bd.SIZE = 320
bd.HEIGHT = 224
bd.SHARED |= {"ember", "gold", "gem", "wisp", "hair", "steel", "wood", "mane", "finger"} | {f"kind{i}" for i in range(7)}

HIDE = ("040408", "08080e", "0d0e17", "141621", "1d202e", "2a2e40", "3c4157")
BELLY = ("0b090d", "17131a", "272029", "3b313a", "54474c", "75645f")
SAIL = ("040409", "07070f", "0b0b18", "101123", "17182f")
HORN = ("08070b", "141218", "24202a", "39333f", "564d59", "7d717c")
GOLD = ("2e1f0e", "573a17", "8a6224", "bd8c3a", "e8c676", "fff0c4")
ASH = ("4d4c50", "6b6968", "8c8881", "b5afa3")
HAIR = ("5c5a60", "8a878a", "b9b5b2", "e0dcd4")
STEEL = ("2f3238", "4d525b", "7a818c", "adb4bd")
MANE = ("08080f", "10101b", "1a1a2b", "282941", "3d3f5f")
LEATHER = ("2c1218", "42191f", "5c2329", "7a3034")
# One crystal for each of the seven dragons, in the order of DragonKind.
SEVEN = (("5a10b8", "a84cff"), ("a81c04", "ff5a14"), ("2a78b0", "8adcff"), ("8a1450", "e8408c"), ("a86004", "ffb41e"), ("04645c", "18c8b0"), ("0c2c9c", "2a74ff"))


# --- Shape ---

BROKEN = ("blade_body2", "blade_neck5", "blade_tail3", "blade_tail4", "blade_tail8")


def blade(name, parent, at, lean, h, wide=2):
    """A crystal on the back that leans to the tail and grows out of a socket of horn."""
    b = bone(name, parent, at, (-lean, 0, 0))
    box(b, (-wide / 2 - 0.5, -2, -3), (wide + 1, 3, 6), "horn")
    low, high = round(h * 0.45), round(h * 0.4)
    if name in BROKEN:
        box(b, (-wide / 2, -low + 1, -2.5), (wide, low - 1, 5), "mane")
        return
    box(b, (-wide / 2, -low, -2.5), (wide, low, 5), "mane")
    box(b, (-wide / 2 + 0.25, -low - high + 1, -1), (max(1, wide - 1), high, 3), "mane")
    box(b, (-0.5, -h, 0.5), (1, h - low - high + 2, 2), "mane")


def horn(name, parent, at, rot, parts):
    """A horn that curves from piece to piece: (thickness, length, turn up, turn out)."""
    here, where = parent, at
    for i, (w, l, up, out) in enumerate(parts):
        turn = rot if i == 0 else (up, out, 0)
        pair(f"{name}{i}_*", here, where, turn, [((-w / 2, -w / 2, -1), (w, w, l + 1), "horn" if i < len(parts) - 1 else "gold")])
        here, where = f"{name}{i}_*", (0, 0, l - 0.5)


def wing(tag, at, arm, mid, tip, thick, deep):
    pair(f"wing{tag}_*", "body", at, (0, 0, 0), [((-2, -thick / 2, -thick / 2), (arm + 2, thick, thick), "hide"), ((arm - 3, -thick / 2 - 1, -thick / 2 - 1), (4, thick + 2, thick + 2), "gold")])
    pair(f"sail{tag}1_*", f"wing{tag}_*", (0, 0, 0), (0, 0, 0), [((-1, 0, 1), (arm + 1, 0, deep[0]), "sail1", ["up"])])
    pair(f"mid{tag}_*", f"wing{tag}_*", (arm, 0, 0), (0, 0, 0), [((-2, -thick / 2 + 0.5, -thick / 2 + 0.5), (mid + 2, thick - 1, thick - 1), "hide"),
        ((-1, -1, -thick / 2 - 7), (2, 2, 8), "gold"), ((-4, -1, -thick / 2 - 4), (2, 2, 5), "horn"), ((mid - 2, -thick / 2, -thick / 2), (3, thick, thick), "gold")])
    pair(f"sail{tag}2_*", f"mid{tag}_*", (0, 0, 0), (0, 0, 0), [((0, 0, 1), (mid, 0, deep[1]), "sail2", ["up"])])
    pair(f"tip{tag}_*", f"mid{tag}_*", (mid, 0, 0), (0, 0, 0), [((-1, -1, -1), (tip // 2, 2, 2), "horn"), ((tip // 2 - 1, -0.5, -0.5), (tip - tip // 2 + 3, 1, 1), "gold")])
    pair(f"sail{tag}3_*", f"tip{tag}_*", (0, 0, 0), (0, 0, 0), [((0, 0, 0), (tip, 0, deep[2]), "sail3", ["up"])])
    for i, a in enumerate((30, 60)):
        pair(f"finger{tag}{i}_*", f"sail{tag}3_*", (0, 0, 0), (0, -math.radians(a), 0), [((1, -0.5, -0.5), (round(min(tip, deep[2]) * 0.93), 1, 1), "finger")])


NECK, TAIL = 7, 11


def shape():
    body = bone("body", None, (0, -3, 0))
    box(body, (-9, -9, -21), (18, 17, 15), "hide")
    box(body, (-8, -8, -6), (16, 15, 12), "hide")
    box(body, (-7.5, -8, 5), (15, 14, 10), "hide")
    box(body, (-10, -10, -18), (20, 8, 10), "hide")
    for i in range(7):
        w = 14 - i
        box(body, (-w / 2, 6.5 - 0.35 * i, -21 + i * 4.6), (w, 3, 5), "plate")
    box(body, (-6, -4, -23), (12, 11, 3), "armor")
    heart = bone("heart", "body", (0, 0.5, -23), (0, 0, math.pi / 4))
    box(heart, (-4, -4, -1), (8, 8, 2), "gold")
    box(heart, (-3, -3, -2), (6, 6, 2), "gem")
    for i, (y, z, h) in enumerate(((-9.5, -17, 15), (-9.5, -11, 18), (-8.5, -5, 17), (-7.5, 7, 16), (-7.5, 12, 14))):
        blade(f"blade_body{i}", "body", (0, y, z), 0.55, h)
    pair("pauldron_*", "body", (9, -4, -13), (0, 0, 0.25), [((-1, -5, -6), (3, 9, 12), "armor"), ((0, 3, -5), (2, 4, 10), "armor"), ((1, -7, -4), (2, 3, 8), "gold")])
    pair("guard_*", "body", (7.5, -4, 8), (0, 0, 0.15), [((-1, -3, -5), (3, 8, 11), "armor")])
    saddle = bone("saddle", "body", (0, -7, -1))
    box(saddle, (-6, -2, -3), (12, 2, 9), "leather")
    box(saddle, (-6, -6, 4), (12, 4, 2), "leather")
    box(saddle, (-7, -7, 5), (14, 2, 1), "gold")
    box(saddle, (-2, -5, -4), (4, 4, 2), "gold")
    box(saddle, (-9, -2, 0), (18, 17, 3), "strap")
    # The neck, from the shoulders to the head.
    parent, pivot = "body", (0, -3, -19)
    for i, w in enumerate((13, 12, 11, 10, 9, 9, 8), 1):
        l = 7
        n = bone(f"neck{i}", parent, pivot)
        box(n, (-w / 2, -w / 2, -l), (w, w, l + 2), "hide")
        box(n, (-w / 2 + 2, w / 2 - 1.5, -l + 0.5), (w - 4, 2, 6), "plate")
        blade(f"blade_neck{i}", f"neck{i}", (0, -w / 2, -l + 4), 0.6, 14 - i)
        parent, pivot = f"neck{i}", (0, 0, -l)
    head = bone("head", f"neck{NECK}", (0, 0, -5))
    box(head, (-5.5, -5.5, -9), (11, 9, 11), "skull")
    box(head, (-4, -2.5, -21), (8, 5, 12), "snout")
    box(head, (-2.5, -4.5, -17), (5, 3, 9), "armor")
    box(head, (-3, -3.5, -21.5), (6, 2, 4), "snout")
    box(head, (-3.5, -6.5, -8), (7, 2, 9), "armor")
    jaw = bone("jaw", "head", (0, 3, -2))
    box(jaw, (-4.5, 0, -5), (9, 4, 7), "jaw")
    box(jaw, (-3, 0, -18), (6, 3, 13), "jaw")
    # A beard of long strands, which DragonModel lets swing.
    for i, (x, z, long) in enumerate(((0, -16, 3), (2, -14, 3), (-2, -14, 2), (3, -10, 3), (-3, -10, 3), (1, -7, 2), (-2, -5, 2), (0, -11, 3), (0, -7, 3))):
        here, where = "jaw", (x, 3, z)
        for k in range(long):
            strand = bone(f"beard{i}_{k}", here, where, ((0.5 if k == 0 else -0.12), 0, 0))
            box(strand, (-1, 0, -0.5) if k < long - 1 else (-0.5, 0, -0.5), (2 if k < long - 1 else 1, 6 if k else 5, 1), "hair")
            here, where = f"beard{i}_{k}", (0, 5 if k else 4, 0)
    chin = bone("chin", "jaw", (0, 2.5, -16), (-0.75, 0, 0))
    box(chin, (-1, -1, 0), (2, 2, 7), "gold")
    pair("jowl_*", "jaw", (4.5, 1, -1), (-0.2, 0.5, 0), [((-1, -1, 0), (2, 2, 9), "horn"), ((-0.5, -0.5, 8), (1, 1, 5), "gold")])
    pair("brow_*", "head", (4, -4.5, -8.5), (0.34, -0.25, 0), [((-1, -2, -3), (3, 3, 8), "armor"), ((-0.5, -2.5, 4), (2, 2, 8), "horn"), ((0, -2, 11), (1, 1, 4), "ember")])
    # Eyelids. They lie over the painted eyes, and DragonModel closes them.
    pair("lid_*", "head", (5.5, -5, -10), (0, 0, 0), [((-0.75, 0, 0), (1, 5, 9), "lid")])
    # A little inside of the lips: with both on one plane the teeth shone through the skin.
    pair("teeth_*", "head", (2.75, 2, -20.5), (0, 0, 0), [((0, 0, 0), (1, 5, 1), "tooth"), ((0, 0, 3), (1, 2, 1), "tooth"), ((0, 0, 5), (1, 4, 1), "tooth"), ((0, 0, 8), (1, 2, 1), "tooth"), ((0, 0, 10), (1, 3, 1), "tooth")])
    pair("under_*", "jaw", (1.7, 0, -17), (0, 0, 0), [((0, -2, 0), (1, 2, 1), "tooth"), ((0, -1, 4), (1, 1, 1), "tooth"), ((0, -2, 8), (1, 2, 1), "tooth")])
    pair("cheek_*", "head", (5.5, 0, 0), (0, 0.5, 0.1), [((-1, -6, 0), (1, 12, 13), "fin", ["east"])])
    nose = bone("nose", "head", (0, -3.5, -17), (-0.7, 0, 0))
    box(nose, (-1, -6, -1), (2, 7, 3), "horn")
    box(nose, (-0.5, -9, 0), (1, 4, 1), "gold")
    horn("great", "head", (3.8, -5, -1), (0.35, 0.42, 0), [(5, 8, 0, 0), (4, 9, 0.12, 0.12), (3, 9, 0.3, -0.12), (2, 8, 0.38, -0.25), (1, 7, 0.35, -0.2)])
    # The right one broke off long ago.
    BONES[:] = [b for b in BONES if b["name"] not in ("great3_right", "great4_right")]
    horn("side", "head", (5, -2, -1), (0.02, 0.75, 0), [(3, 7, 0, 0), (2, 7, 0.1, -0.3), (1, 6, 0.2, -0.3)])
    horn("small", "head", (2, -6, 0), (0.95, 0.15, 0), [(2, 6, 0, 0), (1, 6, -0.25, 0)])
    for i, turn in enumerate(((0.05, 1.1), (0.1, -0.5), (0.05, -0.25))):
        pair(f"whisker{i}_*", "head" if i == 0 else f"whisker{i - 1}_*", (3.8, 0.5, -18) if i == 0 else (0, 0, 9), (turn[0], turn[1], 0), [((-0.5, -0.5, 0), (1, 1, 10), "wisp")])
    # A ring that turns behind the head, with a crystal for each of the seven dragons and a black thorn between them.
    halo = bone("halo", "head", (0, -3, 7), (0.18, 0, 0))
    ring = bone("ring", "halo", (0, 0, 0))
    turn = 2 * math.pi / 14
    for i in range(14):
        arc = bone(f"arc{i}", "ring", (0, 0, 0), (0, 0, turn * (i + 0.5)))
        box(arc, (-4, -17.5, -0.5), (8, 1, 1), "gold")
        c = bone(f"crystal{i}", "ring", (0, 0, 0), (0, 0, turn * i))
        if i % 2 == 0:
            skin = f"kind{i // 2}"
            box(c, (-1.5, -22, -1.5), (3, 7, 3), skin)
            box(c, (-1, -26, -1), (2, 4, 2), skin)
            box(c, (-0.5, -30, -0.5), (1, 4, 1), skin)
            box(c, (-1, -15, -1), (2, 3, 2), skin)
        else:
            box(c, (-1, -21, -1), (2, 6, 2), "horn")
            box(c, (-0.5, -25, -0.5), (1, 4, 1), "gold")
    # The tail.
    parent, pivot = "body", (0, -2, 13)
    for i, w in enumerate((12, 11, 10, 9, 8, 7, 6, 5, 5, 4, 3), 1):
        l = 9
        t = bone(f"tail{i}", parent, pivot)
        box(t, (-w / 2, -w / 2, 0), (w, w, l + 1), "hide")
        if i < 9:
            box(t, (-w / 2 + 1, w / 2 - 1.5, 1), (w - 2, 2, 7), "plate")
        if i < 11:
            blade(f"blade_tail{i}", f"tail{i}", (0, -w / 2 + 0.5, 4), 0.7, max(5, 14 - i), 2 if i < 8 else 1)
        parent, pivot = f"tail{i}", (0, 0, l)
    star = bone("star", f"tail{TAIL}", (0, 0, 6))
    box(star, (-14, 0, 0), (28, 0, 34), "spade", ["up"])
    box(star, (0, -9, 2), (1, 18, 26), "keel", ["east"])
    box(star, (-1, -1, -2), (2, 2, 20), "gold")
    pair("star_*", "star", (1.5, 0, 0), (0, 1.0, 0), [((-1, -1, 0), (2, 2, 10), "gold")])
    # What those who came before left in its back.
    for i, (parent, at, turn, long) in enumerate((("body", (5, -8, -9), (0.5, 0, 0.75), 20), ("body", (-6, -7, 2), (-0.35, 0, -0.6), 15), ("tail2", (3, -5, 5), (-0.5, 0, 0.5), 13), ("neck3", (-4, -3, -3), (0.3, 0, -0.9), 12))):
        shaft = bone(f"relic{i}", parent, at, turn)
        if i % 2 == 0:
            box(shaft, (-0.5, -long, -0.5), (1, long, 1), "wood")
        else:
            box(shaft, (-1, -long + 5, -0.5), (2, long - 5, 1), "steel")
            box(shaft, (-3, -long + 4, -1), (6, 1, 2), "gold")
            box(shaft, (-0.5, -long, -0.5), (1, 4, 1), "wood")
    # Legs, at the places that DragonModel expects.
    pair("arm_*", "body", (9, 2, -13), (0.35, 0, -0.08), [((-3.5, -4, -4), (8, 16, 9), "hide")])
    pair("forearm_*", "arm_*", (0, 11, 0), (-0.7, 0, 0.08), [((-2.5, -2, -2.5), (5, 15, 6), "hide"), ((-3, 1, -3.5), (6, 8, 3), "armor"), ((-0.5, -2, 3), (1, 2, 6), "gold")])
    claws = lambda y, z, wide: [((x - 0.5, y, z), (1, 2, 5), "claw") for x in (-wide, 0, wide)]
    pair("hand_*", "forearm_*", (0, 12, 0.5), (0.35, 0, 0), [((-3.5, -1, -6), (7, 3, 9), "hide"), *claws(0, -10, 2.7)])
    pair("thigh_*", "body", (8, 0, 8), (-0.55, 0, -0.06), [((-3, -5, -6), (8, 18, 12), "hide")])
    pair("shin_*", "thigh_*", (0.5, 12, 1), (1.05, 0, 0.06), [((-3, -2, -3), (6, 15, 7), "hide"), ((-3.5, 0, -4), (7, 9, 3), "armor"), ((-0.5, 8, 3), (1, 2, 5), "gold")])
    pair("foot_*", "shin_*", (0, 12, 1), (-0.5, 0, 0), [((-4, -1, -8), (8, 3, 12), "hide"), *claws(0, -12, 3)])
    wing("", (8, -8, -13), 32, 38, 46, 6, (44, 50, 50))
    wing("b", (7, -5, 3), 18, 22, 28, 4, (26, 32, 32))


# --- Noise, for whole pictures at once ---

def hash3(x, y, z, seed=0):
    seed = int(seed)
    n = (x.astype(np.int64) * 374761393 + y.astype(np.int64) * 668265263 + z.astype(np.int64) * 2147483647 + seed * 1274126177) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    n = ((n ^ (n >> 16)) * 2246822519) & 0xffffffff
    return ((n ^ (n >> 15)) & 0xffff) / 65535


def smooth(x, y, z, seed=0):
    x, y, z = np.broadcast_arrays(x, y, z)
    ix, iy, iz = np.floor(x), np.floor(y), np.floor(z)
    fx, fy, fz = (f * f * (3 - 2 * f) for f in (x - ix, y - iy, z - iz))
    out = 0
    for dx, wx in ((0, 1 - fx), (1, fx)):
        for dy, wy in ((0, 1 - fy), (1, fy)):
            for dz, wz in ((0, 1 - fz), (1, fz)):
                out = out + wx * wy * wz * hash3(ix + dx, iy + dy, iz + dz, seed)
    return out


def cloud(x, y, z, seed=0):
    return 0.55 * smooth(x, y, z, seed) + 0.3 * smooth(x * 2.1, y * 2.1, z * 2.1, seed + 1) + 0.15 * smooth(x * 4.3, y * 4.3, z * 4.3, seed + 2)


def rgb(ramp):
    return np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in ramp], dtype=float)


def pick(ramp, t):
    """Steps, not a blend: it has to look like it was painted with a few colors."""
    colors = rgb(ramp)
    return colors[np.clip(np.floor(t), 0, len(colors) - 1).astype(int)]


def step(a, b, t):
    t = np.clip((t - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


# --- Paint ---

class Skin:
    """What a face of a box looks like: its color, the light that is always there (color and strength), and that of the shimmer."""

    def __init__(self, color):
        n = color.shape[:2]
        self.color = color
        self.glow = np.zeros((*n, 3))
        self.shine = np.zeros(n)
        self.one = np.zeros(n)
        self.two = np.zeros(n)
        self.keep = np.ones(n, dtype=bool)

    def light(self, where, ramp, t, strength=1.0):
        t = np.broadcast_to(np.asarray(t, dtype=float), where.shape)
        strength = np.broadcast_to(np.asarray(strength, dtype=float), where.shape)
        self.glow[where] = pick(ramp, t)[where]
        self.shine[where] = strength[where]


STAR = ("9fb4ff", "ffffff")


def stars(s, x, y, z, seed, many=0.004):
    h = hash3(np.floor(x * FINE), np.floor(y * FINE), np.floor(z * FINE), seed)
    s.light(h > 1 - many, STAR, np.where(h > 1 - many * 0.6, 1, 0), 0.95)


def hide(face, x, y, z, i, j, w, h, name):
    """Scales in rows, dark with a worn golden rim here and there, and light that flows along the flanks."""
    upright = face not in ("top", "belly")
    across = y if upright else x
    size = 2.0
    row = np.floor(across / size)
    along = z / 3 + (row % 2) * 0.5
    u, v = along - np.floor(along), across / size - row
    # A scale is round towards the tail.
    edge = np.hypot((u - 0.35) * 1.5, (v - 0.5) * 1.15)
    broad = cloud(x / 9, y / 9, z / 11, 5)
    own = hash3(np.floor(along), row, np.floor(x / 9) * 0, 7)
    t = 1.1 + 2.6 * broad + 0.9 * own - 1.6 * step(0.5, 0.72, edge) + 0.8 * (1 - step(0.12, 0.3, edge))
    t += {"top": 0.7, "belly": -0.6}.get(face, 0)
    if upright:
        t += 0.9 * (1 - j / h) - 0.7 * (j / h)
    s = Skin(pick(HIDE, t))
    # Age: the edges of the scales have worn pale, above all on the back, and some scales are missing.
    worn = cloud(x / 8, y / 8, z / 8, 21) + (0.14 if face == "top" else -0.12 * np.clip((y + 6) / 12, 0, 1) if upright else -0.2)
    rim = (edge > 0.5) & (edge < 0.78) & (worn > 0.5)
    s.color[rim] = pick(ASH, (worn - 0.5) * 9 + 1.2 * own - 0.4)[rim]
    gone = (own > 0.94) & (edge < 0.6)
    s.color[gone] = pick(("1c1013", "2b171a", "3a2023"), 3 * smooth(x, y, z, 23))[gone]
    # Long scars, one beside the other, as claws leave them.
    if upright:
        for n, (cz, cy) in enumerate(((-9, -4), (9, -2), (-34, -4), (28, -3))):
            for k in (0, 2.2, 4.4):
                far = np.abs((z - cz - k) + 0.55 * (y - cy)) + 0.4 * (smooth(x, y / 2, z, 25) - 0.5)
                here = np.abs(y - cy) < 4.2 - 0.4 * k
                s.color[here & (far < 0.55)] = (122, 84, 82)
                s.color[here & (far >= 0.55) & (far < 0.95)] = rgb(HIDE)[0]
    # Two ribbons of light, like the northern lights, that fade in and out.
    middle = y + 3 + 3.2 * np.sin(z / 9.5) + 1.1 * np.sin(z / 3.7 + 1)
    for part, off, wide in ((s.one, 0, 0.9), (s.two, 2.6, 0.55)):
        near = np.abs(middle - off) + (smooth(x / 2, y / 2, z / 4, 31) - 0.5) * 1.4
        flow = step(0.36, 0.62, cloud(x / 14, y / 20, z / 13, 33 + off))
        light = (1 - step(wide * 0.35, wide, near)) * flow if upright else np.zeros_like(x)
        part[:] = np.maximum(part, light * 0.95)
    # Cracks between the scales, as if there was a fire under them.
    crack = np.abs(cloud(x / 10, y / 10, z / 10, 35) - 0.5)
    s.one[(crack < 0.018) & (edge > 0.42)] = 1
    s.one[(crack < 0.05) & (edge > 0.6)] = np.maximum(s.one, 0.55)[(crack < 0.05) & (edge > 0.6)]
    if face == "top":
        dust = cloud(x / 6, y / 6, z / 9, 41)
        s.one[:] = np.maximum(s.one, step(0.56, 0.75, dust) * 0.35)
    s.one[(u < 0.12) | (edge > 0.7)] *= 0.55
    stars(s, x, y, z, 51)
    return s


def plate(face, x, y, z, i, j, w, h, name):
    rim = np.minimum(np.minimum(i, w - i), np.minimum(j, h - j))
    broad = cloud(x / 5, y / 5, z / 5, 61)
    s = Skin(pick(BELLY, 1.2 + 3 * broad + 1.1 * (1 - np.abs(i / w - 0.5) * 2) - 1.4 * (rim < 0.5) + 0.8 * ((rim > 0.5) & (rim < 1))))
    seam = (z - np.floor(z / 4.6) * 4.6) < 0.4
    s.one[seam] = 0.5
    return s


def metal(ramp, face, x, y, z, i, j, w, h, glow=0.0):
    rim = np.minimum(np.minimum(i, w - i), np.minimum(j, h - j))
    grain = smooth(x / 1.3, y / 1.3, z / 4, 71)
    t = 1.4 + 1.6 * grain + {"top": 1.2, "belly": -0.8}.get(face, 0) + 0.9 * (rim < 0.4) * (min(w, h) > 1.5)
    s = Skin(pick(ramp, t))
    if glow:
        s.light(grain > 0.35, GOLD, 2 + 2.5 * grain, glow)
    return s


def armor(face, x, y, z, i, j, w, h, name):
    """Night-blue plates with a golden border and a line of light engraved in them."""
    rim = np.minimum(np.minimum(i, w - i), np.minimum(j, h - j))
    broad = cloud(x / 4, y / 4, z / 4, 81)
    s = Skin(pick(HIDE, 2.2 + 2.6 * broad + 0.8 * (1 - j / h)))
    if min(w, h) >= 3:
        border = rim < 0.99
        s.color[border] = pick(GOLD, 1.3 + 2 * smooth(x, y, z, 82) + (rim < 0.34))[border]
        if min(w, h) >= 5:
            cx, cy = i / w - 0.5, j / h - 0.5
            line = np.abs(np.abs(cx) + np.abs(cy) - 0.27)
            s.one[line < 0.5 / min(w, h)] = 1
            s.two[np.abs(cx) + np.abs(cy) < 0.09] = 1
    return s


def snout(face, x, y, z, i, j, w, h, name):
    s = hide(face, x, y, z, i, j, w, h, name)
    s.one[:] = 0
    s.two[:] = 0
    if face == "belly":
        s.color[:] = pick(("4a1024", "6d1a32", "8c2740"), 3 * smooth(x, y, z, 91))
        s.one[np.abs(x) < 0.8] = 0.6
        s.shine[:] = 0
    elif face == "north" and h > 4:
        hole = (np.abs(np.abs(i - w / 2) - w * 0.27) < 0.7) & (np.abs(j - h * 0.35) < 0.5)
        s.color[hole] = (4, 4, 8)
        s.one[hole] = 0.8
    elif face in ("west", "east"):
        lip = h - j < 0.7
        s.color[lip] = pick(GOLD, 1.5 + 1.5 * smooth(x, y, z, 92))[lip]
    return s


def skull(face, x, y, z, i, j, w, h, name):
    s = snout(face, x, y, z, i, j, w, h, name) if face in ("west", "east") else hide(face, x, y, z, i, j, w, h, name)
    if face not in ("west", "east"):
        return s
    # The eye: a long almond that is drawn down to the nose, with a slit and a star in it.
    at = bd.flat("head")
    ez, ey = z - at[2] + 5.4, y - at[1] + 1.5
    t = ez / 3.6
    top, low = -1.5 * (1 - t * t) + 0.35 * t, 1.15 * (1 - t * t)
    inside = (np.abs(t) < 1) & (ey > top - ez * 0.12) & (ey < low - ez * 0.12)
    around = (np.abs(ez) < 5) & (ey > top - 1 - ez * 0.12) & (ey < low + 0.8 - ez * 0.12)
    s.color[around] = rgb(HIDE)[0]
    s.shine[around] = 0
    r = np.hypot(ez, ey * 1.2)
    s.light(inside, ("ff2a10", "ff7a18", "ffd23c", "fff6c0"), 3.4 - r * 1.05, 1)
    s.color[inside] = (255, 150, 40)
    if face == "west":
        # This eye went blind in a fight. A scar runs over it.
        s.light(inside, ("8fa0a8", "c4d4da", "eef8fa"), 2.6 - r, 0.8)
        s.color[inside] = (196, 210, 214)
        scar = (np.abs(ez - 0.45 * ey) < 0.45) & (ey > -4) & (ey < 5)
        s.color[scar] = (138, 96, 92)
        s.shine[scar] = 0
        return s
    slit = inside & (np.abs(ez + 0.1) < 0.34)
    s.color[slit] = (10, 4, 16)
    s.shine[slit] = 0
    mark = (np.abs(ey - 2.6 - 0.35 * ez) < 0.35) & (ez > -4) & (ez < 6)
    s.one[mark] = 1
    return s


def crystal(ramp, face, x, y, z, i, j, w, h):
    """Cut faces: lighter at one edge, with sparks inside. Always glowing."""
    t = 0.45 * (1 - j / h) + 0.35 * i / w + 0.5 * smooth(x / 1.2, y / 2, z / 1.2, 101)
    s = Skin(pick(ramp, t * len(ramp) * 0.75))
    s.light(np.ones(x.shape, dtype=bool), ramp, t * len(ramp) * 0.75 + 0.6 * (np.minimum(i, w - i) < 0.35), 0.95)
    return s


def mane(face, x, y, z, i, j, w, h, name):
    """The crystals of the back: black at the root, full of light at the tip."""
    up = 1 - j / h if face not in ("top", "belly") else np.ones_like(x) * (face == "top")
    grain = smooth(x, y / 2, z, 111)
    s = Skin(pick(MANE, 0.6 + 2.6 * up + 1.2 * grain))
    s.one[:] = np.round(np.clip(up * 1.3 - 0.55 + 0.4 * (grain - 0.5), 0, 1) * 4) / 4 * 0.9
    s.one[np.minimum(i, w - i) < 0.34] = 0.95
    return s


def sail_edge(skin, u, v, w, h):
    """How far a place on a sail is from its ragged edge. Negative is off the sail. And whether a painted finger runs there."""
    if skin == "sail1":
        reach = h * (0.84 + 0.13 * u / w - 0.2 * np.sin(np.pi * u / w))
        return reach - v, u > w - 1
    if skin == "sail2":
        # One more finger in the middle.
        t = (u / w * 2) % 1
        reach = h * (0.95 + 0.03 * u / w - 0.15 * np.sin(np.pi * t))
        return reach - v, (u > w - 0.8) | (np.abs(u - w / 2) < 0.6)
    r, a = np.hypot(u, v), np.degrees(np.arctan2(v, u))
    t = (a / 30) % 1
    reach = np.interp(a, (0, 30, 60, 90), (w, h * 0.99, h * 0.99, h * 0.97)) - h * 0.2 * np.sin(np.pi * t)
    # The first finger is the bone itself.
    return reach - r, (np.abs(a - 90) * np.pi / 180 * r < 0.7) & (r > 2)


def sail(skin, face, x, y, z, i, j, w, h, name):
    """A piece of the night sky: dim clouds, veins of light and stars, some of them joined."""
    left, finger = sail_edge(skin, i, j, w, h)
    # The same picture over all three sails.
    across = i + {"1": 0, "2": 32, "3": 70}[skin[4]] * (0.58 if "b" in name.split("_")[0] else 1)
    seed = 120 if "b" not in name.split("_")[0] else 150
    swirl = 5 * smooth(across / 16, j / 16, 0.5, seed)
    a = cloud(across / 13 + swirl * 0.35, j / 11 + swirl * 0.2, 0.5, seed + 1)
    b = cloud(across / 10 - swirl * 0.3, j / 14, 5.5, seed + 4)
    # Torn: slits that come in from the edge, and holes.
    slits = smooth(across / 2.6, j / 40, 0.5, seed + 30)
    left = left - 15 * (h / 50) * step(0.72, 0.9, slits)
    hole = smooth(across / 5, j / 7, 2.5, seed + 31)
    left = np.where(left < h * 0.6, np.minimum(left, (0.86 - hole) * 30), left)
    s = Skin(pick(SAIL, 0.5 + 3.6 * a + 0.8 * j / h))
    s.one[:] = np.round(step(0.46, 0.78, a) * 6) / 6 * 0.5
    s.two[:] = np.round(step(0.52, 0.8, b) * 5) / 5 * 0.4
    # Veins of light run through the skin, thick at the bones and thin at the edge.
    warp = 6 * smooth(across / 9, j / 9, 0.5, seed + 20)
    for n, scale in ((21, 11), (23, 6)):
        vein = np.abs(smooth((across + warp) / scale, (j - warp) / (scale * 1.6), 0.5, seed + n) - 0.5)
        thin = 0.034 if scale > 8 else 0.02
        s.one[vein < thin] = 0.95 if scale > 8 else 0.6
        s.one[(vein >= thin) & (vein < thin * 2.4)] = np.maximum(s.one, 0.4)[(vein >= thin) & (vein < thin * 2.4)]
    # Bright at the edge, as if light ran along it.
    s.one[:] = np.maximum(s.one, 0.95 * (left < 0.8))
    s.one[:] = np.maximum(s.one, np.round(4 * np.clip(0.75 - left / 7, 0, 1)) / 4)
    s.two[(left < 1.6) & (left >= 0.8)] = 0.8
    cell = 7
    cx, cy = np.floor(across / cell), np.floor(j / cell)

    def star_at(gx, gy):
        return (gx + 0.2 + 0.6 * hash3(gx, gy, gx * 0, seed + 7)) * cell, (gy + 0.2 + 0.6 * hash3(gx, gy, gx * 0, seed + 8)) * cell, hash3(gx, gy, gx * 0, seed + 9)

    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            sx, sy, big = star_at(cx + dx, cy + dy)
            # A thin line to the next star on the right or below, for some of them.
            for nx, ny, chance in ((1, 0, 0.85), (0, 1, 0.9)):
                ex, ey, other = star_at(cx + dx + nx, cy + dy + ny)
                vx, vy = ex - sx, ey - sy
                t = np.clip(((across - sx) * vx + (j - sy) * vy) / (vx * vx + vy * vy), 0, 1)
                far = np.hypot(across - sx - t * vx, j - sy - t * vy)
                joined = hash3(cx + dx, cy + dy, cx * 0 + nx, seed + 10) > chance
                s.light(joined & (far < 0.2) & (s.shine < 0.6), GOLD, 3, 0.55)
            px, py = np.abs(across - sx), np.abs(j - sy)
            s.light((px + py < 0.5) & (big > 0.25), STAR, 1, 1)
            s.light((np.minimum(px, py) < 0.2) & (px + py < 1.5) & (big > 0.85), GOLD, 4, 0.95)
    stars(s, across, j, j * 0, seed + 11, 0.012)
    if np.any(finger):
        s.color[finger] = pick(HORN, 1 + 2 * smooth(across, j / 3, 0.5, 131))[finger]
        s.shine[finger] = 0
        s.one[finger] = 0.25
        s.two[finger] = 0
    s.keep = left > 0
    return s


def fan(skin, face, x, y, z, i, j, w, h, name):
    if skin == "spade":
        # A star with a long point.
        cu, cv = np.abs(i - w / 2) / (w / 2), j / h
        keep = cu < np.where(cv < 0.32, (cv / 0.32) ** 1.6, ((1 - cv) / 0.68) ** 1.5)
        out, ray = np.maximum(cu, cv), cu < 0.06
    elif skin == "keel":
        cu, cv = np.abs(j - h / 2) / (h / 2), i / w
        keep = cu < np.where(cv < 0.3, (cv / 0.3) ** 1.4, ((1 - cv) / 0.7) ** 1.4)
        out, ray = np.maximum(cu, cv), cu < 0.08
    else:
        du, dv = i / w, (j - h / 2) / (h / 2)
        out, a = np.hypot(du, dv * 0.8), np.degrees(np.arctan2(dv, du)) + 180
        near = a % 22
        keep = out < 0.97 - 0.22 * np.abs(near - 11) / 11 * 1.0
        ray = (near < 2.5) | (near > 19.5)
    grain = cloud(x / 4, y / 4, z / 6, 141)
    s = Skin(pick(SAIL, 0.6 + 2 * out + 2 * grain))
    s.one[:] = np.round(np.clip(out * 1.1 - 0.25 + 0.5 * (grain - 0.5), 0, 1) * 5) / 5
    s.two[:] = np.round(step(0.5, 0.7, grain) * 4) / 4 * 0.7
    s.light(ray, GOLD, 3, 0.7)
    s.color[ray] = pick(GOLD, 2.5 + 0 * x)[ray]
    stars(s, x, y, z, 142, 0.012)
    s.keep = keep
    return s


def paint(skin, face, x, y, z, i, j, w, h, name):
    if skin == "hide":
        return hide(face, x, y, z, i, j, w, h, name)
    if skin in ("plate", "jaw"):
        if skin == "jaw" and face == "top":
            return snout("belly", x, y, z, i, j, w, h, name)
        if skin == "jaw" and face != "belly":
            return snout(face, x, y, z, i, j, w, h, name)
        return plate(face, x, y, z, i, j, w, h, name)
    if skin == "lid":
        s = hide(face, x, y, z, i, j, w, h, name)
        s.one[:] = s.two[:] = 0
        s.color[(h - j < 0.7) if face not in ("top", "belly") else np.zeros(x.shape, dtype=bool)] = rgb(HIDE)[0]
        return s
    if skin in ("snout", "skull", "armor"):
        return globals()[skin](face, x, y, z, i, j, w, h, name)
    if skin == "gold":
        return metal(GOLD, face, x, y, z, i, j, w, h, 0.45)
    if skin in ("horn", "claw", "finger"):
        s = metal(HORN, face, x, y, z, i, j, w, h)
        if skin == "horn" and min(w, h) > 1.5:
            ring = (z - np.floor(z / 3) * 3) < 0.4
            s.color[ring] = pick(HORN, 0.8 + 0 * x)[ring]
            s.light(ring & (hash3(np.floor(x), np.floor(y), np.floor(z / 3), 77) > 0.4), GOLD, 3, 0.6)
        return s
    if skin == "tooth":
        return Skin(pick(("cfc3a4", "eee6cc", "fffaea"), 3 * (1 - j / h)))
    if skin == "hair":
        s = Skin(pick(HAIR, 0.3 + 2.2 * smooth(x * 1.5, y / 6, z * 1.5, 162) + 1.6 * (j / h)))
        return s
    if skin in ("steel", "wood"):
        ramp = STEEL if skin == "steel" else ("2a1d14", "3f2d1e", "5a4330")
        return Skin(pick(ramp, len(ramp) * smooth(x, y / 3, z, 163) + 0.4))
    if skin == "wisp":
        s = Skin(pick(HAIR, 1 + 2 * smooth(x, y, z / 4, 161)))
        s.one[:] = np.where(smooth(x, y, z / 3, 164) > 0.55, 0.8, 0)
        return s
    if skin == "mane":
        return mane(face, x, y, z, i, j, w, h, name)
    if skin == "gem":
        s = crystal(("ffffff", "fff8d8", "ffffff"), face, x, y, z, i, j, w, h)
        middle = np.hypot(i - w / 2, j - h / 2) / (w / 2)
        s.shine[:] = 0
        s.one[:] = 1
        s.two[:] = 0.8 * (middle < 0.75)
        s.light(middle < 0.4, STAR, 1, 1)
        return s
    if skin == "ember":
        return crystal(("ff7a12", "ffc040", "fff0b0"), face, x, y, z, i, j, w, h)
    if skin.startswith("kind"):
        low, high = SEVEN[int(skin[4])]
        dark = "%02x%02x%02x" % tuple(int(low[k:k + 2], 16) // 3 for k in (0, 2, 4))
        return crystal((dark, low, low, high, high, "fff4e0"), face, x, y, z, i, j, w, h)
    if skin == "leather":
        rim = np.minimum(np.minimum(i, w - i), np.minimum(j, h - j))
        s = Skin(pick(LEATHER, 1 + 2.4 * smooth(x, y, z, 171)))
        if min(w, h) > 3:
            stitch = (rim > 0.5) & (rim < 0.9)
            s.color[stitch] = rgb(GOLD)[2]
        return s
    if skin == "strap":
        s = Skin(pick(LEATHER, 0.4 + 2 * smooth(x, y, z, 172)))
        rim = np.minimum(j if h > w else i, (h - j) if h > w else (w - i))
        s.color[np.minimum(np.minimum(i, w - i), np.minimum(j, h - j)) < 0.34] = rgb(GOLD)[1]
        return s
    if skin.startswith("sail"):
        return sail(skin, face, x, y, z, i, j, w, h, name)
    if skin in ("fin", "spade", "keel"):
        return fan(skin, face, x, y, z, i, j, w, h, name)
    raise ValueError(skin)


def texels(c):
    """For every face of a box: its name, its place in the picture, and where each of its pixels lies on the bone."""
    for name, a, b, cc, ua, va, ub, vb in bd.face_quads(c):
        nu, nv = round(abs(ub - ua) * FINE), round(abs(vb - va) * FINE)
        fu, fv = np.meshgrid((np.arange(nu) + 0.5) / nu, (np.arange(nv) + 0.5) / nv)
        p = [b[k] + (a[k] - b[k]) * fu + (cc[k] - b[k]) * fv for k in range(3)]
        flip = (slice(None, None, 1 if vb > va else -1), slice(None, None, 1 if ub > ua else -1))
        place = (slice(round(min(va, vb) * FINE), round(max(va, vb) * FINE)), slice(round(min(ua, ub) * FINE), round(max(ua, ub) * FINE)))
        yield bd.SEEN.get(name, name), place, flip, p, fu * nu / FINE, fv * nv / FINE, nu / FINE, nv / FINE


def shimmer(s, x, y, z):
    """Shares the light of a face out to the three textures, by where on the animal it is. They are drawn one over the other."""
    # Where something of its own color shines, the shimmer stays away.
    one, two = (np.where(s.shine > 0.3, 0, light) for light in (s.one, s.two))
    strength = np.clip(np.maximum(one, two), 0, 1)
    phase = z / 120 + np.abs(x) / 95 + 0.5 * cloud(x / 26, y / 26, z / 26, 181) + 0.3 * (two > one)
    left, out = np.zeros_like(strength), []
    for k in (2, 1, 0):
        far = np.abs((phase - k / 3 + 0.5) % 1 - 0.5)
        share = strength * np.clip(1 - 3 * far, 0, 1)
        # What is drawn later covers a part of what is below.
        out.append(np.clip(share / np.maximum(1 - left, 0.05), 0, 1))
        left = left + share
    return [np.where(strength > 0.08, a, 0) for a in reversed(out)]


def textures(spots):
    high, wide = bd.HEIGHT * FINE, bd.SIZE * FINE
    made = [np.zeros((high, wide, 4), dtype=np.uint8) for _ in range(5)]
    for group in spots:
        b, _, c = group[0]
        at = bd.flat(b["name"])
        for face, place, flip, p, i, j, w, h in texels(c):
            p = [q + o for q, o in zip(p, at)]
            s = paint(c["skin"], face, *p, i, j, w, h, b["name"])
            white = np.full((*s.keep.shape, 3), 255)
            for picture, color, alpha in ((made[0], s.color, s.keep * 1), (made[1], s.glow, s.shine), *((m, white, a) for m, a in zip(made[2:], shimmer(s, *p)))):
                pixels = np.concatenate([np.clip(color, 0, 255), np.round(255 * alpha)[..., None]], -1).astype(np.uint8)
                # Nothing at all where nothing is, which also keeps the files small.
                picture[place] = (pixels * (s.keep & (alpha > 0))[..., None])[flip]
    return dict(zip(("", "_glow", "_shimmer0", "_shimmer1", "_shimmer2"), made))


# --- A look at it, without the game ---

def look(folder, pictures, colors=("ff5a1e", "7a34ff", "18b8d8"), size=(1500, 1000)):
    seen = pictures[""][..., :3].astype(float) * 0.9
    for name, color in (("_glow", pictures["_glow"][..., :3]), *((f"_shimmer{k}", rgb([c])[0]) for k, c in enumerate(colors))):
        a = pictures[name][..., 3:] / 255
        seen = seen * (1 - a) + color * a
    solid = pictures[""][..., 3] > 0
    stand = {f"neck{i + 1}": {"rot": (r, 0, 0)} for i, r in enumerate(np.interp(np.linspace(0, 4, NECK), range(5), (-0.55, -0.45, -0.05, 0.35, 0.45)) * 5 / NECK)}
    stand["head"] = {"rot": (0.28, 0, 0)}
    open_wings, fold = {}, {}
    for side, k in (("left", 1), ("right", -1)):
        for tag, lift in (("", -0.5), ("b", -0.2)):
            open_wings |= {f"wing{tag}_{side}": {"rot": (0, k * 0.12, k * lift)}, f"mid{tag}_{side}": {"rot": (0, -k * 0.22, k * 0.2)}, f"tip{tag}_{side}": {"rot": (0, -k * 0.16, k * 0.25)}}
    views = {"side": (stand | open_wings, 78, 8, (0, -8, -5), 5.2), "front": (stand | open_wings, 22, 6, (0, -14, -40), 5.6),
             "head": (stand, 50, 5, (0, -46, -68), 17), "above": (open_wings, 150, 48, (0, 0, 5), 4.6)}
    for name, (pose, turn, tilt, middle, zoom) in views.items():
        frames = bd.chain(pose)
        points, dyes = [], []
        for b in BONES:
            m, o = frames[b["name"]]
            for c in b["cubes"]:
                for face, place, flip, p, *_ in texels(c):
                    keep = solid[place][flip]
                    q = np.stack([v[keep] for v in p], -1) @ np.array(m).T + np.array(o)
                    points.append(q)
                    dyes.append(seen[place][flip][keep] * {"top": 1, "belly": 0.6, "north": 0.85, "south": 0.8}.get(face, 0.75))
        p, col = np.concatenate(points) - np.array(middle), np.concatenate(dyes)
        a, e = math.radians(turn), math.radians(tilt)
        # The camera stands ahead of it and to the side, and looks at its middle.
        right = np.array([math.cos(a), 0, math.sin(a)])
        to = np.array([math.sin(a) * math.cos(e), -math.sin(e), -math.cos(a) * math.cos(e)])
        up = np.cross(to, right)
        sx, sy, depth = p @ right * zoom + size[0] / 2, size[1] / 2 - p @ up * zoom, p @ to
        if up[1] > 0:
            sy = size[1] - sy
        picture = np.full((size[1], size[0], 3), (150, 180, 225), dtype=np.uint8)
        near = np.full((size[1], size[0]), -1e9)
        r = int(math.ceil(zoom / FINE / 2 + 0.3))
        order = np.argsort(depth)
        X, Y = np.round(sx[order]).astype(int), np.round(sy[order]).astype(int)
        col = col[order].astype(np.uint8)
        # Far to near, so the nearest stays. Every point is a small square.
        flat = np.zeros((size[1] * size[0]), dtype=np.int64) - 1
        for dx in range(-r, r + 1):
            for dy in range(-r, r + 1):
                x, y = X + dx, Y + dy
                ok = (x >= 0) & (x < size[0]) & (y >= 0) & (y < size[1])
                np.maximum.at(flat, (y * size[0] + x)[ok], np.nonzero(ok)[0])
        hit = flat >= 0
        picture.reshape(-1, 3)[hit] = col[flat[hit]]
        Image.fromarray(picture).save(Path(folder) / f"elder_{name}.png")


def build():
    shape()
    spots = bd.layout()
    bd.write_shape("dragon/elder.json")
    folder = bd.RES / "textures/entity/dragon"
    pictures = textures(spots)
    for suffix, picture in pictures.items():
        Image.fromarray(picture).save(folder / f"elder{suffix}.png", optimize=True)
    return pictures


if __name__ == "__main__":
    made = build()
    if "--look" in sys.argv:
        look(sys.argv[sys.argv.index("--look") + 1], made)
