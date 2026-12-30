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

def hollow_reaper():
    c = Creature("hollow_reaper", 256, FOLDER)
    wood = ("241a1c", "33262a", "443338", "574348", "6d565a")
    grain = strands(wood, "150e10")
    cloth = ("2a1420", "3a1b2b", "4d2435", "63303f", "7a3d46")
    fall = ("8a2f12", "b04a16", "cf6c1c", "e2912a", "f0b545")
    soul = ("9a4dff", "c78bff", "f0dcff")
    rag = strands(cloth, "190b14")
    leaves = all_of(fall, 0.38)

    def hem(depth):
        def draw(piece, g, m, a, r):
            h, w = m.shape
            for x in range(w):
                for y in range(h):
                    if r.random() < (y / h) ** 2.2 * 0.75:
                        piece[y, x] = hexes(*fall)[int(r.integers(0, 5))]
        return both(rag, draw, ragged(depth))

    c.part("body", (0, -20, 0))
    # A cage of ribs with a purple light in it.
    c.box((-2, 0, 1), (4, 22, 4), wood, all=grain)
    c.box((-3, 4, -3), (6, 8, 5), soul, all=shining)
    for i in range(5):
        w = 16 - i * 2
        c.box((-w / 2, 1 + i * 4, -5), (w, 2, 1), wood, all=grain)
        c.box((-w / 2, 1 + i * 4, -4), (1, 2, 8), wood, all=grain)
        c.box((w / 2 - 1, 1 + i * 4, -4), (1, 2, 8), wood, all=grain)
    c.box((-11, -3, -4), (22, 5, 9), wood, all=grain)
    # The cloak hangs from the shoulders in pieces.
    c.part("mantle", (0, -4, 0), "body")
    c.box((-13, 0, -6), (26, 9, 13), cloth, all=both(rag, ragged(5)), up=all_of(fall + cloth[:2]), down=nothing)
    c.box((-15, -2, -7), (30, 5, 15), fall, all=leaves)
    c.part("cloak", (0, -2, 5), "body", rot(6))
    c.box((-13, 0, 0), (26, 50, 0), cloth, all=hem(14))
    c.part("cloak_mid", (0, 0, 2), "cloak", rot(5))
    c.box((-10, 0, 0), (20, 56, 0), cloth, all=hem(16))
    for side, s in SIDES:
        c.part(side + "_cloak", (11 * s, 0, 0), "body", rot(0, 0, -7 * s))
        c.box((0, 0, -6), (0, 44, 12), cloth, all=hem(14))
        c.part(side + "_front", (8 * s, 1, -5), "body", rot(-4, 0, -3 * s))
        c.box((-4, 0, 0), (8, 40, 0), cloth, all=hem(14))
    # Roots where its legs should be.
    for i, (x, z, n, tx, tz) in enumerate(((0, 0, 24, 8, 0), (-4, -1, 20, 4, 12), (4, 0, 21, 6, -12), (-2, 2, 17, 26, 8), (3, 3, 18, 28, -9))):
        c.part(f"root_{i}", (x, 20, z), "body", rot(tx, 0, tz))
        c.box((-1.5, 0, -1.5), (3, n // 2 + 1, 3), wood, all=grain)
        c.part(f"root_{i}_low", (0, n // 2, 0), f"root_{i}", rot(14, 0, 0))
        c.box((-1, 0, -1), (2, n // 2 + 2, 2), wood, all=grain)
    c.part("neck", (0, -3, 0), "body", rot(24))
    c.box((-2, -8, -2), (4, 9, 4), wood, all=grain)
    c.part("head", (0, -7, 0), "neck", rot(-24))
    # A long mask of dead wood under a hood.
    c.box((-5, -12, -6), (10, 13, 9), wood, all=grain, north=pixels(["..........", "..........", ".dd....dd.", "dvvd..dvvd", "dvwvddvwvd", ".dvvddvvd.", "..dd..dd..", "....dd....", "....dd....", "..d.dd.d..", ".dvdvvdvd.", "..dvddvd.."], dict(d="0c0608", v="b266ff", w="ffffff"), (0, 0), "vw"))
    c.box((-3, 0, -6), (6, 7, 5), wood, all=grain, north=pixels(["dvddvd", ".dvvd.", ".d..d."], dict(d="0c0608", v="b266ff"), (0, 0), "v"))
    c.part("hood", (0, 0, 0), "head")
    c.box((-7, -14, -5), (14, 19, 12), cloth, all=both(rag, ragged(4)), north=nothing, down=nothing, up=both(rag, cover(fall, 5)))
    for side, s in SIDES:
        c.part(side + "_branch", (4 * s, -13, 0), "head", rot(-16, 0, 26 * s))
        c.box((-1.5, -13, -1.5), (3, 14, 3), wood, all=grain)
        c.part(side + "_branch_top", (0, -12, 0), side + "_branch", rot(10, 0, 26 * s))
        c.box((-1, -12, -1), (2, 13, 2), wood, all=grain)
        for i, (y, n, tx, tz, up) in enumerate(((-5, 10, 30, 52, 0), (-9, 11, -34, -44, 0), (-4, 9, 20, -56, 1), (-8, 8, -20, 50, 1))):
            c.part(f"{side}_twig_{i}", (0, y, 0), side + ("_branch_top" if up else "_branch"), rot(tx, 0, tz * s))
            c.box((-0.5, -n, -0.5), (1, n, 1), wood, all=grain)
            c.box((-2.5, -n - 1, -2.5), (5, 4, 5), fall, all=all_of(fall, 0.5))
        c.part(side + "_arm", (12 * s, -1, 0), "body", rot(-18, 0, -14 * s))
        c.box((-2, -2, -2), (4, 21, 4), wood, all=grain)
        c.box((-4, -3, -4), (8, 18, 8), cloth, all=both(rag, ragged(8)), down=nothing)
        c.part(side + "_hand", (0, 18, 0), side + "_arm", rot(-52))
        c.box((-1.5, -1, -1.5), (3, 19, 3), wood, all=grain)
        c.box((-3, 0, -3), (6, 12, 6), cloth, all=both(rag, ragged(9)), down=nothing)
        for i in range(4):
            c.box((-2.5 + i * 1.5, 17, -2 + (i % 2)), (1, 8, 1), ("6d565a", "8a7075", "b09a94"))
    # The scythe lies in its right hand.
    c.part("scythe", (0, 20, 0), "right_hand", rot(66, 0, 6))
    c.box((-1, -40, -1), (2, 66, 2), wood, all=grain)
    c.box((-1.5, -39, -1.5), (3, 6, 3), ("8a6a2a", "b58c3a", "e0bb5c"))
    c.part("blade", (0, -38, 0), "scythe")
    steel = ("b9a6c9", "d6c8e2", "f1eaf7")
    edge = both(all_of(steel), cracks(soul, 2))
    for i, (y, z, n, h) in enumerate(((-2, -8, 8, 7), (-1, -16, 8, 6), (2, -23, 7, 5), (6, -29, 6, 4), (10, -34, 5, 3))):
        c.box((-0.5, y, z), (1, h, n + 1), steel, all=edge, down=all_of(soul, 0, 1.0))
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

    feather = ("0c0a12", "15111f", "1f1930", "2b2342")
    c = Creature("boss_crow", 64, FOLDER)
    c.part("body", (0, 19, 0))
    c.box((-2, -2, -4), (4, 4, 8), feather)
    c.box((-1.5, -4, -7), (3, 3, 4), feather, west=pixels(["v"], dict(v="c78bff"), (2, 1), "v"), east=pixels(["v"], dict(v="c78bff"), (1, 1), "v"))
    c.box((-0.5, -3, -10), (1, 1, 3), ("6a5a3a", "8a7648"))
    c.box((-2, -1, 4), (4, 1, 4), feather)
    for side, s in SIDES:
        c.part(side + "_wing", (2 * s, -1, 0), "body")
        c.box((0 if s > 0 else -6, 0, -3), (6, 1, 6), feather, s < 0)
        c.part(side + "_tip", (6 * s, 0, 0), side + "_wing")
        c.box((0 if s > 0 else -6, 0, -2), (6, 1, 5), feather, s < 0, up=ragged(2), down=ragged(2))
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
    hollow_reaper()
    frost_matriarch()
