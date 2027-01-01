#!/usr/bin/env python3
"""Shapes and paints the five keepers of the halls, the door of the Waymaker's Key, and the guards. All of it is our own.
Works like tools/boss/build_bosses.py. Look at one with: python3 tools/boss/preview.py keeper_thorn out.png"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

T = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(T / "end"), str(T / "boss")]
from build_bosses import SIDES, all_of, cover, cracks, ice, nothing, rot, strands  # noqa: E402
from build_creatures import Creature, both, pixels, ragged, shining  # noqa: E402
from build_end import ASSETS, cloud, hexes, rng  # noqa: E402

FOLDER = "entity/boss"
GOLD = ("7a5418", "9c7428", "b58c3a", "e0bb5c")
STEEL = ("2b2d33", "383b43", "484c56", "5b606c", "737987")


def trim(color, *rows):
    def draw(piece, g, m, a, r):
        for y in rows:
            if -len(piece) <= y < len(piece):
                piece[y] = hexes(color)[0]
    return draw


def plates(colors, edge, rivet=None):
    """Hammered plates with a bright edge at the top and a dark one at the bottom."""
    c, e = hexes(*colors), hexes(edge)[0]

    def draw(piece, g, m, a, r):
        h, w = m.shape
        if not h or not w:
            return
        piece[:] = c[np.clip((r.random((h, w)) * 0.7 + np.linspace(0.75, 0, h)[:, None]) * len(c) * 0.75, 0, len(c) - 1).astype(int)]
        piece[0] = piece[:, 0] = e
        piece[-1] = c[0] * 0.7
        if rivet and h > 3 and w > 3:
            for y, x in ((1, 1), (1, w - 2), (h - 2, 1), (h - 2, w - 2)):
                piece[y, x] = hexes(rivet)[0]
    return draw


def body(c, cloth, flesh, armor, wide=1.0, legs=True):
    """The frame that all of them share: a big, bent person. What each one is made of comes from outside."""
    w = lambda n: round(n * wide)  # noqa: E731
    c.part("body", (0, 9, 0))
    c.box((-w(6), -5, -3), (2 * w(6), 6, 6), cloth[0], all=cloth[1])
    c.box((-w(6) - 0.5, -2, -3.5), (2 * w(6) + 1, 2, 7), GOLD, all=plates(GOLD, "f7d98a"))
    # Cloth that hangs from the belt.
    c.part("front", (0, 0, -3.6), "body", rot(-3))
    c.box((-4, 0, 0), (8, 12, 0), cloth[0], all=both(cloth[1], ragged(4)))
    c.part("back", (0, 0, 3.6), "body", rot(5))
    c.box((-5, 0, 0), (10, 13, 0), cloth[0], all=both(cloth[1], ragged(4)))
    c.part("chest", (0, -5, 0), "body", rot(7))
    c.box((-w(8), -12, -4), (2 * w(8), 12, 9), armor[0], **armor[1])
    c.part("head", (0, -12, -2), "chest", rot(-7))
    for side, s in SIDES:
        c.part(side + "_arm", (w(8) * s + 2.5 * s, -9, 0), "chest", rot(-4, 0, -5 * s))
        c.box((-2.5, -2, -2.5), (5, 11, 5), flesh[0], all=flesh[1])
        c.part(side + "_hand", (0, 9, 0), side + "_arm", rot(-16))
        c.box((-2.5, 0, -2.5), (5, 10, 5), flesh[0], all=flesh[1])
        if legs:
            c.part(side + "_leg", (3.4 * s, 0, 0), "body")
            c.box((-3, 0, -3), (6, 8, 6), cloth[0], all=cloth[1])
            c.part(side + "_leg_low", (0, 8, 0), side + "_leg")
            c.box((-2.5, 0, -2.5), (5, 7, 5), flesh[0], all=flesh[1])
            c.box((-3, 3, -4), (6, 4, 7), armor[0], **armor[1])


def done(c):
    c.write()
    c.paint()


def thorn():
    c = Creature("keeper_thorn", 128, FOLDER)
    bark = ("2c2016", "3b2b1d", "4a3725", "5b452f", "6d5439")
    moss, bloom = ("2f5a24", "3f7430", "54903c", "6cab4a"), ("f7a8cb", "fbc4dc", "ffe0ec", "f48ab8")
    grain = strands(bark, "1c130c")
    old = plates(("3a4038", "4a5246", "5c6556", "6f7867"), "8b9480")
    veins = cracks(("6de04a", "b6ff6a"), 0.9, "2f6a24")
    cloth = (("23431d", "2e5626", "3b6a30"), strands(("23431d", "2e5626", "3b6a30", "4a7d3a"), "16290f"))
    body(c, cloth, (bark, both(grain, veins)), (moss, {"all": both(old, veins), "up": all_of(moss), "sides": both(old, cover(moss, 4), veins)}), 1.05)
    # A knight that a hedge grew through.
    c.part("back_moss", (0, -10, 5), "chest", rot(12))
    c.box((-9, -3, -1), (18, 7, 4), moss, all=all_of(moss))
    c.part("cape", (0, -9, 5.2), "chest", rot(6))
    c.box((-8, 0, 0), (16, 25, 0), moss, all=both(all_of(("23431d", "2f5a24", "3f7430", "54903c"), 0.16), ragged(8)))
    for i, (x, y, tx, tz, n) in enumerate(((-7, -12, -30, -38, 9), (7, -12, -26, 42, 10), (-3, -12, -46, -14, 11), (4, -12, -42, 18, 9))):
        c.part(f"thorn_{i}", (x, y, 4), "chest", rot(tx, 0, tz))
        c.box((-1, -n, -1), (2, n, 2), bark, all=grain)
        c.box((-0.5, -n - 4, -0.5), (1, 4, 1), ("6cab4a", "9bd267", "eaffb0"), all=shining)
    c.box((-2, -6, -2), (4, 3, 4), bloom, all=all_of(bloom))
    c.part("helm", (0, 0, 0), "head")
    c.box((-4, -9, -4), (8, 9, 8), moss, all=old, up=all_of(moss), sides=both(old, cover(moss, 3)), north=both(old, pixels(["........", "...mm...", "...mm...", "kkkkkkkk", "kggkkggk", "kkkmmkkk", ".k.mm.k.", ".k.mm.k.", ".k.mm.k."], dict(k="120d0a", g="b6ff6a", m="8b9480"), (0, 0), "g")))
    # A crown of brambles.
    for i in range(6):
        a = 60 * i + 30
        x, z = 4.4 * np.sin(np.radians(a)), 4.4 * np.cos(np.radians(a))
        c.part(f"crown_{i}", (round(x, 2), -8, round(z, 2)), "helm", rot(-20 if i in (2, 3) else 18 if i in (0, 5) else 0, 0, -26 if x > 0 else 26))
        c.box((-1, -6 - i % 2 * 2, -1), (2, 7 + i % 2 * 2, 2), bark, all=grain)
    c.box((-1.5, -9, -1.5), (3, 3, 3), bloom, all=all_of(bloom, 0, 0.3))
    for side, s in SIDES:
        c.part(side + "_pad", (0, -2, 0), side + "_arm", rot(0, 0, 10 * s))
        c.box((-4, -2, -4), (8, 6, 8), moss, all=old, up=all_of(moss), sides=both(old, cover(moss, 3)))
        c.part(side + "_spine", (2.5 * s, -1, 0), side + "_pad", rot(0, 0, 38 * s))
        c.box((-1, -7, -1), (2, 7, 2), bark, all=grain)
    # A club out of a root, and in the other hand the vine with its hook.
    c.part("weapon", (0, 9, 0), "right_hand", rot(78, 0, 0))
    c.box((-1, -5, -1), (2, 14, 2), bark, all=grain)
    c.part("weapon_head", (0, 9, 0), "weapon")
    c.box((-2.5, 0, -2.5), (5, 13, 5), bark, all=both(grain, veins))
    for i, (y, turn) in enumerate(((3, 0), (5, 90), (8, 180), (10, 270), (6, 45), (9, 225))):
        c.part(f"spike_{i}", (0, y, 0), "weapon_head", rot(0, turn, 0))
        c.box((-0.5, -0.5, -6), (1, 1, 4), ("9bd267", "eaffb0"), all=all_of(("9bd267", "cfe8a0")))
    c.part("relic", (0, 9, 0), "left_hand", rot(20))
    for i in range(3):
        c.box((-2 + i, -1 - i % 2, -3 + i), (3, 3, 5), moss, all=strands(moss))
    c.part("hook", (0, 2, -1), "relic")
    c.box((-0.5, 0, -0.5), (1, 5, 1), STEEL)
    c.box((-0.5, 4, -3.5), (1, 1, 3), STEEL)
    c.box((-0.5, 2, -3.5), (1, 2, 1), STEEL)
    done(c)


def cinder():
    c = Creature("keeper_cinder", 128, FOLDER)
    rock, fire = ("17120f", "211a16", "2d2420", "3a2f29", "4a3c34"), ("ff5a12", "ff8a1e", "ffc23c", "fff0a0")
    veins = cracks(fire, 2.0, "8a2408")
    lava = all_of(("ff6a14", "ff8a1e", "ffb02e", "ffe27a"), 0, 1.0)
    iron = plates(("2a2523", "38302d", "473d38", "574b45"), "7d6a5e", "c99a4a")
    hide = (("4a2a18", "5c3620", "6f4429"), both(strands(("4a2a18", "5c3620", "6f4429", "7d5033"), "2b170c")))
    body(c, hide, (rock, both(all_of(rock), veins)), (rock, {"all": iron, "sides": both(iron, cracks(fire, 0.6, "8a2408"))}), 1.2)
    # A smith in his apron, with the furnace on his back.
    c.part("apron", (0, -11, -4.6), "chest", rot(-6))
    c.box((-6, 0, 0), (12, 24, 0), hide[0], all=both(hide[1], pixels(["", "", "..bbbbbbbb..", "", "", "", "", "", "", "", "", "", "..ss....ss..", "..ss....ss.."], dict(b="b58c3a", s="3b2214")), ragged(3)))
    c.part("furnace", (0, -13, 5), "chest", rot(-6))
    c.box((-7, 0, 0), (14, 12, 6), rock, all=iron, south=both(iron, pixels(["", "", "...kkkkkkkk...", "..kfkfffkffk..", "..kffwffwffk..", "..kfwwwfwwfk..", "...kkkkkkkk..."], dict(k="120d0a", f="ff7a18", w="ffe27a"), (0, 1), "fw")))
    for i, x in enumerate((-4.5, 4.5)):
        c.part(f"chimney_{i}", (x, 0, 3), "furnace", rot(-8, 0, 9 if x > 0 else -9))
        c.box((-2, -11 + 3 * i, -2), (4, 12 - 3 * i, 4), rock, all=iron, up=lava)
        c.box((-2.5, -11 + 3 * i, -2.5), (5, 2, 5), GOLD, all=plates(GOLD, "f7d98a"), up=lava)
    c.part("helm", (0, 0, 0), "head")
    c.box((-4, -8, -4), (8, 8, 8), rock, all=both(all_of(rock), cracks(fire, 1.2, "8a2408")), north=both(all_of(rock), pixels(["........", "........", "kkkkkkkk", "kffkkffk", "kwfkkfwk", ".kk..kk."], dict(k="120d0a", f="ff8a1e", w="fff0a0"), (0, 0), "fw")))
    c.box((-4.5, -9, -4.5), (9, 3, 9), rock, all=iron)
    c.box((-1.5, -11, -5), (3, 5, 10), GOLD, all=plates(GOLD, "f7d98a"))
    # His beard burns.
    c.part("beard", (0, -2, -4), "helm", rot(-8))
    for i, (x, n) in enumerate(((-4, 6), (-2, 9), (0, 10), (2, 8))):
        c.box((x, 0, -1.5), (2, n, 2), fire, all=both(strands(fire), shining))
    for side, s in SIDES:
        c.part(side + "_pad", (0, -2, 0), side + "_arm", rot(0, 0, 8 * s))
        c.box((-4.5, -3, -4.5), (9, 6, 9), rock, all=iron)
        c.box((-3, -4, -3), (6, 1, 6), fire, all=lava)
        c.part(side + "_glove", (0, 4, 0), side + "_hand")
        c.box((-3.5, 0, -3.5), (7, 6, 7), hide[0], all=hide[1])
    c.part("weapon", (0, 9, 0), "right_hand", rot(80, 0, 0))
    c.box((-1, -7, -1), (2, 24, 2), hide[0], all=hide[1])
    c.part("weapon_head", (0, 15, 0), "weapon")
    c.box((-4, -3, -7), (8, 8, 14), rock, all=both(iron, cracks(fire, 2.2, "8a2408")), north=lava, south=lava)
    c.box((-4.5, -1, -3), (9, 4, 6), GOLD, all=plates(GOLD, "f7d98a"))
    c.part("relic", (0, 9, 0), "left_hand", rot(10))
    c.box((-1, 0, -5), (2, 2, 9), STEEL)
    c.box((-1.5, 0, -9), (3, 3, 4), fire, all=lava)
    done(c)


def hollow():
    c = Creature("keeper_hollow", 128, FOLDER)
    bone, robe = ("6d655c", "8a8176", "a69c8f", "c2b9aa"), ("17121c", "211a29", "2d2438", "3a2f48", "483b59")
    soul = ("6a2bc4", "9a4dff", "c78bff", "f0dcff")
    rag = strands(robe, "0d0a11")
    body(c, (robe, rag), (bone, both(all_of(bone), strands(bone, "3a342e"))), (robe, {"all": rag, "up": all_of(robe)}), 0.85, legs=False)
    # The robe goes to the ground, with nothing in it.
    c.part("skirt", (0, 0, 0), "body")
    c.box((-6, 0, -4), (12, 15, 8), robe, all=both(rag, ragged(6)), down=nothing, up=nothing)
    c.box((-7, 6, -5), (14, 9, 10), robe, all=both(rag, ragged(6)), down=nothing, up=nothing)
    for side, s in SIDES:
        c.part(side + "_leg", (3 * s, 0, 0), "body")
        c.part(side + "_leg_low", (0, 8, 0), side + "_leg")
        c.box((-1.5, 0, -1.5), (3, 7, 3), bone)
    c.part("ribs", (0, -10, -4.4), "chest")
    c.box((-5, 0, 0), (10, 9, 1), bone, all=pixels(["bbbb..bbbb", "..........", "bbbb..bbbb", "..........", ".bbb..bbb.", "..........", ".bb....bb."], dict(b="c2b9aa")), north=both(all_of(robe), pixels(["bbbbvvbbbb", "kkkkvvkkkk", "bbbbvvbbbb", "kkkkvvkkkk", ".bbbvvbbb.", ".kkkvvkkk.", ".bb.vv.bb."], dict(b="c2b9aa", k="0c0810", v="9a4dff"), (0, 1), "v")))
    c.part("mantle", (0, -12, 0), "chest")
    c.box((-9, -1, -5), (18, 7, 11), robe, all=both(rag, trim("8a6a2a", 0), ragged(4)), up=all_of(robe), down=nothing)
    c.part("cape", (0, 0, 5.6), "mantle", rot(7))
    c.box((-9, 0, 0), (18, 34, 0), robe, all=both(rag, ragged(11)))
    c.part("helm", (0, 0, 0), "head")
    c.box((-3.5, -8, -3.5), (7, 8, 7), bone, all=all_of(bone), north=both(all_of(bone), pixels([".......", ".......", ".kk.kk.", "kvvkvvk", "kvwkwvk", ".kk.kk.", "...k...", ".k.k.k."], dict(k="0c0810", v="9a4dff", w="f0dcff"), (0, 0), "vw")))
    c.box((-5, -10, -4), (10, 13, 10), robe, all=both(rag, ragged(3)), north=nothing, down=nothing, up=rag)
    c.part("hood_tip", (0, -8, 5), "helm", rot(38))
    c.box((-3, -3, 0), (6, 6, 6), robe, all=rag)
    # A gravedigger's spade, and the lantern that never goes out.
    wood = ("33262a", "443338", "574348")
    c.part("weapon", (0, 9, 0), "right_hand", rot(76, 0, 0))
    c.box((-1, -14, -1), (2, 30, 2), wood, all=strands(wood))
    c.box((-3, -15, -1), (6, 2, 2), wood, all=strands(wood))
    c.part("weapon_head", (0, 15, 0), "weapon")
    c.box((-4, 0, -0.5), (8, 9, 1), STEEL, all=both(plates(STEEL, "9aa2b4"), cracks(soul, 0.8)))
    c.box((-2.5, 9, -0.5), (5, 3, 1), STEEL, all=plates(STEEL, "9aa2b4"))
    c.part("relic", (0, 10, 0), "left_hand", rot(18))
    c.box((-0.5, 0, -0.5), (1, 5, 1), STEEL)
    c.part("lantern", (0, 5, 0), "relic")
    c.box((-3, 0, -3), (6, 1, 6), STEEL, all=plates(STEEL, "9aa2b4"))
    c.box((-2, 1, -2), (4, 6, 4), soul, all=shining)
    for x in (-3, 2):
        for z in (-3, 2):
            c.box((x, 1, z), (1, 6, 1), STEEL)
    c.box((-3, 7, -3), (6, 1, 6), STEEL, all=plates(STEEL, "9aa2b4"))
    done(c)


def frost():
    c = Creature("keeper_frost", 128, FOLDER)
    clear, fur = ("5fa8d8", "7fc0e8", "a5d8f4", "cfeeff"), ("b9c6d6", "cfdae6", "e2eaf2", "f6fafd")
    skin = ("39506b", "47627f", "587692", "6c8ba6")
    deep = ("1d3b5e", "264c76", "315f8f", "3f74a8")
    wool = strands(fur, "93a3b8")
    mail = plates(("4b6a8c", "5d80a4", "7196ba", "88adcf"), "cfeeff", "ffffff")
    body(c, (deep, strands(deep, "122640")), (skin, both(all_of(skin), cracks(("9be4ff", "d8f5ff"), 0.5))), (clear, {"all": mail, "up": all_of(fur)}), 1.15)
    c.part("mantle", (0, -12, 0), "chest")
    c.box((-11, -2, -6), (22, 6, 13), fur, all=both(wool, ragged(2)), up=all_of(fur), down=nothing)
    c.part("cape", (0, 0, 6.4), "mantle", rot(6))
    c.box((-10, 0, 0), (20, 30, 0), fur, all=both(strands(deep, "122640"), ragged(6)), south=both(strands(deep, "122640"), cover(fur, 4), ragged(6)))
    # Ice stands up on the shoulders.
    for side, s in SIDES:
        for i, (x, z, n, tx, tz) in enumerate(((1, 0, 11, 0, 22), (3, -3, 8, 14, 38), (3, 3, 9, -16, 34))):
            c.part(f"{side}_ice_{i}", (x * s, -2, z), side + "_arm", rot(tx, 0, tz * s))
            c.box((-1.5, -n, -1.5), (3, n, 3), clear, all=ice)
        c.part(side + "_glove", (0, 3, 0), side + "_hand")
        c.box((-3.5, 0, -3.5), (7, 3, 7), fur, all=wool)
    c.part("helm", (0, 0, 0), "head")
    c.box((-4, -9, -4), (8, 9, 8), skin, all=mail, north=both(all_of(skin), pixels(["mmmmmmmm", "mmmmmmmm", "mmmmmmmm", "kkkmmkkk", "kccmmcck", "kkkmmkkk", "...mm..."], dict(k="0f1d30", c="b6f4ff", m="88adcf"), (0, 0), "c")))
    c.box((-4.5, -9, -4.5), (9, 2, 9), GOLD, all=plates(("6f8fae", "a9c6de", "e4f4ff"), "ffffff"))
    c.part("beard", (0, -2, -4), "helm", rot(-10))
    c.box((-4, 0, -1), (8, 11, 2), fur, all=both(wool, ragged(4)))
    for side, s in SIDES:
        c.part(side + "_horn", (4 * s, -7, 0), "helm", rot(0, 0, 58 * s))
        c.box((-1.5, -6, -1.5), (3, 7, 3), fur, all=strands(("a3947e", "c3b59d", "e2d8c4")))
        c.part(side + "_horn_tip", (0, -5, 0), side + "_horn", rot(-14, 0, -48 * s))
        c.box((-1, -9, -1), (2, 9, 2), clear, all=ice)
    wood = ("4a3725", "5b452f", "6d5439")
    c.part("weapon", (0, 9, 0), "right_hand", rot(80, 0, 0))
    c.box((-1, -7, -1), (2, 22, 2), wood, all=strands(wood))
    c.part("weapon_head", (0, 14, 0), "weapon")
    c.box((-3, 0, -3), (6, 8, 6), clear, all=ice)
    for i in range(4):
        c.part(f"spike_{i}", (0, 4, 0), "weapon_head", rot(0, 90 * i, 0))
        c.box((-1.5, -1.5, -8), (3, 3, 5), clear, all=ice)
    c.part("weapon_tip", (0, 8, 0), "weapon_head")
    c.box((-1.5, 0, -1.5), (3, 5, 3), clear, all=ice)
    # The horn of an old beast, bound in gold.
    tusk = ("a3947e", "c3b59d", "e2d8c4", "f2ecdd")
    c.part("relic", (0, 9, -1), "left_hand", rot(-20, 90, 0))
    c.box((-2.5, -2.5, -4), (5, 5, 6), tusk, all=strands(tusk), north=all_of(("120d0a",)))
    c.box((-3, -3, -5), (6, 6, 2), GOLD, all=plates(GOLD, "f7d98a"), north=all_of(("120d0a", "2a1c10")))
    c.part("relic_mid", (0, 0, 2), "relic", rot(32))
    c.box((-2, -2, 0), (4, 4, 6), tusk, all=strands(tusk))
    c.part("relic_tip", (0, 0, 6), "relic_mid", rot(32))
    c.box((-1, -1, 0), (2, 2, 6), tusk, all=strands(tusk))
    c.box((-1.5, -1.5, 5), (3, 3, 1), GOLD, all=plates(GOLD, "f7d98a"))
    done(c)


def closed():
    c = Creature("keeper_closed", 256, FOLDER)
    stone, robe = ("24262c", "2f323a", "3c404a", "4b505c", "5c6270"), ("1a1d2b", "232739", "2e3349", "3b415b")
    gold = both(plates(GOLD, "f7d98a"))
    lights = ("6de04a", "ff8a1e", "b266ff", "6fe0ff")
    cloth = both(strands(robe, "0f111a"), trim("b58c3a", -1, 1))
    carved = plates(stone, "7a8292")

    def runes(piece, g, m, a, r):
        h, w = m.shape
        for i in range(max(1, w * h // 70)):
            y, x, col = int(r.integers(1, max(2, h - 3))), int(r.integers(1, max(2, w - 3))), hexes(lights[int(r.integers(0, 4))])[0]
            for dy, dx in ((0, 0), (1, 0), (2, 0), (0, 1), (int(r.integers(0, 3)), 2)):
                if y + dy < h and x + dx < w:
                    piece[y + dy, x + dx] = g[y + dy, x + dx] = col
                    m[y + dy, x + dx] = 1

    body(c, (robe, cloth), (stone, both(carved, runes)), (stone, {"all": both(carved, runes), "up": carved}), 1.1)
    c.part("robe", (0, 0, 0), "body")
    for side, s in SIDES:
        c.part(side + "_robe", (4 * s, 0, 0), "robe", rot(0, 0, -5 * s))
        c.box((-4, 0, -4), (8, 14, 8), robe, all=both(cloth, ragged(3)), down=nothing, up=nothing)
    c.part("mantle", (0, -12, 0), "chest")
    c.box((-11, -2, -6), (22, 7, 13), robe, all=both(cloth, ragged(3)), up=all_of(robe), down=nothing)
    c.box((-3, 1, -6.5), (6, 6, 1), GOLD, all=gold, north=both(gold, pixels(["gggooo", "gg..oo", "g....o", "v....c", "vv..cc", "vvvccc"], dict(g=lights[0], o=lights[1], v=lights[2], c=lights[3]), (0, 0), "govc")))
    c.part("cape", (0, 0, 6.6), "mantle", rot(6))
    c.box((-11, 0, 0), (22, 37, 0), robe, all=both(cloth, ragged(5)), south=both(cloth, runes, ragged(5)))
    # No face, only the four lights of the stones.
    c.part("helm", (0, 0, 0), "head")
    c.box((-4, -11, -4), (8, 11, 8), stone, all=carved, north=both(carved, pixels(["...yy...", "..y..y..", "........", ".gg..oo.", ".gg..oo.", "........", ".vv..cc.", ".vv..cc.", "........", "..yyyy.."], dict(g=lights[0], o=lights[1], v=lights[2], c=lights[3], y="e0bb5c"), (0, 0), "govc")))
    c.box((-5, -12, -3.5), (10, 13, 9), robe, all=both(cloth, ragged(3)), north=nothing, down=nothing, up=all_of(robe))
    for i, (x, n) in enumerate(((-4, 5), (-1.5, 8), (1, 8), (3.5, 5))):
        c.box((x - 0.5, -12 - n, -4), (2, n + 1, 2), GOLD, all=gold)
    for side, s in SIDES:
        c.part(side + "_pad", (0, -2, 0), side + "_arm", rot(0, 0, 8 * s))
        c.box((-4, -2, -4), (8, 6, 8), stone, all=both(carved, runes))
        c.box((-4.5, 3, -4.5), (9, 1, 9), GOLD, all=gold)
        c.part(side + "_sleeve", (0, 2, 0), side + "_hand")
        c.box((-3.5, 0, -3.5), (7, 6, 7), robe, all=both(cloth, ragged(2)), down=nothing)
    # The key is as long as a staff.
    c.part("weapon", (0, 9, 0), "right_hand", rot(80, 0, 0))
    c.box((-1, -16, -1), (2, 34, 2), GOLD, all=gold)
    c.part("weapon_head", (0, 16, 0), "weapon")
    c.box((-1, -2, -7), (2, 3, 6), GOLD, all=gold)
    c.box((-1, 3, -6), (2, 3, 5), GOLD, all=gold)
    c.box((-2, 6, -2), (4, 4, 4), ("ffffff", "e6ffff"), all=shining)
    c.part("bow", (0, -20, 0), "weapon")
    for start, size in (((-5, -4, -1), (2, 9, 2)), ((3, -4, -1), (2, 9, 2)), ((-3, -6, -1), (6, 2, 2)), ((-3, 5, -1), (6, 2, 2))):
        c.box(start, size, GOLD, all=gold)
    c.box((-2, -2, -0.5), (4, 5, 1), ("9be4ff", "ffffff"), all=shining)
    c.part("relic", (0, 10, 0), "left_hand")
    # Four small runestones go round it. The light of the one whose blows it uses is the brightest.
    c.part("ring", (0, -8, 0), "body")
    for i, col in enumerate(lights):
        c.part(f"stone_{i}", (round(20 * np.sin(np.radians(90 * i)), 2), 0, round(20 * np.cos(np.radians(90 * i)), 2)), "ring", rot(0, 90 * i, 0))
        c.box((-2.5, -5, -1.5), (5, 10, 3), stone, all=carved, south=both(carved, pixels([".ccc.", "c...c", "c.c.c", "c...c", ".ccc.", "..c..", ".ccc."], dict(c=col), (0, 1), "c")), north=both(carved, pixels([".ccc.", "c...c", "c.c.c", "c...c", ".ccc.", "..c..", ".ccc."], dict(c=col), (0, 1), "c")))
    done(c)


def door():
    """An arch of four colors, with a veil of light in it."""
    c = Creature("way_door", 128, FOLDER)
    lights = ("6de04a", "ff8a1e", "b266ff", "6fe0ff")
    c.part("arch", (0, 24, 0))
    for i, (start, size) in enumerate((((-13, -18, -1.5), (3, 18, 3)), ((-13, -36, -1.5), (3, 18, 3)), ((10, -36, -1.5), (3, 18, 3)), ((10, -18, -1.5), (3, 18, 3)))):
        c.box(start, size, (lights[i], "ffffff"), all=both(strands((lights[i], lights[i], "ffffff")), shining))
    c.box((-10, -39, -1.5), (10, 3, 3), (lights[1], "ffffff"), all=both(all_of((lights[1], lights[1], "ffffff")), shining))
    c.box((0, -39, -1.5), (10, 3, 3), (lights[2], "ffffff"), all=both(all_of((lights[2], lights[2], "ffffff")), shining))
    c.part("veil", (0, 24, 0), None)

    def veil(piece, g, m, a, r):
        h, w = m.shape
        v = cloud(r, 64, 6)[:h, :w] * 0.6 + 0.4 * r.random((h, w))
        cols = hexes(*lights)
        y, x = np.mgrid[0:h, 0:w]
        k = np.where(y > h / 2, np.where(x < w / 2, 0, 3), np.where(x < w / 2, 1, 2))
        piece[:] = cols[k] * (0.35 + 0.4 * v[..., None]) + 255 * np.clip(v - 0.62, 0, 1)[..., None]
        g[:] = piece
        m[:] = 1
        a[r.random((h, w)) < 0.3] = 0
        m[a == 0] = 0
    c.box((-10, -36, 0), (20, 36, 0), lights, all=veil)
    done(c)


# ---------------------------------------------------------------- guards

def guards():
    """The marauders of their house, long after: the color has gone out of them, and their hall has grown into them."""
    looks = {"thorn": ("thorn", (0.62, 0.78, 0.55), ("2f5a24", "3f7430", "54903c", "6cab4a"), ("b6ff6a", "eaffb0")),
             "cinder": ("cinder", (0.62, 0.5, 0.45), ("17120f", "2d2420", "ff5a12", "ff8a1e"), ("ffc23c", "fff0a0")),
             "hollow": ("hollow", (0.62, 0.58, 0.7), ("211a29", "2d2438", "6d655c", "a69c8f"), ("b266ff", "f0dcff")),
             "frost": ("frost", (0.62, 0.8, 0.98), ("7fc0e8", "a5d8f4", "e2eaf2", "ffffff"), ("6fe0ff", "e6ffff"))}
    folder = ASSETS / "textures/entity"
    (folder / "hall_guard").mkdir(exist_ok=True)
    for name, (clan, tint, growth, light) in looks.items():
        r = rng("guard " + name)
        img = np.array(Image.open(folder / f"marauder/{clan}.png").convert("RGBA")).astype(float)
        lit = np.array(Image.open(folder / f"marauder/{clan}_glow.png").convert("RGBA")).astype(float)
        on = img[..., 3] > 0
        grey = img[..., :3].mean(-1, keepdims=True)
        rgb = (img[..., :3] * 0.35 + grey * 0.65) * np.array(tint) * 1.05
        h, w = on.shape
        n = np.zeros((h, w))
        for y in range(0, h, 16):
            for x in range(0, w, 16):
                n[y:y + 16, x:x + 16] = cloud(r, 16, 5)
        grown = (n + 0.25 * r.random((h, w)) > 0.76) & on
        # The face stays free, so that one sees that it was someone.
        grown[8:16, 8:16] = False
        g = hexes(*growth)
        rgb[grown] = g[r.integers(0, len(g), (h, w))][grown]
        glow = np.zeros((h, w, 4))
        eyes = lit[..., 3] > 0
        glow[eyes] = np.append(hexes(light[1])[0], 255)
        rgb[eyes] = hexes(light[1])[0]
        some = grown & (r.random((h, w)) < 0.1)
        glow[some] = np.append(hexes(light[0])[0], 255)
        rgb[some] = hexes(light[0])[0]
        out = np.dstack([np.clip(rgb, 0, 255), img[..., 3]]).astype(np.uint8)
        Image.fromarray(out).save(folder / f"hall_guard/{name}.png")
        Image.fromarray(glow.astype(np.uint8)).save(folder / f"hall_guard/{name}_glow.png")


if __name__ == "__main__":
    for make in (thorn, cinder, hollow, frost, closed, door, guards):
        make()
