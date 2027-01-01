"""The animals of the warm lands. Used by build_animals.py, and written in the same way."""
import math

from build_animals import DARK, GLINT, SIDES, Animal, feather, legs, rgb, rnd, soft, wings
from sea import block


def hide(p, *ramp, bias=0.0):
    """Skin without fur: broad folds, and only a little grain."""
    k = min(max((.8 * p.c + .2 * p.r - .5) * 1.3 + .5 + bias, 0), .999) * len(ramp)
    c = rgb(ramp[int(k)])
    return c * .93 if math.floor(p.y + 2.2 * soft(p.x, p.y, p.z, 5, 9)) % 4 == 0 and p.r > .3 else c


def patches(p, size, gap, seed=3):
    """A net of pale lines with dark patches between them: how far a place is inside its patch, and a number for the patch."""
    q = (p.x / size + 40, p.y / size + 40, p.z / size + 40)
    i = [math.floor(v) for v in q]
    near = []
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            for c in (-1, 0, 1):
                k = (i[0] + a, i[1] + b, i[2] + c)
                at = [k[n] + .15 + .7 * rnd(*k, seed + n) for n in range(3)]
                near.append((math.dist(at, q), rnd(*k, seed + 7)))
    near.sort()
    return near[1][0] - near[0][0] - gap, near[0][1]


def tail(a, parent, at, length, turn, tuft=3, thick=1):
    """A thin tail with a tuft."""
    x, y, z = at
    a.part("tail", at, parent, (turn, 0, 0))
    a.box((-thick / 2, y - length, z - thick / 2), (thick, length, thick), .1)
    a.part("tail_tip", (0, y - length, z), "tail", (-turn * .5, 0, 0))
    a.box((-thick / 2, y - length - tuft, z - .5), (thick, tuft, 1), .35)


# ---------------------------------------------------------------- elephant

def elephant(folder):
    coats = {
        "": (("605d5b", "6d6a67", "7a7673", "878380"), ("4c4947", "585553"), ("9a8580", "a8928b")),
        "_dusty": (("84563c", "935f43", "a26d4f", "b07b5c"), ("6a432f", "774d37"), ("b28069", "bf8e77")),
        "_dark": (("3c3c40", "47474b", "525257", "5e5e63"), ("2c2c2f", "353539"), ("6d6264", "7a6e70")),
        "_white": (("c9bfb6", "d6cdc4", "e2dad2", "ece5de"), ("b3a89e", "bfb4aa"), ("dfb9ae", "e8c6bc")),
    }
    for name in ("elephant", "elephant_cow", "elephant_calf"):
        bull, calf = name == "elephant", name == "elephant_calf"
        a = Animal(name, {"elephant": 1.5, "elephant_cow": 1.28, "elephant_calf": .62}[name], 256)
        a.part("body", (0, 25, 0))
        a.part("chest", (0, 25, -1), "body")
        block(a, -15, 0, 18, 13, 36, 2)
        a.box((-5, 35, -13), (10, 2, 10), .2)
        a.part("rump", (0, 25, 0), "body")
        block(a, -1, 13, 18, 13.5, 35.5, 2, -.15)
        a.box((-7, 16, 12.5), (14, 16, 2), .05)
        a.box((-4, 35, 1), (8, 1, 9), .25)
        tail(a, "rump", (0, 31, 14.5), 14, 8, 4)
        a.part("neck", (0, 29, -13), "chest")
        a.box((-6, 21, -18), (12, 14, 6))
        a.part("head", (0, 30, -17), "neck", (4, 0, 0))
        a.box((-6, 24, -26), (12, 13, 10))
        a.box((-5, 36, -25), (10, 3, 8), .1)
        a.box((-4, 22.5, -27), (8, 8, 3), .1)
        a.box((-3.5, 29, -27), (7, 7, 2), 0)
        a.part("jaw", (0, 24, -20), "head")
        a.box((-2.5, 20.5, -26), (5, 4, 7), 0)
        y = 30
        parent = "head"
        for i, (w, h, turn) in enumerate(((6, 6, -22), (5, 6, 12), (5, 5, 8), (4, 5, 4), (4, 4, -8), (3, 4, -16))):
            z = -26.5
            a.part(f"trunk_{i}", (0, y, z), parent, (turn, 0, 0))
            a.box((-w / 2, y - h, z - w / 2), (w, h + 1, w), .06 if i % 2 else 0)
            parent, y = f"trunk_{i}", y - h
        for side, s in SIDES:
            a.part(side + "_ear", (5.8 * s, 35, -18), "head", (0, 0, 0))
            a.box((5.8 * s - (0 if s > 0 else 12), 24, -18.5), (12, 12, 1), .05)
            a.box((5.8 * s - (0 if s > 0 else 14), 27, -18.5), (14, 8, 1), 0)
            a.box((5.8 * s - (0 if s > 0 else 9), 19, -18.5), (9, 6, 1), 0)
            a.box((5.8 * s - (0 if s > 0 else 6), 16.5, -18.5), (6, 3, 1), -.04)
            if not calf:
                n = 9 if bull else 6
                a.part(side + "_tusk", (3.4 * s, 25, -26), "head", (38, -10 * s, 0))
                a.box((3.4 * s - 1, 24, -26 - n), (2, 2, n + 1), .1 if bull else -.25)
                a.part(side + "_tusk_tip", (3.4 * s, 25, -26 - n), side + "_tusk", (-32, 9 * s, 0))
                a.box((3.4 * s - 1, 24, -25.6 - n * 1.8), (2, 2, round(n * .8)), -.18 if bull else -.42)
        legs(a, "front", 5.3, 18, -9.5, (7, 11, 7), (6, 9, 6), (7, 2, 7), 8.6, 8.4, "chest", (7, 12, 11, 5, 0))
        legs(a, "hind", 5.3, 18, 8, (7, 11, 8), (6, 9, 6), (7, 2, 7), 8.6, 8.4, "rump", (7, 13, 12, 6, 0))

        def paint(p, skin):
            coat, dark, pink = coats[skin]
            k = p.part
            if "tusk" in k:
                return p.fur("e8dcc0", "f1e7cf", "f9f2e0")
            if k == "tail_tip":
                return p.fur("1c1a19", "282523")
            if k.endswith("foot"):
                if p.front and p.y < 1.5 and math.floor(p.x + 40) % 2:
                    return p.fur("c9b9a2", "d8c9b2")
                return hide(p, *dark)
            if k.endswith("_ear"):
                edge = p.ax > 15 or p.y < 20
                if p.y > 34.9 or p.ax > 18.6 or p.y < 17.6 or p.ax > 16.8 and (p.y > 34 or p.y < 28):
                    return hide(p, *dark)
                if p.back and (abs(p.y - 27 + .5 * (p.ax - 6)) < .5 or abs(p.y - 31 - .1 * (p.ax - 6)) < .5) and p.r > .3:  # veins
                    return hide(p, *dark, bias=.2)
                if p.front or p.back:
                    if p.c > (.5 if edge else .68) and p.ax > 10:  # worn pink at the edges
                        return p.fur(*pink)
                    return p.fur(*coat, bias=.28 if p.back else -.1)
                return p.fur(*coat)
            if "trunk" in k:
                c = hide(p, *coat, bias=.12)
                return c * .82 if math.floor(p.y) % 2 == 0 and not p.back else p.fur(*pink) if p.front and p.c > .74 else c
            if k == "head":
                if p.side and math.floor(p.y) == 30 and math.floor(p.z) in (-24, -23):
                    return DARK if math.floor(p.z) == -24 else rgb("5b3a1e")
                if p.side and math.floor(p.y) in (29, 31) and math.floor(p.z) in (-24, -23):
                    return hide(p, *dark)
                if p.front and p.y > 31 and p.c > .66:
                    return p.fur(*pink)
                return hide(p, *coat, bias=.15 if p.up else .05)
            if k == "jaw":
                return p.fur(*pink) if p.up else hide(p, *dark)
            if calf and p.up and p.r > .8:
                return p.fur("5a3a26", "6b4630")
            if p.down:
                return hide(p, *dark)
            if ("front" in k or "hind" in k) and math.floor(p.y) in (9, 10) and not p.side and p.r > .35:
                return hide(p, *dark)
            return hide(p, *coat, bias=(p.y - 22) * .02)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- giraffe

def giraffe(folder):
    # The patches, the net between them, and how wide that net is.
    coats = {
        "": (("8a4f26", "9a5b2e", "aa6937"), ("e0c496", "ead2a8", "f2dfbb"), .12),
        "_dark": (("3d2415", "4b2e1b", "5a3822"), ("cfae7c", "dbbd8d", "e6cb9f"), .15),
        "_golden": (("c98a3c", "d69a4a", "e1aa5c"), ("f1e2bf", "f7ebcf", "fcf4e0"), .2),
        "_white": (("dccdb4", "e5d8c2", "ece1ce"), ("f4eee2", "faf6ee", "fffdf8"), .16),
    }
    for name in ("giraffe", "giraffe_calf"):
        calf = name == "giraffe_calf"
        a = Animal(name, .56 if calf else 1.12, 256)
        a.part("body", (0, 33, 0))
        a.part("chest", (0, 33, -1), "body")
        block(a, -11, 0, 10, 27, 41, 1)
        a.box((-3, 40, -10), (6, 3, 8), .1)
        a.part("rump", (0, 33, 0), "body")
        block(a, -1, 9, 10, 27.5, 39, 1, -.1)
        a.box((-3, 38.4, -3), (6, 2, 5), .05)
        tail(a, "rump", (0, 37, 9), 13, 10, 5)
        y, parent = 38, "chest"
        for i, (w, d, h, turn) in enumerate(((7, 8, 8, 34), (5, 7, 8, -7), (5, 5, 8, -5), (4, 5, 8, -3))):
            a.part(f"neck_{i}", (0, y, -8), parent, (turn, 0, 0))
            a.box((-w / 2, y - 1, -8 - d / 2), (w, h + 2, d), .02 if i % 2 else 0)
            a.box((-.5, y, -8 + d / 2), (1, h, 2), .1)
            parent, y = f"neck_{i}", y + h
        a.part("head", (0, y + 1, -8), parent, (4, 0, 0))
        a.box((-2.5, y - 1, -12), (5, 6, 7), .05)
        a.box((-2, y - .6, -17), (4, 4, 5), .1)
        a.box((-1.5, y - .8, -19.5), (3, 4, 3), .12)
        a.part("jaw", (0, y - .4, -12), "head")
        a.box((-1.5, y - 2, -18.5), (3, 1, 8), .15)
        for side, s in SIDES:
            a.part(side + "_horn", (1.4 * s, y + 5, -8), "head", (-16, 0, 7 * s))
            a.box((1.4 * s - .5, y + 4.5, -8.5), (1, 5, 1), .12)
            a.box((1.4 * s - .5, y + 8.5, -8.5), (1, 2, 1), .4)
            a.part(side + "_ear", (2.4 * s, y + 3.6, -6.5), "head", (0, 0, 74 * s))
            a.box((2.4 * s - 1, y + 3.6, -7), (2, 5, 1), .1)
        legs(a, "front", 3.1, 31, -7.8, (4, 17, 4), (3, 15, 3), (4, 2, 4), 15, 14.8, "chest", (5, 13, 7, 3, 0))
        legs(a, "hind", 3.1, 31, 6, (4, 17, 5), (3, 15, 3), (4, 2, 4), 15, 14.8, "rump", (5, 14, 8, 3, 0))
        top = y

        def paint(p, skin):
            dark, net, gap = coats[skin]
            k = p.part
            if k.endswith("foot"):
                return p.fur("3a2a20", "4a372a")
            if k == "tail_tip":
                return p.fur("1d1410", "2a1d16")
            if "horn" in k:
                return p.fur("231811", "32231a") if p.y > top + 8 else p.fur(*dark)
            if k.endswith("_ear"):
                return p.fur(*net, bias=.2) if p.front and abs(p.ax - 2.4) < .6 else p.fur(*net, bias=-.3)
            if k in ("head", "jaw"):
                y = math.floor(p.y - top)
                if k == "head" and p.side and -12 <= p.z < -5:
                    if y == 2 and math.floor(p.z) in (-11, -10):
                        return DARK if math.floor(p.z) == -11 else rgb("2a190f")
                    if y == 3 and math.floor(p.z) in (-12, -11, -10):  # lashes
                        return rgb("1d120b")
                if k == "jaw" or p.z < -17:
                    if p.front and math.floor(p.ax) == 1 and y == 1:
                        return rgb("2c1c14")
                    return p.fur(*net, bias=-.1)
                if p.up or p.front:
                    return p.fur(*dark, bias=.1)
                inside, tone = patches(p, 3.2, .26)
                return p.fur(*dark, bias=.2) if inside > 0 and p.y > top + .5 else p.fur(*net)
            if "neck" in k and p.z > -5.2 and p.ax < .8 and not p.front and (p.back or p.side and p.ax < .7):
                return p.fur("6a3a1c", "7a4624", "8a532d") if skin != "_white" else p.fur("d8c8ae", "e2d4bd")
            if p.y < 13 + 2 * p.c and ("front" in k or "hind" in k):
                return p.fur(*net, bias=(8 - p.y) * .03)
            size = 5.6 if "neck" not in k and p.y > 22 else 4.6
            inside, tone = patches(p, size, gap)
            if p.down or inside < 0:
                return p.fur(*net)
            return p.fur(*dark, bias=(tone - .5) * .5) * (.9 if inside > .5 else 1)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- zebra

def zebra(folder):
    black, white = ("15131a", "1e1b22", "27242b"), ("dedad2", "ebe8e1", "f6f4ef")
    coats = {"": (black, white), "_brown": (("4a2f20", "593a28", "684631"), ("d9c5a4", "e4d3b6", "eee0c8")), "_golden": (("c49a5c", "cfa86c", "d9b67e"), ("f0e6d2", "f7f0e1", "fdf9ef")), "_dotted": (white, black)}
    for name in ("zebra", "zebra_foal"):
        foal = name == "zebra_foal"
        a = Animal(name, .62 if foal else 1.06, 128)
        a.part("body", (0, 18, 0))
        a.part("chest", (0, 18, -1), "body")
        block(a, -11, 0, 9, 12, 23, 1)
        a.box((-2.5, 22, -10), (5, 2, 6), .05)
        a.part("rump", (0, 18, 0), "body")
        block(a, -1, 10, 9, 12.4, 23, 1, .08)
        a.part("tail", (0, 21.5, 10), "rump", (14, 0, 0))
        a.box((-.5, 14, 9.5), (1, 8, 1), .1)
        a.part("tail_tip", (0, 14, 10), "tail", (-8, 0, 0))
        a.box((-.5, 8, 9.5), (1, 6, 1), .4)
        a.part("neck", (0, 19.5, -9), "chest", (44, 0, 0))
        a.box((-2.5, 16.5, -12.5), (5, 9, 8), .1)
        a.box((-.5, 18, -5), (1, 8, 3), .12)
        a.part("neck_top", (0, 25, -9), "neck", (-10, 0, 0))
        a.box((-2, 24, -12), (4, 7, 6), .1)
        a.box((-.5, 24, -6.5), (1, 8, 3), .1)
        a.part("head", (0, 30, -9), "neck_top", (-6, 0, 0))
        a.box((-2.5, 26.5, -14), (5, 6, 7), 0)
        a.box((-2, 26.4, -19), (4, 4, 5), .1)
        a.box((-2, 26, -21), (4, 4, 3), .02)
        a.box((-.5, 31.5, -11), (1, 2, 4), .1)
        a.part("jaw", (0, 27, -13), "head")
        a.box((-1.5, 25, -20), (3, 1, 7), .2)
        for side, s in SIDES:
            a.part(side + "_ear", (1.7 * s, 32, -8.5), "head", (0, 0, 16 * s))
            a.box((1.7 * s - 1, 32, -9), (2, 4, 1), .1)
        legs(a, "front", 2.8, 16, -8, (3, 9, 4), (2, 8, 2), (3, 2, 3), 7.2, 7.8, "chest", (4, 9, 6, 2, 0))
        legs(a, "hind", 2.8, 16.5, 7.2, (3, 9, 5), (2, 8, 2), (3, 2, 3), 7.5, 8, "rump", (4, 11, 8, 3, 0))

        def paint(p, skin):
            dark, pale = coats[skin]
            k = p.part
            dots = skin == "_dotted"
            if k.endswith("foot"):
                return p.fur("1a1614", "262120")
            if k == "tail_tip":
                return p.fur("18151a", "252127") if not dots else p.fur(*pale)
            wave = 1.6 * (soft(p.x * .6, p.y, p.z, 5, 4) - .5)
            if k in ("head", "jaw"):
                if p.z < -18.6 or k == "jaw" and p.z < -17:
                    if p.front and math.floor(p.ax) == 1 and math.floor(p.y) == 28:
                        return rgb("050406")
                    return p.fur("1b181c", "262227") if skin != "_golden" else p.fur("a98254", "b89164")
                if p.side and math.floor(p.y) == 30 and math.floor(p.z) in (-13, -12):
                    return DARK if math.floor(p.z) == -13 else rgb("20140e")
                if dots:
                    return p.fur(*pale)
                if p.up or p.front:
                    stripe = math.floor(p.x + 50) % 2 == 0
                else:
                    stripe = math.sin((p.y * .9 + p.z * .75 + wave) * 1.7) > .05
                return p.fur(*(dark if stripe else pale))
            if k.endswith("_ear"):
                return p.fur(*pale) if (p.front and p.y < 35) else p.fur(*dark)
            if dots:  # a rare one, born with spots in place of stripes
                inside, _ = patches(p, 2.6, 0)
                return p.fur("e6e2da", "f6f4ef") if inside > .55 and p.y > 8 else p.fur(*pale)
            if p.down and k in ("chest", "rump"):
                return p.fur(*pale)
            quagga = skin == "_brown"
            leg = ("front" in k or "hind" in k)
            if leg and "haunch" not in k:
                stripe = math.sin((p.y + wave * .6) * (1.9 if p.y > 9 else 2.3)) > .1
                if quagga:
                    return p.fur(*pale, bias=.1)
            elif k == "rump" and p.z > 3 or "hind_haunch" in k:  # broad bands that bend over the hips
                stripe = math.sin((p.y * .95 - (p.z - 4) * .5 + wave) * 1.35) > .08
                if quagga:
                    return p.fur("9c7048", "a97c53", "b78960", bias=(p.y - 18) * .05)
            else:
                stripe = math.sin((p.z + (.35 * (p.y - 18) if "neck" not in k else .9 * p.y) + wave) * 1.5) > .05
                if quagga and k == "rump":
                    return p.fur("9c7048", "a97c53", "b78960", bias=(p.y - 18) * .05)
            if p.up and p.ax < .8 and k in ("chest", "rump"):
                stripe = True
            if "neck" in k and p.ax < .7 and p.z > -5 + (.2 if k == "neck" else -1.5) and p.back:
                return p.fur(*dark)
            return p.fur(*(dark if stripe else pale))
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- lion

def lion(folder):
    # The coat, the belly, the mane inside, the mane outside.
    coats = {
        "": (("b07f44", "bd8c50", "c9995d", "d4a76c"), ("dcc095", "e6cea8", "efdcbb"), ("b5702c", "c27e38", "ce8d47"), ("6b3d1c", "7c4923", "8c562c")),
        "_dark": (("94693a", "a17645", "ae8351", "ba905e"), ("cbac80", "d6ba91", "e0c8a3"), ("4a2c18", "58361e", "664126"), ("1a120e", "251a14", "31231b")),
        "_pale": (("cfae7a", "d9ba88", "e2c697", "ebd2a7"), ("eddcbd", "f4e7ce", "faf1de"), ("d4a866", "deb576", "e7c287"), ("b08148", "bd8e55", "c99b63")),
        "_white": (("e3dccf", "ece6da", "f4efe5", "fbf8f1"), ("f3eee4", "f9f5ed", "fefcf7"), ("e9dfcb", "f0e8d7", "f7f1e3"), ("d3c5aa", "ddd0b7", "e6dbc5")),
    }
    for name in ("lion", "lioness", "lion_cub"):
        male, cub = name == "lion", name == "lion_cub"
        a = Animal(name, {"lion": 1.12, "lioness": 1.0, "lion_cub": .52}[name], 128)
        a.part("body", (0, 14, 0))
        a.part("chest", (0, 14.5, -1), "body")
        block(a, -11, 0, 8, 9, 19, 1, .1)
        a.part("rump", (0, 14.5, 0), "body")
        block(a, -1, 11, 8, 9.8, 18.6, 1, -.08)
        for i, n in enumerate((8, 8, 4)):
            a.part(f"tail_{i}", (0, 17.4, [11, 18.6, 26.2][i]), "rump" if i == 0 else f"tail_{i - 1}", ((-52, 24, 22)[i], 0, 0))
            a.box((-.5, 16.9, [11, 18.6, 26.2][i]), (1, 1, n), .08 if i < 2 else .5)
        a.part("neck", (0, 16, -10), "chest", (-6, 0, 0))
        a.box((-3, 12.5, -15), (6, 7, 7), .1)
        a.part("head", (0, 18, -14), "neck", (6, 0, 0))
        a.box((-3.5, 15, -20), (7, 7, 7), 0)
        a.box((-2, 15, -23), (4, 3, 3), .2)
        a.box((-1, 17.6, -22.6), (2, 2, 4), .1)
        a.part("jaw", (0, 15.6, -18), "head")
        a.box((-1.5, 13.6, -22.4), (3, 1, 6), .25)
        if male:
            a.part("mane", (0, 17.5, -14), "neck")
            block(a, -17, -14, 13, 10, 25, 2)
            block(a, -14, -10, 15, 7, 24, 2, .05)
            block(a, -10.2, -6.2, 12, 7, 22, 2, .1)
            a.part("bib", (0, 11, -12), "mane", (-8, 0, 0))
            a.box((-3.5, 4.5, -14), (7, 7, 6), .1)
        for side, s in SIDES:
            a.part(side + "_ear", (2.9 * s, 21.6, -17), "head", (0, 0, 26 * s))
            a.box((2.9 * s - 1, 21.2, -17.5), (2, 3 if male else 2, 1), .35)
        legs(a, "front", 2.7, 12, -8, (3, 7, 4), (3, 6, 3), (4, 2, 5), 5.3, 5.7, "chest", (3, 7, 6, 3, 0))
        legs(a, "hind", 2.7, 12.4, 7.6, (3, 7, 5), (2, 6, 3), (4, 2, 5), 5.5, 5.9, "rump", (3, 8, 7, 3, 0))

        def paint(p, skin):
            coat, pale, inner, outer = coats[skin]
            k = p.part
            if k in ("mane", "bib"):
                edge = max(p.ax / 7.5, abs(p.y - 16.5) / 9)
                deep = p.z > -13 or k == "bib"
                lock = math.floor(p.x * .8 + p.z * .9 + 60 + 2 * p.c) % 3 == 0
                return p.fur(*(outer if deep or edge > .86 else inner), bias=-.25 if lock else .12)
            if k == "tail_2":
                return p.fur(*outer) if skin != "_white" else p.fur("c3b394", "cfc0a3")
            if k in ("head", "jaw"):
                y, z = math.floor(p.y), math.floor(p.z)
                if k == "jaw":
                    return p.fur("7c3232", "923f3c") if p.up else p.fur(*pale)
                if p.front and p.z < -22 and y == 18 and p.ax < 1.2 or p.up and p.z < -22 and p.ax < 1.2 and p.y > 19:
                    return p.fur("3a2420", "48302a") if skin != "_white" else p.fur("c98a80", "d3978d")
                if p.z < -19.9 and p.y < 18.3:
                    return (rgb("8a6a48") if p.side and p.r > .7 else p.fur(*pale, bias=.2))
                if p.front and y == 19 and 1.6 < p.ax < 3.6:
                    return (rgb("d99a2b") if skin != "_white" else rgb("6fb4d6")) if math.floor(p.ax) == 2 else DARK
                if p.front and y == 20 and 1.6 < p.ax < 3.6:
                    return p.fur(*outer, bias=-.2) if skin != "_white" else p.fur("b8a98c", "c4b598")
                if p.front and y in (17, 18) and p.ax > 1.6:
                    return p.fur(*pale)
                if cub and p.up and p.r > .6:
                    return p.fur(*inner)
                return p.fur(*coat, bias=.1)
            if k.endswith("_ear"):
                return p.fur(*pale) if p.front and p.y < 22.6 else p.fur(*(outer if p.back else coat))
            if p.down or k in ("chest", "rump") and p.y < 10.6 + p.c:
                return p.fur(*pale)
            if k.endswith("foot"):
                return p.fur(*pale, bias=-.1) * (.8 if p.front and p.y < 1.4 and math.floor(p.x + 40) % 2 else 1)
            if cub and p.y > 5 and rnd(int((p.y + 40) // 2), int((p.z + 40) // 2), 5) > .62 and p.r > .2:
                return p.fur(*inner, bias=-.1)
            return p.fur(*coat, bias=(p.y - 13) * .035)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- rhino

def rhino(folder):
    coats = {
        "": (("77746f", "84817b", "918d87", "9d9993"), ("5d5a56", "696662"), ("a48f86", "b09b91")),
        "_dark": (("47454a", "525055", "5d5b60", "69666b"), ("343237", "3e3c41"), ("75696a", "827576")),
        "_mud": (("8c6a4b", "997756", "a68462", "b29170"), ("6c4f37", "795b41"), ("ad8a72", "ba987f")),
        "_white": (("c6beb5", "d2cac1", "ddd6ce", "e7e1da"), ("aea59b", "bab1a7"), ("dcb8ad", "e5c4ba")),
    }
    for name in ("rhino", "rhino_calf"):
        calf = name == "rhino_calf"
        a = Animal(name, .58 if calf else 1.22, 256)
        a.part("body", (0, 18, 0))
        a.part("chest", (0, 18, -1), "body")
        block(a, -14, 0, 16, 8, 26, 2)
        a.box((-4, 25, -13), (8, 3, 8), .15)
        a.part("rump", (0, 18, 0), "body")
        block(a, -1, 13, 16, 8.4, 25.6, 2, -.12)
        a.box((-6, 11, 12.5), (12, 12, 2), 0)
        tail(a, "rump", (0, 23, 14.4), 8, 10, 2)
        a.part("neck", (0, 19, -12), "chest", (12, 0, 0))
        block(a, -19, -11, 13, 11, 25, 2)
        a.part("head", (0, 18, -18), "neck", (16, 0, 0))
        a.box((-4.5, 12.5, -25), (9, 9, 8), 0)
        a.box((-3.5, 12, -31), (7, 7, 7), .05)
        a.box((-4, 11.4, -34), (8, 6, 4), 0)
        a.part("jaw", (0, 13, -24), "head")
        a.box((-3, 10.2, -33), (6, 2, 9), .05)
        if not calf:
            a.part("horn", (0, 17.6, -32), "head", (-14, 0, 0))
            a.box((-1.5, 17, -33.6), (3, 4, 4), .05)
            a.part("horn_mid", (0, 20.6, -31.8), "horn", (-14, 0, 0))
            a.box((-1, 20, -32.8), (2, 5, 2), .2)
            a.part("horn_tip", (0, 24.6, -31.8), "horn_mid", (-14, 0, 0))
            a.box((-.5, 24, -32.3), (1, 5, 1), .25)
            a.part("horn_back", (0, 19, -26.5), "head", (-10, 0, 0))
            a.box((-1, 18.4, -27.5), (2, 4, 2), .25)
            a.box((-.5, 22, -27), (1, 2, 1), .2)
        else:
            a.part("horn", (0, 18, -31.5), "head")
            a.box((-1, 17.4, -32.5), (2, 2, 2))
        for side, s in SIDES:
            a.part(side + "_ear", (3.4 * s, 21, -19), "head", (-8, 0, 20 * s))
            a.box((3.4 * s - 1.5, 21, -19.5), (3, 4, 1), .1)
            a.box((3.4 * s - .5, 24.6, -19.5), (1, 1, 1), .1)
        legs(a, "front", 4.7, 12, -8.5, (6, 8, 6), (5, 6, 5), (6, 2, 6), 5.4, 5.6, "chest", (6, 9, 10, 5, 0))
        legs(a, "hind", 4.7, 12.4, 8, (6, 8, 7), (5, 6, 5), (6, 2, 6), 5.6, 5.8, "rump", (7, 10, 11, 6, 0))

        def paint(p, skin):
            coat, dark, pink = coats[skin]
            k = p.part
            if "horn" in k:
                return p.fur("5b5044", "6b5f51", "7c6f60", bias=(p.y - 21) * .06)
            if k == "tail_tip":
                return p.fur("201d1c", "2b2726")
            if k.endswith("foot"):
                return p.fur("b3a691", "c2b5a0") if p.front and p.y < 1.5 and math.floor(p.x + 41) % 2 else hide(p, *dark)
            if k.endswith("_ear"):
                return p.fur(*pink) if p.front and abs(p.ax - 3.4) < 1 and p.y < 24.5 else hide(p, *coat) if p.y < 24.5 else p.fur(*dark)
            if k in ("head", "jaw"):
                if p.side and math.floor(p.y) == 18 and math.floor(p.z) in (-25, -24):
                    return DARK if math.floor(p.z) == -25 else rgb("3b2415")
                if p.side and math.floor(p.y) in (17, 19) and math.floor(p.z) in (-25, -24):
                    return hide(p, *dark)
                if p.front and p.z < -33 and math.floor(p.ax) == 2 and math.floor(p.y) == 15:
                    return rgb("2a2322")
                if p.z < -32 and p.y < 13.5:
                    return p.fur(*pink)
                return hide(p, *coat, bias=.1)
            # Folds: behind the shoulder, before the hip, and around the neck.
            if k in ("chest", "rump") and not p.up and (abs(p.z + 3.4 + .1 * (p.y - 18)) < .8 or abs(p.z - 4 + .12 * (p.y - 18)) < .8) or k == "neck" and abs(p.z + 13.5) < .7:
                return hide(p, *dark)
            if skin == "_mud" and p.y < 14 + 5 * p.c and k != "neck":
                return p.fur("5a3f2a", "684a32", "76563c")
            if p.down:
                return hide(p, *dark)
            return hide(p, *coat, bias=(p.y - 16) * .02)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- flamingo

def flamingo(folder):
    a = Animal("flamingo", .8, 128)
    a.part("body", (0, 24, 0), turn=(-10, 0, 0))
    a.box((-3, 20.5, -5), (6, 7, 9))
    a.box((-2.5, 21, -6.4), (5, 6, 2), 0)
    a.box((-2.5, 21.4, 3), (5, 5, 4), 0)
    a.part("tail", (0, 24.5, 6.6), "body", (-20, 0, 0))
    a.box((-2, 23.6, 6), (4, 2, 4), -.05)
    y, parent = 25, "body"
    for i, (h, turn) in enumerate(((5, 74), (5, -44), (5, -34), (5, 2), (4, 20))):
        a.part(f"neck_{i}", (0, y, -5.4), parent, (turn, 0, 0))
        a.box((-1, y - .5, -6.4), (2, h + 1, 2), [.3, .18, .1, .04, .02][i])
        parent, y = f"neck_{i}", y + h
    a.part("head", (0, y, -5.4), parent, (4, 0, 0))
    a.box((-1.5, y - .6, -8), (3, 3, 4), .02)
    a.part("beak", (0, y + .6, -8), "head", (20, 0, 0))
    a.box((-1, y - .2, -11), (2, 2, 3), .1)
    a.part("beak_tip", (0, y + .8, -10.8), "beak", (52, 0, 0))
    a.box((-1, y - .4, -14), (2, 2, 3), 0)
    a.part("jaw", (0, y - .2, -8), "head", (24, 0, 0))
    a.box((-.5, y - 1, -10.8), (1, 1, 3), .3)
    wings(a, 3, 26.6, -3.6, (8, 9, 9), (8, 8, 7), fold=((3, 20.6, -4.6), (6, 12)))
    for side, s in SIDES:
        a.part(side + "_leg", (1.5 * s, 21.6, .5), "body", (10, 0, 0))
        a.box((1.5 * s - 1, 19, -.5), (2, 3, 2), .1)
        a.box((1.5 * s - .5, 11, 0), (1, 9, 1), .05)
        a.part(side + "_shin", (1.5 * s, 11, .5), side + "_leg")
        a.box((1.5 * s - .5, .6, 0), (1, 11, 1), 0)
        a.box((1.5 * s - .5, 10.4, 0), (1, 1, 1), .28)
        a.part(side + "_foot", (1.5 * s, .5, .5), side + "_shin")
        a.box((1.5 * s - 1.5, 0, -2.9), (3, 1, 4), -.15)
    top = y
    coats = {
        "": (("e8839a", "ee94a8", "f4a6b6", "f9b9c5"), ("d9506e", "e3637f"), ("efa0ab", "e07f92")),
        "_pale": (("efc4c8", "f4d1d3", "f8dddd", "fce9e8"), ("e88da0", "ef9fae"), ("e9a9a6", "d98f90")),
        "_scarlet": (("d84a3e", "e2594a", "ea6a59", "f17d6b"), ("b92d2c", "c83a36"), ("d9776a", "c55a50")),
        "_grey": (("a9a29c", "b5aea8", "c1bab4", "cdc7c1"), ("837c77", "918a84"), ("7d7873", "6c6762")),
    }

    def paint(p, skin):
        coat, strong, feet = coats[skin]
        k = p.part
        if k == "beak":
            return p.fur("f3dcd2", "f8e6de")
        if k == "beak_tip":
            return p.fur("1a1719", "262224") if p.z < -11.8 else p.fur("f0b7b2", "e9a7a4")
        if k == "jaw":
            return p.fur("efd3c9", "2a2425") if p.z < -10 else p.fur("f3dcd2", "f8e6de")
        if "foot" in k or "shin" in k or k.endswith("_leg") and p.y < 19:
            knee = 10.3 < p.y < 11.6
            return p.fur(*feet) * (.82 if knee else 1)
        if k == "head":
            if p.side and math.floor(p.y - top) == 1 and math.floor(p.z) in (-8, -7):
                return DARK if math.floor(p.z) == -7 else rgb("f2dc72")
            return p.fur(*coat, bias=.15)
        if "fold" in k:
            if p.y < 22 or p.z > 5:
                return p.fur("1f1b1e", "2c2629") if p.z > 3 and p.y < 23 else p.fur(*strong)
            return p.fur(*(strong if p.r > .55 else coat), bias=.1)
        if "wing" in k:
            if p.z < -1.6:
                return p.fur(*strong)
            return feather(p, ("1f1b1e", "2c2629") if "tip" in k or p.z > 1.5 else strong, -2.6, 8 if "tip" not in k else 7)
        return p.fur(*coat, bias=(p.y - 24) * .03)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- toucan

def toucan(folder):
    a = Animal("toucan", .5, 128)
    a.part("body", (0, 7, 0), turn=(-34, 0, 0))
    a.box((-3, 3, -5), (6, 7, 9))
    a.box((-2.5, 3.5, -6.5), (5, 6, 2), 0)
    a.box((-2.5, 4, 3.5), (5, 5, 3), 0)
    a.part("tail", (0, 7.5, 6), "body", (20, 0, 0))
    a.box((-2, 7, 5.6), (4, 1, 9), 0)
    a.part("head", (0, 10, -4.6), "body", (34, 0, 0))
    a.box((-2.5, 8.5, -8), (5, 6, 6), 0)
    a.part("beak", (0, 12, -7.6), "head", (4, 0, 0))
    a.box((-1.5, 11, -13), (3, 3, 6), .1)
    a.box((-1, 11, -17), (2, 3, 4), .2)
    a.part("beak_tip", (0, 12.6, -16.8), "beak", (24, 0, 0))
    a.box((-1, 11.4, -19), (2, 2, 2), .1)
    a.part("jaw", (0, 10.9, -7.6), "head", (4, 0, 0))
    a.box((-1, 9.4, -16.6), (2, 1, 9), .3)
    wings(a, 3, 9, -3.5, (5, 5, 5), (6, 6, 5), fold=((3, 3.6, -4), (6, 10)))
    for side, s in SIDES:
        a.part(side + "_leg", (1.4 * s, 3.4, .5), "body", (34, 0, 0))
        a.box((1.4 * s - .5, .4, 0), (1, 3, 1), .15)
        a.part(side + "_foot", (1.4 * s, .5, .5), side + "_leg")
        a.box((1.4 * s - 1, 0, -1.9), (2, 1, 4), -.1)
    black = ("121216", "1a1a20", "23232a")
    # The body, the bib, the patch below the tail, the skin around the eye, the beak above, below and at its tip.
    coats = {
        "": (black, ("efece4", "f8f6f0"), "c22f2a", "4f9bd0", ("e07a1c", "ea8c2c", "f29d3f"), ("d8641a", "e27426"), "15130f"),
        "_rainbow": (black, ("efd23a", "f6df55"), "c9302b", "7cc452", ("7fbf3f", "9acb4a", "e2a03a"), ("4aa6cf", "62b6d8"), "b9322c"),
        "_chestnut": (black, ("f0cf35", "f7dd50"), "c22f2a", "7cb850", ("e8c63a", "f0d24c", "f6de62"), ("5a2b1a", "6a3522"), "e8c63a"),
        "_red": (black, ("e8473a", "f05c4b"), "e04438", "3f8fd0", ("1b1a1e", "26252a", "313036"), ("232228", "2e2d33"), "1b1a1e"),
    }

    def paint(p, skin):
        body, bib, below, ring, beak, lower, tip = coats[skin]
        k = p.part
        if k == "beak_tip":
            return rgb(tip) * (1 if p.r > .4 else 1.12)
        if k == "beak":
            if p.z > -8.4:
                return rgb("17151a")
            if p.z < -15.6 and p.y > 12 and skin == "":
                return rgb(tip)
            if skin == "_rainbow" and p.side and p.y < 12.3 and p.z < -9:
                return p.fur("e88a2a", "ef9b3d")
            return p.fur(*beak, bias=.2 if p.up else -.05)
        if k == "jaw":
            return rgb("8a2f2c") if p.up else p.fur(*lower)
        if "foot" in k or "leg" in k:
            return p.fur("5f86a8", "7096b6") if skin != "_red" else p.fur("3f4d5c", "4d5b6a")
        if k == "head":
            y, z = math.floor(p.y), math.floor(p.z)
            if p.side and y == 12 and z == -7:
                return DARK
            if p.side and y in (11, 12, 13) and z in (-8, -7, -6) and not (y != 12 and z == -6):
                return rgb(ring)
            return p.fur(*bib) if p.y < 11.6 and p.z < -4.6 or p.down else p.fur(*body)
        if k == "body":
            if p.front or p.z < -4 and p.side:
                return p.fur(*bib)
            if p.down:
                return p.fur(below, below) if p.z > 2.5 else p.fur(*(bib if p.z < -3 else body))
            return p.fur(*body)
        if "wing" in k:
            return p.fur(*body) if p.z < -1.5 else feather(p, body, -2.5, 6 if "tip" not in k else 5)
        if k == "tail":
            return feather(p, body, 5.6, 9)
        return p.fur(*body, bias=.1 if math.floor(p.z + 40) % 3 else -.2)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- peacock

def peacock(folder):
    # Neck and breast, the back, the wings, the train, the eye (ring, disc, heart).
    coats = {
        "": (("1b3f9e", "2450b4", "2f63c8", "3d78d8"), ("2e6b4a", "3b7f58", "4a9468"), ("8a7a5c", "9a8a6a", "aa9a7a"), ("3c6b2a", "4b7d33", "5b9040", "6fa44e"), ("b98a3a", "2aa6a8", "1a2f86")),
        "_green": (("1f6b4a", "2a7f58", "379468", "48a97a"), ("6b7a2e", "7f8f3a", "93a348"), ("27506b", "31607e", "3d7090"), ("4a5f1e", "5c7328", "6e8733", "829b42"), ("c9a03a", "35b08a", "1a3f5c")),
        "_dark": (("14204f", "1b2b66", "24387d", "2f4794"), ("23262e", "2d313b", "383d48"), ("1c1b20", "26252b", "312f36"), ("22423a", "2b5147", "356155", "417264"), ("8a6a3a", "2f8f9a", "131a44")),
        "_white": (("e4e4e2", "eeeeec", "f6f6f4", "fdfdfc"),) * 4 + (("e0dccf", "f4f2ea", "d5d2c8"),),
    }
    coats["_white"] = (coats["_white"][0], coats["_white"][0][:3], coats["_white"][0][:3], coats["_white"][0], ("dedacb", "f6f4ec", "cfcbbd"))
    for name in ("peacock", "peahen"):
        male = name == "peacock"
        a = Animal(name, .8 if male else .68, 128)
        a.part("body", (0, 13, 0), turn=(-16, 0, 0))
        a.box((-3, 9.5, -5), (6, 7, 9))
        a.box((-2.5, 10, -6.6), (5, 6, 2), 0)
        a.box((-2.5, 10.4, 3.4), (5, 6, 4), .05)
        y, parent = 14.5, "body"
        for i, (w, h, turn) in enumerate(((4, 4, 34), (3, 5, -14), (2, 5, -8))):
            a.part(f"neck_{i}", (0, y, -4.6), parent, (turn, 0, 0))
            a.box((-w / 2, y - .6, -4.6 - w / 2), (w, h + 1, w), [0, .05, .25][i])
            parent, y = f"neck_{i}", y + h
        a.part("head", (0, y, -4.6), parent, (4, 0, 0))
        a.box((-1.5, y - .4, -6.8), (3, 3, 4), 0)
        a.part("beak", (0, y + .8, -6.6), "head", (10, 0, 0))
        a.box((-.5, y + .3, -9), (1, 1, 3), .12)
        a.part("jaw", (0, y + .2, -6.6), "head", (8, 0, 0))
        a.box((-.5, y - .3, -8.4), (1, 1, 2), -.08)
        a.part("crest", (0, y + 2.4, -4.4), "head", (-12, 0, 0))
        a.box((0, y + 2.4, -6.4), (0, 4, 5), 0)
        top = y
        wings(a, 3, 15.4, -3.6, (6, 7, 7), (7, 7, 6), fold=((3, 9.8, -4.4), (6, 11)))
        a.part("tail", (0, 15, 6.6), "body", (6, 0, 0))
        a.box((-2, 14.4, 6.4), (4, 1, 7 if male else 8), .1)
        if male:
            z, parent = 6.4, "tail"
            for i, (w, d) in enumerate(((5, 9), (7, 10), (7, 10))):
                a.part(f"train_{i}", (0, 15.6, z), parent, ((-4, -10, -2)[i], 0, 0))
                a.box((-w / 2, 15, z), (w, 1, d), .15 - .05 * i)
                a.box((-(w - 2) / 2, 15.6, z), (w - 2, 1, d), .05)
                parent, z = f"train_{i}", z + d - .4
            a.part("fan", (0, 15.5, 7), "body", (16, 0, 0))
            for row, (n, length, width, back) in enumerate(((17, 30, 5, .0), (14, 23, 5, -.5), (11, 16, 5, -1.0))):
                for i in range(n):
                    turn = (i / (n - 1) * 2 - 1) * (104 - 6 * row)
                    a.part(f"fan_{row}_{i}", (0, 15.5, 7 + back + .04 * i), "fan", (0, 0, turn))
                    a.box((-width / 2, 16.5, 7 + back + .04 * i), (width, length, 0), 0)
        for side, s in SIDES:
            a.part(side + "_leg", (1.6 * s, 10.4, .6), "body", (16, 0, 0))
            a.box((1.6 * s - 1, 7, -.4), (2, 4, 2), .2)
            a.part(side + "_shin", (1.6 * s, 6.6, .6), side + "_leg")
            a.box((1.6 * s - .5, .6, .1), (1, 7, 1), .05)
            a.part(side + "_foot", (1.6 * s, .5, .6), side + "_shin")
            a.box((1.6 * s - 1.5, 0, -2.8), (3, 1, 5), -.2)

        def paint(p, skin):
            neck, back, wing, train, eye = coats[skin]
            k, white = p.part, skin == "_white"
            if "fan_" in k:
                row = int(k.split("_")[1])
                length = (30, 23, 16)[row]
                u, x = p.y - 16.5 - length, p.x  # from the tip down
                if u > -5:  # the eye
                    r = math.hypot(x / 2.3, (u + 2.5) / 2.5)
                    if r > 1.02:
                        return None
                    if r < .38 and u < -1.4:
                        return rgb(eye[2])
                    return rgb(eye[1]) * (1 if p.r > .4 else 1.1) if r < .68 else rgb(eye[0]) * (1 if p.r > .4 else 1.1)
                if p.ax < .5:
                    return p.fur("c9b070", "d8c184") if not white else p.fur("f4f1e6", "fffdf6")
                lane = math.floor(p.y - p.ax * .8) % 2
                if p.ax > 1.5 and (lane or u < -length * .6):
                    return None
                return p.fur(*train, bias=.15 if lane else -.15)
            if k == "crest":
                h = p.y - top - 2.4
                lane = math.floor(p.z + 40) % 2
                if h > 2.6:
                    return rgb(neck[2]) if male else p.fur("6b8f5a", "7da06b")
                return p.fur("3a3a3a", "4a4a48") if lane and not white else rgb("d9d6cc") if lane else None
            if k in ("beak", "jaw"):
                return p.fur("b8ac98", "c7bba7")
            if "shin" in k or "foot" in k:
                return p.fur("8c8070", "9b8f7f")
            hen = not male and not white
            if k == "head":
                if p.side:
                    yy, z = math.floor(p.y - top), math.floor(p.z)
                    if yy == 1 and z == -6:
                        return DARK
                    if yy in (0, 2) and z in (-7, -6, -5):
                        return p.fur("eceae4", "f8f6f1")
                return p.fur(*neck) if not hen else p.fur("8a5b38", "996843")
            if "neck" in k:
                if hen:
                    return p.fur("2f7a5a", "3c8c69", "4b9d79") if p.y > 16 or p.back else p.fur("d8ccb4", "e4d9c4")
                return p.fur(*neck, bias=(p.y - 18) * .03)
            if "fold" in k or "wing" in k:
                brown = ("6f5b45", "7f6a52", "8f7a60") if hen else wing
                long = ("5a3a22", "6b4629", "7c5332") if not white and skin != "_dark" else wing
                if "fold" in k:
                    return p.fur(*(long if p.y < 12 or p.z > 4 else brown), bias=.25 if p.r > .7 else -.1)
                return p.fur(*brown) if p.z < -1.6 else feather(p, long if "tip" in k or p.z > 1 else brown, -2.6, 7 if "tip" not in k else 6)
            if "train" in k:
                z = (p.z - 6.4) % 5
                if p.up or p.down:
                    r = math.hypot((abs(p.x) % 3.4) - 1.7, z - 2.5)
                    if p.z > 9 and r < 1.0:
                        return rgb(eye[2])
                    if p.z > 9 and r < 1.7:
                        return rgb(eye[1])
                    if p.z > 9 and r < 2.1:
                        return rgb(eye[0])
                if p.z > 32.6 and math.floor(p.x + 40) % 2:
                    return None
                return p.fur(*train, bias=-.12 if math.floor(p.x + 40) % 2 else .12)
            if k == "tail":
                return feather(p, ("6f5b45", "7f6a52") if not white else wing, 6.4, 7 if male else 8)
            if "leg" in k:
                return p.fur(*(wing if male else ("8f7a60", "9f8a70")), bias=-.1)
            if hen:
                return p.fur("e0d5bf", "ebe2cf") if p.down or p.front and p.y < 12.5 else p.fur("7a654c", "8a755a", "9a8569")
            if p.front or p.y < 12.4 and p.z < 2:
                return p.fur(*neck)
            return p.fur(*(back if p.up or p.y > 14 else neck), bias=.1)
        a.save(folder, paint, list(coats))


ALL = (elephant, giraffe, zebra, lion, rhino, flamingo, toucan, peacock)
