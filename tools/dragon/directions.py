#!/usr/bin/env python3
"""Pictures of the directions for our own dragon species, to choose from. Nothing here goes into the game.

python3 tools/dragon/directions.py <folder> [A B C]
"""
import copy
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import build_dragon as bd
import build_species as bs
import species_paint as sp
import species_shapes as sh
from build_dragon import BONES, bone, box, pair
from build_elder import cloud, hash3, rgb, smooth
from species_paint import r
from species_shapes import both, curve, fold, horns, leg, limbs, plane_up, spread, tucked, wing


# --- B: the same kinds, but armoured, spiked and scarred with light ---

def spikes(name, tall, wide=3, up=None):
    b = next(b for b in BONES if b["name"] == name)
    c = next(c for c in b["cubes"] if c["skin"] in ("hide", "down", "ruff"))
    y, z, long = (c["at"][1] if up is None else up), c["at"][2], c["size"][2]
    for q in range(max(1, long // 8)):
        s = bone(f"thorn_{name}_{q}", name, (0, y + 1, z + 2 + q * 8), (0.75, 0, 0))
        box(s, (-wide / 2, -wide / 2, 0), (wide, wide, tall // 2), "horn")
        box(s, (-wide / 2 + 0.5, -wide / 2 + 0.5, tall // 2), (wide - 1, wide - 1, tall // 3), "horntip")
        box(s, (-0.5, -0.5, tall // 2 + tall // 3), (1, 1, tall // 3 + 1), "horntip")


def side_spikes(name, tall, y=0, n=1):
    b = next(b for b in BONES if b["name"] == name)
    c = b["cubes"][0]
    for q in range(n):
        pair(f"barb_{name}_{q}_*", name, (c["size"][0] / 2 - 1, y, c["at"][2] + 3 + q * 8), (0.15, 0.8, 0), [((-1.5, -1.5, 0), (3, 3, tall // 2), "horn"), ((-1, -1, tall // 2), (2, 2, tall // 3), "horntip"), ((-0.5, -0.5, tall // 2 + tall // 3), (1, 1, 4), "horntip")])


def fierce(name):
    def make():
        spec = sh.SPECIES[name]()
        if name == "mossback":
            gone = {b["name"] for b in BONES if b["name"].startswith(("garden", "plant", "cap", "sapling", "slab"))}
            BONES[:] = [b for b in BONES if b["name"] not in gone]
            for i, (x, z, t) in enumerate(((5, -15, 14), (6, -4, 20), (6, 7, 16), (12, -9, 12), (12, 3, 13))):
                pair(f"crag{i}_*", "body", (x, -12 if x < 9 else -9, z), (1.05, 0.5 if x < 9 else 1.0, 0), [((-3, -3, -2), (6, 6, t // 2 + 2), "stone"), ((-2, -2, t // 2), (4, 4, t // 3), "stone"), ((-1, -1, t // 2 + t // 3), (2, 2, t // 3), "horntip")])
            horns("tusk", "jaw", (5, 1, -11), ((4, 6, 0, 0), (3, 6, 0.7, 0.2), (2, 5, 0.5, 0.2)), (0.2, 2.2, 0))
            for q in range(4):
                s = bone(f"clubspike{q}", "club", (0, 0, 6), (0, math.pi / 2 if q % 2 else -math.pi / 2, 0) if q < 2 else (math.pi / 2 * (1 if q == 2 else -1), 0, 0))
                box(s, (-2, -2, 3), (4, 4, 5), "stone")
                box(s, (-1, -1, 8), (2, 2, 5), "horntip")
        else:
            for b in list(BONES):
                n = b["name"]
                if n.startswith("neck"):
                    spikes(n, {"tidewyrm": 12, "galewing": 8, "rimefeather": 12}[name])
                elif n.startswith("tail") and n[4:].isdigit() and int(n[4:]) < 6:
                    spikes(n, 12 - int(n[4:]), 2)
            spikes("body", 14, 4)
            side_spikes("head", 10, 1)
            horns("crown", "head", (3, -4, -1), ((4, 8, 0, 0), (3, 8, -0.3, 0.1), (2, 7, -0.3, 0.1), (1, 6, -0.3, 0)), (0.75, 0.35, 0))
        return spec
    return make


DARK = {
    "mossback": dict(name="b", hide=r("14100f 1e1917 2a2320 382f2a 483d36 5c4f45"), belly=r("2c2420 3c312b 4e4138 625246"), horn=r("16110f 241c19 3a2e28 6a5444"),
                     sail=r("26301a 34421f 485a28 607a34"), mark=r("2a2622 38332d 48423a"), glow=r("58c81e a0f040 f0ffb0"), eye="b8ff3a"),
    "galewing": dict(name="b", hide=r("0c0f1a 121726 1a2134 242d45 323d5a 465474"), belly=r("3a4256 4c566c 626e86 7c8aa4"), horn=r("0a0c12 161a24 2a3040 4a5468"),
                     sail=r("121a30 1a2644 24345c 324878"), mark=r("2a6ac0 4a9af0 9ad8ff"), glow=r("3a9aff 8ad4ff f4fcff"), eye="8ae8ff"),
    "tidewyrm": dict(name="b", hide=r("060c14 0a1420 0f1e2e 162a3e 1f3a52 2e506a"), belly=r("34484e 465e64 5c787c 789698"), horn=r("20101c 381a30 5a284a 8a4470"),
                     sail=r("0c2438 123450 1a4a6c 24648c"), mark=r("7a2a5a a03c78 cc5a9c"), glow=r("14c8b4 5cffe0 e8fff8"), eye="ff5ab0"),
    "rimefeather": dict(name="b", hide=r("1c222e 283040 364054 48546c 606e88 8494ac"), belly=r("6c7a90 8896aa a4b2c4 c4d0de"), horn=r("48b0e0 78ccf0 a8e4fa e4faff"),
                        sail=r("202838 2e3a50 42526e 5c7092"), mark=r("0e121a 181e2a 262e3e"), glow=r("38a8ff 8cdcff f4feff"), eye="ff4a3a"),
}


# --- C: one great dragon for every season ---

def springcrown():
    """Slender as a stag, a coat of bark and leaves, with a tree in bloom for antlers."""
    b = bone("body", None, (0, -10, 0))
    box(b, (-7, -7, -16), (14, 15, 17), "hide")
    box(b, (-6, -6, 0), (12, 12, 15), "hide")
    box(b, (-7.5, -8, -15), (15, 5, 28), "moss")
    box(b, (-4, 7, -15), (8, 3, 14), "plate")

    def ridge(i, b, w, h, l):
        box(b, (-w / 2 - 0.5, -h / 2 - 1, -l - 0.5), (w + 1, 6, l), "moss")
    end, at = limbs("neck", "body", (0, -3, -14), ((11, 12, 8), (10, 10, 8), (9, 9, 8), (8, 8, 7)), 3, extra=ridge)
    h = bone("head", end, at)
    box(h, (-4.5, -5, -8), (9, 9, 10), "hide")
    box(h, (-3, -1, -18), (6, 5, 11), "snout")
    box(h, (-5, -6, -7), (10, 3, 9), "moss")
    j = bone("jaw", "head", (0, 4, -2))
    box(j, (-3, 0, -15), (6, 2, 15), "jaw")
    pair("ear_*", "head", (4, -3, 0), (0.2, 0.95, 0.3), [((0, -4, 0), (1, 8, 13), "quillup", ["east"])])
    horns("antler", "head", (3, -5, -1), ((4, 11, 0, 0), (3, 11, 0.45, 0.0), (2, 10, -0.2, -0.35)), (0.9, 0.6, 0))
    for k, (at0, z, rot, long) in enumerate((("antler0_*", 7, (0.8, -0.8, 0), 11), ("antler1_*", 5, (-0.9, 0.7, 0), 12), ("antler1_*", 9, (0.7, -0.5, 0), 10))):
        pair(f"twig{k}_*", at0, (0, 0, z), rot, [((-1, -1, 0), (2, 2, long), "horn"), ((-4, -4, long - 4), (8, 8, 7), "leaf")])
    pair("bloom_*", "antler2_*", (0, 0, 9), (0, 0, 0), [((-5, -5, -3), (10, 9, 9), "leaf")])
    pair("beard_*", "jaw", (2, 2, -8), (0, 0.3, 0), [((0, 0, -3), (1, 9, 9), "vine", ["east"])])
    end, at = limbs("tail", "body", (0, -2, 14), ((9, 9, 9), (8, 8, 9), (7, 6, 9), (6, 5, 9), (4, 4, 9), (3, 3, 9)), 2)
    for i in range(1, 6):
        pair(f"sprig{i}_*", f"tail{i}", (1, -4 + i * 0.4, 3), (0.5, 0.7, 0.4), [((-3, 0, 0), (6, 0, 13), "leafy", ["up"])])
    for q in range(3):
        pair(f"tailleaf{q}_*", end, (0, 0, q * 3 - 2), (0, 0.25 + q * 0.32, 0.1), [((-5, 0, 0), (10, 0, 26 - q * 4), "leafy", ["up"])])
    leg(False, (6, 3, -11), (6, 8), 16, 14, (6, 3, 8), 2, low=(4, 4))
    leg(True, (6, 1, 9), (7, 11), 16, 16, (6, 3, 9), 2, low=(4, 5))
    wing((7, -6, -10), 24, 28, 32, 5, (26, 32, 34), skin="feather", bony="hide", claw=False)
    return dict(size=(320, 1.45), hip=(-12, 11), eye=(-4.5, -1, 1.5),
                stand=curve("neck", (-0.6, -0.3, 0.1, 0.35)) | {"head": (0.45, 0, 0)} | curve("tail", (-0.35, -0.1, 0.1, 0.15, 0.1, 0.05)) | both(fold, -0.45, -0.75, 1.5, -1.5, -0.95),
                fly=curve("neck", (-0.2, 0, 0.1)) | both(spread) | tucked())


def summerblaze():
    """A lion of the high sun: golden, broad in the chest, with a burning halo for a mane."""
    spec = sh.ashmane()
    for b in list(BONES):
        if b["name"].startswith(("horn", "brow", "shell")):
            BONES.remove(b)
    for q in range(11):
        a = (q - 5) * 0.42
        # Rays around the head, like a sun behind it.
        s = bone(f"ray{q}", "neck3", (math.sin(a) * 6, -math.cos(a) * 6, -5), (0, 0, a))
        t = bone(f"rayup{q}", f"ray{q}", (0, 0, 0), (1.25, 0, 0))
        long = 22 if q % 2 else 15
        box(t, (-2, -1, 0), (4, 2, long // 2), "horn")
        box(t, (-1, -0.5, long // 2), (2, 1, long // 2), "horntip")
    horns("brow", "head", (3, -6, -3), ((3, 7, 0, 0), (2, 6, -0.35, 0)), (0.6, 0.3, 0))
    return spec


def autumnshade():
    """Hunched on two legs in a cloak of dead leaves, with a hollow face and lights inside."""
    spec = sh.galewing()
    BONES[:] = [b for b in BONES if not b["name"].startswith(("crest", "spur", "vane", "rudder", "wing", "mid", "tip", "sail", "saddle"))]
    for b in BONES:
        for c in b["cubes"]:
            if b["name"] == "head" and c["skin"] == "horn":
                c["skin"] = "bone"
        b["cubes"] = [c for c in b["cubes"] if c["skin"] != "fin"]
    horns("antler", "head", (3, -3, 0), ((3, 9, 0, 0), (3, 9, -0.5, -0.4), (2, 9, 0.6, -0.4), (1, 8, 0.4, -0.2)), (0.9, 0.7, 0))
    pair("prong0_*", "antler1_*", (0, 0, 4), (1.0, 0.3, 0), [((-1, -1, 0), (2, 2, 9), "horntip")])
    pair("prong1_*", "antler2_*", (0, 0, 4), (0.9, 0.4, 0), [((-0.5, -0.5, 0), (1, 1, 8), "horntip")])
    for i in range(1, 6):
        pair(f"ruff{i}_*", f"neck{i}", (2.5, -2, -5), (0.35, 0.45, 0.6), [((-5, 0, 0), (10, 0, 17), "leafy", ["up"])])
        bone(f"rufft{i}", f"neck{i}", (0, -3.5, -5), (0.5, 0, 0))
        box(BONES[-1], (-5, 0, 0), (10, 0, 16), "leafy", ["up"])
    for i in range(1, 8):
        pair(f"rag{i}_*", f"tail{i}", (1.5, -1, 0), (-0.1, 0.55, 0.5), [((-3, 0, 0), (7, 0, 15), "leafy", ["up"])])
    pair("lamp_*", "antler1_*", (0, 1, 6), (0, 0, 0), [((-0.5, 0, -0.5), (1, 5, 1), "horn"), ((-2, 5, -2), (4, 5, 4), "lamp")])
    wing((6, -5, -8), 26, 36, 44, 5, (34, 36, 38), skin="feather", bony="hide")
    spec["stand"] |= both(fold, -0.35, -0.7, 1.75, -1.9, -1.0)
    spec["size"] = (320, 1.45)
    return spec


def winterfang():
    """Long, low and heavy as a glacier, with a crown and a back of clear ice."""
    b = bone("body", None, (0, -1, 0))
    box(b, (-10, -9, -20), (20, 18, 20), "down")
    box(b, (-9, -8, -1), (18, 15, 20), "down")
    box(b, (-11, -10, -21), (22, 15, 12), "ruff")
    end, at = limbs("neck", "body", (0, -3, -18), ((16, 16, 7), (14, 14, 7), (12, 12, 7)), 3, skin="ruff")
    h = bone("head", end, at)
    box(h, (-6, -6, -10), (12, 11, 12), "hide")
    box(h, (-5, -1, -20), (10, 6, 11), "snout")
    box(h, (-4, -3, -16), (8, 3, 7), "hide")
    j = bone("jaw", "head", (0, 5, -3))
    box(j, (-5, 0, -16), (10, 3, 16), "jaw")
    horns("sabre", "head", (4.5, 3, -16), ((3, 7, 0, 0), (2, 7, 0.35, 0)), (-1.25, 0.15, 0))
    for q, (x, y, a, t, w) in enumerate(((2, -5, 0.15, 17, 4), (4.5, -4, 0.45, 15, 4), (5.5, -1, 0.85, 12, 3), (5.5, 2, 1.2, 9, 3))):
        pair(f"crown{q}_*", "head", (x, y, -1), (0.85 - q * 0.25, a, 0), [((-w / 2, -w / 2, 0), (w, w, t), "ice"), ((-w / 2 + 1, -w / 2 + 1, t), (w - 2, w - 2, 5), "icetip")])
    for q, (z, t) in enumerate(((-15, 15), (-7, 20), (1, 17), (9, 13))):
        for k, (x, a) in enumerate(((3, 0.35), (7.5, 0.95))):
            pair(f"shard{q}{k}_*", "body", (x, -8, z), (0.95, a, 0), [((-2.5, -2.5, -2), (5, 5, t - k * 5), "ice"), ((-1.5, -1.5, t - 2 - k * 5), (3, 3, 5), "icetip")])
    pair("icicle_*", "jaw", (3, 3, -11), (0, 0, 0), [((-1, 0, 0), (2, 5, 2), "ice"), ((-1, 0, 5), (2, 7, 2), "ice")])

    def shards(i, b, w, h, l):
        s = bone(f"tailice{i}", f"tail{i}", (0, -h / 2 + 1, 2), (0.9, 0, 0))
        box(s, (-1.5, -1.5, -1), (3, 3, 13 - i), "ice")
    end, at = limbs("tail", "body", (0, -2, 17), ((14, 13, 9), (12, 11, 9), (10, 9, 9), (8, 8, 9), (7, 6, 9), (5, 5, 9)), 2, skin="down", extra=shards)
    for q in range(5):
        a = (q - 2) * 0.5
        s = bone(f"mace{q}", end, (0, 0, 0), (0, a, 0))
        box(s, (-2, -2, 0), (4, 4, 15 - 2 * abs(q - 2)), "ice")
    leg(False, (9, 4, -13), (10, 11), 11, 9, (10, 4, 11), 4, skin="down", low=(8, 8))
    leg(True, (8, 3, 11), (10, 13), 11, 9, (9, 4, 11), 4, skin="down", low=(7, 8))
    wing((9, -8, -12), 25, 32, 36, 6, (30, 34, 36))
    return dict(size=(320, 1.55), hip=(-14, 13), eye=(-5.5, -1.2, 1.7),
                stand=curve("neck", (-0.35, -0.1, 0.2)) | {"head": (0.3, 0, 0)} | curve("tail", (-0.25, -0.1, 0.05, 0.12, 0.12, 0.06)) | both(fold, -0.3, -0.8, 1.7, -1.8, -0.85),
                fly=curve("neck", (-0.1, 0, 0.05)) | both(spread) | tucked())


C = {"springcrown": ("mossback", springcrown, "spring", dict(name="oak", hide=r("2e2618 40351f 54472a 6a5a36 826f45 9c8857"), belly=r("6a7a3e 84964e a0b264 c0ce84"), horn=r("3a2a1c 543e28 705538 90704a"),
         sail=r("3e7a34 5a9a40 86bc56 f0a0c0"), mark=r("d8709c f098b8 ffc8da"), glow=r("9ae83a d0ff7a f8ffd8"), eye="ff8ac0")),
     "summerblaze": ("ashmane", summerblaze, "summer", dict(name="ash", hide=r("8a4a14 a8621c c47e28 dc9c3a f0bc58 ffda84"), belly=r("c89850 deb468 f0cf88 ffe8b0"), horn=r("a86a14 cc8c22 ecb43c ffe07c"),
         sail=r("a83c10 cc5616 ec7a22 ffa63e"), mark=r("9a3a12 b84c18 d46422"), glow=r("ff9a1e ffd040 fffad0"), eye="fff6a0")),
     "autumnshade": ("mossback", autumnshade, "fall", dict(name="oak", hide=r("1c121a 291a24 382430 48303a 5c3e44 745250"), belly=r("4a3438 604648 7a5c58 98766a"), horn=r("6a5a48 8e7c64 b8a688 e0d2b4"),
         sail=r("7a2c14 a84618 d0701e f0a832"), mark=r("4a1a10 6a2614 8c3a18"), glow=r("a040ff d08aff f8e4ff"), eye="c878ff")),
     "winterfang": ("rimefeather", winterfang, "winter", dict(name="snow", hide=r("6a84a4 88a2be a8c0d6 c6d8e8 e0ecf4 ffffff"), belly=r("8aa0b8 a8bccf c6d6e4 e8f2f8"), horn=r("3a7ab4 5aa4d8 90ccf0 daf6ff"),
         sail=r("2a5a94 3e7cb8 68a8dc a8d8f6"), mark=r("4a688c 6484a8 86a4c4"), glow=r("4ab8ff a0e4ff f8ffff"), eye="4ae0ff"))}


paint0 = sp.paint
FIERCE = [False]


def paint(name, c, season, skin, face, x, y, z, i, j, w, h, b, spec):
    if skin in ("leafy", "quillup"):
        if skin == "quillup":
            i, j, w, h = j, i, h, w
        d, out = np.abs(i - w / 2) / (w / 2), j / h
        own = hash3(np.floor(i), np.floor(j), 0 * i, 77)
        s = sp.Skin(sp.pick(c["sail"], 0.5 + 3 * smooth(x / 4, y / 4, z / 4, 71) + own + 0.5 * out))
        s.dye((d < 0.15) | (np.abs((out * h + d * 4) % 4 - 2) < 0.4), c["mark"] if season == "fall" else c["sail"], 0.4)
        s.keep = d < np.sin(np.pi * np.clip(out * 0.9 + 0.1, 0, 1)) ** 0.8 * (0.85 + 0.15 * ((np.floor(j) % 3) > 0))
        return s
    if skin == "lamp":
        s = sp.Skin(sp.pick(c["horn"], 0 * x))
        s.light((np.minimum(i, w - i) > 0.6) & (np.minimum(j, h - j) > 0.6), r("ff8a1e ffc850 fff4c0"), 1.6)
        return s
    if skin in ("ice", "icetip"):
        k = 0.4 + 2.2 * cloud(x / 3, y / 3, z / 5, 81) + 1.4 * (np.minimum(i, w - i) < 0.6)
        s = sp.Skin(sp.pick(c["horn"], k + (skin == "icetip")))
        s.light(np.abs(cloud(x / 4, y / 4, z / 6, 82) - 0.5) < 0.05, c["glow"], 1.5, 0.8)
        return s
    s = paint0(name, c, season, skin, face, x, y, z, i, j, w, h, b, spec)
    if FIERCE[0]:
        if skin in ("hide", "down", "ruff", "stone") and b != "head":
            line = np.abs(cloud(x / 9, y / 9, z / 9, 91) - 0.5)
            s.light((line < 0.028) & (cloud(x / 14, y / 14, z / 14, 92) > 0.47), c["glow"], 2.9 - line * 70, 1)
        if skin == "horntip":
            s.light(np.ones_like(x, dtype=bool), c["glow"], 0.3 + 1.2 * hash3(np.floor(x), np.floor(y), np.floor(z), 93), 0.55)
    return s


sp.paint = paint


# --- The scene ---

GROUND = {"grass": r("4e7a34 5a8a3c 669844 74a64e"), "rock": r("5c6068 686c74 767a82 868a92"), "sand": r("c8ae78 d4bc86 dec896 e8d4a6"), "snow": r("d0dce8 dce6ef e8eff5 f6fafc"),
          "ash": r("28242a 332e33 403a3e 4e474a"), "moss": r("34502c 3e5e34 4a6c3c 5a7c48"), "water": r("1c4e80 245c90 2e6ca2 3c80b6"), "leaves": r("7a4a20 945c24 ae702c c88a38"), "pink": r("6a9a4a 78a854 e09ab8 f4bcd0"), "cloud": None}


def cloud_of(name, make, coat, season, pose, scaleby=1.0, skin=None, move=None):
    """skin: hangs the sails on several bones at once. move: changes the pose, for a moving picture."""
    bd.BONES.clear()
    bd.SHARED = bs.SHARED
    spec = make()
    bd.BONES[:] = [b for b in bd.BONES if not b["name"].startswith("saddle")]
    bd.SIZE, scale = spec["size"]
    bd.SIZE = 512
    bd.HEIGHT = 700
    spots = bd.layout()
    sp.HEAD[:] = bd.flat("head")
    plain, glow = bs.textures(name, spec, spots, coat, season)
    p = bs.standing(spec) if pose == "stand" else {k: {"rot": v} for k, v in spec.get("fly", spec["stand"]).items()}
    if move:
        move(p)
    a = glow[..., 3:] / 255
    seen = plain[..., :3] * (1 - a) + glow[..., :3] * a
    solid = plain[..., 3] > 0
    frames = bd.chain(p)
    sun = np.array([-0.45, -0.8, -0.42])
    pts, dyes = [], []
    for b in bd.BONES:
        m, o = (np.array(v) for v in frames[b["name"]])
        for c in b["cubes"]:
            for face, place, flip, q, *_ in bs.texels(c):
                keep = solid[place][flip]
                normal = m @ np.array({"top": (0, -1, 0), "belly": (0, 1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}.get(face, (0, -1, 0)), dtype=float)
                if c["mirror"] and face in ("west", "east"):
                    normal = -normal
                d = float(normal @ sun)
                shade = 0.72 + 0.34 * (abs(d) if c["faces"] else max(d, 0)) - 0.12 * max(normal[1], 0)
                hung = skin(b, c, [v[keep] for v in q], frames, pose == "stand") if skin else None
                pts.append(np.stack([v[keep] for v in q], -1) @ m.T + o if hung is None else hung[0])
                if hung is not None:
                    shade = (0.72 + 0.34 * np.abs(hung[1] @ sun))[:, None]
                g = a[place][flip][keep]
                dyes.append(seen[place][flip][keep] * (shade * (1 - g) + g))
    p = np.concatenate(pts)
    return (p - (0, 24, 0)) * scale * scaleby, np.concatenate(dyes)


def person():
    pts, dyes = [], []
    for (x, y, z), (w, h, d), color in (((-4, -32, -4), (8, 8, 8), "c69a7a"), ((-4, -32, -4.2), (8, 3, 8.4), "4a3020"), ((-4, -24, -2), (8, 12, 4), "1a9a9a"), ((-8, -24, -2), (4, 12, 4), "c69a7a"), ((4, -24, -2), (4, 12, 4), "c69a7a"),
                                        ((-8, -24, -2.1), (16, 4, 4.2), "1a9a9a"), ((-4, -12, -2), (8, 12, 4), "3a3f9a"), ((-4, -2, -2.1), (8, 2, 4.2), "6a6a6a")):
        g = np.stack(np.meshgrid(*(np.arange(0.25, s, 0.5) for s in (w, h, d)), indexing="ij"), -1).reshape(-1, 3)
        edge = (g < 0.5).any(1) | (g > np.array((w, h, d)) - 0.5).any(1)
        g = g[edge]
        shade = np.where(g[:, 2] < 0.5, 0.95, np.where(g[:, 0] < 0.5, 0.85, 0.8))
        pts.append(g + (x, y, z))
        dyes.append(rgb([color])[0] * shade[:, None])
    return np.concatenate(pts), np.concatenate(dyes)


def scene(dragon, ground, sky, size, **k):
    big = draw(dragon, ground, sky, (size[0] * 2, size[1] * 2), **k)
    return big.resize(size, Image.BOX)


def draw(dragon, ground, sky, size, turn=58, tilt=11, lift=0, man=True, zoom=1.0, fit=None):
    """fit: the places that must be in the picture, so that the camera stays still while the dragon moves."""
    p, col = dragon
    fit = p if fit is None else fit
    if lift:
        p, fit = p - (0, fit[:, 1].max() + lift, 0), fit - (0, fit[:, 1].max() + lift, 0)
    low, high = fit.min(0), fit.max(0)
    points, dyes, flags = [p], [col], []
    span = max(high[0] - low[0], high[2] - low[2])
    a, e = math.radians(turn), math.radians(tilt)
    right = np.array([math.cos(a), 0, math.sin(a)])
    to = np.array([math.sin(a) * math.cos(e), math.sin(e), -math.cos(a) * math.cos(e)]) * -1
    # Camera in front and to the side of the head.
    eyeway = np.array([-math.sin(a) * math.cos(e), -math.sin(e), -math.cos(a) * math.cos(e)])
    fwd = -eyeway
    right = np.cross(np.array([0, -1, 0]), fwd)
    right /= np.linalg.norm(right)
    down = np.cross(fwd, right)
    if down[1] < 0:
        down = -down
    if man:
        q, c = person()
        t = math.radians(-turn) * 0.7
        q = q @ np.array([[math.cos(t), 0, math.sin(t)], [0, 1, 0], [-math.sin(t), 0, math.cos(t)]]).T
        body = p[:, 1] > -8 if not lift else slice(None)
        side = (fit @ right)
        where = right * (side.max() + 16) if man == "right" else right * (side.min() - 16)
        ahead = float(np.median(fit @ fwd))
        flat = np.array([where[0], 0, where[2]]) + np.array([fwd[0], 0, fwd[2]]) * (0 if lift else 0)
        points.append(q + flat)
        dyes.append(c)
    solid = np.concatenate(points)
    if GROUND[ground]:
        reach = 700
        s = 1.0
        X, Z = np.meshgrid(np.arange(-reach, reach, s), np.arange(-reach, reach, s))
        X, Z = X.ravel(), Z.ravel()
        near = (np.stack([X, 0 * X, Z], -1) @ fwd) < reach
        X, Z = X[near], Z[near]
        bx, bz = np.floor(X / 16), np.floor(Z / 16)
        far = np.hypot(X, Z)
        hill = 0 * X
        tone = 0.2 + 2.0 * smooth(bx / 3, bz / 3, 0 * bx, 12) + 1.6 * hash3(np.floor(X / 2), np.floor(Z / 2), 0 * X, 13)
        c = sp.pick(GROUND[ground], tone)
        # A soft shadow under everything that stands or flies here.
        grid = np.zeros((2 * reach // 4, 2 * reach // 4))
        gx, gz = ((solid[:, 0] - solid[:, 1] * -0.35 + reach) // 4).astype(int), ((solid[:, 2] - solid[:, 1] * -0.35 + reach) // 4).astype(int)
        ok = (gx >= 0) & (gz >= 0) & (gx < grid.shape[0]) & (gz < grid.shape[0])
        grid[gx[ok], gz[ok]] = 1
        dark = grid[((X + reach) // 4).astype(int), ((Z + reach) // 4).astype(int)]
        c = c * (1 - 0.42 * dark)[:, None]
        points.append(np.stack([X, -hill, Z], -1))
        dyes.append(c)
    n_solid = len(solid)
    P, D = np.concatenate(points), np.concatenate(dyes)
    half = np.full(len(P), 0.62)
    half[:len(p)] = 0.44
    half[len(p):n_solid] = 0.36
    middle = (low + high) / 2
    dist = span * 2.3 + 60
    eye = middle - fwd * dist
    v = P - eye
    depth = v @ fwd
    sx, sy = v @ right, v @ down
    f0 = 1.0
    d = fit - eye
    dx, dy = (d @ right) / (d @ fwd), (d @ down) / (d @ fwd)
    focal = zoom * 0.86 * min(size[0] / (np.ptp(dx) + (0.2 if man else 0)), size[1] * 0.78 / np.ptp(dy))
    ox, oy = (dx.min() + dx.max()) / 2, (dy.min() + dy.max()) / 2
    ok = depth > 20
    P, D, depth, sx, sy, half = P[ok], D[ok], depth[ok], sx[ok], sy[ok], half[ok]
    # Haze far away.
    skytop, skylow = (rgb([k])[0] for k in sky)
    haze = np.clip((depth - dist * 1.25) / 650, 0, 1)[:, None]
    D = D * (1 - haze) + skylow * haze
    X = (sx / depth - ox) * focal + size[0] / 2
    Y = (sy / depth - oy) * focal + size[1] * 0.46
    order = np.argsort(-depth)
    r = np.ceil(focal / depth * half).astype(int)[order]
    X, Y, D = np.round(X[order]).astype(int), np.round(Y[order]).astype(int), D[order]
    flat = np.full(size[0] * size[1], -1, dtype=np.int64)
    n = np.arange(len(X))
    big = min(int(r.max()), 7)
    for ax in range(-big, big + 1):
        for ay in range(-big, big + 1):
            ok = (np.maximum(abs(ax), abs(ay)) <= r) & (X + ax >= 0) & (X + ax < size[0]) & (Y + ay >= 0) & (Y + ay < size[1])
            if ok.any():
                np.maximum.at(flat, ((Y + ay) * size[0] + X + ax)[ok], n[ok])
    t = np.linspace(0, 1, size[1])[:, None, None]
    picture = np.broadcast_to(skytop * (1 - t) + skylow * t, (size[1], size[0], 3)).copy()
    hit = flat >= 0
    picture.reshape(-1, 3)[hit] = D[flat[hit]]
    return Image.fromarray(np.clip(picture, 0, 255).astype(np.uint8))


def font(size, bold=True):
    return ImageFont.truetype(f"/usr/share/fonts/truetype/dejavu/DejaVuSans{'-Bold' if bold else ''}.ttf", size)


def board(title, line, panels, across, cell, file):
    rows = math.ceil(len(panels) / across)
    top = 96
    sheet = Image.new("RGB", (across * cell[0], top + rows * cell[1]), (24, 26, 34))
    d = ImageDraw.Draw(sheet)
    d.text((24, 14), title, font=font(34), fill=(255, 236, 190))
    d.text((24, 58), line, font=font(20, False), fill=(215, 220, 232))
    for k, (picture, name, text) in enumerate(panels):
        x, y = k % across * cell[0], top + k // across * cell[1]
        sheet.paste(picture, (x, y))
        d.rectangle((x, y + cell[1] - 50, x + cell[0], y + cell[1]), fill=(24, 26, 34))
        d.text((x + 14, y + cell[1] - 47), name, font=font(19), fill=(255, 255, 255))
        d.text((x + 14, y + cell[1] - 24), text, font=font(14, False), fill=(200, 206, 220))
        d.rectangle((x, y, x + cell[0] - 1, y + cell[1] - 1), outline=(24, 26, 34), width=2)
    sheet.save(file, quality=90)


DAY, DUSK, GREY, COLD, FIRE = ("6f9fe0", "c4dcf4"), ("4a3a6a", "f0a070"), ("5a6678", "a8b4c0"), ("7fa4cc", "dfeaf4"), ("2a1a24", "a8482a")


def main(folder, which):
    folder = Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    S = sh.SPECIES
    W = sp.COATS
    if "A" in which:
        cell = (560, 420)
        rows = [("mossback", "Mossback", "A walking hill. Its garden follows the seasons.", "moss", DAY, "stand", 0),
                ("galewing", "Galewing", "All wing. Rides the storms in the high peaks.", "rock", GREY, "fly", 60),
                ("tidewyrm", "Tidewyrm", "A reef that swims. Lives in the sea.", "water", DAY, "stand", 0),
                ("dunestrider", "Dunestrider", "The fastest runner. Its sail drinks the sun.", "sand", DAY, "stand", 0),
                ("rimefeather", "Rimefeather", "White feathers, silent as an owl.", "snow", COLD, "stand", 0),
                ("lanternwing", "Lanternwing", "Small as a cat, with a lamp on its tail.", "moss", DUSK, "fly", 14),
                ("ashmane", "Ashmane", "Lord of the volcano, with a burning mane.", "ash", FIRE, "stand", 0),
                ("cloudcoil", "Cloudcoil", "No wings. It swims through the air.", "pink", DAY, "fly", 45)]
        FIERCE[0] = False
        panels = [(scene(cloud_of(n, S[n], W[n][0], "summer", pose), g, sky, cell, lift=lift, turn=40 if pose == "fly" else 58, tilt=20 if pose == "fly" else 11, man=True), t, l) for n, t, l, g, sky, pose, lift in rows]
        board("A   Wonders of the land", "Eight kinds, each with its own body, home and way of life.", panels, 4, cell, folder / "A-wonders-of-the-land.jpg")
    if "B" in which:
        cell = (800, 500)
        FIERCE[0] = True
        rows = [("mossback", "Mossback", "Stone spikes for a garden, tusks and a mace.", "moss", GREY, "stand", 0),
                ("galewing", "Galewing", "Black as a storm, with lightning in its skin.", "rock", ("1c2234", "5a6884"), "stand", 0),
                ("tidewyrm", "Tidewyrm", "A hunter from the deep that glows in the dark.", "water", ("141c30", "3a5674"), "stand", 0),
                ("rimefeather", "Rimefeather", "Night feathers, horns of ice and red eyes.", "snow", ("26304a", "8094b4"), "stand", 0)]
        panels = [(scene(cloud_of(n, fierce(n), DARK[n], "summer", pose), g, sky, cell, lift=lift, man=True), t, l) for n, t, l, g, sky, pose, lift in rows]
        board("B   Fierce and old", "The same kinds, but dark, spiked and armoured, close to our elder dragon. Four of eight shown.", panels, 2, cell, folder / "B-fierce-and-old.jpg")
        FIERCE[0] = False
    if "C" in which:
        cell = (800, 500)
        rows = [("springcrown", "Springcrown", "Spring: slender as a stag, a tree in bloom for antlers.", "pink", DAY), ("summerblaze", "Summerblaze", "Summer: a golden lion with the sun behind its head.", "sand", ("4a90e0", "ffe6b0")),
                ("autumnshade", "Autumnshade", "Autumn: two legs, a cloak of dead leaves, lamps in its antlers.", "leaves", DUSK), ("winterfang", "Winterfang", "Winter: heavy as a glacier, with a crown and back of ice.", "snow", COLD)]
        panels = []
        for n, t, l, g, sky in rows:
            like, make, season, coat = C[n]
            panels.append((scene(cloud_of(like, make, coat, season, "stand"), g, sky, cell, man=True), t, l))
        board("C   Dragons of the seasons", "Four great dragons. Each one is awake only in its own season.", panels, 2, cell, folder / "C-dragons-of-the-seasons.jpg")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:] or list("ABC"))
