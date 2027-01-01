"""The animals of the sea. Used by build_animals.py, and written in the same way."""
import math

from build_animals import DARK, GLINT, SIDES, Animal, rgb, rnd, soft


def tube(a, name, parent, pivot, z0, z1, w, y0, y1, r=1, turn=(0, 0, 0), grow=0.0):
    """A piece of a long body from z0 to z1, with edges cut off by r so that it is round and no beam."""
    a.part(name, pivot, parent, turn)
    block(a, z0, z1, w, y0, y1, r, grow)


def block(a, z0, z1, w, y0, y1, r=1, grow=0.0):
    a.box((-w / 2, y0 + r, z0), (w, y1 - y0 - 2 * r, z1 - z0), grow)
    if r:
        a.box((-w / 2 + r, y0, z0), (w - 2 * r, y1 - y0, z1 - z0), grow)


def fin(a, side, root, steps, thick=1):
    """A flat fin that goes out to one side. steps: (how far on, from z, to z), from the body outwards."""
    x, y, _ = root
    for i, (far, z0, z1) in enumerate(steps):
        a.box((x if side > 0 else x - far, y - thick / 2, z0), (far, thick, z1 - z0), -.02 * i)
        x += far * side


def sail(a, root, steps, thick=1):
    """A fin that stands up, or hangs down where the steps are below zero."""
    x, y, _ = root
    for i, (high, z0, z1) in enumerate(steps):
        a.box((x - thick / 2, y if high > 0 else y + high, z0), (thick, abs(high), z1 - z0), -.02 * i)
        y += high


# ---------------------------------------------------------------- whales

def eye(p, y, z, r=1):
    return p.side and math.floor(p.y) == y and z <= math.floor(p.z) < z + r


def humpback(folder):
    a = Animal("humpback", 2.4, 256)
    tube(a, "body", None, (0, 12, 0), -12, 8, 18, 4, 20, 3)
    tube(a, "head", "body", (0, 12, -11), -34, -11, 14, 12, 18.0, 1, grow=.05)
    block(a, -24, -11, 16, 11, 19, 2)
    a.part("jaw", (0, 11, -12), "head")
    block(a, -33, -11, 15, 4, 12, 2, .1)
    block(a, -35, -30, 11, 6, 11, 1)
    a.part("knobs", (0, 18, -20), "head")
    for x, z in ((0, -32), (0, -27), (-4, -30), (3, -30), (-5, -25), (4, -25)):
        a.box((x - .5, 17.6, z), (1, 1, 1), -.1)
    tube(a, "tail_0", "body", (0, 12, 7), 7, 19, 14, 5, 18, 3)
    a.part("dorsal", (0, 17.6, 11), "tail_0")
    sail(a, (0, 17.5, 0), [(1, 9, 16), (1, 11, 16), (1, 13, 16)], 2)
    tube(a, "tail_1", "tail_0", (0, 12, 18), 18, 29, 9, 7, 16.0, 2)
    tube(a, "tail_2", "tail_1", (0, 12, 28), 28, 37, 5, 9, 15, 1)
    for side, s in SIDES:
        a.part(side + "_fluke", (1.5 * s, 12, 34), "tail_2")
        fin(a, s, (1.5 * s, 12, 0), [(4, 33, 41), (4, 34, 42), (4, 36, 43), (3, 38, 44), (2, 41, 45)])
        a.part(side + "_flipper", (8 * s, 7, -8), "body", (0, -28 * s, 24 * s))
        fin(a, s, (8 * s, 7, 0), [(3, -10, -4), (5, -11, -4), (5, -11, -5)], 2)
        a.part(side + "_flipper_tip", (20.5 * s, 7, -8), side + "_flipper", (0, -12 * s, -6 * s))
        fin(a, s, (20.5 * s, 7, 0), [(5, -10.5, -5.5), (4, -10, -6), (2, -9, -7)], 2)

    def paint(p, skin):
        back = ("232b33", "2a333c", "323c46", "3b4650") if not skin else ("dfe4e6", "e8ecee", "f0f3f4", "f8fafa")
        white = ("c9d2d6", "d9e0e3", "e8edef", "f3f6f7")
        k = p.part
        if "flipper" in k:
            under = p.down or soft(p.x, 3, p.z, 2.6, 3) > .6 or abs(p.x) > 17 and p.r > .4
            return p.fur(*white) if under else p.fur(*back)
        if "fluke" in k:
            if p.down and abs(p.x) < 15 and soft(p.x, 0, p.z, 3, 8) > .38:
                return p.fur(*white)
            return p.fur(*back, bias=-.2)
        if k == "knobs":
            return p.fur("46525d", "56636f") if not skin else p.fur("cfd6d9", "dde3e5")
        if eye(p, 12, -16):
            return DARK
        if eye(p, 13, -16) or eye(p, 11, -16):
            return p.fur(*back) * .8
        if k == "head" and p.side and p.y < 13 and p.z < -17:
            return p.fur(*back) * .72
        if p.y < 9.5 + 1.2 * p.c and p.z < 9:
            c = p.fur(*white) if p.y < 7.5 + 1.6 * p.c else p.fur("5b6873", "6d7a85", "84919b")
            groove = p.ax % 2 < 1 if not p.side else math.floor(p.y) % 2 == 0
            return c * .7 if groove and not p.front else c
        if k == "jaw" and p.front and rnd(p.x * 2, p.y * 2, 5) > .8 or k in ("jaw", "head") and p.up and rnd(p.x, p.z, 9) > .94:
            return rgb("b9b8a6")
        if p.y < 8 and p.z < 20 and p.c > .45:
            return p.fur(*white) * .85
        return p.fur(*back, bias=(p.y - 14) * .03)
    a.save(folder, paint, ["", "_white"])


def blue_whale(folder):
    a = Animal("blue_whale", 2.8, 256)
    tube(a, "body", None, (0, 12, 0), -14, 10, 17, 5, 19.0, 3)
    tube(a, "head", "body", (0, 12, -13), -37, -13, 14, 13, 17.0, 1, grow=.05)
    block(a, -27, -13, 15, 12, 18, 2)
    a.box((-1, 16.6, -26), (2, 2, 8), -.1)
    a.part("jaw", (0, 12, -14), "head")
    block(a, -37, -13, 15, 5, 13, 2, .1)
    block(a, -39, -36, 11, 8, 13, 1)
    tube(a, "tail_0", "body", (0, 12, 9), 9, 24, 13, 6, 18, 3)
    tube(a, "tail_1", "tail_0", (0, 12, 23), 23, 37, 8, 8, 16, 2)
    a.part("dorsal", (0, 16, 30), "tail_1")
    sail(a, (0, 15.6, 0), [(1, 28, 33), (1, 30, 33)])
    tube(a, "tail_2", "tail_1", (0, 12, 36), 36, 46, 4, 9.5, 14.5, 1)
    for side, s in SIDES:
        a.part(side + "_fluke", (1.5 * s, 12, 43), "tail_2")
        fin(a, s, (1.5 * s, 12, 0), [(4, 42, 49), (4, 44, 50), (4, 46, 51), (2, 49, 52)])
        a.part(side + "_flipper", (7.5 * s, 8, -9), "body", (0, -34 * s, 22 * s))
        fin(a, s, (7.5 * s, 8, 0), [(4, -12, -6), (4, -11.5, -6.5)], 1)
        a.part(side + "_flipper_tip", (15 * s, 8, -9), side + "_flipper", (0, -14 * s, -4 * s))
        fin(a, s, (15 * s, 8, 0), [(3, -11, -7), (2, -10, -7)], 1)

    def paint(p, skin):
        back = ("3d5f7d", "476b8a", "527896", "5f86a3")
        k = p.part
        if eye(p, 13, -18):
            return DARK
        if k == "head" and p.side and p.y < 14 and p.z < -19:
            return p.fur(*back) * .7
        if "flipper" in k and p.down or "fluke" in k and p.down and p.r > .3:
            return p.fur("a9bcc8", "bccbd5", "cbd8df")
        if "fluke" in k or "flipper" in k:
            return p.fur(*back, bias=-.15)
        if p.y < 9.5 and p.z < 11:
            c = p.fur("8ea7b6", "9db4c1", "aec2cc")
            groove = p.ax % 2 < 1 if not p.side else math.floor(p.y) % 2 == 0
            return c * .74 if groove and not p.front else c
        if soft(p.x if not p.side else 0, p.y, p.z, 2.1, 31) > .58:  # light flecks, each whale its own
            return p.fur("86a5ba", "95b2c4", "a3bdcc")
        return p.fur(*back, bias=(p.y - 13) * .03)
    a.save(folder, paint)


def sperm_whale(folder):
    a = Animal("sperm_whale", 2.5, 256)
    tube(a, "body", None, (0, 12, 0), -9, 11, 16, 4, 20, 3)
    tube(a, "head", "body", (0, 12, -8), -36, -8, 15, 6.0, 21.0, 2, grow=.05)
    block(a, -37, -34, 11, 9, 20, 1)
    a.part("jaw", (0, 6.6, -11), "head")
    a.box((-2, 4.6, -30), (4, 2, 20), .05)
    a.part("teeth", (0, 6.6, -11), "jaw")
    a.box((-2, 6.6, -30), (4, 1, 16), 0)
    tube(a, "tail_0", "body", (0, 12, 10), 10, 22, 13, 5, 18, 2)
    a.part("dorsal", (0, 17.6, 16), "tail_0")
    sail(a, (0, 17.5, 0), [(1, 12, 22), (1, 15, 20)], 2)
    tube(a, "tail_1", "tail_0", (0, 12, 21), 21, 32, 8, 7, 16, 2)
    a.box((-1, 15.6, 22), (2, 1, 2), 0)
    a.box((-1, 15.6, 26), (2, 1, 2), 0)
    tube(a, "tail_2", "tail_1", (0, 12, 31), 31, 40, 5, 9, 15, 1)
    for side, s in SIDES:
        a.part(side + "_fluke", (1.5 * s, 12, 38), "tail_2")
        fin(a, s, (1.5 * s, 12, 0), [(4, 37, 46), (4, 39, 46), (4, 41, 46), (2, 43, 46)])
        a.part(side + "_flipper", (7.5 * s, 6.5, -4), "body", (0, -30 * s, 22 * s))
        fin(a, s, (7.5 * s, 6.5, 0), [(5, -7, 0), (3, -6.5, -.5)], 1)
        a.part(side + "_flipper_tip", (15 * s, 6.5, -3), side + "_flipper", (0, -8 * s, -4 * s))
        fin(a, s, (15 * s, 6.5, 0), [(2, -6, -1), (1, -5, -2)], 1)

    def paint(p, skin):
        back = ("3a3936", "444340", "4f4e4a", "5a5955") if not skin else ("d5d4cd", "dfded8", "e9e8e3", "f2f1ed")
        k = p.part
        if k == "teeth":
            if p.up or p.down:
                return rgb("b98f86") if p.down else None
            return rgb("efe9d8") if math.floor(p.z if p.side else p.x) % 2 == 0 and not p.back else None
        if k == "jaw":
            return p.fur("c9c3b8", "d8d3c9", "e4e0d7") if not p.up else rgb("b98f86")
        if eye(p, 9, -12):
            return DARK
        if k == "head" and (p.side or p.down) and p.y < 8 and p.r > .35:
            return p.fur("b7b2a8", "cbc6bc")
        if k == "head" and p.up and p.z < -32 and 1 < p.x < 4:
            return rgb("191817")
        if k == "head" and p.side and soft(0, p.y, p.z * .45, 1.3, 12) > .72:  # scars of giant squids
            return p.fur("8d8b85", "a19f99")
        if k in ("body", "tail_0", "tail_1") and p.side and math.floor(p.y + 1.5 * soft(0, 0, p.z, 4, 3)) % 3 == 0 and p.z > -4:
            return p.fur(*back) * .84  # wrinkled like a plum
        if p.down and p.c > .5 and k != "head":
            return p.fur("7d7b75", "8f8d87")
        return p.fur(*back, bias=(p.y - 13) * .02)
    a.save(folder, paint, ["", "_white"])


# ---------------------------------------------------------------- orca

def orca(folder):
    for name, bull in (("orca", True), ("orca_cow", False)):
        a = Animal(name, 1.9 if bull else 1.65, 128)
        tube(a, "body", None, (0, 11, 0), -9, 7, 12, 5, 17.0, 2)
        tube(a, "head", "body", (0, 11, -8), -17, -8, 10, 6.6, 15.6, 2, grow=.05)
        a.box((-3.5, 8.6, -20), (7, 5, 4), 0)
        a.part("jaw", (0, 7.6, -10), "head")
        a.box((-3, 5.6, -19), (6, 2, 11), .1)
        a.part("teeth", (0, 7.6, -10), "jaw")
        a.box((-3, 7.5, -19), (6, 1, 8), -.05)
        tube(a, "tail_0", "body", (0, 11, 6), 6, 15, 10, 6, 16, 2)
        tube(a, "tail_1", "tail_0", (0, 11, 14), 14, 22, 6, 7.5, 14.5, 1)
        tube(a, "tail_2", "tail_1", (0, 11, 21), 21, 27, 3, 9, 13, 0)
        a.part("dorsal", (0, 16.5, -1), "body")
        sail(a, (0, 16.5, 0), [(3, -3, 4), (3, -1.5, 4), (3, 0, 4), (3, 1, 4), (1, 2, 4)] if bull else [(2, -3, 4), (2, -1, 4), (2, 1.5, 4), (1, 3, 5)])
        for side, s in SIDES:
            a.part(side + "_fluke", (1 * s, 11, 25), "tail_2")
            fin(a, s, (1 * s, 11, 0), [(3, 24, 30), (3, 26, 31), (3, 28, 32), (1, 30, 32)])
            a.part(side + "_flipper", (5.5 * s, 7, -6), "body", (0, -24 * s, 30 * s))
            fin(a, s, (5.5 * s, 7, 0), [(4, -9, -3), (3, -9, -2.0), (2, -8, -2)], 1)

        def paint(p, skin):
            black = ("0f1215", "14181c", "1a1f24", "21272d") if skin != "_white" else ("dedfdb", "e8e9e5", "f0f1ee", "f8f9f6")
            white = ("dfe5e8", "e9eef0", "f3f6f7", "fbfcfc") if skin != "_white" else ("f6f4ea", "fbf9f1", "fffefa")
            if skin == "_old":
                black = ("2a3037", "333a42", "3c444d", "454e58")
                white = ("cfc9b0", "d9d4bd", "e4dfcb")
            k = p.part
            if k == "teeth":
                if p.up:
                    return rgb("b76e6c")
                return None if p.down or p.back or math.floor((p.z if p.side else p.x) * 1) % 2 else rgb("f4f1e4")
            if k == "jaw":
                return rgb("b76e6c") if p.up else p.fur(*white)
            if k == "head" and p.side and math.floor(p.y) == 10 and math.floor(p.z) == -15:
                return DARK if skin != "_white" else rgb("3a4a58")
            if "head" == k and p.side and 11 <= p.y < 13.7 and -14 < p.z < -8.6 and not (p.y >= 12.6 and p.z < -12.6) and not (p.y < 11.6 and p.z > -10):
                return p.fur(*white)  # the patch behind the eye
            if "fluke" in k:
                return p.fur(*white) if p.down and p.ax < 9 else p.fur(*black)
            if "flipper" in k or k == "dorsal":
                return p.fur(*black)
            if k == "head" and p.y < 8.6 or k == "head" and p.front and p.y < 9.4 and p.z < -18:
                return p.fur(*white)
            if k == "body" and p.y < 7.2 and p.ax < 4.6:
                return p.fur(*white)
            if k in ("body", "tail_0") and p.y < 10 and 3 < p.z < 14 and p.y < 6 + 4.6 * max(0, 1 - abs(p.z - 9) / 5):
                return p.fur(*white)  # the flank patch
            if k == "tail_0" and p.down or k == "tail_1" and p.down:
                return p.fur(*white)
            if k == "body" and p.y > 14.6 and p.z > 3.4 and p.ax > .8:
                return p.fur("5b636b", "6d757d", "7d858d") if skin != "_white" else p.fur("cfd0cc", "d9dad6")  # the gray saddle
            return p.fur(*black)
        a.save(folder, paint, ["", "_old", "_white"])


# ---------------------------------------------------------------- sharks

def shark(a, w, h, y, head, nose, long=1.0, caudal=((3, 2), (4, 3.2)), r=2):
    """Body, tail and fins of a shark: w wide and h high in the middle, its middle at y."""
    L = lambda v: round(v * long)
    lo, hi = y - h / 2, y + h / 2
    tube(a, "body", None, (0, y, 0), L(-7), L(6), w, lo, hi, r)
    tube(a, "tail_0", "body", (0, y, L(5)), L(5), L(13), w - 2, lo + 1, hi - 1, r)
    tube(a, "tail_1", "tail_0", (0, y, L(12)), L(12), L(19), w - 5, lo + 2, hi - 2, 1)
    tube(a, "tail_2", "tail_1", (0, y, L(18)), L(18), L(24), 2, y - 1.5, y + 1.5, 0)
    a.part("caudal", (0, y, L(23)), "tail_2")


def great_white(folder):
    a = Animal("great_white", 1.75)
    shark(a, 11, 12, 11, 0, 0)
    sail(a, (0, 11, 0), [(3, 21, 27), (3, 23.0, 28), (3, 25, 29), (2, 27, 30)])
    sail(a, (0, 11, 0), [(-3, 22, 27), (-3, 24, 28), (-2, 26, 28)])
    tube(a, "head", "body", (0, 11, -6), -14, -6, 9, 7.6, 16.0, 1, grow=.05)
    a.box((-3.5, 9.6, -18), (7, 5, 4), .05)
    a.box((-2.5, 10.6, -21), (5, 3, 3), .05)
    a.part("teeth_up", (0, 9.6, -12), "head")
    a.box((-3, 8.4, -17.6), (6, 1, 6), 0)
    a.part("jaw", (0, 8, -8), "head")
    a.box((-3.5, 6, -16), (7, 2, 9), .1)
    a.part("teeth", (0, 8, -8), "jaw")
    a.box((-3, 8, -16), (6, 1, 6), 0)
    a.part("dorsal", (0, 16.5, -2), "body")
    sail(a, (0, 16.5, 0), [(2, -4, 3), (2, -2.5, 3), (2, -1, 3), (1, 1, 4)])
    a.part("dorsal_2", (0, 15, 14), "tail_1")
    sail(a, (0, 14.6, 0), [(1, 14, 17), (1, 15, 17)])
    for side, s in SIDES:
        a.part(side + "_flipper", (5 * s, 7.5, -4), "body", (0, -26 * s, 22 * s))
        fin(a, s, (5 * s, 7.5, 0), [(4, -7, 0), (4, -6, 0), (3, -4, 0), (1, -2, 1)])
        a.part(side + "_pelvic", (2.5 * s, 6.6, 9), "tail_0", (0, -30 * s, 30 * s))
        fin(a, s, (2.5 * s, 6.6, 0), [(2, 8, 11), (1, 9, 11)])

    def paint(p, skin):
        back = {"": ("5c6770", "66727b", "717d87", "7c8892"), "_dark": ("33393f", "3c434a", "464e55", "515a61"), "_bronze": ("6b5f4f", "776a59", "847664", "918371")}[skin]
        white = ("dfe3e3", "e8ebeb", "f1f3f3", "f9fafa")
        k = p.part
        if "teeth" in k:
            if p.up or p.down:
                return rgb("8f3b3e")
            return None if p.back else rgb("f6f5ee") if (math.floor(p.z if p.side else p.x) + math.floor(p.y)) % 2 else rgb("8f3b3e")
        if k == "jaw":
            return rgb("8f3b3e") if p.up else p.fur(*white)
        if eye(p, 12, -14):
            return rgb("0a0b0c")
        if k == "head" and p.front and p.z < -20 and p.ax > 1 and math.floor(p.y) == 11:
            return rgb("39424a")
        if k == "body" and p.side and p.z < -3.4 and math.floor(p.z) % 2 == 0 and 8.5 < p.y < 13.5:
            return p.fur(*back) * .68  # gills
        if "flipper" in k or "pelvic" in k:
            return p.fur(*white) if p.down else p.fur(*back, bias=-.1)
        if k in ("dorsal", "dorsal_2", "caudal"):
            return p.fur(*back, bias=-.15)
        edge = 10 + .9 * soft(0, 0, p.z, 1.6, 7)
        if p.y < edge and not p.up or p.down:
            return p.fur(*white)
        return p.fur(*back, bias=(p.y - 13) * .05)
    a.save(folder, paint, ["", "_dark", "_bronze"])


def hammerhead(folder):
    a = Animal("hammerhead", 1.45)
    shark(a, 9, 9, 11, 0, 0)
    sail(a, (0, 11, 0), [(3, 21, 26), (3, 23.0, 27), (3, 25, 29), (3, 27, 31)])
    sail(a, (0, 11, 0), [(-3, 22, 26), (-2, 24, 27)])
    tube(a, "head", "body", (0, 11, -6), -12, -6, 7, 8, 14, 1, grow=.05)
    a.box((-4, 10, -15), (8, 3, 4), 0)
    for side, s in SIDES:
        a.box((4 * s - (0 if s > 0 else 4), 10, -15), (4, 3, 4), -.03)
        a.box((8 * s - (0 if s > 0 else 3), 10, -14), (3, 3, 4), -.06)
    a.part("jaw", (0, 8.4, -8), "head")
    a.box((-2.5, 7, -12), (5, 1, 5), .1)
    a.part("dorsal", (0, 15, -2), "body")
    sail(a, (0, 15, 0), [(3, -4, 2), (2, -2.5, 2), (2, -1, 2), (2, .5, 3)])
    a.part("dorsal_2", (0, 14, 14), "tail_1")
    sail(a, (0, 13.6, 0), [(1, 13, 17), (1, 15, 18)])
    for side, s in SIDES:
        a.part(side + "_flipper", (4 * s, 8.5, -4), "body", (0, -26 * s, 20 * s))
        fin(a, s, (4 * s, 8.5, 0), [(3, -6, 0), (3, -5, 0), (2, -3, 0)])
        a.part(side + "_pelvic", (2 * s, 7.6, 9), "tail_0", (0, -30 * s, 30 * s))
        fin(a, s, (2 * s, 7.6, 0), [(2, 8, 11), (1, 9, 11)])

    def paint(p, skin):
        back = {"": ("6d6a57", "7a7662", "87836e", "948f7a"), "_gray": ("57626b", "626e77", "6e7a84", "7a8791")}[skin]
        white = ("d9d9ce", "e3e3d9", "edede5", "f5f5ef")
        k = p.part
        if k == "head" and p.side and p.ax > 10.5 and math.floor(p.y) == 11 and -13 <= p.z < -11:
            return DARK if p.z < -12 else GLINT * .9
        if k == "jaw" and p.up:
            return rgb("7c3c3c")
        if k == "body" and p.side and p.z < -3.4 and math.floor(p.z) % 2 == 0 and 9 < p.y < 13:
            return p.fur(*back) * .7
        if "flipper" in k and p.down and p.ax > 10:
            return rgb("4a4a40")
        if p.down or p.y < 9.6 + .8 * soft(0, 0, p.z, 1.6, 7) and "dorsal" not in k and k != "caudal":
            return p.fur(*white)
        return p.fur(*back, bias=(p.y - 12) * .05)
    a.save(folder, paint, ["", "_gray"])


def reef_shark(folder):
    a = Animal("reef_shark", .95)
    shark(a, 8, 8, 11, 0, 0, r=1)
    sail(a, (0, 11, 0), [(3, 21, 26), (3, 23.0, 27), (3, 25, 29), (2, 27, 30)])
    sail(a, (0, 11, 0), [(-3, 22, 26), (-2, 24, 26)])
    tube(a, "head", "body", (0, 11, -6), -13, -6, 7, 8, 14, 1, grow=.05)
    a.box((-2.5, 9.6, -16), (5, 3, 3), .05)
    a.part("jaw", (0, 8.8, -8), "head")
    a.box((-2.5, 7.4, -13), (5, 1, 6), .1)
    a.part("dorsal", (0, 15, -2), "body")
    sail(a, (0, 15, 0), [(2, -3, 2), (2, -1.5, 2), (1, 0, 2)])
    a.part("dorsal_2", (0, 14, 14), "tail_1")
    sail(a, (0, 12.6, 0), [(1, 13, 16), (1, 14, 16)])
    for side, s in SIDES:
        a.part(side + "_flipper", (3.5 * s, 8.5, -4), "body", (0, -28 * s, 20 * s))
        fin(a, s, (3.5 * s, 8.5, 0), [(3, -6, -1), (3, -5, -1), (2, -3, -1)])
        a.part(side + "_pelvic", (2 * s, 7.9, 9), "tail_0", (0, -30 * s, 30 * s))
        fin(a, s, (2 * s, 7.9, 0), [(2, 8, 11)])

    def paint(p, skin):
        back = ("8a7d68", "978a75", "a59883", "b2a591") if not skin else ("7f8b93", "8b979f", "98a4ac", "a5b0b8")
        tip = rgb("16181a") if not skin else rgb("eef2f3")
        white = ("e6e4dc", "eeede6", "f6f5f0")
        k = p.part
        if eye(p, 11, -12):
            return DARK
        if k == "dorsal" and p.y > 18 or k == "caudal" and (p.y > 20 or p.y < 7) or "flipper" in k and p.ax > 9.4 or k == "dorsal_2" and p.y > 13.6:
            return tip * (.95 + .1 * p.r)
        if k == "dorsal" and p.y > 17:
            return p.fur("f0efe9", "e4e3dc") if not skin else p.fur(*back)
        if k == "body" and p.side and p.z < -3.4 and math.floor(p.z) % 2 == 0 and 10 < p.y < 13:
            return p.fur(*back) * .74
        if p.down or p.y < 9.8 + .8 * soft(0, 0, p.z, 1.6, 7) and "dorsal" not in k and k != "caudal":
            return p.fur(*white)
        return p.fur(*back, bias=(p.y - 12) * .05)
    a.save(folder, paint, ["", "_silver"])


def whale_shark(folder):
    a = Animal("whale_shark", 2.6, 256)
    shark(a, 15, 12, 12, 0, 0, 1.25)
    sail(a, (0, 12, 0), [(3, 27, 33), (3, 29, 34), (3, 31, 36), (3, 33, 37)])
    sail(a, (0, 12, 0), [(-3, 28, 33), (-3, 30, 34)])
    tube(a, "head", "body", (0, 12, -8), -20, -8, 16, 7.4, 16.4, 2, grow=.05)
    a.box((-7, 10.4, -22), (14, 4, 3), 0)
    a.part("jaw", (0, 10, -12), "head")
    a.box((-7, 7.4, -22), (14, 3, 11), .05)
    a.part("dorsal", (0, 17.5, 3), "body")
    sail(a, (0, 17.5, 0), [(2, 0, 7), (2, 2, 7), (1, 4, 8)])
    a.part("dorsal_2", (0, 16, 18), "tail_1")
    sail(a, (0, 15.6, 0), [(1, 17, 21), (1, 19, 21)])
    for side, s in SIDES:
        a.part(side + "_flipper", (7 * s, 8, -5), "body", (0, -28 * s, 18 * s))
        fin(a, s, (7 * s, 8, 0), [(4, -9, -1), (4, -7.5, -1), (3, -5, -1)])
        a.part(side + "_pelvic", (3 * s, 7.5, 12), "tail_0", (0, -30 * s, 26 * s))
        fin(a, s, (3 * s, 7.5, 0), [(3, 10, 14)])

    def paint(p, skin):
        back = ("33475a", "3b5166", "445b71", "4e667c")
        k = p.part
        if k == "jaw" and p.up or k == "head" and p.front and p.y < 11.4 and p.z < -21:
            return rgb("23282f")
        if k == "head" and p.side and math.floor(p.y) == 11 and math.floor(p.z) == -19:
            return DARK
        if p.down or p.y < 9 and "flipper" not in k and "caudal" != k:
            return p.fur("dfe4e2", "e9edeb", "f2f5f3")
        if k == "body" and p.side and p.z < -4 and math.floor(p.z) % 2 == 0 and 9 < p.y < 14:
            return p.fur(*back) * .7
        u, v = (p.x, p.z) if p.up else (p.y, p.z)
        cell = 2 if k == "head" else 3
        i, j = math.floor(u / cell), math.floor(v / cell)
        spot = (math.floor(u) % cell == int(rnd(i, j, 5) * 2)) and math.floor(v) % cell == int(rnd(i, j, 6) * 2)
        if spot and (k != "caudal" or p.r > .3):
            return p.fur("cfdde2", "dfe9ec", "eef4f5")  # stars on a dark sky
        if cell == 3 and p.up and v % 6 < 1 and k in ("body", "tail_0"):
            return p.fur("6f879a", "7c94a6")
        return p.fur(*back, bias=(p.y - 13) * .04)
    a.save(folder, paint)


# ---------------------------------------------------------------- rays

def rays(folder):
    """Three rays. Their wings are rows of thin plates, so that a wave can run along them."""
    for name, scale, widths, whip in (("manta", 2.2, ((5, -7, 6), (5, -6, 4), (5, -4, 2), (4, -2, 1), (3, 0, 2)), 3), ("eagle_ray", 1.15, ((4, -6, 5), (4, -5, 3), (4, -3, 2), (4, -1, 2), (2, 1, 3)), 5), ("stingray", .95, ((3, -8, 7), (3, -7, 6), (3, -5, 5), (2, -3, 4), (1, -1, 3)), 4)):
        a = Animal(name, scale)
        thick = 4 if name != "stingray" else 3
        a.part("body", (0, 8, 0))
        a.box((-4, 8 - thick / 2, -9), (8, thick, 16), .05)
        a.box((-2.5, 8 + thick / 2 - .5, -6), (5, 1, 10), 0)
        if name == "manta":
            a.part("head", (0, 8, -8), "body")
            a.box((-5, 6.6, -11), (10, 3, 4), 0)
            for side, s in SIDES:
                a.part(side + "_horn", (4.4 * s, 8, -10.5), "head", (0, 6 * s, 0))
                a.box((4.4 * s - .5, 6.8, -15), (1, 2, 5), .1)
        elif name == "eagle_ray":
            a.part("head", (0, 8.4, -8), "body")
            a.box((-2.5, 6.8, -13), (5, 4, 6), .05)
            a.box((-1.5, 6.6, -16), (3, 2, 3), .05)
        else:
            a.part("head", (0, 8, -7), "body")
            a.box((-3, 6.8, -11), (6, 2, 4), .05)
            for side, s in SIDES:
                a.box((1.9 * s - 1, 9, -6), (2, 2, 2), 0)
        for side, s in SIDES:
            x, parent = 4 * s, "body"
            for i, (w, z0, z1) in enumerate(widths):
                n = f"{side}_wing_{i}"
                a.part(n, (x, 8, 0), parent)
                t = 2 if i < 2 and name != "stingray" or i == 0 else 1
                a.box((x if s > 0 else x - w, 8 - t / 2, z0), (w, t, z1 - z0), .03 if i % 2 else 0)
                x, parent = x + w * s, n
            a.part(side + "_pelvic", (2 * s, 8, 6), "body", (0, 14 * s, 0))
            a.box((2 * s - 1.5, 7.5, 6), (3, 1, 3), 0)
        parent, z = "body", 7
        for i in range(whip):
            a.part(f"whip_{i}", (0, 8, z), parent)
            a.box((-.5, 7.5, z), (1, 1, 6), -.06 * i)
            parent, z = f"whip_{i}", z + 6

        skins = {"manta": ["", "_black"], "eagle_ray": [""], "stingray": ["", "_blue"]}[name]

        def paint(p, skin):
            k = p.part
            belly = ("dfe4e6", "e9eef0", "f4f7f8")
            if name == "manta":
                back = ("1d2733", "243040", "2c394a", "354354")
                if p.down:
                    if skin:
                        return p.fur(*back)
                    if k == "body" and p.z < 0 and p.ax > 1.4 and math.floor(p.z) % 2 == 0:
                        return rgb("59636c")
                    return p.fur("3a4656", "4b5868") if "wing" in k and p.z > 1.0 and p.r > .4 else p.fur(*belly)
                if k == "head" and p.side and p.ax > 4.6 and math.floor(p.y) == 8 and math.floor(p.z) == -10:
                    return DARK if not skin else GLINT
                if k == "head" and p.front:
                    return rgb("0d1116") if 7 < p.y < 9 and p.ax < 4 else p.fur(*belly)
                if p.up and not skin and "wing_0" in k and -5 < p.z < 0 or p.up and not skin and "wing_1" in k and -3.4 < p.z < -.6:
                    return p.fur(*belly)  # the white shoulders
                return p.fur(*back)
            if name == "eagle_ray":
                back = ("2a3550", "323f5d", "3b496a", "455578")
                if p.down or k == "head" and p.y < 8.6:
                    return p.fur(*belly)
                if k == "head" and p.side and math.floor(p.y) == 9 and math.floor(p.z) == -11:
                    return DARK
                if p.up and "whip" not in k and (math.floor(p.x) + 2 * math.floor(p.z)) % 5 == 0 and rnd(p.x, p.z, 3) > .22:
                    return p.fur("dbe6ef", "eef4f8")
                return p.fur(*back)
            back = ("8d7650", "9a835c", "a8916a", "b59f79")
            if p.down:
                return p.fur(*belly)
            if k == "body" and p.side and p.y > 9 and p.z < -4 and math.floor(p.y) == 10 and p.ax > 2 or k == "head" and p.y > 9.9 and p.side and math.floor(p.y) == 10:
                return DARK
            if skin:
                if "whip" in k:
                    return p.fur("3f74c8", "4f86d6") if math.floor(p.x * 2) % 2 else p.fur(*back)
                if p.up and "head" not in k and rnd(math.floor(p.x / 2), math.floor(p.z / 2), 4) > .58 and math.floor(p.x) % 2 == math.floor(p.z) % 2:
                    return p.fur("2f6fd6", "4a8cf0")
            elif p.up and p.c > .66:
                return p.fur(*back) * .84
            return p.fur(*back)
        a.save(folder, paint, skins)


# ---------------------------------------------------------------- jellyfish

def jellyfish(folder):
    for name, scale, w, h, arms, strings in (("moon_jelly", .55, 14, 5, 2, 1), ("lion_jelly", 1.5, 14, 6, 3, 4), ("sting_jelly", .5, 10, 8, 4, 4)):
        a = Animal(name, scale)
        a.part("bell", (0, 20, 0))
        a.box((-w / 2, 20, -w / 2 + 2), (w, h - 2, w - 4), 0)
        a.box((-w / 2 + 2, 20, -w / 2), (w - 4, h - 2, w), 0)
        a.box((-w / 2 + 2, 20 + h - 2, -w / 2 + 2), (w - 4, 2, w - 4), 0)
        a.part("rim", (0, 20, 0), "bell")
        a.box((-w / 2 + 1, 18.5, -w / 2 + 1), (w - 2, 2, w - 2), 0)
        a.part("heart", (0, 21, 0), "bell")
        a.box((-3, 20.5, -3), (6, 2, 6), 0)
        for i, (x, z) in enumerate(((-2, -2), (2, -2), (2, 2), (-2, 2))):
            parent, y = "bell", 20
            for j in range(arms):
                a.part(f"arm_{i}_{j}", (x, y, z), parent)
                a.box((x - 1.5, y - 6, z), (3, 6, 0), 0)
                a.box((x, y - 6, z - 1.5), (0, 6, 3), 0)
                parent, y = f"arm_{i}_{j}", y - 6
        for i in range(8):
            g = i * math.pi / 4 + math.pi / 8
            x, z = round((w / 2 - 1.2) * math.cos(g), 2), round((w / 2 - 1.2) * math.sin(g), 2)
            parent, y = "bell", 19
            for j in range(strings):
                a.part(f"string_{i}_{j}", (x, y, z), parent, (0, 0, 0) if j else (0, -round(math.degrees(g)) + 90, 0))
                a.box((x - 1, y - 7, z), (2, 7, 0), 0)
                parent, y = f"string_{i}_{j}", y - 7
        looks = {"moon_jelly": {"": (("b9cfe8", "c8daef", "d8e6f5"), "e9a8d0", "dfeaf7"), "_blue": (("6fa8e8", "86b8ee", "9dc8f4"), "d6ecff", "a9d2f8")},
            "lion_jelly": {"": (("b8482a", "c95a30", "d96e3a", "e78648"), "8a2c1e", "e9a056"), "_gold": (("d99a34", "e3aa46", "edba5c", "f4ca76"), "b5651e", "f6d78c")},
            "sting_jelly": {"": (("a53f9c", "b551ac", "c566bc", "d37ecb"), "ffd1f4", "e6a3df"), "_amber": (("e0a24c", "eab261", "f2c278", "f8d291"), "8a4a1c", "f0c58a")}}[name]

        def paint(p, skin):
            bell, heart, thread = looks[skin]
            k = p.part
            if k == "heart":
                return rgb(heart) * (.9 + .15 * p.r)
            if "string" in k:
                return rgb(thread) * (.85 + .2 * p.r) if math.floor(p.x * 1.001 + .5 * math.sin(p.y * 1.3)) % 2 == 0 or p.r > .86 else None
            if "arm" in k:
                edge = .9 if (math.floor(p.y * 1) + math.floor(p.x + p.z)) % 2 else 1.06
                return p.fur(*bell) * edge if p.r > .16 else None
            if k == "rim":
                if p.up:
                    return None
                return rgb(thread) * (.9 if math.floor(p.x + p.z) % 2 else 1.03) if not p.down else None
            c = p.fur(*bell, bias=(p.y - 22) * .05)
            if p.up and name != "moon_jelly" and (abs(p.x) < .8 or abs(p.z) < .8 or abs(abs(p.x) - abs(p.z)) < .9):
                return rgb(heart) * .5 + c * .5
            if p.up and name == "moon_jelly" and p.y > 22 and 1.2 < math.hypot(abs(p.x) - 2.4, abs(p.z) - 2.4) < 2.4:
                return rgb(heart)
            if p.down:
                return None
            return c
        a.save(folder, paint, list(looks))


# ---------------------------------------------------------------- seahorse

def seahorse(folder):
    a = Animal("seahorse", .5)
    a.part("body", (0, 17, 0))
    a.box((-2.5, 13, -3), (5, 8, 6), 0)
    a.box((-2, 12, -4), (4, 7, 1), 0)
    a.part("neck", (0, 21, -.5), "body", (-16, 0, 0))
    a.box((-2, 20, -2.5), (4, 5, 4), 0)
    a.part("head", (0, 24.5, -1), "neck", (36, 0, 0))
    a.box((-2, 23, -4), (4, 4, 5), .05)
    a.box((-1, 23.4, -8), (2, 2, 4), 0)
    a.box((-1, 23.2, -9), (2, 2, 1), .15)
    a.part("crown", (0, 27, -1), "head")
    a.box((-.5, 27, -3), (1, 2, 1), 0)
    a.box((-.5, 27, -1), (1, 3, 1), 0)
    a.box((-.5, 27, 1), (1, 2, 1), 0)
    a.part("dorsal", (0, 17, 3), "body")
    a.box((0, 14.5, 3), (0, 5, 4), 0)
    for side, s in SIDES:
        a.part(side + "_fin", (2 * s, 23.4, .4), "neck", (0, 30 * s, 0))
        a.box((2 * s, 22.4, .4), (0, 2, 2), 0)
    parent, y = "body", 13
    for i, (w, h) in enumerate(((4, 4), (3, 4), (3, 3), (2, 3), (2, 3), (1, 3))):
        a.part(f"tail_{i}", (0, y, 0), parent)
        a.box((-w / 2, y - h, -w / 2), (w, h, w), .04 if i % 2 else 0)
        parent, y = f"tail_{i}", y - h
    coats = {"": ("d99a1e", "e6ac2c", "f0be40", "f7cf5a"), "_orange": ("c9501e", "d9622a", "e6763a", "f08c4e"), "_purple": ("70409c", "8150ad", "9363bd", "a679cc"),
        "_pink": ("d4688f", "e07c9f", "ea91b0", "f3a8c1"), "_green": ("4f8f4a", "5fa057", "71b167", "86c27a"), "_white": ("dcdccf", "e7e7dc", "f1f1e9", "fafaf5")}

    def paint(p, skin):
        coat = coats[skin]
        k = p.part
        if k == "dorsal" or "_fin" in k:
            return rgb(coat[3]) * (1.08 if math.floor(p.y) % 2 else .9) if (p.r > .1) else None
        if k == "head" and p.side and math.floor(p.y) == 25 and math.floor(p.z) in (-3, -2):
            return DARK if math.floor(p.z) == -3 else GLINT
        if k == "crown":
            return rgb(coat[3]) * 1.05
        ring = math.floor(p.y) % 2 == 0
        c = p.fur(*coat, bias=.12 if ring else -.2)
        if p.front and "tail" not in k and p.ax < 2 and p.y < 21:
            c = rgb(coat[3]) * (1.1 if ring else .95)
        return c if p.r > .07 else c * .75
    a.save(folder, paint, list(coats))


ALL = (humpback, blue_whale, sperm_whale, orca, great_white, hammerhead, reef_shark, whale_shark, rays, jellyfish, seahorse)
