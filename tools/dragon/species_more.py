"""Five more wild dragons: their shapes and coats. species_shapes.py and species_paint.py add them to theirs.

A second head has the same parts as the first one, with a b: neckb1.., headb, jawb."""
import math

from build_dragon import bone, box, pair
import species_shapes
from species_shapes import both, curve, fold, leg, limbs, plane_up, saddle, spread, tucked, wing


def duskveil():
    """A night hunter in soft plumes, with a round owl's face and a long veil of feathers for a tail."""
    b = bone("body", None, (0, -4, 0))
    box(b, (-6, -6, -15), (12, 14, 16), "down")
    box(b, (-5, -5, 0), (10, 11, 14), "down")
    box(b, (-7, -7, -16), (14, 12, 9), "ruff")
    saddle((0, -6, 1), 12, 13)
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
    saddle((0, -8, -9), 18, 17)
    # The first row leaves room for a rider.
    for row, (z, n, long, lean) in enumerate(((-1, 5, 17, 0.9), (4, 7, 24, 0.8), (9, 7, 26, 0.7), (14, 7, 22, 0.5))):
        for q in range(n):
            a = (q - (n - 1) / 2) * 0.36
            s = bone(f"rank{row}_{q}", "body", (math.sin(a) * 8, -4 - 4 * math.cos(a), z), (0, 0, a))
            t = bone(f"quill{row}_{q}", s["name"], (0, 0, 0), (lean, 0, 0))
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
    saddle((0, -6, -3), 16, 12)
    for q in (0, 3, 4):
        f = bone(f"dorsal{q}", "body", (0, -5, -15 + q * 7))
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
    box(b, (-10, -8, -12), (20, 16, 24), "hide")
    # Both ends go away when it rolls up.
    e = bone("ends", "body", (0, 0, 0))
    box(e, (-9, -7, -16), (18, 14, 32), "hide")
    for q, (z, w, hh) in enumerate(((-20, 24, 15), (-13, 28, 18), (-6, 30, 20), (1, 30, 20), (8, 28, 18), (15, 23, 14))):
        p = bone(f"band{q}", "body", (0, -4, z), (0.1, 0, 0))
        box(p, (-w / 2, -hh * 0.5, 0), (w, round(hh * 0.85), 8), "stone")
        box(p, (-w / 2 + 3, -hh * 0.5 - 3, 0), (w - 6, 4, 8), "stone")
        for k in (-1, 1) if q in (1, 2, 3) else (-1, 0, 1):
            box(p, (k * w * 0.28 - 1.5, -hh * 0.5 - 5, 4), (3, 3, 5), "horn")
        # Another plate lies under it and slides out when it rolls up, as on an armadillo.
        p = bone(f"slip{q}", "body", (0, -4, z), (0.1, 0, 0))
        box(p, (-w / 2 + 1, -hh * 0.5 + 1, 1), (w - 2, round(hh * 0.85) - 2, 6), "stone")
        box(p, (-w / 2 + 4, -hh * 0.5 - 2, 1), (w - 8, 3, 6), "stone")
    # The round sides of the ball, which only show when it is rolled up.
    c = bone("core", "body", (0, 0, 0))
    for turn, parent in ((0, "core"), (math.pi / 4, "core2")):
        if turn:
            c = bone("core2", "core", (0, 0, 0), (turn, 0, 0))
        w = 15 if turn else 16
        box(c, (-w, -14, -14), (2 * w, 28, 28), "stone")
        box(c, (-w - 2, -9, -9), (2 * w + 4, 18, 18), "stone")
    saddle((0, -17, 0), 30, 20)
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
    saddle((0, -6, 0), 18, 13)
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


SPECIES = dict(duskveil=duskveil, quillcrest=quillcrest, emberlash=emberlash, cragback=cragback, twinreed=twinreed)
species_shapes.SPECIES.update(SPECIES)


def r(text):
    return text.split()


# As in species_paint.py. The last one of each is the rare one.
COATS = {
    "duskveil": [
        dict(name="plum", hide=r("2c2038 3c2c4c 503c62 6a527c 8a7098 ae96b8"), belly=r("9a86a4 b8a4be d6c6d8 f2e8f0"), horn=r("2a1c26 46303c 6e505c 9c7c84"),
             sail=r("38284a 523c68 74588c 9c80b0"), mark=r("c89a5c e0b878 f6dca8"), glow=r("ffb45c ffd898 fff6e0"), eye="ffb648"),
        dict(name="bark", hide=r("2a2018 3c2e22 524030 6c5642 8c745a b09878"), belly=r("a89478 c2b094 dccdb4 f4ead8"), horn=r("241a14 40301f 68523c 967c5e"),
             sail=r("34281c 503e2c 745c42 9a8060"), mark=r("5a7a48 7c9c62 a8c48c"), glow=r("9ae07a c8f8a8 f4ffe8"), eye="d8f070"),
        dict(name="moonlit", hide=r("6c7896 8490ac 9eaac2 bac4d8 d6deea f4f8fc"), belly=r("a8b2c8 c2cad8 dce2ec ffffff"), horn=r("1c2036 343a58 585f84 8a92b4"),
             sail=r("7480a8 929ec2 b4bedc d8e0f2"), mark=r("3a2c6c 54449a 7c6cc8"), glow=r("b49cff d8c8ff f8f2ff"), eye="c8a8ff"),
    ],
    "quillcrest": [
        dict(name="hazel", hide=r("4a3a30 62503f 7e6852 9c8468 bca486 dcc8a8"), belly=r("c8b494 dccab0 eee0ca fff6e6"), horn=r("2a1e1c 4a342c ae9478 ece0c8"),
             sail=r("7a2c48 a04060 c8607c ee90a0"), mark=r("2a201e 3a2c28 4c3a34"), glow=r("ff9a6a ffc8a0 fff0e0"), eye="ffd050"),
        dict(name="flint", hide=r("30363c 424a50 586268 727c80 929a9c b4bab8"), belly=r("a4aaa8 bcc2be d6dad4 f2f4ee"), horn=r("1a1e22 343a3e 98a09c e6eae4"),
             sail=r("2a5870 3c7a94 5ca0b8 90ccdc"), mark=r("1c2226 282e34 383f46"), glow=r("6ad0ff a8e8ff f0fcff"), eye="8ae0ff"),
        dict(name="russet", hide=r("6a2c16 883c1e a6502a c26a3c dc8c5a f2b484"), belly=r("e4c49c f0d6b4 fae8d0 fffaf0"), horn=r("3a1a10 6a3418 d0a058 fff0c0"),
             sail=r("2c5a34 417c48 64a468 98cc94"), mark=r("3a1a10 502416 683020"), glow=r("ffd24a ffe890 fffce0"), eye="a0f070"),
    ],
    "emberlash": [
        dict(name="verdigris", hide=r("12343a 1a464c 245c60 327678 4a9490 74b4aa"), belly=r("b86a34 cc8448 e2a466 f6c890"), horn=r("2a1a16 4a2c22 7a4a34 b07c58"),
             sail=r("8a3c1c ae5426 d47838 f4a458"), mark=r("10282e 183840 224a52"), glow=r("ff6a1c ffa838 ffe89c"), eye="ffc83c"),
        dict(name="cinnabar", hide=r("4a1a20 64242a 803236 9c4444 b85e58 d48478"), belly=r("d8a070 e6b888 f4d0a8 ffe8cc"), horn=r("241418 42262c 6c444a 9c7070"),
             sail=r("5c1c3c 7c2a50 a44068 cc6484"), mark=r("38141a 4a1c22 5e262c"), glow=r("ffc02a ffe070 fffad0"), eye="ffe860"),
        dict(name="bluefire", hide=r("1a1c26 262a38 363c4e 4a5268 687088 8c94aa"), belly=r("6a7ea8 849ac0 a4b8d8 ccdcf0"), horn=r("10121a 222636 404660 6a7294"),
             sail=r("1c3a7c 2a56a8 4480d4 78b0f4"), mark=r("12141c 1c1f2a 282c3a"), glow=r("2a7cff 64c0ff e0fbff"), eye="70d8ff"),
    ],
    "cragback": [
        dict(name="copper", hide=r("5a3c34 74504a 8e685c aa8474 c4a08c dcc0aa"), belly=r("a88878 c0a494 d8c0b0 ecdcd0"), horn=r("2c5a5c 42807e 68aca4 a8dcd0"),
             sail=r("4a5a60 62747a 7e9094 9eb0b2"), mark=r("8a6a5c a08272 b89c8a"), glow=r("3cd0c0 88f4e4 e4fffa"), eye="7cf0dc"),
        dict(name="granite", hide=r("4a3a3c 624e50 7c6666 988080 b49c9a d0bab6"), belly=r("988080 b09898 c8b4b0 e2d2cc"), horn=r("5a3430 7e4c42 a8705e d4a08a"),
             sail=r("6a5048 866a5e a4887a c4aa9a"), mark=r("7a6060 927878 aa9090"), glow=r("ff8a5a ffb890 fff0e4"), eye="ffa070"),
        dict(name="geode", hide=r("26222e 36303f 484154 5e566c 7a7088 9a90a8"), belly=r("6a6078 847a92 a096ac c0b8ca"), horn=r("4a2a8c 6e44bc 9a70e4 d0b4ff"),
             sail=r("3a3644 4e4a5a 666274 847f92"), mark=r("3c3648 4e475c 625a72"), glow=r("a45cff cc9cff f6ecff"), eye="c890ff"),
    ],
    "twinreed": [
        dict(name="apricot", hide=r("a8745c c08c70 d8a888 ecc8a8 f8e2cc fff6ec"), belly=r("e0ccb8 eedfd0 f8f0e6 ffffff"), horn=r("2c3a4a 44586c 6a8298 9cb4c6"),
             sail=r("8a4434 b0604a d08c70 f0bca0"), mark=r("2a4a66 3c6688 5c8cb0"), glow=r("6cc8ff b0e8ff f4fdff"), eye="48b8e0"),
        dict(name="slateblue", hide=r("3c5068 50667e 687f98 869cb2 a8bacc ccd8e4"), belly=r("b4c0cc cad4dc e0e8ee ffffff"), horn=r("6a4a1c 947030 c49c50 f0d08a"),
             sail=r("2c4460 405e80 5c80a4 88a8c6"), mark=r("1c2434 2a3448 3c4a62"), glow=r("ffd070 ffe8a8 fffbe8"), eye="ffc850"),
        dict(name="rosy", hide=r("b8607c d07c94 e49cae f2bcc8 fadce2 fff4f6"), belly=r("f0d0d4 f8e0e2 fff0f0 ffffff"), horn=r("241a24 40303e 685466 988298"),
             sail=r("a83c64 cc5c82 e88ca8 fcc0d0"), mark=r("4a1c34 682a4a 8c4064"), glow=r("ff8ac0 ffc0dc fff2f8"), eye="ffe070"),
    ],
}
# Whose patterns they wear.
LIKE = {"duskveil": "rimefeather", "quillcrest": "dunestrider", "emberlash": "ashmane", "cragback": "mossback", "twinreed": "rimefeather"}
