#!/usr/bin/env python3
"""Shapes and paints the four season bosses. All of it is our own. Works like tools/end/build_creatures.py."""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "end"))
from build_creatures import Creature, both, pixels, ragged, shining, spots, trim  # noqa: E402
from build_end import hexes  # noqa: E402

FOLDER = "entity/boss"


# ---------------------------------------------------------------- paint

def strands(colors, dark=None):
    """Long lines from top to bottom, for bark and fur."""
    c = hexes(*colors)

    def draw(piece, g, m, a, r):
        h, w = m.shape
        for x in range(w):
            y, k = 0, int(r.integers(0, len(c)))
            while y < h:
                n = int(r.integers(3, 9))
                piece[y:y + n, x] = c[k] + (np.linspace(6, -10, min(n, h - y))[:, None])
                k = int(np.clip(k + r.integers(-1, 2), 0, len(c) - 1))
                y += n
        if dark is not None:
            for _ in range(w * h // 40):
                y, x, n = r.integers(0, h), r.integers(0, w), r.integers(2, 6)
                piece[y:y + n, x] = hexes(dark)[0]
    return draw


def cracks(colors, count, halo=None):
    """Glowing cracks that wander over a face, hot in the middle."""
    c = hexes(*colors)

    def draw(piece, g, m, a, r):
        h, w = m.shape
        if h < 3 or w < 3:
            return
        seen = np.zeros((h, w), bool)
        for _ in range(max(1, round(count * h * w / 300))):
            y, x = float(r.integers(0, h)), float(r.integers(0, w))
            turn = r.random() * 6.28
            for i in range(int(r.integers(6, 6 + max(h, w)))):
                py, px = int(y), int(x)
                if not (0 <= py < h and 0 <= px < w):
                    break
                col = c[min(len(c) - 1, int(r.random() ** 1.6 * len(c)))]
                piece[py, px] = g[py, px] = col
                m[py, px], seen[py, px] = 1, True
                turn += r.normal() * 0.55
                y, x = y + np.sin(turn), x + np.cos(turn)
        if halo:
            near = np.zeros_like(seen)
            near[1:] |= seen[:-1]
            near[:-1] |= seen[1:]
            near[:, 1:] |= seen[:, :-1]
            near[:, :-1] |= seen[:, 1:]
            near &= ~seen
            piece[near] = piece[near] * 0.45 + hexes(halo)[0] * 0.55
    return draw


def cover(colors, depth, wild=3):
    """Something that lies on top and hangs over the edge: moss, snow, ash."""
    c = hexes(*colors)

    def draw(piece, g, m, a, r):
        h, w = m.shape
        n = depth
        for x in range(w):
            n = int(np.clip(n + r.integers(-1, 2), max(1, depth - wild), depth + wild))
            for y in range(min(n, h)):
                piece[y, x] = c[int(r.integers(0, len(c)))] * (1.05 - 0.25 * y / max(1, n))
    return draw


def all_of(colors, holes=0.0, glow=0.0):
    c = hexes(*colors)

    def draw(piece, g, m, a, r):
        piece[:] = c[r.integers(0, len(c), m.shape)]
        if holes:
            a[r.random(m.shape) < holes] = 0
        if glow:
            g[:] = piece * glow
            m[:] = a > 0
    return draw


def ice(piece, g, m, a, r):
    """Clear ice: bright edges and slanting glints, with a cold light inside."""
    h, w = m.shape
    y, x = np.mgrid[0:h, 0:w]
    band = ((x + y + int(r.integers(0, 9))) % 9) < 2
    piece[band] = piece[band] * 0.6 + np.array([215, 242, 255]) * 0.4
    piece[:, 0] = piece[:, 0] * 0.4 + np.array([225, 245, 255]) * 0.6
    g[:] = piece * 0.2
    m[:] = 1


def nothing(piece, g, m, a, r):
    a[:] = 0


def rot(x=0.0, y=0.0, z=0.0):
    return (x, y, z)


SIDES = (("left", 1), ("right", -1))


# ---------------------------------------------------------------- spring

def thorn_stag():
    c = Creature("thorn_stag", 256, FOLDER)
    bark = ("2c2016", "3b2b1d", "4a3725", "5b452f", "6d5439")
    grain = strands(bark, "1c130c")
    moss = ("2f5a24", "3f7430", "54903c", "6cab4a", "8cc75c")
    leaf = ("3c7a2e", "549a3b", "74b84c", "9bd267")
    bloom = ("f7a8cb", "fbc4dc", "ffe0ec", "f48ab8", "ffffff")
    sap = ("6de04a", "b6ff6a", "eaffb0")
    veins = cracks(sap, 1.3, "2f6a24")
    mossy = {"all": grain, "up": all_of(moss), "sides": both(cover(moss, 4), veins)}

    c.part("body", (0, -7, 0))
    c.box((-9, -11, -15), (18, 20, 17), bark, all=grain, up=all_of(moss), sides=both(cover(moss, 5), veins))
    c.box((-7.5, -9, 2), (15, 16, 9), bark, **mossy)
    c.box((-8.5, -10, 10), (17, 18, 13), bark, **mossy)
    # A heart of light behind the ribs.
    c.box((-5, -4, -16), (10, 11, 1), sap, all=shining)
    for x in (-6, -2.5, 1, 4.5):
        c.box((x, -7, -17), (2, 15, 2), bark, all=grain)
    c.box((-7, -7, -17), (14, 2, 2), bark, all=grain)
    # Vines and leaves under the belly.
    for i, (z, h) in enumerate(((-11, 9), (-4, 12), (4, 10), (13, 8))):
        c.part(f"vine_{i}", (0, 7, z), "body")
        c.box((-8, 0, 0), (16, h, 0), leaf, all=both(all_of(leaf, 0.42), ragged(6)))
    # What grows on its back.
    for i, (x, z, h, tx, tz) in enumerate(((-6, -10, 14, -18, -30), (6, -8, 15, -14, 32), (-5, 3, 10, 14, -34), (5, 5, 11, 18, 30), (0, -4, 9, 10, 4), (-6, 15, 10, 34, -24), (6, 17, 9, 38, 22))):
        c.part(f"thorn_{i}", (x, -10, z), "body", rot(tx, 0, tz))
        c.box((-1.5, -h * 0.55, -1.5), (3, int(h * 0.6), 3), bark, all=grain)
        c.box((-0.5, -h, -0.5), (1, int(h * 0.5), 1), ("8c7350", "b59a6c", "d8c190"))
    for i, (x, z) in enumerate(((-4, -12), (3, -1), (-2, 11), (5, 13), (-7, 3))):
        c.part(f"bush_{i}", (x, -11, z), "body", rot(0, 35 * i, 0))
        c.box((-4, -4, -4), (8, 5, 8), leaf, all=both(all_of(leaf, 0.28), spots(bloom, 5)))

    c.part("neck", (0, -6, -12), "body", rot(38))
    c.box((-5.5, -20, -5), (11, 22, 11), bark, all=grain, sides=veins)
    c.part("mane", (0, 0, 0), "neck")
    c.box((-7, -18, -7), (14, 22, 15), leaf, all=both(all_of(moss + leaf, 0.35), ragged(7)), down=nothing, up=nothing)
    c.part("head", (0, -18, 0), "neck", rot(-38))
    c.box((-5, -10, -8), (10, 11, 12), bark, all=grain, up=all_of(moss),
          west=both(cover(moss, 2), pixels(["ggg.", "gwwg", ".ggg"], dict(g="7cf04a", w="f4ffd0"), (6, 2), "gw")),
          east=both(cover(moss, 2), pixels([".ggg", "gwwg", "ggg."], dict(g="7cf04a", w="f4ffd0"), (2, 2), "gw")),
          north=both(grain, cover(moss, 2), pixels(["gg......gg", "wg......gw"], dict(g="7cf04a", w="f4ffd0"), (0, 3), "gw")))
    c.box((-3.5, -6, -18), (7, 6, 10), bark, all=grain, north=pixels(["dd...dd", "dd...dd"], dict(d="120c07"), (0, 1)))
    c.box((-5, -11, -9), (10, 3, 3), bark, all=grain)
    c.part("jaw", (0, 0, -6), "head", rot(10))
    c.box((-3, 0, -10), (6, 3, 11), bark, all=grain)
    c.box((-2.5, 3, -8), (5, 9, 0), leaf, all=both(all_of(moss, 0.35), ragged(5)))
    for side, s in SIDES:
        c.part(side + "_ear", (5 * s, -8, 1), "head", rot(0, 0, 25 * s))
        c.box((0 if s > 0 else -9, -2, -1), (9, 5, 1), leaf, s < 0, all=all_of(leaf))
        # Antlers: a beam that sweeps out and up, with tines and blossom.
        c.part(side + "_antler", (3.5 * s, -10, -1), "head", rot(-14, 0, 38 * s))
        c.box((-1.5, -15, -1.5), (3, 16, 3), bark, all=grain, sides=veins)
        c.part(side + "_antler_b", (0, -14, 0), side + "_antler", rot(-12, 0, -26 * s))
        c.box((-1.5, -16, -1.5), (3, 17, 3), bark, all=grain, sides=veins)
        c.part(side + "_antler_c", (0, -15, 0), side + "_antler_b", rot(16, 0, -24 * s))
        c.box((-1, -13, -1), (2, 14, 2), bark, all=grain)
        for i, (parent, y, n, tx, tz) in enumerate((("", -5, 12, 62, 10), ("", -11, 11, 20, 62), ("_b", -4, 13, 58, 20), ("_b", -9, 12, -48, 34), ("_b", -13, 11, 12, 58), ("_c", -5, 9, 44, -30), ("_c", -8, 8, -30, 42))):
            c.part(f"{side}_tine_{i}", (0, y, 0), side + "_antler" + parent, rot(tx, 0, tz * s))
            c.box((-1, -n, -1), (2, n, 2), bark, all=grain)
            c.box((-3, -n - 3, -3), (6, 5, 6), bloom, all=all_of(bloom if i % 3 else leaf + bloom[:2], 0.25, 0.25))
        c.part(side + "_crown", (0, -13, 0), side + "_antler_c")
        c.box((-4, -4, -4), (8, 6, 8), bloom, all=all_of(bloom, 0.25, 0.25))
        for i, (name, z, w) in enumerate((("front", -9, 7), ("back", 16, 8))):
            c.part(f"{side}_{name}", (6.5 * s, 2, z), "body")
            c.box((-w / 2, -5, -4), (w, 17, 9), bark, all=grain, sides=both(cover(moss, 3), veins))
            c.part(f"{side}_{name}_low", (0, 11, 0), f"{side}_{name}")
            c.box((-2, 0, -2), (4, 15, 4), bark, all=grain)
            c.box((-3, 9, -2.5), (6, 3, 5), leaf, all=all_of(leaf, 0.3))
            c.box((-3, 14, -4), (6, 4, 7), ("17100a", "221810", "2e2116"))
    c.part("tail", (0, -7, 22), "body", rot(32))
    c.box((-2, 0, 0), (4, 12, 2), leaf, all=all_of(leaf + bloom[:1], 0.2))
    c.write()
    c.paint()


# ---------------------------------------------------------------- summer

def cinder_giant():
    c = Creature("cinder_giant", 256, FOLDER)
    rock = ("17120f", "211a16", "2d2420", "3a2f29", "4a3c34")
    fire = ("ff5a12", "ff8a1e", "ffc23c", "fff0a0")
    veins, few = cracks(fire, 3.2, "8a2408"), cracks(fire, 1.6, "8a2408")
    ash = ("6b605a", "7d716a", "918580")
    lava = all_of(("ff6a14", "ff8a1e", "ffb02e", "ffe27a"), 0, 1.0)
    crust = {"all": few, "sides": veins, "up": both(all_of(ash + rock[2:]), few)}

    c.part("body", (0, -10, 0))
    # Hips, waist of fire, and a chest that is split open.
    c.box((-10, -4, -7), (20, 9, 14), rock, **crust)
    c.box((-7, -11, -5), (14, 8, 10), fire, all=lava)
    c.part("chest", (0, -10, 0), "body")
    c.box((-18, -23, -10), (15, 24, 20), rock, **crust)
    c.box((3, -23, -10), (15, 24, 20), rock, **crust)
    c.box((-3, -22, -8), (6, 23, 16), fire, all=lava)
    c.box((-19, -21, -13), (14, 11, 4), rock, **crust)
    c.box((5, -21, -13), (14, 11, 4), rock, **crust)
    c.box((-14, -8, -12), (10, 6, 3), rock, **crust)
    c.box((4, -8, -12), (10, 6, 3), rock, **crust)
    # The chimneys on its back smoke.
    for i, (x, y, z, w, h, tx, tz) in enumerate(((-9, -20, 6, 8, 19, -28, -14), (8, -20, 7, 9, 24, -24, 12), (0, -13, 9, 7, 15, -46, 0), (-14, -10, 8, 5, 11, -50, -26), (14, -9, 8, 5, 12, -52, 24))):
        c.part(f"chimney_{i}", (x, y, z), "chest", rot(tx, 0, tz))
        c.box((-w / 2, -h, -w / 2), (w, h, w), rock, sides=veins, up=lava)
        c.box((-w / 2 - 1, -h + 1, -w / 2 - 1), (w + 2, 3, w + 2), rock, sides=few, up=lava)
    c.part("head", (0, -21, -9), "chest")
    c.box((-6, -9, -8), (12, 11, 11), rock, all=few, north=pixels(["............", "............", "ff........ff", "wwff....ffww", ".wwf....fww.", "............", "............", "............", "...f.ff.f...", "..ffwffwff..", "..fffwwfff.."], dict(f="ff7a18", w="fff2b0"), (0, 0), "fw"))
    c.box((-7, -11, -10), (14, 5, 6), rock, **crust)
    c.part("jaw", (0, 1, -3), "head")
    c.box((-7, 0, -7), (14, 5, 9), rock, all=few, up=lava)
    for x in (-6, -3, 2, 5):
        c.box((x, -2, -7), (1, 2, 1), ("5a4a40", "7a675a"))
    for side, s in SIDES:
        c.part(side + "_horn", (6 * s, -8, -3), "head", rot(0, 0, 62 * s))
        c.box((-2, -9, -2), (4, 10, 4), rock, all=few)
        c.part(side + "_horn_tip", (0, -8, 0), side + "_horn", rot(-10, 0, -58 * s))
        c.box((-1.5, -11, -1.5), (3, 12, 3), ("ff5a12", "ff8a1e", "ffc23c"), all=shining)
        c.part(side + "_arm", (21 * s, -17, 0), "chest")
        c.box((-7, -8, -8), (14, 15, 16), rock, **crust)
        # Shoulders like small volcanoes.
        c.box((-5, -12, -5), (10, 5, 10), rock, sides=veins, up=lava)
        c.box((-4, 6, -4), (8, 12, 8), rock, all=veins)
        glass = ("0c0a0c", "1a151a", "2d2630", "4d4454")
        c.part(side + "_fist", (0, 17, 0), side + "_arm")
        c.box((-3, -1, -3), (6, 4, 6), fire, all=lava)
        c.box((-6.5, 2, -7), (13, 15, 14), rock, **crust)
        c.box((-7.5, 6, -8), (15, 4, 16), rock, all=few)
        for z in (-6, -2, 2):
            c.box((-5 if s > 0 else -6, 16, z), (11, 8, 3), rock, sides=few, down=lava)
        # Splinters of black glass stand out of its shoulders and arms.
        for i, (parent, x, y, z, w, h, tx, tz) in enumerate((("_arm", 6, -6, -4, 4, 13, 18, 48), ("_arm", 6, -4, 4, 4, 11, -26, 56), ("_arm", 6, 2, 0, 3, 9, 4, 84), ("_fist", 6, 6, -5, 4, 11, 12, 60), ("_fist", 6, 8, 5, 4, 10, -22, 66))):
            c.part(f"{side}_splinter_{i}", (x * s, y, z), side + parent, rot(tx, 0, tz * s))
            c.box((-w / 2, -h, -w / 2), (w, h, w), glass, all=few)
            c.box((-w / 2 + 1, -h - 3, -w / 2 + 1), (w - 2, 3, w - 2), fire[:3], all=shining)
        c.part(side + "_leg", (8 * s, 3, 0), "body")
        c.box((-6, -2, -6), (12, 15, 12), rock, **crust)
        c.part(side + "_leg_low", (0, 13, 0), side + "_leg")
        c.box((-4, -1, -4), (8, 4, 8), fire, all=lava)
        c.box((-6.5, 2, -8), (13, 16, 15), rock, **crust)
    c.write()
    c.paint()


# ---------------------------------------------------------------- fall

COPPER = ("2a1610", "3d2014", "56301a", "74431f", "955c28")
GOLD = ("8a5a14", "b57d1e", "dba432", "f3cb5c", "ffeaa0")
STRAW = ("9a7226", "b98d35", "d3a94a", "e6c46a", "f2da90")
WICKER = ("5a3816", "76501f", "93682c", "ae8140", "c79a55")
VINE = ("23401c", "335a26", "467833", "5f9641")
PUMPKIN = ("a8430c", "c9570f", "e26f16", "f28a28", "f9a544")
LEAF = ("8a2412", "b03d14", "cf5f1a", "e28a26", "efb23e")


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
                g[y, x], m[y, x] = p, .6 * (1 - .6 * v) * (a[y, x] > 0)  # embers in the whole leaf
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


def turkey(name, king=True):
    """King: the Harvestwing. Otherwise one of its flock, with a small tail and no crown."""
    c = Creature(name, 512, FOLDER)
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
        c.write()
        c.paint()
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
    c.write()
    c.paint()


# ---------------------------------------------------------------- winter

def frost_matriarch():
    c = Creature("frost_matriarch", 512, FOLDER)
    fur = ("4a5f7c", "5d7593", "738cab", "8ea6c2", "aec3d9")
    coat = strands(fur, "374a64")
    hide = ("3a4a63", "46597a", "566b8c", "687fa0")
    snow = ("dcecf7", "eaf5fc", "ffffff", "cfe2f0")
    frost = ("2f7fc0", "4a9fd8", "6fbde8", "98d6f4")
    glow = ("6fe0ff", "b6f4ff", "ffffff")

    def fringe(depth):
        return both(coat, ragged(depth))

    c.part("body", (0, -14, 0))
    c.box((-16, -21, -22), (32, 34, 24), fur, all=coat, up=all_of(snow), sides=both(coat, cover(snow, 7)))
    c.box((-15, -16, 1), (30, 29, 23), fur, all=coat, up=all_of(snow), sides=both(coat, cover(snow, 6)))
    c.box((-12, -26, -18), (24, 7, 17), fur, all=coat, up=all_of(snow), sides=both(coat, cover(snow, 4)))
    # The coat hangs far down.
    for side, s in SIDES:
        c.part(side + "_coat", (16 * s, 6, 0), "body", rot(0, 0, -5 * s))
        c.box((0.5 * s, 0, -22), (0, 21, 46), fur, all=fringe(12))
        c.part(side + "_coat_top", (16 * s, -8, 0), "body", rot(0, 0, -8 * s))
        c.box((1 * s, 0, -20), (0, 20, 40), fur, all=fringe(11))
    c.part("coat_front", (0, 8, -22), "body")
    c.box((-15, 0, -0.5), (30, 17, 0), fur, all=fringe(10))
    c.part("coat_back", (0, 6, 24), "body")
    c.box((-14, 0, 0.5), (28, 18, 0), fur, all=fringe(10))
    # A ridge of ice over the back.
    for i, (x, y, z, w, h, tx, tz) in enumerate(((0, -25, -14, 7, 24, -14, 0), (-8, -24, -9, 6, 17, -18, -24), (8, -24, -10, 6, 19, -16, 22), (0, -24, -3, 6, 19, -30, 4), (-9, -15, 5, 6, 15, -34, -24), (8, -15, 7, 6, 16, -36, 22), (0, -15, 12, 6, 15, -46, -3), (-13, -18, -15, 5, 13, -6, -46), (13, -18, -16, 5, 14, -6, 46))):
        c.part(f"crystal_{i}", (x, y, z), "body", rot(tx, 0, tz))
        c.box((-w / 2, -h * 0.65, -w / 2), (w, int(h * 0.7), w), frost, all=ice)
        c.box((-w / 2 + 1, -h, -w / 2 + 1), (w - 2, int(h * 0.4), w - 2), frost, all=ice)
    c.part("head", (0, -14, -22), "body")
    c.box((-11, -16, -16), (22, 24, 18), fur, all=coat, up=all_of(snow), sides=both(coat, cover(snow, 5)),
          west=both(coat, cover(snow, 5), pixels(["ddddd", "dgwgd", ".dgd."], dict(d="1b2638", g="6fe0ff", w="ffffff"), (12, 10), "gw")),
          east=both(coat, cover(snow, 5), pixels(["ddddd", "dgwgd", ".dgd."], dict(d="1b2638", g="6fe0ff", w="ffffff"), (1, 10), "gw")),
          north=both(coat, cover(snow, 6), pixels(["gg..................gg", "gwg................gwg", ".gg................gg."], dict(g="6fe0ff", w="ffffff"), (0, 10), "gw")))
    c.box((-9, -21, -13), (18, 6, 14), fur, all=coat, up=all_of(snow), sides=both(coat, cover(snow, 3)))
    # A crown: she is the oldest of her herd.
    for i, (x, h, tz) in enumerate(((0, 15, 0), (-5, 11, -14), (5, 11, 14), (-9, 8, -28), (9, 8, 28))):
        c.part(f"crown_{i}", (x, -20, -11), "head", rot(8, 0, tz))
        c.box((-1.5, -h, -1.5), (3, h, 3), glow, all=shining)
    parent, first = "head", True
    for i, (w, n, tx) in enumerate(((10, 11, -12), (9, 10, 4), (8, 10, 6), (7, 9, 10), (6, 8, 16), (5, 7, 22))):
        c.part(f"trunk_{i}", (0, 0 if i == 0 else [11, 10, 10, 9, 8][i - 1] - 1, -15 if i == 0 else 0), parent, rot(tx))
        c.box((-w / 2, 0, -w / 2), (w, n, w), hide, all=strands(hide, "2c3a50"), north=both(strands(hide, "2c3a50"), cover(snow, 1)) if i else coat)
        parent = f"trunk_{i}"
    c.part("jaw", (0, 7, -12), "head", rot(12))
    c.box((-5, 0, -4), (10, 5, 12), hide, all=strands(hide))
    for side, s in SIDES:
        c.part(side + "_ear", (11 * s, -10, -3), "head", rot(0, -28 * s, -8 * s))
        c.box((0 if s > 0 else -12, -4, 0), (12, 18, 2), hide, s < 0, all=both(coat, ragged(3)))
        parent = "head"
        for i, (w, n, at, turn) in enumerate(((7, 14, (8 * s, 4, -15), (-30, 0, -24 * s)), (6, 15, (0, 13, 0), (-28, 0, 4 * s)), (5, 15, (0, 14, 0), (-34, 0, 8 * s)), (4, 13, (0, 14, 0), (-34, 0, 9 * s)), (3, 10, (0, 12, 0), (-26, 0, 8 * s)))):
            name = f"{side}_tusk_{i}"
            c.part(name, at, parent, turn)
            c.box((-w / 2, 0, -w / 2), (w, n, w), frost, all=ice)
            parent = name
        for name, z in (("front", -14), ("back", 15)):
            c.part(f"{side}_{name}", (10 * s, 10, z), "body")
            c.box((-6, -2, -6), (12, 18, 12), fur, all=coat)
            c.part(f"{side}_{name}_low", (0, 15, 0), f"{side}_{name}")
            c.box((-6.5, 0, -6.5), (13, 13, 13), fur, all=both(coat, cover(fur[2:], 4)))
            for x in (-5, -1, 3):
                c.box((x, 9, -8), (3, 4, 2), frost, all=ice)
    c.part("tail", (0, -10, 24), "body", rot(14))
    c.box((-2, 0, 0), (4, 20, 3), fur, all=fringe(6))
    c.write()
    c.paint()


# ---------------------------------------------------------------- what they throw

def props():
    bark = ("3b2b1d", "4a3725", "5b452f", "6d5439")
    c = Creature("boss_thorn", 64, FOLDER)
    for i, (x, z, h, w, tx, tz) in enumerate(((0, 0, 38, 7, 0, 0), (-5, 2, 26, 5, 6, -20), (5, -1, 28, 5, -5, 19), (1, 6, 22, 5, -20, 4), (-1, -6, 24, 5, 20, -4))):
        c.part(f"t{i}", (x, 26, z), None, rot(tx, 40 * i, tz))
        c.box((-w / 2, -h * 0.5, -w / 2), (w, int(h * 0.5), w), bark, all=strands(bark, "1c130c"), sides=cracks(("6de04a", "b6ff6a"), 1.2))
        c.box((-w / 2 + 1, -h * 0.8, -w / 2 + 1), (w - 2, int(h * 0.35), w - 2), bark, all=strands(bark))
        c.box((-0.5, -h, -0.5), (1, int(h * 0.3), 1), ("b59a6c", "d8c190", "f0e2bc"))
    c.write()
    c.paint()

    frost = ("2f7fc0", "4a9fd8", "6fbde8", "98d6f4")
    for name, flip in (("boss_ice_spike", 1), ("boss_icicle", -1)):
        c = Creature(name, 64, FOLDER)
        for i, (x, z, h, w, tx, tz) in enumerate(((0, 0, 38, 8, 0, 0), (-5, 1, 25, 6, 5, -16), (5, 1, 28, 6, 4, 15), (0, 5, 22, 5, -16, 2), (1, -5, 20, 5, 17, 3))):
            c.part(f"t{i}", (x, 26 if flip > 0 else -14, z), None, rot(tx * flip, 30 * i, tz * flip))
            for a, b, k in ((0, 0.45, 0), (0.45, 0.78, 1.5), (0.78, 1, 2.5)):
                ww = max(1, int(w - 2 * k))
                y0, n = int(h * a), int(h * (b - a)) + 1
                c.box((-ww / 2, -y0 - n if flip > 0 else y0, -ww / 2), (ww, n, ww), frost, all=ice)
        c.write()
        c.paint()

    rock, fire = ("17120f", "211a16", "2d2420", "3a2f29"), ("ff5a12", "ff8a1e", "ffc23c", "fff0a0")
    c = Creature("boss_ember_rock", 128, FOLDER)
    c.part("rock", (0, 10, 0), None, rot(20, 30, 12))
    for start, size in (((-9, -9, -9), (18, 18, 18)), ((-11, -6, -6), (22, 12, 12)), ((-6, -11, -6), (12, 22, 12)), ((-6, -6, -11), (12, 12, 22))):
        c.box(start, size, rock, all=cracks(fire, 4, "8a2408"))
    c.write()
    c.paint()

    # A feather out of the tail of the Harvestwing, its tip ahead.
    c = Creature("boss_quill", 32, FOLDER)
    c.part("quill", (0, 16, 0), None, rot(90))
    for turn in (0, 90):
        c.part(f"vane_{turn}", (0, 0, 0), "quill", rot(0, turn, 0))
        c.box((-4, -13, 0), (8, 26, 0), COPPER, all=plume())
    c.write()
    c.paint()

    bloom, green = ("f7a8cb", "fbc4dc", "ffe0ec", "f48ab8"), ("2f5a24", "3f7430", "54903c", "6cab4a")
    c = Creature("boss_flower", 64, FOLDER)
    c.part("stem", (0, 24, 0))
    c.box((-1, -18, -1), (2, 18, 2), green)
    for i in range(4):
        c.part(f"leaf_{i}", (0, 0, 0), "stem", rot(-32, 90 * i + 45, 0))
        c.box((-2.5, -10, 0), (5, 10, 0), green, all=all_of(green, 0.12))
    c.part("head", (0, -18, 0), "stem", rot(14))
    c.box((-3, -4, -3), (6, 4, 6), ("ffd84a", "ffe98a", "fff6c8"), all=shining)
    for i in range(6):
        c.part(f"petal_{i}", (0, -1, 0), "head", rot(-52 if i % 2 else -68, 60 * i, 0))
        c.box((-3, -11, 0), (6, 11, 1), bloom, all=all_of(bloom, 0, 0.35))
    c.write()
    c.paint()


if __name__ == "__main__":
    props()
    thorn_stag()
    cinder_giant()
    turkey("harvestwing")
    turkey("boss_turkey", False)
    frost_matriarch()
