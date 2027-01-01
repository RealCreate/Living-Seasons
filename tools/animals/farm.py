"""Minecraft's own animals, made new. As large as before, so that pens and farms fit them. All shapes and skins are ours."""
import math

from build_animals import DARK, SIDES, Animal, ball, feather, legs, rgb, rnd, soft, wings
from woods import smooth_folds

PINK = ("c98f86", "d8a198", "e4b3aa")
WHITE = ("d8cfc1", "e7e0d4", "f4efe6")


# ---------------------------------------------------------------- cows

# The coat, its dark parts, its white parts, how much of it is white, and the muzzle.
COWS = {
    "cow": {
        "": (("5a3a24", "66442b", "724e33", "7f5a3c"), ("3a2517", "442c1c", "4f3422"), WHITE, .56, PINK),
        "_black": (("1d1b1c", "262324", "2f2c2d", "3a3637"), ("151314", "1c1a1b", "242122"), ("dcdad6", "e9e7e3", "f6f4f1"), .5, PINK),
        "_cream": (("b98f5e", "c79d6b", "d3ab79", "deb988"), ("8d6a43", "9b774e", "a9855a"), ("e9dfcd", "f1e9da", "f9f3e8"), .7, ("c79a88", "d6aa98", "e2bbaa")),
        "_red": (("7d3520", "8c3f27", "9b4a2f", "a95839"), ("562314", "63291a", "703121"), ("e0d6c8", "ece4d8", "f7f1e8"), .47, PINK),
    },
    "cow_cold": {
        "": (("9a5724", "ab652c", "bd7436", "cd8744"), ("6e3c18", "7d461e", "8c5226"), ("cd8744", "d9975a", "e4a86e"), 2, ("b98a7c", "c99a8b", "d7ab9c")),
        "_black": (("231f1e", "2c2726", "37312f", "433c39"), ("171413", "1e1a19", "262120"), ("433c39", "4d4542", "58504c"), 2, ("6b5b57", "786763", "86746f")),
        "_silver": (("a39b8e", "b3aa9c", "c2b9ab", "d1c9bc"), ("7d766b", "8b8478", "999185"), ("d1c9bc", "ddd6ca", "e8e2d8"), 2, ("b0948a", "bfa398", "cdb3a8")),
        "_dun": (("6d4a2c", "7c5635", "8b633f", "9a714b"), ("48301c", "543923", "61432b"), ("9a714b", "a87f58", "b68e66"), 2, ("a5806f", "b4907f", "c3a08f")),
    },
    "cow_warm": {
        "": (("6b2c1c", "7a3523", "893f2b", "984b35"), ("461b11", "522116", "5f281b"), ("c98f78", "d6a08a", "e2b29d"), 2, ("3a2a26", "46332e", "533e38")),
        "_gray": (("8d8984", "9c9893", "aba7a2", "bab6b1"), ("5a5753", "676460", "75716d"), ("c9c6c1", "d6d3cf", "e2e0dc"), 2, ("2d2a29", "383534", "444040")),
        "_speckled": (("d9cfc0", "e4dbcd", "eee6da", "f6f0e6"), ("7a3b26", "8a4630", "9a523a"), ("e9e1d4", "f2ebe0", "faf5ec"), 3, ("3a2a26", "46332e", "533e38")),
        "_sand": (("b08355", "bf9162", "cd9f70", "daae80"), ("7c5835", "8a6540", "98724b"), ("e0c8a4", "ead5b5", "f3e2c8"), 2, ("4a3830", "57433a", "655045")),
    },
    "mooshroom": {
        "": (("7f1512", "921a16", "a5201b", "b62a24"), ("560d0b", "640f0d", "731311"), ("c9c2b8", "dbd5cc", "ece7e0"), .5, ("c98f86", "d8a198", "e4b3aa")),
        "_brown": (("7a5b3e", "886848", "967553", "a4835f"), ("523b27", "5f452f", "6c5038"), ("b98e68", "c79d78", "d4ac88"), .5, ("c98f86", "d8a198", "e4b3aa")),
    },
}


def shroom(a, name, at, parent, size, turn=(0, 0, 0)):
    """A mushroom with a round cap. It grows out of the back."""
    w = size
    a.part(name + "_stem", at, parent, turn)
    a.box((at[0] - .5, at[1] - .6, at[2] - .5), (1, 2 + w // 3, 1), .2)
    y = at[1] + 1 + w // 3
    a.part(name, (at[0], y, at[2]), name + "_stem")
    a.box((at[0] - w / 2, y, at[2] - w / 2), (w, 2, w), 0)
    a.box((at[0] - w / 2 + 1, y + 1.7, at[2] - w / 2 + 1), (w - 2, 1, w - 2), .1)


def grown(folder, kind):
    cold, warm, shrooms = kind == "cow_cold", kind == "cow_warm", kind == "mooshroom"
    a = Animal(kind, 1.0, 128)
    a.part("body", (0, 16, 0))
    a.part("chest", (0, 17, -1), "body")
    a.box((-5.5, 11, -8), (11, 11, 9), .3 if cold else 0)
    a.box((-4.5, 12, -8.8), (9, 9, 2), .2 if cold else 0)
    a.box((-4, 21.4, -8), (8, 1, 9), .35 if cold else .15)
    if warm:  # the hump, and the loose skin below the neck
        a.part("hump", (0, 21.5, -5), "chest", (-8, 0, 0))
        a.box((-3, 20.6, -8.4), (6, 4, 7), .1)
        a.box((-2, 24.4, -7.2), (4, 1, 4), .2)
    a.part("rump", (0, 17, 0), "body")
    a.box((-6, 11, 0), (12, 11, 7), .05 if cold else -.25)
    a.box((-5, 12, 6), (10, 10, 4), .35 if cold else .2 if not warm else 0)
    if cold:  # long hair, down to the knees
        for side, s in SIDES:
            a.part(side + "_skirt", (5.4 * s, 15, -3.5), "chest", (0, 0, 5 * s))
            a.box((5.4 * s, 7, -8), (0, 9, 9))
            a.part(side + "_skirt_back", (6.3 * s, 15, 4), "rump", (0, 0, 4 * s))
            a.box((6.3 * s, 7.6, 0), (0, 8, 10))
        a.part("bib", (0, 15, -8.5), "chest", (6, 0, 0))
        a.box((-5, 6.6, -8.5), (10, 9, 0))
    a.part("udder", (0, 11, 5), "rump")
    a.box((-2.5, 9.4, 2.5), (5, 2, 5))
    for x in (-1.5, .5):
        a.box((x, 8.6, 3.4), (1, 1, 1), -.1)
        a.box((x, 8.6, 5.6), (1, 1, 1), -.1)
    a.part("tail", (0, 21.5, 10), "rump", (10, 0, 0))
    a.box((-.5, 14.5, 9.8), (1, 7, 1), .25 if cold else .1)
    a.part("tail_tip", (0, 14.5, 10.3), "tail")
    a.box((-1, 10.5, 9.8), (2, 4, 1), .4 if cold else .2)
    a.part("neck", (0, 19, -7), "chest", (-6, 0, 0))
    a.box((-3, 14, -11), (6, 8, 6), .5 if cold else .1)
    a.box((-1, 12, -10), (2, 3, 6), .05)
    if warm:
        a.box((0, 10.5, -11), (0, 5, 8))
    if cold:
        a.part("mane", (0, 14.6, -9), "neck", (4, 0, 0))
        a.box((-3.5, 9, -11.6), (7, 6, 0))
    a.part("head", (0, 21, -10), "neck", (12, 0, 0))
    a.box((-3.5, 17.5, -15), (7, 6, 6), .1)
    a.box((-2.5, 16.5, -18.5), (5, 5, 4), .2)
    if warm:
        a.box((-2, 23.2, -14), (4, 1, 4), .3)
    else:
        a.box((-2, 23.2, -14), (4, 1, 4), .1)
    a.part("jaw", (0, 17, -13.5), "head")
    a.box((-2, 15.5, -18), (4, 2, 5), .05)
    if cold:  # hair over the eyes
        a.part("fringe", (0, 24, -14.6), "head", (-10, 0, 0))
        a.box((-3.5, 18.6, -15.4), (7, 6, 1), .1)
        a.box((-3, 23.8, -15), (6, 1, 5), .25)
    for side, s in SIDES:
        a.part(side + "_ear", (3.5 * s, 22, -10.5), "head", (0, -18 * s, (-34 if warm else -14 if cold else 12) * s))
        a.box((3.5 * s - (0 if s > 0 else 4), 20.8, -11), (4, 2, 1), .1 if not cold else .3)
        if cold:  # long horns, out and up
            a.part(side + "_horn", (3 * s, 23.2, -11.5), "head", (0, 10 * s, 84 * s))
            a.box((3 * s - .5, 23, -12), (1, 5, 1), .3)
            a.part(side + "_horn_mid", (3 * s, 28, -11.5), side + "_horn", (24, 0, -30 * s))
            a.box((3 * s - .5, 27.7, -12), (1, 4, 1), .12)
            a.part(side + "_horn_tip", (3 * s, 31.5, -11.5), side + "_horn_mid", (0, 0, -32 * s))
            a.box((3 * s - .5, 31.3, -12), (1, 4, 1), -.1)
        elif warm:  # a lyre
            a.part(side + "_horn", (2.6 * s, 23.4, -11.5), "head", (-8, 0, 56 * s))
            a.box((2.6 * s - 1, 23, -12.5), (2, 4, 2), 0)
            a.part(side + "_horn_mid", (2.6 * s, 27, -11.5), side + "_horn", (0, 0, -40 * s))
            a.box((2.6 * s - .5, 26.6, -12), (1, 6, 1), .3)
            a.part(side + "_horn_tip", (2.6 * s, 32.3, -11.5), side + "_horn_mid", (-6, 0, -32 * s))
            a.box((2.6 * s - .5, 32, -12), (1, 4, 1), 0)
        else:
            a.part(side + "_horn", (2.8 * s, 23.3, -11.5), "head", (0, 0, 50 * s))
            a.box((2.8 * s - .5, 23, -12), (1, 3, 1), .15)
            a.part(side + "_horn_tip", (2.8 * s, 26, -11.5), side + "_horn", (22, 0, -48 * s))
            a.box((2.8 * s - .5, 25.8, -12), (1, 3, 1), -.1)
    if shrooms:
        shroom(a, "shroom_0", (1.5, 22.3, -4), "chest", 6, (4, 20, -8))
        shroom(a, "shroom_1", (-3, 22, -.5), "chest", 4, (-6, 0, 14))
        shroom(a, "shroom_2", (-.5, 22, 5.5), "rump", 6, (-8, 40, 5))
        shroom(a, "shroom_3", (1, 23.9, -12), "head", 4, (8, 0, -6))
    legs(a, "front", 3.2, 12.5, -5, (3, 7, 4), (3, 6, 3), (3, 2, 4), 5.6, 5.9, "chest", (4, 8, 6, 3, 0))
    legs(a, "hind", 3.7, 13, 6.5, (3, 7, 4), (3, 6, 3), (3, 2, 4), 6, 6.2, "rump", (4, 10, 7, 4, .3))
    a.save(folder, lambda p, skin: cow_skin(p, kind, skin), list(COWS[kind]))


def strands(p, base):
    """Hair that hangs down and ends in tips."""
    along = p.z if p.side else p.x
    lane = math.floor(along + 40)
    if p.y < base + 2.6 * rnd(lane, 3, 1, 5) + (.8 if lane % 3 == 0 else 0):
        return None
    return lane


def cow_skin(p, kind, skin):
    k = p.part
    brown, dark, white, much, muzzle = COWS[kind][skin]
    cold, warm = kind.endswith("cold"), kind.endswith("warm")
    if "shroom" in k:
        red = skin == ""
        if "stem" in k:
            return p.fur("cfc6b4", "dcd4c4", "e8e2d5")
        if p.down:
            return p.fur("b9ac96", "c8bca8")
        if red and not p.down and soft(p.x, p.y, p.z, 1.7, 21) > .66:
            return p.fur("e8e0d4", "f5f0e8")
        return p.fur("a3120f", "b81813", "cc211b") if red else p.fur("7a5a40", "8b694c", "9c795a")
    if "horn" in k:
        if "tip" in k:
            return p.fur("4b423a", "5b5146", "6b6053")
        return p.fur("cfc3a8", "ded4bb") if "mid" not in k else p.fur("b8ab92", "c9bda4")
    if k.endswith("foot"):
        return p.fur("2b241f", "3a312a")
    if k == "udder":
        return p.fur(*PINK)
    if "skirt" in k or k in ("bib", "mane"):
        lane = strands(p, {"bib": 6.6, "mane": 9}.get(k, 7 if "back" not in k else 7.6))
        return None if lane is None else p.fur(*brown, bias=(-.22 if lane % 2 else .12) + (p.y - 12) * .03)
    if k == "fringe":
        if p.front and p.y < 19.6 + 1.6 * rnd(math.floor(p.x + 40), 1, 1, 9):
            return None
        return p.fur(*brown, bias=.25 if math.floor(p.x + 40) % 2 else 0)
    if k == "jaw":
        return p.fur(*muzzle) if p.z < -16 else p.fur(*(white if not cold else brown))
    if k == "head":
        if p.z < -14.9 and p.y < 21.8:
            if p.front and math.floor(p.y) == 19 and 1 < p.ax < 2.2:
                return rgb(muzzle[0]) * .5
            if p.z < -16.6:
                return p.fur(*muzzle)
            return p.fur(*(white if much < 1 or warm else brown))
        if p.side and math.floor(p.y) == 20 and math.floor(p.z) in (-14, -13):
            return DARK if math.floor(p.z) == -14 else rgb("2b1b12")
        if p.side and math.floor(p.y) == 21 and math.floor(p.z) in (-14, -13):
            return p.fur(*dark)
        if much < 1 and (p.front or p.up) and p.ax < 1.6 - .3 * p.c:
            return p.fur(*white)
        return p.fur(*brown)
    if "ear" in k:
        return p.fur(*PINK) if p.front and 4.2 < p.ax < 6.6 and p.y > 21.5 else p.fur(*dark)
    if k == "tail_tip":
        return p.fur(*dark, bias=-.1)
    leg = ("front" in k or "hind" in k) and p.y < 12
    if much == 3:  # speckled: dark flecks, close together on the flanks
        n = soft(p.x, p.y, p.z, 1.5, 31)
        if leg:
            return p.fur(*(dark if p.y < 4 else brown))
        return p.fur(*dark) if n > .7 - .12 * (k == "neck") else p.fur(*brown)
    if leg:
        if much < 1:
            return p.fur(*(white if p.y < 3 + 3.5 * p.c else brown), bias=(p.y - 9) * .03)
        return p.fur(*(dark if p.y < (5 if warm else 2.5) + 2 * p.c else brown), bias=(p.y - 9) * .03)
    if warm:
        if p.down:
            return p.fur(*white)
        if k == "hump" or p.up and p.ax < 1.2:
            return p.fur(*dark)
        return p.fur(*brown, bias=(p.y - 17) * .04)
    if cold:
        lane = math.floor((p.z if p.side else p.x) + 40)
        return p.fur(*brown, bias=(p.y - 17) * .03 + (-.12 if lane % 2 else .12) + (-.25 if p.up and p.ax < 1.2 else 0))
    patch = soft(p.x if not p.side else p.x * .4, p.y, p.z, 5.2, 11 + len(skin))
    if (patch > much and p.z > -6 and (k in ("chest", "rump") or "haunch" in k and p.y > 11)) or p.down:
        return p.fur(*white)
    return p.fur(*brown, bias=(p.y - 17) * .03)


def young(folder, kind):
    """Big head, long legs, no horns yet."""
    cold, warm, shrooms = kind.endswith("cold"), kind.endswith("warm"), kind == "calf_mooshroom"
    of = "mooshroom" if shrooms else "cow" + kind[4:]
    a = Animal(kind, .62, 128)
    a.part("body", (0, 15.5, 0))
    a.part("chest", (0, 16, -1), "body")
    a.box((-4, 11.6, -7), (8, 9, 8), .35 if cold else .05)
    a.part("rump", (0, 16, 0), "body")
    a.box((-4, 11.8, 0), (8, 9, 8), .45 if cold else .2)
    if cold:
        for side, s in SIDES:
            a.part(side + "_skirt", (4.5 * s, 13, 0), "body", (0, 0, 6 * s))
            a.box((4.5 * s, 9.4, -7), (0, 4, 15))
    a.part("tail", (0, 20, 8), "rump", (12, 0, 0))
    a.box((-.5, 14.5, 7.8), (1, 6, 1), .1)
    a.part("tail_tip", (0, 14.5, 8.3), "tail")
    a.box((-.5, 12, 7.8), (1, 3, 1), .35)
    a.part("neck", (0, 18, -6), "chest", (-4, 0, 0))
    a.box((-2.5, 15, -10), (5, 8, 5), .35 if cold else .1)
    a.part("head", (0, 21.5, -9), "neck", (8, 0, 0))
    a.box((-4, 17.6, -14.4), (8, 7, 7), .1 if not cold else .25)
    a.box((-2.5, 17, -17), (5, 4, 3), .1)
    if cold:
        a.box((-2.5, 24.3, -14), (5, 1, 4), .5)
    a.part("jaw", (0, 17.4, -13), "head")
    a.box((-2, 16.2, -16.6), (4, 1, 4), .1)
    for side, s in SIDES:
        a.part(side + "_ear", (3.9 * s, 22.6, -9.5), "head", (0, -18 * s, (-30 if warm else 4) * s))
        a.box((3.9 * s - (0 if s > 0 else 4), 21.4, -10), (4, 2, 1), .25)
    if shrooms:
        shroom(a, "shroom_0", (0, 20.6, -2.6), "chest", 4, (4, 20, -8))
        shroom(a, "shroom_1", (.5, 20.8, 4), "rump", 4, (-8, 40, 5))
    legs(a, "front", 2.5, 12.5, -4.6, (3, 7, 3), (2, 6, 2), (3, 2, 3), 5.6, 5.9, "chest", (3, 7, 5, 2, 0))
    legs(a, "hind", 2.5, 13, 5, (3, 7, 3), (2, 6, 2), (3, 2, 3), 6, 6.2, "rump", (3, 8, 6, 3, .3))

    def paint(p, skin):
        brown, dark, white, much, muzzle = COWS[of][skin]
        k = p.part
        if k == "head":
            if p.z < -14.3 and p.y < 21.2:
                if p.front and math.floor(p.y) == 19 and 1 < p.ax < 2.2:
                    return rgb(muzzle[0]) * .5
                return p.fur(*muzzle) if p.z < -15.9 else p.fur(*(white if much < 1 or warm else brown))
            if p.side and math.floor(p.y - .6) in (20, 21) and math.floor(p.z - .6) in (-14, -13):
                return rgb("e9eef2") if math.floor(p.y - .6) == 21 and math.floor(p.z - .6) == -13 else DARK
            if much < 1 and (p.front or p.up) and p.ax < 1.6 - .3 * p.c:
                return p.fur(*white)
            return p.fur(*brown, bias=.12)
        if "ear" in k:
            return p.fur(*PINK) if p.front and 4.6 < p.ax < 7 and p.y > 22 else p.fur(*dark)
        if "skirt" in k:
            lane = strands(p, 9.4)
            return None if lane is None else p.fur(*brown, bias=-.2 if lane % 2 else .15)
        if k == "jaw":
            return p.fur(*muzzle) if p.z < -15 else p.fur(*white if not cold else brown)
        c = cow_skin(p, of, skin)
        return c if c is None else c + 8
    a.save(folder, paint, list(COWS[of]))


def cow(folder): grown(folder, "cow")
def cow_cold(folder): grown(folder, "cow_cold")
def cow_warm(folder): grown(folder, "cow_warm")
def mooshroom(folder): grown(folder, "mooshroom")
def calf(folder): young(folder, "calf")
def calf_cold(folder): young(folder, "calf_cold")
def calf_warm(folder): young(folder, "calf_warm")
def calf_mooshroom(folder): young(folder, "calf_mooshroom")


# ---------------------------------------------------------------- chickens

# The breast, the back, the wings, the tail, the neck, the legs.
CHICKENS = {
    "chicken": {
        "": (("dedbd4", "e9e7e1", "f3f1ec", "fcfbf8"),) * 5 + (("c98f2c", "d9a03a", "e6b04b"),),
        "_brown": (("9a5a30", "aa683a", "b97746", "c78755"), ("7a3f20", "8a4a27", "995630"), ("6b361b", "7b4122", "8b4d2b"), ("2c211c", "382a23", "45352c"), ("a9622f", "b9723a", "c98449"), ("c98f2c", "d9a03a", "e6b04b")),
        "_black": (("1b1c20", "23252a", "2c2e34", "363940"), ("1a2426", "223032", "2b3d3f"), ("171a1d", "1f2428", "283035"), ("15211f", "1c2e2b", "254039"), ("1f2125", "282a30", "32353c"), ("5d5a52", "6c6960", "7b776d")),
        "_speckled": (("8f9196", "a3a5a9", "b7b9bc", "cbccce"), ("6f7177", "83858a", "97999d"), ("66686e", "7b7d82", "909296"), ("55575d", "6a6c72", "808287"), ("a3a5a9", "b7b9bc", "cbccce"), ("c98f2c", "d9a03a", "e6b04b")),
    },
    "chicken_cold": {
        "": (("6d6a84", "7b7893", "8a87a2", "9a97b1"), ("54516a", "615e78", "6e6b86"), ("4c4961", "585570", "66637e"), ("43405a", "4f4c68", "5c5976"), ("5b5872", "686580", "76738e"), ("b98a76", "c99a86", "d8aa96")),
        "_buff": (("c9964f", "d6a55e", "e2b46f", "ecc382"), ("b27f3d", "c08d49", "cd9b57"), ("a67436", "b58242", "c3904f"), ("7d5628", "8d6431", "9c723c"), ("d0a058", "ddae67", "e8bd79"), ("c9a03a", "d8b04b", "e5c05e")),
        "_white": (("d9dbe0", "e5e7eb", "f0f1f4", "fafafc"),) * 5 + (("7d8698", "8c95a7", "9ba4b5"),),
        "_dark": (("5b4634", "69523d", "775f48", "856d54"), ("3a2b20", "463528", "523f30"), ("33261c", "3f2f23", "4b392b"), ("231b16", "2d231c", "382c23"), ("8a6a44", "997851", "a8865e"), ("c98f2c", "d9a03a", "e6b04b")),
    },
    "chicken_warm": {
        "": (("dd9b45", "e9ab55", "f3bc68", "fbcd7e"), ("c97c2e", "d78b3a", "e49a48"), ("b9682a", "c87735", "d68743"), ("3b2a22", "49352b", "584135"), ("eab058", "f3c06b", "fbd082"), ("a3623e", "b3714b", "c38159")),
        "_red": (("5a2417", "692b1c", "783323", "873d2c"), ("7f2a17", "93331d", "a73d24"), ("32302f", "3e3b39", "4b4745"), ("16292a", "1e3a39", "274c49"), ("c8701f", "d8812b", "e6933a"), ("7d756a", "8c8478", "9b9387")),
        "_dark": (("2a2220", "352b28", "413531", "4d403b"), ("5a3320", "693d28", "784831"), ("23201f", "2d2928", "383332"), ("182423", "213331", "2b4340"), ("a8642a", "b87436", "c78544"), ("57524b", "666058", "757066")),
        "_cream": (("e0d0b0", "eaddc0", "f3e9d0", "faf3e0"), ("cdb48c", "d9c29b", "e4d0ab"), ("b99b70", "c8aa7e", "d6b98e"), ("8b6a48", "9a7854", "a98661"), ("e5cfa2", "efdcb3", "f7e8c5"), ("c98f2c", "d9a03a", "e6b04b")),
    },
}
RED = ("a81d18", "bf2520", "d43029")


def hen(folder, kind):
    cold, warm = kind.endswith("cold"), kind.endswith("warm")
    a = Animal(kind, 1.0, 64)
    g = .45 if cold else -.1 if warm else .1
    a.part("body", (0, 7.4, 0), turn=(-10 if not warm else -18, 0, 0))
    a.box((-3, 4.2, -3.4), (6, 6, 7), g)
    a.box((-3, 4.7, -4.4), (6, 5, 2), g - .05)
    a.box((-2, 5.2, -5), (4, 4, 1), g)
    a.box((-2.5, 5.2, 3), (5, 5, 1), g)
    a.box((-2, 6, 4), (4, 4, 1), g)
    a.box((-1.5, 6.8, 5), (3, 3, 1), g)
    a.part("tail", (0, 9, 4.6), "body", (24 if not warm else 14, 0, 0))
    if warm:  # long feathers in an arch
        for i, (x, turn) in enumerate(((-.9, -10), (0, 0), (.9, 10))):
            a.part(f"plume_{i}", (x, 9.4, 4.8), "tail", (-2 - 8 * (i % 2), turn, 0))
            a.box((x - .5, 9, 4.6), (1, 2, 5), .02 * i)
            a.part(f"plume_tip_{i}", (x, 10, 9.4), f"plume_{i}", (-52, 0, 0))
            a.box((x - .5, 9, 9), (1, 2, 5), -.06 + .02 * i)
    else:
        for i, (x, turn) in enumerate(((-1, -13), (0, 0), (1, 13))):
            a.part(f"plume_{i}", (x, 9, 4.6), "tail", (12 - 6 * (i % 2), turn, 0))
            a.box((x - .5, 8, 4.4), (1, 4, 4), .3 if cold else .05 * i)
    a.part("neck", (0, 9, -3.4), "body", (14 if not warm else 20, 0, 0))
    a.box((-1.5, 8, -5), (3, 5, 3), .45 if cold else .15)
    a.part("head", (0, 12.6, -3.6), "neck", (-4 if not warm else -2, 0, 0))
    a.box((-1.5, 11.8, -5.6), (3, 3, 3), .1)
    a.part("beak", (0, 13, -5.6), "head", (6, 0, 0))
    a.box((-.5, 12.7, -7.3), (1, 1, 2), .1)
    a.part("jaw", (0, 12.6, -5.5), "head", (8, 0, 0))
    a.box((-.5, 12.1, -6.9), (1, 1, 2), -.14)
    a.part("comb", (0, 14.7, -4.6), "head", (0, 0, 14 if warm else 0))
    if cold:
        a.box((-.5, 14.4, -5.6), (1, 1, 2), -.1)
        ball(a, "tuft", 1.6, (0, 15.2, -3.5), "head", (.9, .8, .9), 1)
    else:
        n = 0
        a.box((-.5, 14.4, -5.8), (1, 1 + n, 4), -.1)
        for i in range(3):
            a.box((-.5, 15.2 + n, -5.7 + i * 1.35), (1, 1 + (i == 1 and warm), 1), -.12)
    for side, s in SIDES:
        a.part(side + "_wattle", (.55 * s, 12.2, -5.4), "head", (0, 0, 8 * s))
        a.box((.55 * s - .5, 10.5 + .4 * cold, -5.9), (1, 2, 1), -.15)
    wings(a, 2.9, 9.4, -2.6, (4, 4, 3), (5, 5, 4), fold=((2.9 + g, 5.6, -2.8), (4, 5)))
    for part in a.parts:  # a shut wing that runs out into a tip
        if part["name"].endswith("_fold"):
            last = part["boxes"].pop()
            a.boxes = [b for b in a.boxes if b[0] is not last]
            s = 1 if part["name"][0] == "l" else -1
            x = (2.9 + g) * s - (0 if s > 0 else 1)
            o = a.pivots[part["name"]]
            for at, size, grow in (((x, 6.6, 2), (1, 3, 2), 0), ((x, 7.6, 3.8), (1, 2, 2), -.06)):
                b = {"from": [round(at[0] - o[0], 3), round(o[1] - at[1] - size[1], 3), round(at[2] - o[2], 3)], "size": list(size), "grow": grow}
                part["boxes"].append(b)
                a.boxes.append((b, part["name"], at))
    for side, s in SIDES:
        x = 1.5 * s
        a.part(side + "_leg", (x, 5, .6), "body", (10 if not warm else 18, 0, 0))
        a.box((x - 1, 3.2, -.4), (2, 2, 2), .35 if cold else .1)
        a.part(side + "_shin", (x, 3.4, .6), side + "_leg")
        a.box((x - .5, .6, .1), (1, 3, 1), .25 if cold else -.1)
        a.part(side + "_foot", (x, .5, .6), side + "_shin")
        a.box((x - 1.5, 0, -1.8), (3, 1, 3), -.2)
        if cold:  # slippers
            a.part(side + "_slipper", (x, .5, .6), side + "_foot")
            a.box((x - 1, .2, -1), (2, 1, 2), .35)

    def paint(p, skin):
        breast, back, wing, tail, neck, shanks = CHICKENS[kind][skin]
        k = p.part

        def coat(ramp, bias=0.0):
            c = p.fur(*ramp, bias=bias)
            if skin == "_speckled":  # soft flecks, no rows
                n = soft(p.x, p.y, p.z, 1.1, 77)
                return rgb("3e4046") * .6 + c * .4 if n > .66 else rgb("e6e7e9") * .5 + c * .5 if n < .33 else c
            return c
        if k in ("comb",) or "wattle" in k:
            return p.fur(*RED) if not (cold and skin == "") else p.fur("8f2430", "a32c39", "b73644")
        if k in ("beak", "jaw"):
            return p.fur("d9a441", "e7b453") if sum(rgb(shanks[1])) > 400 else p.fur("7a7466", "8a8475")
        if "foot" in k:
            return p.fur(*shanks)
        if "shin" in k and not cold:
            return p.fur(*shanks)
        if "shin" in k or "slipper" in k:
            return coat(breast, -.1)
        if k == "head":
            y, z = math.floor(p.y - 11.8), math.floor(p.z + 5.6)
            if p.side and y == 1 and z == 1:
                return DARK
            if p.side and y == 1 and z == 0 or p.side and y == 0 and z == 1:
                return p.fur(*RED) if not cold else p.fur("8a4a54", "9a5661")
            if p.side and y == 0 and z == 2:
                return p.fur("e8e0d2", "f4eee3")  # the ear lobe
            return coat(neck, .1)
        if k == "tuft":
            return coat(neck, .15 if p.up else -.05)
        if k == "neck":
            if warm and not p.front and skin != "" and math.floor(p.x * 2 + p.z * 2 + 40) % 2:
                return coat(neck, .3)
            return coat(neck)
        if "plume" in k:
            return coat(tail, .2 if "tip" in k else 0)
        if "fold" in k:
            return coat(wing, .3 if p.r > .75 else -.12 if p.y < 6.4 else 0)
        if "wing" in k:
            return coat(wing) if p.z < -1.2 else feather(p, wing, -2, 5 if "tip" not in k else 4)
        if "leg" in k:
            return coat(breast, -.1)
        if p.up or p.y > 9.2:
            return coat(back)
        return coat(breast, (p.y - 7) * .05)
    a.save(folder, paint, list(CHICKENS[kind]))


def chicken(folder): hen(folder, "chicken")
def chicken_cold(folder): hen(folder, "chicken_cold")
def chicken_warm(folder): hen(folder, "chicken_warm")


ALL = (cow, cow_cold, cow_warm, mooshroom, calf, calf_cold, calf_warm, calf_mooshroom, chicken, chicken_cold, chicken_warm)
