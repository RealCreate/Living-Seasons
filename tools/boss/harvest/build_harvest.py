#!/usr/bin/env python3
"""Designs for the new boss of fall. All of it is our own. Usage: build_harvest.py <folder>   (nothing goes into the game)"""
import sys
from pathlib import Path

import numpy as np

sys.path[:0] = [str(Path(__file__).resolve().parents[1]), str(Path(__file__).resolve().parents[2] / "end")]
import build_creatures  # noqa: E402
import build_end  # noqa: E402
from build_bosses import SIDES, all_of, cover, nothing, rot, strands  # noqa: E402
from build_creatures import Creature, both, pixels, ragged, shining  # noqa: E402
from build_end import hexes  # noqa: E402

COPPER = ("2a1610", "3d2014", "56301a", "74431f", "955c28")
GOLD = ("8a5a14", "b57d1e", "dba432", "f3cb5c", "ffeaa0")
STRAW = ("9a7226", "b98d35", "d3a94a", "e6c46a", "f2da90")
WICKER = ("5a3816", "76501f", "93682c", "ae8140", "c79a55")
VINE = ("23401c", "335a26", "467833", "5f9641")
PUMPKIN = ("a8430c", "c9570f", "e26f16", "f28a28", "f9a544")
LEAF = ("8a2412", "b03d14", "cf5f1a", "e28a26", "efb23e")
FIRE = ("ff9a1e", "ffc04a", "ffe9a0")


def c1(h):
    return hexes(h)[0]


def feathers(fw=6, fh=5, base=("5a2c18", "7d4420", "b06628", "d58f3a"), edge="24120d", tip=None, shine=("2f6a4a", "7a3f7c", "c98a2c")):
    """Rows of round feathers with a dark rim, and a glance of green and gold on them."""
    b, sh = hexes(*base), hexes(*shine)

    def draw(piece, g, m, a, r):
        h, w = m.shape
        if not h or not w:
            return
        for y in range(h):
            row, v = divmod(y, fh)
            for x in range(w):
                q = (x + (row % 2) * (fw // 2)) % fw
                k = min(len(b) - 1, int(v / fh * len(b) + r.random() * .8))
                c = b[k] * (.94 + .12 * r.random())
                if q == fw // 2:
                    c = c * 1.14
                if r.random() < .13:
                    c = c * .55 + sh[int(r.integers(0, len(sh)))] * .45
                if v == fh - 1 or v == fh - 2 and q in (0, fw - 1):
                    c = c1(edge)
                if tip and v == fh - 2 and 0 < q < fw - 1:
                    c = c1(tip) * (.92 + .1 * r.random())
                piece[y, x] = c
    return draw


def plume(kind="tail"):
    """One great feather: a shaft, bars, a glowing eye and a round end. The tip is on top."""
    def draw(piece, g, m, a, r):
        h, w = m.shape
        if not h or not w:
            return
        mid = (w - 1) / 2
        ramp = hexes("f6d27a", "f0b23c", "e58424", "cc5418", "a03212", "6c2010", "43160e", "2a100c")
        for y in range(h):
            v = y / h
            c = ramp[min(7, int(v * 8.4))]
            # A leaf: round at the end, slim at the root.
            half = (w / 2 + .3) * min(1, .42 + (y + 1) / w * 1.05) * (1 if v < .55 else 1 - (v - .55) * 1.1)
            for x in range(w):
                d = abs(x - mid)
                p = c * (.9 + .2 * r.random())
                if (y + int(d * .8)) % 6 == 5 and v > .3:
                    p = p * .5
                if 5 <= y + int(d * .5) <= 7:
                    p = c1("3a120c") * (.9 + .3 * r.random())
                if y + int(d * .5) <= 1:
                    p = c1("fff0c4")
                if d < .8:
                    p = p * .55 + c1("ffe3a0") * .45
                a[y, x] = 255 if d < half and not (d > half - 1.2 and r.random() < .22) else 0
                e = ((x - mid) / 3.1) ** 2 + ((y - 13) / 4.6) ** 2
                if e < 1.35:
                    p = c1("2a0d10")
                if e < .85:
                    p = c1("ff8a1e") if e > .4 else c1("ffe08a") if e > .1 else c1("fff8dc")
                    g[y, x], m[y, x] = p, 1
                piece[y, x] = p
    return draw


def barred(light="e8d9b8", dark="3a2418", tip=0):
    """Wing feathers side by side, barred."""
    def draw(piece, g, m, a, r):
        h, w = m.shape
        if not h or not w:
            return
        for x in range(w):
            f, q = divmod(x, 5)
            end = h - 1 - (f * 3 % 5) - (1 if q in (0, 4) else 0) if tip else h
            for y in range(h):
                c = c1(light if (y + q // 2 + f) % 6 < 3 else dark) * (.88 + .16 * r.random())
                piece[y, x] = c * .6 if q == 0 else c
                if y >= end:
                    a[y, x] = 0
    return draw


def turkey(c, king=True):
    """King: the boss. Otherwise one of its flock, with a small shut tail and no crown."""
    fe, fine = feathers(), feathers(4, 4, ("4a2418", "6e391d", "a35a24", "d08a34"), tip="efb95a")
    red, blue, bone = ("7d1512", "a31f18", "c8322a", "e25a48"), ("50708f", "7296b4", "9dbdd2", "cfe0e8"), ("6a4a1c", "a07a34", "d2ac58", "f0d692")
    rump = feathers(7, 6, ("4a2414", "7a3c18", "b2611f", "dc9434"), tip="f4c860")
    c.part("body", (0, -14, 0))
    c.box((-13, -13, -14), (26, 26, 27), COPPER, all=fe)
    c.box((-10, -16, -10), (20, 4, 22), COPPER, all=fe)
    c.box((-11, -9, -20), (22, 23, 7), COPPER, all=fine)
    c.box((-8, -5, -24), (16, 15, 5), COPPER, all=fine)
    c.box((-9, 12, -11), (18, 4, 21), COPPER, all=fine)
    c.box((-10, -14, 12), (20, 19, 7), COPPER, all=rump)
    c.box((-7, -11, 18), (14, 12, 5), COPPER, all=rump)
    # The beard on its breast.
    c.part("beard", (0, 6, -24), "body", rot(10))
    c.box((-1.5, 0, -1), (3, 14, 2), ("120c0c", "231817", "3a2a26"), all=both(strands(("120c0c", "231817", "3a2a26")), ragged(4)))
    # A neck that can stretch and strike.
    c.part("neck", (0, -8, -17), "body", rot(38))
    c.box((-6, -11, -5), (12, 14, 11), COPPER, all=fine)
    c.part("neck_mid", (0, -10, 0), "neck", rot(-22))
    c.box((-4.5, -11, -4), (9, 13, 8), COPPER, all=both(fine, cover(red, 5, 2)))
    c.part("neck_top", (0, -10, 0), "neck_mid", rot(-20))
    c.box((-3.5, -9, -3.5), (7, 11, 7), red, all=all_of(red))
    for x, y, z in ((-4, -4, -4.5), (1, -2, -5), (-1, -6, -4.5), (-4.5, -1, -2), (2.5, -5, -3)):
        c.box((x, y, z), (3, 3, 3), red, all=all_of(red[1:]))
    c.part("head", (0, -8, 0), "neck_top", rot(4))
    eye = pixels(["ddddd", "dfofd", "dowod", "ddddd"], dict(d="1c1420", o="ff9a1e", f="ffd35a", w="fff6d0"), (2, 2), "ofw")
    c.box((-4, -8, -8), (8, 8, 11), blue, all=all_of(blue), west=eye, east=eye)
    c.box((-4.5, -9, -7), (9, 2, 8), blue, all=all_of(("3a5670", "50708f", "6c8dab")))
    c.part("beak", (0, -4, -8), "head")
    c.box((-2.5, -2, -6), (5, 3, 6), bone)
    c.box((-1.5, -1, -8), (3, 4, 3), bone)
    c.part("jaw", (0, 0, -7), "head", rot(6))
    c.box((-2, -2, -6), (4, 2, 6), bone)
    c.part("wattle", (0, 0, -5), "head", rot(4))
    c.box((-1, 0, -3), (2, 10, 5), red, all=both(all_of(red[1:]), ragged(3)))
    c.part("snood", (0, -7, -8), "head")
    c.box((-1.5, -2, -2), (3, 3, 3), red)
    c.box((1, -1, -2), (2, 10, 2), red, all=all_of(red[1:]))
    for side, s in SIDES:
        # The wing folds up on itself: three plates that lie on each other.
        c.part(side + "_wing", (13 * s, -11, -8), "body", rot(0, 0, 0))
        o = -1 if s > 0 else 0
        c.box((o + .5 * s, 0, -4), (1, 20, 26), COPPER, all=feathers(5, 5, ("4a2416", "6b3719", "9a5a22", "c98a34")))
        c.part(side + "_wing_mid", (1.2 * s, 19, 0), side + "_wing", rot(0, 0, 0))
        c.box((o + .5 * s, 0, -4), (1, 20, 30), COPPER, all=both(barred(), cover(("6b3719", "9a5a22", "c98a34"), 7)))
        c.part(side + "_wing_tip", (1.2 * s, 19, 0), side + "_wing_mid", rot(0, 0, 0))
        c.box((o + .5 * s, 0, -2), (1, 26, 28), COPPER, all=barred(tip=1), down=nothing)
        c.part(side + "_leg", (8 * s, 9, 1), "body", rot(-14))
        c.box((-5, -4, -6), (10, 15, 12), COPPER, all=fine)
        c.part(side + "_leg_low", (0, 10, 0), side + "_leg", rot(30))
        scale = ("7a4a3a", "9a6650", "b8836a", "cf9f86")
        c.box((-2.5, -1, -2.5), (5, 16, 5), scale)
        c.box((-1, 9, 2), (2, 2, 6), GOLD)
        c.part(side + "_leg_foot", (0, 15, 0), side + "_leg_low", rot(-16))
        for i, y in enumerate((-24, 0, 24)):
            c.part(f"{side}_toe_{i}", (0, 0, -1), side + "_leg_foot", rot(0, y, 0))
            c.box((-1.5, -1, -11), (3, 3, 12), scale)
            c.box((-1, 0, -15), (2, 2, 4), ("2a1c18", "4a342a", "6d5040"))
        c.box((-1, 0, 0), (2, 2, 6), scale)
    c.part("fan", (0, -9, 17), "body", rot(-4))
    if not king:
        for i in range(5):
            c.part(f"fan_{i}", (0, 0, 1 + i * .3), "fan", rot(0, 0, (i - 2) * 9))
            c.box((-6, -34, 0), (12, 34, 0), COPPER, all=plume())
        return
    for i in range(15):
        c.part(f"fan_{i}", (0, 0, 2 + .22 * abs(i - 7) + .05 * i), "fan", rot(0, 0, (i - 7) * 14.5))
        c.box((-8, -60, 0), (16, 60, 0), COPPER, all=plume())
    for i in range(11):
        c.part(f"small_{i}", (0, 0, -1 + .15 * abs(i - 5) + .04 * i), "fan", rot(0, 0, (i - 5) * 17))
        c.box((-6, -32, 0), (12, 32, 0), COPPER, all=feathers(12, 8, ("4a2012", "8a3c14", "c96f1e", "efb23e"), tip="ffe9b0"))
    # A crown of wheat, and a collar of the harvest.
    for i, (x, z, tx, tz) in enumerate(((0, -5, 6, 0), (-3, -4, 2, -20), (3, -4, 2, 20), (-4, 0, -14, -34), (4, 0, -14, 34))):
        n = 15 - abs(tz) // 7
        c.part(f"wheat_{i}", (x, -9, z), "head", rot(tx, 0, tz))
        c.box((-.5, -6, -.5), (1, 7, 1), GOLD)
        c.box((-1.5, -n, -1.5), (3, n - 5, 3), GOLD, all=both(strands(GOLD, "8a5a14"), lambda p, g, m, a, r: (g.__setitem__(slice(None), p * .12), m.__setitem__(slice(None), 1))))
        c.box((-.5, -n - 4, -.5), (1, 4, 1), GOLD)
    c.part("collar", (0, -1, 0), "neck", rot(6))
    c.box((-8, -2, -7), (16, 4, 15), WICKER, all=strands(WICKER, "3a2410"))
    for i, (x, y, z, w, col) in enumerate(((-9, 0, -11, 7, PUMPKIN), (-2, 1, -12, 5, ("6a1020", "93182c", "bf2c3c")), (3, 0, -11, 6, STRAW), (-11, 0, -4, 5, LEAF), (7, 0, -5, 6, PUMPKIN), (-5, 5, -11, 4, ("4a2a5c", "6a3f80", "8f5ca6")), (1, 5, -11, 4, PUMPKIN))):
        c.box((x, y, z), (w, w - 1, w), col, all=strands(col, col[0]) if col is PUMPKIN else all_of(col))
        c.box((x + w / 2 - .5, y - 2, z + w / 2 - .5), (1, 2, 1), VINE)


FACE = ["..................", "..oo..........oo..", "..offo......offo..", "..offffo..offffo..", "...offwo..owffo...", "....ooo....ooo....", "........oo........", ".o......oo......o.",
        ".fo..o......o..of.", ".offofo.oo.ofoffo.", "..offffoffoffffo..", "...oof.offo.foo...", "....o...oo...o...."]


def ribs(ramp, step=4):
    """The skin of a pumpkin."""
    b = hexes(*ramp)

    def draw(piece, g, m, a, r):
        h, w = m.shape
        if not h or not w:
            return
        for x in range(w):
            q = abs((x + .5) % step - step / 2) / (step / 2)
            for y in range(h):
                piece[y, x] = b[int(np.clip((1 - q) * 3.4 + r.random() * 1.4 - 1.2 * y / h + .4, 0, 4))]
    return draw


def king(c):
    """A king of pumpkin, straw and corn, with a great fork and a horn of plenty."""
    husk = ("5f6a2a", "7f8a3a", "a5a850", "cbc878", "e4dea0")
    straw, wick = strands(STRAW, "6d4d16"), strands(WICKER, "33200c")
    cloth = ("4a1410", "6a1e14", "8a2c18", "a8401e")
    robe = strands(cloth, "2c0c0a")
    glow = lambda p, g, m, a, r: (g.__setitem__(slice(None), p), m.__setitem__(slice(None), 1))

    def hem(depth):
        def draw(piece, g, m, a, r):
            h, w = m.shape
            for x in range(w):
                for y in range(h):
                    if r.random() < (y / h) ** 2 * .8:
                        piece[y, x] = hexes(*LEAF)[int(r.integers(0, 5))]
                    if x % 9 == 4 and y % 11 == 5 or x % 9 in (3, 5) and y % 11 == 6:
                        piece[y, x] = c1("dba432")
        return both(robe, draw, ragged(depth))
    c.part("body", (0, -24, 0))
    c.box((-9, 2, -6), (18, 12, 12), WICKER, all=wick)
    c.box((-7, 4, -7), (14, 8, 3), FIRE, all=both(all_of(FIRE), glow))
    for x in (-7, -3, 1, 5):
        c.box((x, 2, -8), (2, 12, 2), WICKER, all=wick)
    c.box((-11, -10, -7), (22, 13, 14), STRAW, all=straw)
    c.box((-12, -4, -8), (24, 3, 16), WICKER, all=wick)
    c.box((-8, 13, -5), (16, 6, 10), STRAW, all=straw)
    # Corn hangs from its belt.
    c.part("belt", (0, 15, 0), "body")
    c.box((-10, -1, -7), (20, 4, 14), COPPER, all=all_of(("3a2014", "4c2b1a", "5e3822")))
    c.box((-3, -2, -8), (6, 6, 2), GOLD, all=all_of(GOLD))
    for i, (x, z) in enumerate(((-8, -7), (7, -7), (-10, 1), (10, 1))):
        c.part(f"corn_{i}", (x, 2, z), "belt", rot(-6 if z < 0 else 0, 0, 5 if x > 0 else -5))
        col = (GOLD, ("5a1a2a", "8a2c34", "d2a03a", "7a2440"))[i % 2]
        c.box((-2, 3, -2), (4, 11, 4), col, all=all_of(col))
        c.box((-2.5, -1, -2.5), (5, 6, 5), husk, all=both(strands(husk), ragged(3)), down=nothing)
    c.part("cloak", (0, -9, 8), "body", rot(8))
    c.box((-15, 0, 0), (30, 54, 0), cloth, all=hem(9))
    for side, s in SIDES:
        c.part(side + "_skirt", (6 * s, 17, 0), "body", rot(0, 0, -6 * s))
        c.box((-6, 0, -7), (12, 19, 14), husk, all=both(strands(husk, "4a5220"), ragged(7)), down=nothing, up=nothing)
        c.part(side + "_leg", (6 * s, 17, 0), "body")
        c.box((-3.5, 0, -3.5), (7, 15, 7), STRAW, all=straw)
        c.part(side + "_leg_low", (0, 14, 0), side + "_leg")
        c.box((-3, 0, -3), (6, 14, 6), WICKER, all=wick)
        c.part(side + "_leg_foot", (0, 14, 0), side + "_leg_low")
        c.box((-4, -2, -8), (8, 5, 12), COPPER, all=all_of(("2c1a12", "3c2418", "4e3020")))
        # Half a pumpkin lies on each shoulder.
        c.part(side + "_arm", (13 * s, -7, 0), "body", rot(-10, 0, -10 * s))
        c.box((-3, 0, -3), (6, 18, 6), STRAW, all=straw)
        c.box((-6, -6, -7), (13, 9, 14), PUMPKIN, all=ribs(PUMPKIN))
        c.box((-5, 3, -5), (11, 5, 10), husk, all=both(strands(husk), ragged(4)), up=nothing, down=nothing)
        c.part(side + "_hand", (0, 17, 0), side + "_arm", rot(-38))
        c.box((-2.5, 0, -2.5), (5, 14, 5), WICKER, all=wick)
        c.box((-4, 1, -4), (8, 9, 8), cloth, all=both(robe, ragged(4)), down=nothing)
        for i in range(4):
            c.box((-3 + i * 1.6, 13, -2 + (i % 2)), (1, 7, 2), WICKER)
    c.part("neck", (0, -10, -1), "body")
    c.box((-3, -5, -3), (6, 7, 6), VINE, all=strands(VINE))
    c.part("ruff", (0, -9, 0), "body")
    for i in range(8):
        c.part(f"ruff_{i}", (0, 0, 0), "ruff", rot(-66, 45 * i, 0))
        c.box((-5, -17, 0), (10, 17, 0), LEAF, all=both(all_of(LEAF), lambda p, g, m, a, r: [a.__setitem__((y, x), 0) for y in range(m.shape[0]) for x in range(m.shape[1]) if abs(x - 4.5) > 1 + y * .62 or y > 13 and abs(x - 4.5) > 2]))
    c.part("head", (0, -4, 0), "neck")
    c.box((-9, -16, -8), (18, 16, 16), PUMPKIN, all=ribs(PUMPKIN, 5), north=pixels(FACE, dict(o="d8560c", f="ff9c22", w="ffe9a0"), (0, 1), "ofw"), up=ribs(PUMPKIN, 5))
    c.box((-7, -17, -6), (14, 18, 12), PUMPKIN, all=ribs(PUMPKIN[:4] + PUMPKIN[3:4], 5))
    c.box((-10, -13, -6), (20, 10, 12), PUMPKIN, all=ribs(PUMPKIN, 5))
    c.part("crown", (0, -16, 0), "head")
    c.box((-10, -2, -9), (20, 3, 18), GOLD, all=strands(GOLD, "8a5a14"))
    c.box((-1.5, -8, -1.5), (3, 8, 3), VINE)
    for i in range(10):
        an = 36 * i
        c.part(f"ear_{i}", (float(np.sin(np.radians(an)) * 9), -1, float(-np.cos(np.radians(an)) * 8)), "crown", rot(14, -an, 0))
        n = 14 if i % 5 == 0 else 11 if i % 2 else 9
        c.box((-.5, -5, -.5), (1, 5, 1), GOLD)
        c.box((-1.5, -n, -1.5), (3, n - 4, 3), GOLD, all=strands(GOLD, "8a5a14"))
        c.box((-.5, -n - 3, -.5), (1, 3, 1), GOLD)
    # The great fork, as long as the king is tall.
    steel = ("8a6a2a", "b58c3a", "e0bb5c", "ffe9a8")
    c.part("fork", (0, 15, 0), "right_hand", rot(52, 0, 6))
    c.box((-1.5, -34, -1.5), (3, 72, 3), WICKER, all=wick)
    c.box((-2.5, -37, -2.5), (5, 6, 5), GOLD, all=all_of(GOLD))
    c.box((-9, -40, -1.5), (18, 4, 3), steel, all=all_of(steel))
    for x in (-9, -1.5, 6):
        n = 23 if x == -1.5 else 19
        c.box((x, -40 - n, -1), (3, n, 2), steel, all=all_of(steel))
        c.box((x + 1, -44 - n, -.5), (1, 4, 1), ("ffe9a8", "fff6d8"), all=shining)
    # The horn of plenty in its left arm.
    c.part("horn", (0, 12, -2), "left_hand", rot(36, 24, 0))
    for i, (w, z, y) in enumerate(((13, -10, 0), (11, -5, 0), (9, 0, -1), (7, 4, -2), (5, 8, -4), (3, 11, -7))):
        c.box((-w / 2, y - w / 2, z), (w, w, 6), WICKER, all=strands(WICKER, "33200c"), north=all_of(("1c1008", "2a180c")) if not i else strands(WICKER))
    for x, y, z, w, col in ((-5, -2, -13, 6, PUMPKIN), (1, -4, -12, 5, ("7a1420", "a31f2c", "cf3a3c")), (0, 1, -13, 5, GOLD), (-4, -6, -12, 4, ("4a2a5c", "6a3f80", "8f5ca6")), (3, 2, -12, 3, LEAF)):
        c.box((x, y, z), (w, w, w), col, all=all_of(col))


def horn(c):
    """A horn of plenty that woke up hungry: a woven beast with corn for teeth, on legs of vines."""
    weave = hexes(*WICKER)

    def wicker(piece, g, m, a, r):
        h, w = m.shape
        if not h or not w:
            return
        for y in range(h):
            for x in range(w):
                over = (x // 3 + y // 3) % 2
                k = 3.2 - 1.6 * abs((y if over else x) % 3 - 1) - (0 if over else .9)
                piece[y, x] = weave[int(np.clip(k + r.random() * 1.3, 0, 4))]
        piece[::12] = piece[::12] * .55
    fire = lambda p, g, m, a, r: (p.__setitem__(slice(None), hexes("7a1c08", "c9460c", "ff8a1e", "ffc04a")[r.integers(0, 4, m.shape)]), g.__setitem__(slice(None), p), m.__setitem__(slice(None), 1))
    c.part("body", (0, -16, -8))

    def ring(w, z, n):
        q = w * 7 // 10
        c.box((-w / 2, -q / 2, z), (w, q, n), WICKER, all=wicker)
        c.box((-q / 2, -w / 2, z), (q, w, n), WICKER, all=wicker)
        k = w * 6 // 7
        c.box((-k / 2, -k / 2, z + .2), (k, k, n), WICKER, all=wicker)
    # The mouth: a hollow ring with fire deep inside.
    for i in range(12):
        an = 30 * i
        c.part(f"lip_{i}", (0, 0, 0), "body", rot(0, 0, an))
        c.box((-7, -26, -14), (14, 6, 16), WICKER, all=wicker)
        c.box((-7.5, -28, -17), (15, 7, 5), STRAW, all=strands(STRAW, "7a5a1c"))
        n = 9 if i % 2 else 12
        c.part(f"tooth_{i}", (0, -23, -16), f"lip_{i}", rot(24))
        c.box((-2, 0, -2), (4, n, 4), GOLD, all=all_of(GOLD))
        c.box((-1, n, -1), (2, 3, 2), GOLD[2:], all=all_of(GOLD[2:]))
    c.box((0, 0, 0), (1, 1, 1), WICKER)
    c.part("throat", (0, 0, 0), "body")
    c.box((-20, -20, -1), (40, 40, 2), FIRE, all=fire)
    c.part("shell_0", (0, 0, 1), "body", rot(3))
    ring(46, 0, 12)
    parent = "shell_0"
    for i, (w, n, d) in enumerate(((39, 11, 11), (32, 11, 10), (25, 10, 10), (18, 10, 9), (12, 10, 9), (7, 11, 9)), 1):
        c.part(f"shell_{i}", (0, 0, d), parent, rot((9, 14, 18, 24, 30, 34)[i - 1]))
        ring(w, 0, n)
        parent = f"shell_{i}"
    # What it has eaten hangs over the lip and grows on its back.
    for i, (x, y, z, w, col) in enumerate(((-12, -34, -10, 14, PUMPKIN), (3, -33, -6, 11, PUMPKIN), (-19, -27, -4, 9, ("7a1420", "a31f2c", "cf3a3c")), (12, -28, 0, 9, STRAW), (-6, -31, 4, 8, LEAF), (2, -36, -12, 6, ("4a2a5c", "6a3f80", "8f5ca6")))):
        c.part(f"load_{i}", (x + w / 2, y + w, z + w / 2), "body", rot(4 * (i % 3), 20 * i, 5 * (i % 2)))
        c.box((-w / 2, -w, -w / 2), (w, w - 2, w), col, all=ribs(PUMPKIN) if col is PUMPKIN else all_of(col))
        c.box((-1, -w - 3, -1), (2, 4, 2), VINE)
    for side, s in SIDES:
        # Two lantern pumpkins on stalks look for you.
        c.part(side + "_stalk", (15 * s, -22, -10), "body", rot(12, 0, 24 * s))
        c.box((-1.5, -16, -1.5), (3, 18, 3), VINE, all=strands(VINE))
        c.part(side + "_stalk_top", (0, -15, 0), side + "_stalk", rot(20, 0, -20 * s))
        c.box((-1.5, -10, -1.5), (3, 11, 3), VINE, all=strands(VINE))
        c.part(side + "_eye", (0, -10, 0), side + "_stalk_top", rot(-26, 0, 0))
        c.box((-5, -9, -5), (10, 9, 10), PUMPKIN, all=ribs(PUMPKIN), north=pixels(["oo......oo", "offo..offo", "offwoowffo", ".offffffo.", "...offo..."], dict(o="ff9a1e", f="ffcf52", w="fffbe0"), (0, 2), "ofw"))
        c.box((-1, -12, -1), (2, 3, 2), VINE)
        for k, (z, y0) in enumerate(((-4, -40), (12, 0), (26, 38))):
            n = f"{side}_{('front', 'mid', 'back')[k]}"
            c.part(n, (19 * s if k < 2 else 13 * s, 8, z), "body", rot(0, y0 * s, -58 * s))
            c.box((-3.5, 0, -3.5), (7, 25, 7), VINE, all=strands(VINE, "182c14"))
            c.part(n + "_low", (0, 24, 0), n, rot(0, 0, 78 * s))
            c.box((-2.5, 0, -2.5), (5, 32, 5), VINE, all=strands(VINE, "182c14"))
            c.box((-4, 28, -4), (8, 5, 8), VINE, all=both(all_of(VINE), ragged(2)))
            c.box((-6, 4, 0), (12, 9, 0), LEAF, all=all_of(LEAF, .3))
    c.part("tongue", (0, 14, -8), "body", rot(-70))
    c.box((-2.5, 0, -2.5), (5, 16, 5), VINE, all=strands(VINE))
    c.part("tongue_mid", (0, 15, 0), "tongue", rot(-20))
    c.box((-2, 0, -2), (4, 15, 4), VINE, all=strands(VINE))
    c.part("tongue_tip", (0, 14, 0), "tongue_mid", rot(-34))
    c.box((-1, 0, -1), (2, 13, 2), VINE, all=strands(VINE))
    c.box((-4, 9, 0), (8, 8, 0), LEAF, all=all_of(LEAF, .25))


def player(c):
    """Somebody to show how big it is."""
    steel, skin = ("5f7fa8", "7598bf", "8fb2d4", "b4d0e6"), ("b07a5a", "c08a68", "cc9a78")
    c.part("body", (0, 0, 0))
    c.box((-4, 0, -2), (8, 12, 4), steel)
    c.part("head", (0, 0, 0), "body")
    c.box((-4, -8, -4), (8, 8, 8), skin, north=pixels(["........", "........", "wb....bw"], dict(w="ffffff", b="3a4a8a"), (0, 2)))
    c.box((-4.5, -8.5, -4), (9, 5, 9), steel)
    for side, s in SIDES:
        c.part(side + "_arm", (6 * s, 2, 0), "body")
        c.box((-2, -2, -2), (4, 12, 4), steel, down=all_of(skin))
        c.part(side + "_leg", (2 * s, 12, 0), "body")
        c.box((-2, 0, -2), (4, 12, 4), ("3c4c6a", "4a5d80", "5a7096"))
    c.part("sword", (0, 9, 0), "right_arm", rot(80))
    c.box((-.5, -22, -1.5), (1, 20, 3), ("9fe8e0", "c8f6f0", "ffffff"))
    c.box((-1, -2, -3), (2, 2, 6), COPPER)
    c.box((-.5, 0, -.5), (1, 5, 1), COPPER)


if __name__ == "__main__":
    build_creatures.ASSETS = build_end.ASSETS = Path(sys.argv[1])
    for name, width, make in (("turkey", 512, turkey), ("young", 512, lambda c: turkey(c, False)), ("king", 256, king), ("horn", 512, horn), ("player", 64, player)):
        c = Creature(name, width, "entity/harvest")
        make(c)
        c.write()
        c.paint()
