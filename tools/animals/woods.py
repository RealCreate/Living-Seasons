"""The animals of the mountains and woods. Used by build_animals.py, and written in the same way."""
import math

from build_animals import DARK, SIDES, Animal, feather, legs, rgb, rnd, soft, wings
from sea import block


def smooth_folds(a):
    """A bird that sits upright needs no step at the top of its shut wing."""
    for p in a.parts:
        if p["name"].endswith("_fold"):
            last = p["boxes"].pop()
            a.boxes = [b for b in a.boxes if b[0] is not last]


# ---------------------------------------------------------------- eagle

def eagle(folder):
    a = Animal("eagle", .84)
    a.part("body", (0, 11, 0), turn=(24, 0, 0))
    a.box((-4, 5, -4), (8, 11, 8), .1)
    a.box((-3.5, 15, -3.6), (7, 3, 6), 0)
    a.box((-3, 3.4, -1), (6, 4, 6), .05)
    a.part("neck", (0, 17, -.6), "body", (-14, 0, 0))
    a.box((-2.5, 15.6, -3.4), (5, 5, 5), .15)
    a.part("head", (0, 19.6, -.8), "neck", (-10, 0, 0))
    a.box((-2.5, 19, -4.4), (5, 5, 6), .05)
    a.box((-2, 23.6, -3.4), (4, 1, 4), 0)
    for side, s in SIDES:
        a.part(side + "_brow", (2.2 * s, 22.2, -3.4), "head", (10, 0, 6 * s))
        a.box((2.2 * s - .5, 21.8, -4.9), (1, 1, 3), .1)
    a.part("beak", (0, 21, -4.4), "head", (6, 0, 0))
    a.box((-1, 20, -6.8), (2, 2, 3), .1)
    a.part("beak_tip", (0, 21.4, -6.6), "beak", (30, 0, 0))
    a.box((-.5, 19, -7.6), (1, 3, 1), .2)
    a.part("jaw", (0, 20, -4.4), "head", (4, 0, 0))
    a.box((-1, 19.2, -6.2), (2, 1, 2), -.15)
    a.part("tail", (0, 5, 3), "body", (-72, 0, 0))
    a.box((-3, 4.5, 3), (6, 1, 5), .1)
    a.box((-4, 5, 7), (8, 0, 6), 0)
    a.part("shoulders", (0, 15, -2), "body")  # turned against the body in the air, so that the wings lie flat
    wings(a, 4, 15, -2, (9, 11, 12), (9, 9, 8), "shoulders", fold=((4, 3.6, -3.4), (13, 8)))
    smooth_folds(a)
    for side, s in SIDES:
        for i in range(5):  # the long fingers at the tip of the wing
            x, z = (36 + .2 * i) * s, -2.4 + i * 1.9
            a.part(f"{side}_finger_{i}", (x, 15, z), f"{side}_wing_tip", (0, s * (20 - 13 * i), 0))
            a.box((x - (0 if s > 0 else 7), 15, z - 1), (7, 0, 2), 0)
        a.part(side + "_leg", (2.2 * s, 6.4, 2), "body", (-24, 0, 0))
        a.box((2.2 * s - 1.5, 2.2, .1), (3, 5, 4), .1)
        a.box((2.2 * s - .5, .8, 1.6), (1, 2, 1), .2)
        a.part(side + "_foot", (2.2 * s, 1, 2), side + "_leg")
        a.box((2.2 * s - 1.5, 0, -1), (3, 1, 4), 0)
        a.box((2.2 * s - 1.5, 0, -2), (3, 1, 1), -.2)
    a.part("fish", (0, .4, .2), "left_foot")
    a.box((-5.4, -2, -3), (2, 3, 7), .1)
    a.box((-4.4, -1.6, 3.9), (0, 3, 3), 0)
    yellow, horn = ("d99a1c", "e8ad2a", "f3c03c"), ("2b2724", "3a3531")
    # The body, the head and neck, the tail, the long feathers, the beak, the eye.
    coats = {
        "": (("3f2918", "4b321e", "583c26", "65472f"), ("8a5a28", "a06b32", "b67e3f", "c8924f"), ("4b3522", "5b422c"), ("2b1c12", "372518"), horn, "c98a2c"),
        "_bald": (("2c1c13", "362419", "412c1f", "4c3526"), ("e6e0d6", "f0ebe3", "f9f6f0", "ffffff"), ("e9e4db", "fbf9f5"), ("1e130d", "281b13"), yellow, "f0cf55"),
        "_sea": (("5b4a3a", "685644", "76634f", "84715b"), ("a39580", "b3a590", "c2b5a1", "d0c4b1"), ("e6e1d7", "f6f3ec"), ("3a2e25", "473a2f"), ("e3c76a", "edd47d", "f5e092"), "ecd37c"),
        "_white": (("d9d3c8", "e4dfd6", "eeeae3", "f8f5f0"), ("ece6da", "f4efe6", "fbf8f2", "ffffff"), ("ded8cd", "eeeae2"), ("b9b0a2", "c8c0b3"), ("d9b9a0", "e4c8b2"), "7fb6d6"),
    }

    def paint(p, skin):
        body, head, tail, long, beak, eye = coats[skin]
        k = p.part
        if k == "fish":
            return p.fur("6d889b", "7d98ab") if p.y > -.4 else p.fur("cfdbe2", "e4ecf0")
        if k == "beak":
            return p.fur("dca528", "e9b53a") if p.z > -4.9 else p.fur(*beak)
        if k in ("beak_tip", "jaw"):
            return p.fur(*(beak if skin != "" else ("1a1817", "242120")))
        if "brow" in k:
            return p.fur(*head, bias=-.3)
        if k == "head":
            if p.side and math.floor(p.y) == 21 and math.floor(p.z) in (-5, -4):
                return DARK if math.floor(p.z) == -5 else rgb(eye)
            return p.fur(*head, bias=.25 if p.back and p.r > .5 else 0)
        if k == "neck":
            return p.fur(*head, bias=-.1) if p.y > 16.6 + 1.4 * p.c else p.fur(*body)
        if "foot" in k:
            return p.fur("1a1614", "26211e") if p.z < -1 else p.fur("d99a1c", "e8ad2a")
        if "leg" in k:
            return p.fur("d99a1c", "e8ad2a") if p.y < 2.2 else p.fur(*(body if skin != "" else ("6a4a2c", "7b5836")), bias=.15 if p.r > .7 else -.1)
        if k == "tail":
            c = feather(p, tail, 3, 10)
            return c * .55 if c is not None and skin == "" and p.z > 11 else c
        if "finger" in k:
            return None if p.ax > 42 and math.floor(p.z * 2) % 2 else p.fur(*long)
        if "wing" in k:
            if p.z < -.8 or p.n[1] and p.z < 1.4:
                return p.fur(*body)
            c = feather(p, long if p.z > 3 else body, -1, 9 if k.endswith("wing_mid") or k.endswith("_wing") else 8)
            if c is not None and p.down and 1.5 < p.z < 5 and skin == "":  # pale below
                return p.fur("7d6a55", "8d7962", "9c8871")
            return c
        if "fold" in k:
            if p.y < 7 or p.z > 3.4:
                return p.fur(*long)
            return p.fur(*body, bias=.3 if p.r > .68 else -.1)
        if p.y > 16.5 and (p.back or p.up) and skin == "":
            return p.fur(*head, bias=-.25)
        return p.fur(*body, bias=.25 if p.r > .72 else -.08)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- woodpecker

def woodpecker(folder):
    a = Animal("woodpecker", .46)
    a.part("body", (0, 7, 0), turn=(30, 0, 0))
    a.box((-3, 2.6, -3.4), (6, 9, 7), 0)
    a.box((-2.5, 1, -2), (5, 2, 5), .05)
    a.part("head", (0, 11.4, -1), "body", (-28, 0, 0))
    a.box((-2.5, 10.6, -4), (5, 5, 6), .05)
    a.part("crest", (0, 15, -1.6), "head", (-14, 0, 0))
    a.box((-1, 14.6, -3.4), (2, 2, 5), .1)
    a.box((-.5, 16, -1), (1, 1, 4), .1)
    a.part("beak", (0, 12.6, -4), "head")
    a.box((-.5, 12.3, -9), (1, 1, 5), .05)
    a.part("jaw", (0, 11.8, -4), "head")
    a.box((-.5, 11.4, -8.4), (1, 1, 5), 0)
    a.part("tail", (0, 2, 3), "body", (-74, 0, 0))
    a.box((-1.5, 1.5, 2), (3, 1, 5), .05)
    a.box((-1, 1.6, 7), (2, 1, 2), -.05)
    a.part("shoulders", (0, 10.4, -1.6), "body")
    wings(a, 3, 10.4, -1.6, (5, 6, 6), (6, 6, 5), "shoulders", fold=((3, 1.4, -2.6), (10, 6)))
    smooth_folds(a)
    for side, s in SIDES:
        a.part(side + "_leg", (1.5 * s, 3.4, 1), "body", (-30, 0, 0))
        a.box((1.5 * s - .5, .6, .5), (1, 3, 1), .15)
        a.part(side + "_foot", (1.5 * s, .5, 1), side + "_leg")
        a.box((1.5 * s - 1, 0, -1), (2, 1, 4), -.15)
    black, white = ("131318", "1b1b21", "24242b"), ("e4dfd4", "efebe2", "faf7f0")
    red = ("b31d1b", "c92823", "dc3a2f")
    # Back, wings, belly, face, cap, and the patch below the tail.
    coats = {"": (black, black, ("d8cbb2", "e3d8c2", "eee5d3"), white, black, red), "_green": (("5c7a2c", "6a8a35", "789a40"), ("4a5a26", "566830", "63763a"), ("b7bd94", "c4caa3", "d1d6b3"), ("9aa67c", "a8b38a"), red, ("b7bd94", "c4caa3")),
             "_pileated": (black, black, black, white, red, black), "_redhead": (("1b2338", "232c44", "2c3650"), ("1b2338", "232c44", "2c3650"), white, red, red, white)}

    def paint(p, skin):
        back, wing, belly, face, cap, below = coats[skin]
        k = p.part
        if k == "crest":
            return p.fur(*red) if skin == "_pileated" else p.fur(*cap) if p.y < 15.6 and p.z < 1 and skin != "" else None
        if k in ("beak", "jaw"):
            return p.fur("4a4a50", "5a5a60") if skin != "_redhead" else p.fur("8b98a8", "9ba8b6")
        if "foot" in k or "leg" in k:
            return p.fur("6b6a66", "7a7974")
        if k == "head":
            y, z = math.floor(p.y), math.floor(p.z)
            if p.side and y == 13 and z == -3:
                return DARK if skin in ("", "_redhead") else rgb("f2ecd8")
            if skin == "_redhead":
                return p.fur(*red)
            if skin == "_green":
                if p.up or p.y > 14.2:
                    return p.fur(*red)
                if p.side and y in (12, 13) and z < -1:
                    return p.fur("16170f", "212316")
                if p.side and y == 11 and z < 0:
                    return p.fur("16170f", "b02420")
                return p.fur(*face) if p.y < 12.6 else p.fur(*back)
            if p.up or p.y > 14.4:
                return p.fur(*cap)
            if skin == "_pileated":
                return p.fur(*red) if p.side and y == 11 and z < -1 else p.fur(*face) if p.side and (y == 12 or y == 14 and z > -3) or p.down and p.z < -2 else p.fur(*black)
            if p.back:
                return p.fur(*red) if p.y > 12.6 else p.fur(*black)
            if p.side and (y == 11 and z > -4 or z == 1 and y < 13):
                return p.fur(*black)
            return p.fur(*face) if p.y < 14 else p.fur(*black)
        if k == "tail":
            return p.fur(*(back if skin != "_green" else wing)) if p.ax < 1.1 or skin in ("_pileated", "_redhead") else p.fur(*white)
        if "fold" in k or "wing" in k:
            if "fold" in k:
                u, v = p.z + 2.6, 11.4 - p.y
                if skin == "" and (v < 5 and 1 < u < 3.2):  # the long white patch at the shoulder
                    return p.fur(*white)
                if skin == "_redhead" and v > 5:
                    return p.fur(*white)
                if skin == "" and v > 5 and (math.floor(v) % 2 == 0 and math.floor(u + v) % 3 == 0):
                    return p.fur(*white)
                if skin == "_green" and v > 7 and math.floor(u + v) % 3 == 0:
                    return p.fur("d9d6b4", "e6e3c6")
                return p.fur(*(back if v < 6 else wing))
            if p.z < .2 and not p.down:
                return p.fur(*back)
            c = feather(p, wing, -.6, 6 if "tip" not in k else 5)
            if c is None:
                return c
            if skin == "_redhead" and "tip" not in k and p.z > 1 or skin == "_pileated" and p.down and p.z < 2:
                return p.fur(*white)
            return p.fur(*white) if skin in ("", "_green") and math.floor(p.ax) % 3 == 0 and math.floor(p.z + 40) % 2 and p.z > .6 else c
        if p.front or p.down or p.side and p.z < -1.4:
            if p.y < 4.4 + p.c:
                return p.fur(*below)
            return p.fur(*belly)
        return p.fur(*back)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- badger

def badger(folder):
    coats = {
        "": (("6f6a66", "7e7975", "8f8a86", "a29d98"), ("1a1718", "231f20", "2d2829"), ("e5e0d8", "efebe4", "f9f6f1")),
        "_brown": (("8a6a4a", "987757", "a78666", "b89878"), ("3f2a1c", "4b3323", "573d2b"), ("e9dcc6", "f1e6d3", "f8f0e0")),
        "_honey": (("d2ccc2", "ddd8cf", "e8e4dc", "f3f0ea"), ("151314", "1d1a1b", "262223"), ("d2ccc2", "e2ddd4", "f0ece5")),
        "_white": (("dcd6ca", "e7e2d8", "f1ede5", "faf8f3"), ("c9bba8", "d5c8b6", "e0d5c5"), ("f2eee7", "f9f6f1", "ffffff")),
    }
    for name in ("badger", "badger_cub"):
        cub = name == "badger_cub"
        a = Animal(name, .46 if cub else .82)
        a.part("body", (0, 8, 0))
        a.part("chest", (0, 8, -1), "body")
        block(a, -8, 0, 9, 3, 12, 1, 0)
        a.part("rump", (0, 8, 0), "body")
        block(a, -1, 9, 10, 2.8, 12.6, 1, 0)
        a.box((-3.5, 4, 8.6), (7, 7, 2), .05)
        a.part("tail", (0, 9, 10), "rump", (-34, 0, 0))
        a.box((-1.5, 7.6, 9.6), (3, 3, 5), .05)
        a.part("neck", (0, 8, -7.4), "chest", (10, 0, 0))
        a.box((-3.5, 4.2, -11), (7, 7, 5), .05)
        a.part("head", (0, 8, -10.4), "neck", (-4, 0, 0))
        a.box((-3, 5, -15), (6, 6, 5), .05)
        a.box((-2, 5, -18), (4, 4, 3), .1)
        a.box((-1.5, 5.4, -20), (3, 3, 2), 0)
        a.part("jaw", (0, 5.4, -14), "head")
        a.box((-1.5, 4, -19), (3, 1, 5), .1)
        for side, s in SIDES:
            a.part(side + "_ear", (2.5 * s, 10.6, -11.6), "head", (0, 0, 22 * s))
            a.box((2.5 * s - 1, 10.2, -12), (2, 2, 1), .1)
        legs(a, "front", 3, 5.6, -5.4, (3, 4, 4), (3, 3, 3), (3, 1, 5), 2.5, 2.5, "chest")
        legs(a, "hind", 3.1, 5.8, 5.6, (4, 4, 5), (3, 3, 3), (3, 1, 4), 2.6, 2.6, "rump")

        def paint(p, skin):
            coat, dark, pale = coats[skin]
            k = p.part
            honey = skin == "_honey"
            if "foot" in k:
                return p.fur("c9bca6", "d8ccb7") if p.front and math.floor(p.x * 1 + 40) % 2 == 0 else p.fur(*dark)
            if k in ("head", "jaw"):
                if p.z < -19.2 and p.y > 6.6 or p.front and p.z < -19.5 and p.y > 6.2:
                    return p.fur("171314", "241f20") if skin != "_white" else p.fur("c9908a", "d6a19a")
                if honey:
                    return p.fur(*pale) if p.up or p.y > 9.4 else p.fur(*dark)
                if p.side and math.floor(p.y) == 8 and math.floor(p.z) == -15:
                    return DARK if skin in ("_brown", "_white") else rgb("6b4a30")
                if k == "jaw" or p.down:
                    return p.fur(*dark) if p.z > -16 else p.fur(*pale)
                # One black band over each eye, and white between them and on the cheeks.
                band = p.up and 1 < p.ax < 2.7 or p.side and p.y > 7.2 or p.front and 1 < p.ax and p.y > 7.4
                return p.fur(*dark) if band and p.z > -18.6 else p.fur(*pale)
            if k.endswith("_ear"):
                return p.fur(*pale) if p.y > 11.4 or honey else p.fur(*dark)
            if "front" in k or "hind" in k:
                return p.fur(*dark)
            if k == "tail":
                return p.fur(*pale) if p.z > 12 or honey else p.fur(*coat)
            if honey:
                return p.fur(*coat) if p.y > 8.8 + p.c else p.fur(*dark)
            if k == "neck":
                return p.fur(*dark) if p.down or p.y < 6.6 else p.fur(*coat) if not (p.up and p.ax < 1.2) else p.fur(*pale)
            if p.down or p.y < 4.6 + 1.4 * p.c:
                return p.fur(*dark)
            return p.fur(*coat, bias=(.28 if p.r > .7 else -.1) + (p.y - 9) * .03)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- raccoon

def raccoon(folder):
    coats = {
        "": (("5c5854", "6b6762", "7b7671", "8f8a84"), ("1b191b", "252325", "302d2f"), ("cfcac0", "dcd8cf", "e9e6df")),
        "_dark": (("2f2b2b", "3a3535", "464040", "534c4b"), ("121012", "1a181a", "222022"), ("a39b91", "b1a99f", "bfb8ae")),
        "_red": (("8f5630", "a0643a", "b17347", "c28656"), ("43251a", "512e20", "5f3828"), ("ecd9bd", "f3e4cc", "f9eedb")),
        "_white": (("ddd7cc", "e8e3da", "f2eee7", "fbf9f5"), ("c7b9a5", "d3c6b3", "ddd2c1"), ("f4f0e9", "faf8f3", "ffffff")),
    }
    a = Animal("raccoon", .72)
    a.part("body", (0, 8, 0), turn=(4, 0, 0))
    a.part("chest", (0, 8, -1), "body")
    block(a, -7, 0, 7, 4, 11.6, 1, 0)
    a.part("rump", (0, 8, 0), "body")
    block(a, -1, 7, 8, 3.8, 12.8, 1, 0)
    a.box((-3, 5, 6.6), (6, 7, 2), .05)
    parent = "rump"
    for i, (w, n, turn) in enumerate(((3, 4, -34), (4, 5, 12), (4, 5, 12), (3, 4, 10))):
        z = 8 + [0, 3.6, 8.2, 12.8][i]
        a.part(f"tail_{i}", (0, 10, z), parent, (turn, 0, 0))
        a.box((-w / 2, 10 - w / 2, z - .4), (w, w, n), [.1, .15, .1, 0][i])
        parent = f"tail_{i}"
    a.part("neck", (0, 9, -6.4), "chest", (-8, 0, 0))
    a.box((-2.5, 6.4, -9.6), (5, 5, 4), .1)
    a.part("head", (0, 9.4, -8.8), "neck", (6, 0, 0))
    a.box((-3.5, 7, -13.4), (7, 6, 5), 0)
    a.box((-4, 7, -12), (8, 4, 3), .05)
    a.box((-1.5, 7, -16), (3, 3, 3), .1)
    a.box((-.5, 8.8, -16.5), (1, 1, 1), .1)
    a.part("jaw", (0, 7.4, -13), "head")
    a.box((-1, 6.2, -15.6), (2, 1, 3), .1)
    for side, s in SIDES:
        a.part(side + "_ear", (2.5 * s, 12.6, -10.6), "head", (0, 0, 20 * s))
        a.box((2.5 * s - 1, 12.4, -11), (2, 2, 1), .2)
        a.box((2.5 * s - .5, 14.4, -11), (1, 1, 1), .1)
    legs(a, "front", 2.3, 6.4, -4.6, (2, 4, 3), (2, 4, 2), (2, 1, 4), 3, 3, "chest")
    legs(a, "hind", 2.8, 6.6, 4.2, (3, 5, 5), (2, 4, 2), (2, 1, 5), 3.1, 3.1, "rump")
    a.part("berry", (2.3, .6, -6.2), "left_front_foot")
    a.box((1.3, -.4, -7.2), (2, 2, 2), 0)

    def paint(p, skin):
        coat, dark, pale = coats[skin]
        k = p.part
        if k == "berry":
            return p.fur("a8202c", "c22c38", "d84450")
        if "tail" in k:  # the rings are what everyone knows it by
            i = int(k[-1])
            z = p.z - 8 + .6 * (p.c - .5)
            return p.fur(*dark) if i == 3 and z > 13.6 or z % 4.3 > 2.5 else p.fur(*coat, bias=.35)
        if k in ("head", "jaw"):
            y, z = math.floor(p.y), math.floor(p.z)
            if p.z < -15.9 and p.y > 8.6 and p.ax < 1:
                return rgb("151214") if skin != "_white" else rgb("c98d86")
            if p.z < -13.5 or k == "jaw":
                return p.fur(*dark) if p.up and p.ax < .6 else p.fur(*pale)
            if p.front or p.side and p.z < -10.4:
                if y == 9 and (p.front and 1.4 < p.ax < 2.6):
                    return rgb("0c0a0b") if p.ax < 2 else rgb("a06c35")
                if y in (8, 9) and p.ax > .9:  # the mask
                    return p.fur(*dark)
                if y == 10 and p.ax > .7 or y == 7:
                    return p.fur(*pale, bias=.1)
                if p.front and p.ax < .9:
                    return p.fur(*dark, bias=.2)
            return p.fur(*coat, bias=.05)
        if k.endswith("_ear"):
            return p.fur(*dark) if p.front and p.y < 14 and abs(p.ax - 2.5) < .6 else p.fur(*pale)
        if "foot" in k:
            return p.fur(*dark)
        if "low" in k:
            return p.fur(*dark, bias=.2) if skin != "_white" else p.fur(*coat)
        if "front" in k or "hind" in k:
            return p.fur(*coat, bias=-.15)
        if p.down:
            return p.fur(*pale, bias=-.3)
        return p.fur(*coat, bias=(.25 if p.r > .72 else -.1) - (.2 if p.up and p.ax < 1.2 else 0) + (p.y - 8) * .02)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- lynx

def lynx(folder):
    coats = {
        "": (("a8774a", "b68657", "c49667", "d1a678"), ("e6d8c3", "efe4d3", "f8f0e3"), ("6b4528", "7a5233"), .5),
        "_gray": (("8f8a84", "9d9892", "aca7a1", "bcb7b1"), ("dfdbd4", "e9e6e0", "f4f2ed"), ("5d5750", "6c665f"), .35),
        "_bobcat": (("94643a", "a37246", "b38254", "c29263"), ("ead9bf", "f1e4cf", "f7eddd"), ("3a2416", "49301f"), .95),
        "_white": (("dcd6cb", "e7e2d9", "f1ede6", "faf8f4"), ("f0ece5", "f8f5f0", "ffffff"), ("b9ad9c", "c6bbab"), .4),
    }
    for name in ("lynx", "lynx_kitten"):
        kit = name == "lynx_kitten"
        a = Animal(name, .44 if kit else .84)
        a.part("body", (0, 13.4, 0))
        a.part("chest", (0, 13.4, -1), "body")
        block(a, -8, 0, 7, 9, 17, 1, 0)
        a.part("rump", (0, 13.6, 0), "body")
        block(a, -1, 8, 7, 9.6, 17.6, 1, .05)
        a.part("tail", (0, 16, 8), "rump", (-50, 0, 0))
        a.box((-1, 15, 7.6), (2, 2, 5), .1)
        a.part("neck", (0, 14.6, -7.4), "chest", (-14, 0, 0))
        a.box((-2.5, 12, -11), (5, 6, 5), .1)
        a.part("head", (0, 17, -10), "neck", (12, 0, 0))
        a.box((-3.5, 14.4, -15), (7, 6, 6), 0)
        a.box((-1.5, 14.4, -17), (3, 3, 2), .15)
        a.part("jaw", (0, 14.8, -14), "head")
        a.box((-1, 13.4, -16.4), (2, 1, 3), .2)
        for side, s in SIDES:
            a.part(side + "_cheek", (3.4 * s, 16.6, -12), "head", (0, -12 * s, -12 * s))  # the ruff
            a.box((3.4 * s - .5, 11.6, -13.4), (1, 6, 3), .1)
            a.part(side + "_ear", (2.3 * s, 20, -11.4), "head", (-4, 0, 14 * s))
            a.box((2.3 * s - 1, 19.8, -12), (2, 3, 1), .25)
            a.box((2.3 * s - .5, 22.8, -12), (1, 1, 1), .05)
            a.box((2.3 * s - .5, 23.6, -12), (1, 2, 1), -.2)
        legs(a, "front", 2.3, 11.6, -5.8, (3, 7, 3), (2, 6, 3), (3, 2, 4), 5.3, 5.3, "chest", (3, 6, 5, 3, 0))
        legs(a, "hind", 2.4, 12, 5.6, (3, 7, 5), (2, 6, 3), (3, 2, 5), 5.5, 5.5, "rump", (3, 7, 7, 3, 0))

        def paint(p, skin):
            coat, pale, spot, many = coats[skin]
            k = p.part
            if k.endswith("_ear"):
                return p.fur("141112", "1e1a1b") if p.y > 22.3 or p.back else p.fur(*pale)
            if k == "tail":
                return p.fur("141112", "1e1a1b") if p.z > 10.6 else p.fur(*coat)
            if k.endswith("_cheek"):
                return p.fur("231c1a", "322826") if p.y < 12.8 and p.z > -12.4 and p.r > .35 or abs(p.z + 11.6) < .5 and p.y < 15 else p.fur(*pale)
            if k in ("head", "jaw"):
                y = math.floor(p.y * 1 - .4)
                if p.z < -15 and p.up and p.ax < 1 and p.z < -16.2 or p.front and p.z < -17 and p.y > 16.4 and p.ax < 1:
                    return rgb("b0685c")
                if p.z < -15.1 or k == "jaw":
                    return p.fur(*pale)
                if p.front and 17 <= p.y < 18.4 and 1 < p.ax < 3:
                    return rgb("15100d") if p.ax < 2 else rgb("d3a63a") if skin != "_white" else rgb("7fb6d6")
                if p.front and 18.4 <= p.y < 19.4 and 1 < p.ax < 3.2:
                    return p.fur(*pale)
                if p.front and p.y < 17:
                    return p.fur(*pale)
                if p.up and p.ax > .8 and p.r > .55:
                    return p.fur(*spot)
                return p.fur(*coat)
            if p.down or k in ("chest", "neck") and p.front or k in ("chest", "rump") and p.y < 10.6 + p.c:
                return p.fur(*pale)
            if "foot" in k:
                return p.fur(*pale, bias=-.2)
            # Loose spots that do not lie in rows.
            u, v, w = math.floor(p.x / 1.9 + .6 * p.c), math.floor(p.y / 1.7 + .9 * soft(p.z, 0, 0, 4, 2)), math.floor(p.z / 1.9 + .9 * soft(0, p.y, 0, 4, 3))
            if rnd(u if not p.side else 5, v if not p.up else 9, w if not (p.front or p.back) else 7, 21) < many * .38 and p.r > .12:
                return p.fur(*spot)
            return p.fur(*coat, bias=(p.y - 12) * .03)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- boar

def boar(folder):
    coats = {
        "": (("3d2e25", "4a3a2f", "58473a", "6a5848"), ("1c1613", "27201b"), ("8a7460", "9a846f"), ("6a4f45", "7a5e53")),
        "_dark": (("201b1a", "2a2523", "35302d", "433c38"), ("100d0d", "191615"), ("5d534b", "6b6158"), ("43383a", "514547")),
        "_red": (("7a4526", "8a5230", "9b613b", "ac7149"), ("43241a", "522f20"), ("c49a72", "d0a984"), ("a46a58", "b47a67")),
        "_spotted": (("d8c4b0", "e3d2c0", "edddcd", "f6eade"), ("2b2322", "373030"), ("e9d9c8", "f3e7d9"), ("d99f93", "e3b0a4")),
    }
    for name in ("boar", "boar_sow", "boarlet"):
        male, young = name == "boar", name == "boarlet"
        a = Animal(name, {"boar": 1.02, "boar_sow": .88, "boarlet": .46}[name])
        a.part("body", (0, 11, 0), turn=(0 if young else -4, 0, 0))
        a.part("chest", (0, 11, -1), "body")
        block(a, -9, 0, 9, 5.6, 17, 1, .1)
        if not young:
            a.part("mane", (0, 16.6, -4), "chest", (4, 0, 0))
            a.box((-1, 16.4, -10), (2, 3, 11), .1)
            a.box((-.5, 18.6, -8.6), (1, 2, 8), .1)
        a.part("rump", (0, 11, 0), "body")
        block(a, -1, 9, 8, 6, 15.6, 1, 0)
        if not young:
            a.box((-.5, 15, 0), (1, 2, 7), .1)
        a.part("tail", (0, 14, 9), "rump", (16, 0, 0))
        a.box((-.5, 8.4, 8.6), (1, 6, 1), 0)
        a.part("tail_tip", (0, 8.6, 9), "tail")
        a.box((-.5, 6, 8.6), (1, 3, 1), .3)
        a.part("neck", (0, 12, -8), "chest", (12, 0, 0))
        a.box((-4, 7, -12), (8, 9, 5), .05)
        a.part("head", (0, 12, -11), "neck", (16, 0, 0))
        a.box((-3.5, 8, -16), (7, 8, 6), 0)
        a.box((-2.5, 8, -20), (5, 6, 4), .1)
        a.box((-2, 8, -23), (4, 4, 4), .1)
        a.box((-2, 8.6, -24), (4, 4, 1), .1)
        a.part("jaw", (0, 8.6, -15), "head")
        a.box((-1.5, 6.6, -21.6), (3, 2, 7), .1)
        for side, s in SIDES:
            a.part(side + "_ear", (2.8 * s, 15.4, -11.6), "head", (-14, 0, 24 * s))
            a.box((2.8 * s - 1.5, 15.2, -12), (3, 3, 1), .05)
            a.box((2.8 * s - .5, 18, -12), (1, 2, 1), .15)
            if male:
                a.part(side + "_tusk", (2 * s, 9, -20.4), "jaw", (-16, 0, 24 * s))
                a.box((2 * s - .5, 8.6, -21), (1, 3, 1), .1)
                a.part(side + "_tusk_tip", (2 * s, 11.4, -20.5), side + "_tusk", (-24, 0, -14 * s))
                a.box((2 * s - .5, 11.2, -21), (1, 2, 1), -.12)
        legs(a, "front", 2.8, 8.4, -6.2, (3, 6, 4), (2, 4, 2), (3, 2, 3), 3.9, 3.7, "chest", (4, 7, 6, 3, 0))
        legs(a, "hind", 2.6, 8.6, 6.2, (3, 6, 4), (2, 4, 2), (3, 2, 3), 4, 3.8, "rump", (3, 7, 6, 3, 0))

        def paint(p, skin):
            coat, dark, pale, nose = coats[skin]
            k = p.part
            if "tusk" in k:
                return p.fur("e6dcc2", "f2ead4")
            if "foot" in k:
                return rgb("0e0b0a") if p.front and p.ax % 3 > 2.6 else p.fur("2a2320", "352d29") if skin != "_spotted" else p.fur("6a5850", "796660")
            if k in ("head", "jaw"):
                if p.front and p.z < -23.9:
                    return rgb("1a1210") if 9.6 < p.y < 11 and .6 < p.ax < 1.5 else p.fur(*nose)
                if p.z < -22.8:
                    return p.fur(*nose)
                if p.side and math.floor(p.y) == 13 and math.floor(p.z) in (-16, -15):
                    return DARK if math.floor(p.z) == -16 else rgb("4a2c1c")
                if p.side and p.y < 11 and -18 < p.z < -12 and p.r > .3:
                    return p.fur(*pale)
                if young:
                    return p.fur("a5723f", "b5824c", "c4935c")
                return p.fur(*coat, bias=.1 if p.y > 13 else -.05)
            if k == "mane":
                return p.fur(*dark, bias=.1 if p.y < 18 else -.1) if not (p.y > 19.4 and math.floor(p.z + 40) % 2) else p.fur(*pale)
            if k == "tail_tip":
                return p.fur(*dark)
            if k.endswith("_ear"):
                return p.fur(*nose) if p.front and abs(p.ax - 2.8) < .7 and p.y < 18 else p.fur(*(dark if not young else ("8f5f33", "9f6e3f")))
            if ("front" in k or "hind" in k) and "haunch" not in k and p.y < 6 and not young:
                return p.fur(*dark, bias=.1)
            if young:  # pale lines along the back, soft at the edges
                line = math.sin((p.y * 1.15 if p.side or p.back or p.front else p.ax * 1.15 + 2.2) * 1.55 + .5 * (p.c - .5)) > .25
                if p.y > 8 and k in ("chest", "rump", "neck") and line and p.r > .12:
                    return p.fur("dcb984", "e7c896", "f0d6aa")
                return p.fur("e0c49a", "e9d1ab") if p.down else p.fur("94602f", "a5713d", "b5824c")
            if skin == "_spotted" and soft(p.x if not p.side else 2, p.y, p.z, 4.6, 8) > .6:
                return p.fur(*dark)
            if p.down:
                return p.fur(*coat, bias=-.2)
            # Coarse hair: long streaks, lighter at the ends.
            streak = rnd(math.floor(p.x * 1.0), math.floor((p.y + p.z * .5) / 3), math.floor(p.z), 4)
            return p.fur(*coat, bias=(.3 if streak > .76 else -.12 if streak < .3 else 0) + (.05 if k == "rump" else -.04)) if streak < .93 else p.fur(*pale)
        a.save(folder, paint, list(coats))


ALL = (eagle, woodpecker, badger, raccoon, lynx, boar)
