#!/usr/bin/env python3
"""Pictures of five more of our own dragons, to look at before they go into the game.

python3 tools/dragon/five.py <folder> [names]
"""
import math
import sys
from pathlib import Path

import numpy as np

import build_dragon as bd
import directions as d
import species_paint as sp
from build_dragon import bone, box, pair
from species_paint import r
from species_shapes import both, curve, fold, horns, leg, limbs, plane_up, spread, tucked, wing


def duskveil():
    """A night hunter in soft plumes, with a round owl's face and a long veil of feathers for a tail."""
    b = bone("body", None, (0, -4, 0))
    box(b, (-6, -6, -15), (12, 14, 16), "down")
    box(b, (-5, -5, 0), (10, 11, 14), "down")
    box(b, (-7, -7, -16), (14, 12, 9), "ruff")
    end, at = limbs("neck", "body", (0, -3, -13), ((11, 11, 7), (10, 10, 7), (9, 9, 6)), 3, skin="ruff")
    h = bone("head", end, at)
    box(h, (-6, -6, -8), (12, 11, 10), "down")
    box(h, (-2, 0, -12), (4, 4, 5), "beak")
    j = bone("jaw", "head", (0, 4, -4))
    box(j, (-2, 0, -6), (4, 1, 7), "jaw")
    pair("mask_*", "head", (5, 0, -2), (0, 0.6, 0), [((0, -11, 0), (1, 22, 12), "mask", ["east"])])
    for q in range(3):
        pair(f"ear{q}_*", "head", (3 + q, -5 + q * 2, -1), (0.9 - q * 0.3, 0.3 + q * 0.2, 0), [((0, -3, 0), (1, 6, 20 - q * 4), "plume", ["east"])])
    end, at = limbs("tail", "body", (0, -2, 12), ((8, 8, 9), (7, 7, 9), (6, 6, 9), (5, 5, 9), (4, 4, 9)), 2, skin="down")
    for q in range(4):
        pair(f"veil{q}_*", f"tail{5 - q}", (1, 0, 4), (-0.05 * q, 0.1 + q * 0.16, 0.25), [((-3, 0, 0), (7, 0, 44 - q * 7), "quill", ["up"])])
    leg(False, (5, 4, -9), (6, 7), 12, 11, (6, 3, 8), 3, skin="down", low=(3, 4))
    leg(True, (5, 2, 8), (7, 10), 13, 12, (6, 3, 9), 3, skin="down", low=(3, 5))
    wing((6, -5, -9), 26, 34, 42, 4, (44, 44, 46), skin="feather", bony="down", claw=False)
    return dict(size=(320, 1.2), hip=(-10, 9), eye=(-5, -1, 2.4),
                stand=curve("neck", (-0.5, -0.2, 0.25)) | {"head": (0.4, 0, 0)} | curve("tail", (-0.25, -0.05, 0.1, 0.1, 0.05)) | both(fold, 0, -1.0, 2.3, -2.42, -0.6),
                fly=curve("neck", (-0.05, 0, 0.05)) | both(spread) | tucked())


def quillcrest():
    """Low and broad, with a badger's stripes and a great fan of quills that it raises and throws."""
    b = bone("body", None, (0, 2, 0))
    box(b, (-9, -8, -17), (18, 17, 18), "hide")
    box(b, (-10, -8, 0), (20, 17, 16), "hide")
    box(b, (-6, 8, -15), (12, 3, 28), "plate")
    for row, (z, n, long, lean) in enumerate(((-12, 5, 17, 1.0), (-5, 7, 24, 0.9), (3, 7, 27, 0.75), (10, 7, 24, 0.55))):
        for q in range(n):
            a = (q - (n - 1) / 2) * 0.36
            s = bone(f"quill{row}_{q}", "body", (math.sin(a) * 8, -4 - 4 * math.cos(a), z), (0, 0, a))
            t = bone(f"quillup{row}_{q}", s["name"], (0, 0, 0), (lean, 0, 0))
            part = long - abs(q - (n - 1) / 2) * 2
            box(t, (-1, -1, 0), (2, 2, int(part * 0.6)), "horn")
            box(t, (-0.5, -0.5, int(part * 0.6)), (1, 1, int(part * 0.4)), "horntip")
    end, at = limbs("neck", "body", (0, 0, -15), ((14, 13, 7), (12, 11, 7)), 3)
    h = bone("head", end, at)
    box(h, (-6, -5, -9), (12, 10, 11), "hide")
    box(h, (-3, -1, -19), (6, 5, 11), "snout")
    j = bone("jaw", "head", (0, 4, -3))
    box(j, (-3, 0, -14), (6, 2, 15), "jaw")
    c = bone("crest", "head", (0, -4, -7))
    plane_up(c, (-0.5, -15, 0), (16, 24), "crest")
    pair("ear_*", "head", (5, -3, 0), (0.3, 0.9, 0.2), [((0, -4, 0), (1, 8, 8), "vane", ["east"])])
    end, at = limbs("tail", "body", (0, 0, 14), ((13, 11, 7), (10, 9, 7), (8, 7, 7), (6, 5, 7)), 2)
    for q in range(7):
        a = (q - 3) * 0.3
        s = bone(f"rattle{q}", end, (0, 0, -2), (0.3, a, 0))
        box(s, (-1, -1, 0), (2, 2, 10), "horn")
        box(s, (-0.5, -0.5, 10), (1, 1, 8), "horntip")
    leg(False, (8, 4, -11), (8, 9), 9, 7, (9, 4, 11), 4, low=(6, 6))
    leg(True, (8, 4, 9), (9, 12), 9, 7, (9, 4, 12), 4, low=(6, 7))
    wing((9, -6, -12), 20, 24, 28, 5, (26, 26, 26))
    return dict(size=(320, 1.35), hip=(-12, 10), eye=(-5, -1, 1.7),
                stand=curve("neck", (-0.3, 0.05)) | {"head": (0.25, 0, 0)} | curve("tail", (-0.1, 0.05, 0.1, 0.1)) | both(fold, 0.35, -0.8, 2.3, -2.4, -0.1),
                fly=curve("neck", (-0.1, 0)) | both(spread) | tucked())


def emberlash():
    """A lizard of the embers: low, smooth and quick, and its whip of a tail is longer than the rest of it."""
    b = bone("body", None, (0, 8, 0))
    box(b, (-8, -6, -17), (16, 12, 18), "hide")
    box(b, (-7, -5, 0), (14, 10, 18), "hide")
    for q in range(5):
        f = bone(f"dorsal{q}", "body", (0, -5, -14 + q * 7))
        plane_up(f, (-0.5, -6, 0), (7, 8), "fin")
    end, at = limbs("neck", "body", (0, -1, -15), ((13, 10, 6), (12, 9, 6)), 3)
    h = bone("head", end, at)
    box(h, (-7, -4, -10), (14, 8, 12), "hide")
    box(h, (-6, -2, -18), (12, 6, 9), "snout")
    j = bone("jaw", "head", (0, 3, -3))
    box(j, (-6, 0, -14), (12, 2, 15), "jaw")
    for q, a in enumerate((-0.7, 0.0, 0.7)):
        pair(f"gill{q}_*", "head", (6, -1 + q, 0), (-a, 0.75, 0), [((0, -3, 0), (1, 7, 20), "mane2", ["east"])])
    segs = [(12, 9, 9), (10, 8, 10), (9, 7, 10), (7, 6, 10), (6, 5, 11), (5, 4, 11), (4, 4, 11), (3, 3, 12), (3, 3, 12), (2, 2, 12)]
    end, at = limbs("tail", "body", (0, 0, 16), segs, 2)
    for q in range(4):
        t = bone(f"wick{q}", end, (0, 0, 6), (0, 0, q * math.pi / 4))
        box(t, (0, -8, -6), (1, 16, 26), "mane2", ["east"])
    leg(False, (9, 1, -11), (6, 7), 9, 8, (9, 3, 9), 4, low=(5, 5))
    leg(True, (9, 1, 12), (7, 9), 9, 8, (9, 3, 10), 4, low=(5, 5))
    wing((7, -5, -9), 18, 26, 30, 4, (25, 25, 26))
    whip = {f"tail{i}": (t, y, 0) for i, (t, y) in enumerate(((0.1, 0.1), (0.1, 0.18), (0.14, 0.22), (0.2, 0.2), (0.24, 0.1), (0.26, -0.05), (0.2, -0.2), (0.05, -0.3), (-0.2, -0.3), (-0.35, -0.2)), 1)}
    return dict(size=(320, 1.35), hip=(-13, 13), eye=(-6, -1.5, 1.7),
                stand=curve("neck", (-0.35, 0.1)) | {"head": (0.2, 0, 0)} | whip | both(fold, 0.1, -1.0, 2.35, -2.45, -0.35),
                fly=curve("neck", (-0.1, 0.05)) | whip | both(spread) | tucked())


def cragback():
    """A wall on four legs. Bands of stone over its back let it roll up, and its claws open any rock. No wings."""
    b = bone("body", None, (0, 3, 0))
    box(b, (-10, -8, -16), (20, 16, 32), "hide")
    for q, (z, w, hh) in enumerate(((-20, 24, 15), (-13, 28, 18), (-6, 30, 20), (1, 30, 20), (8, 28, 18), (15, 23, 14))):
        p = bone(f"band{q}", "body", (0, -4, z), (0.1, 0, 0))
        box(p, (-w / 2, -hh * 0.5, 0), (w, round(hh * 0.85), 8), "stone")
        box(p, (-w / 2 + 3, -hh * 0.5 - 3, 0), (w - 6, 4, 8), "stone")
        for k in (-1, 0, 1):
            box(p, (k * w * 0.28 - 1.5, -hh * 0.5 - 5, 4), (3, 3, 5), "horn")
    end, at = limbs("neck", "body", (0, 2, -18), ((13, 12, 5), (12, 11, 5)), 3)
    h = bone("head", end, at)
    box(h, (-5, -4, -9), (10, 9, 10), "hide")
    box(h, (-3, 0, -20), (6, 5, 12), "snout")
    box(h, (-6, -6, -9), (12, 3, 11), "stone")
    box(h, (-3, -3, -14), (6, 3, 6), "stone")
    j = bone("jaw", "head", (0, 4, -3))
    box(j, (-2, 0, -15), (4, 2, 16), "jaw")
    pair("ear_*", "head", (4, -4, 0), (0.7, 0.4, 0), [((-1, -3, 0), (2, 6, 10), "horn")])

    def rings(i, b, w, h, l):
        box(b, (-w / 2 - 1, -h / 2 - 1, 1), (w + 2, h + 1, l - 3), "stone")
    limbs("tail", "body", (0, 1, 18), ((15, 12, 8), (12, 10, 8), (9, 8, 8), (7, 6, 8), (5, 4, 8), (3, 3, 7)), 2, extra=rings)
    leg(False, (10, 4, -11), (9, 10), 9, 7, (10, 4, 11), 0, low=(8, 8))
    pair("dig_*", "hand_*", (0, 1, -6), (0.15, 0, 0), [((-5 + k * 4, -1, -11), (2, 3, 12), "horntip") for k in range(3)])
    leg(True, (10, 4, 11), (10, 12), 9, 7, (10, 4, 11), 4, low=(8, 8))
    return dict(size=(320, 1.35), hip=(-12, 12), eye=(-5, -0.5, 1.4),
                stand=curve("neck", (-0.1, 0.1)) | {"head": (0.15, 0, 0)} | curve("tail", (-0.3, -0.1, 0.05, 0.12, 0.12, 0.08)))


def twinreed():
    """A wader of the marsh on stilts, with two heads that never agree where to look."""
    b = bone("body", None, (0, -16, 0))
    box(b, (-9, -6, -13), (18, 13, 15), "down")
    box(b, (-7, -5, 1), (14, 11, 13), "down")
    segs = ((8, 9, 8), (7, 7, 9), (6, 6, 9), (5, 5, 9), (5, 5, 8))
    for name, head, jaw, x in (("neck", "head", "jaw", 5), ("neckb", "headb", "jawb", -5)):
        parent, pivot = "body", (x, -2, -10)
        for i, (w, hh, l) in enumerate(segs, 1):
            n = bone(f"{name}{i}", parent, pivot)
            box(n, (-w / 2, -hh / 2, -l), (w, hh, l + 2), "down")
            parent, pivot = f"{name}{i}", (0, 0, -l)
        h = bone(head, parent, pivot)
        box(h, (-4, -4, -7), (8, 8, 9), "down")
        box(h, (-1.5, 0, -21), (3, 3, 15), "beak")
        j = bone(jaw, head, (0, 3, -4))
        box(j, (-1, 0, -15), (2, 1, 15), "jaw")
        for q in range(3):
            f = bone(f"{head}plume{q}", head, (0, -3, 0), (0.55 - q * 0.3, (q - 1) * 0.25, 0))
            box(f, (0, -3, 0), (1, 6, 22 - q * 3), "plume", ["east"])
    limbs("tail", "body", (0, -1, 12), ((9, 8, 7), (7, 6, 7), (5, 5, 7)), 2, skin="down")
    for q in range(3):
        pair(f"train{q}_*", "tail3", (0.5, 0, 0), (0, 0.1 + q * 0.3, 0.1), [((-4, 0, 0), (8, 0, 28 - q * 4), "quill", ["up"])])
    leg(False, (6, 4, -7), (5, 6), 20, 20, (7, 2, 10), 3, skin="down", low=(2, 3))
    leg(True, (6, 3, 7), (6, 8), 21, 21, (7, 2, 10), 3, skin="down", low=(2, 3))
    wing((8, -4, -9), 24, 30, 36, 4, (33, 33, 34), skin="feather", bony="down", claw=False)
    necks = {f"neck{i}": (t, -0.1, 0) for i, t in enumerate((-0.9, -0.45, 0.2, 0.55, 0.4), 1)} | {f"neckb{i}": (t, y, 0) for i, (t, y) in enumerate(((-0.35, 0.3), (-0.3, 0.1), (0.05, -0.1), (0.3, -0.15), (0.3, -0.1)), 1)}
    return dict(size=(320, 1.2), hip=(-7, 8), eye=(-3.5, -0.8, 1.4),
                stand=necks | {"head": (0.25, -0.2, 0), "headb": (0.1, 0.0, 0)} | curve("tail", (-0.15, 0, 0.05)) | both(fold, 0, -1.0, 2.3, -2.42, -0.6),
                fly={k: (v[0] * 0.35, v[1], 0) for k, v in necks.items()} | both(spread) | tucked())


FIVE = {
    "duskveil": ("rimefeather", duskveil, dict(name="dusk", hide=r("2c2038 3c2c4c 503c62 6a527c 8a7098 ae96b8"), belly=r("9a86a4 b8a4be d6c6d8 f2e8f0"), horn=r("2a1c26 46303c 6e505c 9c7c84"),
                 sail=r("38284a 523c68 74588c 9c80b0"), mark=r("c89a5c e0b878 f6dca8"), glow=r("ffb45c ffd898 fff6e0"), eye="ffb648"), "moss", ("1c1a38", "5a4a78"),
                 "Duskveil", "Silent night hunter and fast flier. Finds hidden things in the dark."),
    "quillcrest": ("dunestrider", quillcrest, dict(name="amber", hide=r("4a3a30 62503f 7e6852 9c8468 bca486 dcc8a8"), belly=r("c8b494 dccab0 eee0ca fff6e6"), horn=r("2a1e1c 4a342c ae9478 ece0c8"),
                 sail=r("7a2c48 a04060 c8607c ee90a0"), mark=r("2a201e 3a2c28 4c3a34"), glow=r("ff9a6a ffc8a0 fff0e0"), eye="ffd050"), "sand", d.DAY,
                 "Quillcrest", "Throws quills in a wide fan. Guards a camp; shed quills make arrows."),
    "emberlash": ("ashmane", emberlash, dict(name="ash", hide=r("12343a 1a464c 245c60 327678 4a9490 74b4aa"), belly=r("b86a34 cc8448 e2a466 f6c890"), horn=r("2a1a16 4a2c22 7a4a34 b07c58"),
                 sail=r("8a3c1c ae5426 d47838 f4a458"), mark=r("10282e 183840 224a52"), glow=r("ff6a1c ffa838 ffe89c"), eye="ffc83c"), "ash", d.FIRE,
                 "Emberlash", "Cracks a burning tail like a whip. Swims in lava and smelts ore."),
    "cragback": ("mossback", cragback, dict(name="slate", hide=r("5a3c34 74504a 8e685c aa8474 c4a08c dcc0aa"), belly=r("a88878 c0a494 d8c0b0 ecdcd0"), horn=r("2c5a5c 42807e 68aca4 a8dcd0"),
                 sail=r("4a5a60 62747a 7e9094 9eb0b2"), mark=r("8a6a5c a08272 b89c8a"), glow=r("3cd0c0 88f4e4 e4fffa"), eye="7cf0dc"), "rock", d.GREY,
                 "Cragback", "Rolls up into a boulder and charges. Digs tunnels and smells ore."),
    "twinreed": ("rimefeather", twinreed, dict(name="snow", hide=r("a8745c c08c70 d8a888 ecc8a8 f8e2cc fff6ec"), belly=r("e0ccb8 eedfd0 f8f0e6 ffffff"), horn=r("2c3a4a 44586c 6a8298 9cb4c6"),
                 sail=r("8a4434 b0604a d08c70 f0bca0"), mark=r("2a4a66 3c6688 5c8cb0"), glow=r("6cc8ff b0e8ff f4fdff"), eye="48b8e0"), "water", d.COLD,
                 "Twinreed", "One head breathes frost, one steam. Carries two riders, wades deep."),
}

# --- The skin of the wings ---

# As Membrane.java does it in the game: one sheet hangs on ribs, and the panels beside a rib share it, so that nothing
# can gape. A folded rib lies along the body: x away from it, y down, z back, and how much of its length is left.
FOLDED = ((0, 0.2, 1), 0.6), ((0.05, 0.35, 0.94), 0.36), ((0.05, 0.6, 0.8), 0.6)


def unit(v):
    return v / np.linalg.norm(v, axis=-1, keepdims=True)


def stitched(b, c, q, frames, folded):
    """Where the points of a sail are, and the way that the skin faces there. None for all that is no sail."""
    if not c["skin"].startswith(("sail", "feather")) or not len(q[0]):
        return None
    part, side = int(c["skin"][-1]), b["name"].split("_")[1]
    sign = 1 if side == "left" else -1
    (body, _), *bones = [tuple(np.array(v) for v in frames[n]) for n in ("body", f"wing_{side}", f"mid_{side}", f"tip_{side}")]
    (wm, shoulder), (mm, elbow), (tm, wrist) = bones
    if folded:
        ribs = [unit(body @ np.array((v[0] * sign, v[1], v[2]))) * k for v, k in FOLDED]
    else:
        ribs = [body[:, 2] * 0.85, unit(wm[:, 2] + mm[:, 2]), unit(mm[:, 2] + tm[:, 2])]
    x, z = np.abs(q[0]), np.maximum(q[2], 0)
    wide, deep = c["size"][0], c["size"][2]

    def at(x, z):
        if part < 3:
            t = np.clip(x / wide, 0, 1)[:, None]
            here, there, r0, r1 = (shoulder, elbow, ribs[0], ribs[1]) if part == 1 else (elbow, wrist, ribs[1], ribs[2])
            long = np.linalg.norm(r0) * (1 - t) + np.linalg.norm(r1) * t
            down = z[:, None] / deep
            place = here * (1 - t) + there * t + unit(r0 * (1 - t) + r1 * t) * long * z[:, None]
            loose = np.sin(np.pi * t) * down * (1 - 0.35 * down)
        else:
            # A fan from the last bone to the rib of the second joint.
            bone0, rib = unit(tm[:, 0] * sign), unit(ribs[2])
            most = np.arccos(np.clip(bone0 @ rib, -0.999, 0.999))
            t = (np.arctan2(z, x) / (np.pi / 2))[:, None]
            away = np.hypot(x, z)[:, None]
            way = (bone0 * np.sin((1 - t) * most) + rib * np.sin(t * most)) / np.sin(most)
            place = wrist + way * away * (1 - t + np.linalg.norm(ribs[2]) * t)
            loose = np.sin(np.pi * ((t * 3) % 1)) * away / deep * 0.6
        bulge = body[:, 0] * sign * 1.1 if folded else -body[:, 1] * 2.5
        return place + loose * bulge

    here = at(x, z)
    faces = np.cross(at(x + 0.1, z) - here, at(x, z + 0.1) - here)
    return here, faces / np.maximum(np.linalg.norm(faces, axis=1, keepdims=True), 1e-9)


def beat(t):
    """One beat of the wings, t from 0 to 1. The arm leads, the middle and the tip follow, and the body rides on it."""
    a = 2 * math.pi * t

    def move(p):
        for side, k in (("left", 1), ("right", -1)):
            up = max(0.0, -math.cos(a))
            for n, yaw, roll in (("wing", 0, 0.62 * math.sin(a)), ("mid", -0.3 * up, 0.34 * math.sin(a - 0.9)), ("tip", -0.3 * up, 0.4 * math.sin(a - 1.5))):
                x, y, z = p[f"{n}_{side}"]["rot"]
                p[f"{n}_{side}"] = {"rot": (x, y + k * yaw, z + k * roll)}
        p["body"] = {"rot": (0.05 * math.sin(a + 0.6), 0, 0), "move": (0, 3.0 * math.cos(a), 0)}
        for name, n, much in (("neck", 6, 0.05), ("neckb", 6, 0.05), ("tail", 11, 0.07)):
            for i in range(1, n):
                x, y, z = p.get(f"{name}{i}", {"rot": (0, 0, 0)})["rot"]
                p[f"{name}{i}"] = {"rot": (x + much * math.sin(a - i * 0.7), y, z)}
    return move


paint0 = sp.paint


def paint(name, c, season, skin, face, x, y, z, i, j, w, h, b, spec):
    """The second head is painted like the first."""
    if b == "headb":
        kept, sp.HEAD[:] = list(sp.HEAD), bd.flat(b)
        s = paint0(name, c, season, skin, face, x, y, z, i, j, w, h, "head", spec)
        sp.HEAD[:] = kept
        return s
    return paint0(name, c, season, skin, face, x, y, z, i, j, w, h, b, spec)


sp.paint = paint


def main(folder, names):
    folder = Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    if names == ["sheet"]:
        Image = d.Image
        panels = []
        for n, (*_, title, line) in FIVE.items():
            panels += [(Image.open(folder / f"{n}-stand.png"), title, line)]
            if n != "cragback":
                panels += [(Image.open(folder / f"{n}-fly.png"), title, "In the air.")]
        d.board("Five more dragons of our own", "Each with its own body, way of moving and use.", panels, 3, (800, 500), folder / "five-more-dragons.jpg")
        return
    if names[0] == "beat":
        # python3 five.py <folder> beat <name> <pictures in one beat>
        n, count = names[1], int(names[2])
        like, make, coat, ground, sky, title, line = FIVE[n]
        clouds = [d.cloud_of(like, make, coat, "summer", "fly", skin=stitched, move=beat(t / count)) for t in range(count)]
        fit = np.concatenate([p[::40] for p, _ in clouds])
        for t, cloud in enumerate(clouds):
            d.scene(cloud, ground, sky, (800, 500), lift=30, turn=40, tilt=24, fit=fit).save(folder / f"{n}-beat-{t:02}.png")
        return
    for n in names:
        like, make, coat, ground, sky, title, line = FIVE[n]
        for pose in ("stand", "fly") if n != "cragback" else ("stand",):
            fly = pose == "fly"
            picture = d.scene(d.cloud_of(like, make, coat, "summer", pose, skin=stitched), ground, sky, (800, 500), lift=45 * fly, turn=40 if fly else 58, tilt=20 if fly else 11)
            picture.save(folder / f"{n}-{pose}.png")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:] or list(FIVE))
