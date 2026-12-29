#!/usr/bin/env python3
"""Draws companions, soldiers and marauders, 128x64 each, and the things they come with. Run it from anywhere.
The left half is the usual sheet of a player with the nose of a villager at 24,0, the right half has what they wear on top.
Positions must match FighterModel.java."""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures"
SKIN = ((214, 164, 132), (198, 148, 118), (176, 128, 102))
TAN = ((189, 139, 114), (171, 122, 99), (150, 104, 84))
DARK = ((142, 98, 72), (124, 84, 62), (104, 70, 52))
STEEL = ((164, 166, 174), (134, 136, 146), (98, 100, 112))
MAIL = ((128, 128, 136), (102, 102, 110), (78, 78, 86))
LEATHER = ((116, 78, 46), (94, 62, 36), (72, 46, 26))
GOLD = ((246, 214, 118), (214, 162, 58), (150, 102, 32))
FUR = ((178, 152, 118), (146, 118, 86), (108, 84, 60))
WHITE = ((238, 230, 212), (222, 210, 188), (194, 178, 152))

# What the model can put on, as u, v, w, h, d.
HEAD, HAT, BODY, ARM, LEG, NOSE = (0, 0, 8, 8, 8), (32, 0, 8, 8, 8), (16, 16, 8, 12, 4), (40, 16, 4, 12, 4), (0, 16, 4, 12, 4), (24, 0, 2, 4, 2)
BRIM, CROWN = (0, 32, 12, 1, 12), (0, 46, 6, 4, 6)
CAPE, PADS, BEARD, HORN, QUIVER, POLE = (64, 0, 10, 18, 1), (88, 0, 5, 4, 6), (110, 0, 8, 6, 1), (88, 12, 2, 6, 2), (98, 12, 3, 10, 3), (124, 8, 1, 34, 1)
CLOTH, ROBE, PLUME = (64, 22, 14, 20, 1), (94, 26, 5, 11, 5), (64, 44, 1, 5, 8)


def dark(tone, k=0.7):
    return tuple(tuple(int(c * k) for c in t) for t in tone)


def tones(base):
    """Light, middle and dark of a color."""
    return tuple(min(255, int(c * 1.18 + 8)) for c in base), base, tuple(int(c * 0.76) for c in base)


def grain(t, x, y):
    return t[(x * 7 + y * 13 + x * y * 3) % 5 // 2]


def folds(t, x, y, h):
    """Cloth: folds that run down, darker toward the hem."""
    return t[min(2, (0 if x % 4 == 1 else 1 if x % 4 != 3 else 2) + (y > h * 0.75 and (x + y) % 2))]


def plate(t, x, y, w, h):
    """Metal: light on top, dark at the edges."""
    return t[0] if y == 0 or x == 1 and y < h - 2 else t[2] if y == h - 1 or x == w - 1 else t[1]


class Sheet:
    def __init__(self):
        self.im = Image.new("RGBA", (128, 64))

    def box(self, part, paint):
        """paint(side, x, y, w, h) gives a color, or None for nothing there."""
        u, v, w, h, d = part
        for side, (x0, y0, fw, fh) in {"right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
                                       "back": (u + 2 * d + w, v + d, w, h), "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d)}.items():
            for y in range(fh):
                for x in range(fw):
                    c = paint(side, x, y, fw, fh)
                    if c is not None:
                        self.im.putpixel((x0 + x, y0 + y), (*c, 255))

    def save(self, path):
        path = ASSETS / "entity" / path
        path.parent.mkdir(parents=True, exist_ok=True)
        self.im.save(path)


def head(skin, hair, eyes, *, beard=False, long=False, bald=False, stripe=None, brows=None):
    def paint(side, x, y, w, h):
        if not bald:
            back = 8 if long else 6
            if side == "top" or side == "back" and y < back or side in ("left", "right") and (y < 3 or y < (8 if long else 5) and (x < 4 if side == "right" else x > 3)):
                return grain(hair, x, y // 2)
            if side == "front" and (y == 0 or y == 1 and x not in (3, 4) or long and x in (0, 7) and y < 6):
                return grain(hair, x, y)
        if side == "front":
            if y == 3 and x in (1, 2, 5, 6):
                return (brows or hair)[2]
            if y == 4 and x in (1, 6):
                return 240, 236, 228
            if y == 4 and x in (2, 5):
                return eyes
            if stripe and y in (4, 5) and x in (0, 1, 6, 7):
                return stripe
            if beard and (y == 7 or y == 6 and x not in (3, 4) or y == 5 and x in (0, 7)):
                return grain(hair, x, y)
            if y == 7:
                return skin[2]
            if y == 6 and x in (3, 4):
                return tuple(int(c * 0.82) for c in skin[2])
        return grain(skin, x, y)
    return paint


def nose(skin):
    return lambda side, x, y, w, h: skin[1] if side in ("front", "top") else skin[2]


def tunic(main, belt=LEATHER, *, collar=None, buckle=GOLD[0], sides=None, emblem=(), trim=None, split=None):
    """emblem: rows of the front with letters for colors."""
    def paint(side, x, y, w, h):
        if side in ("top", "bottom"):
            return grain(collar or main, x, y)
        if y == 8:
            return buckle if side == "front" and x in (3, 4) else grain(belt, x, y)
        if y == 0 and collar:
            return collar[1]
        if sides and side in ("left", "right"):
            return grain(sides, x, y)
        if side == "front" and y - 2 < len(emblem) and y >= 2:
            key = emblem[y - 2][x]
            if key != ".":
                return {"g": GOLD[0], "G": GOLD[1], "w": WHITE[0], "s": STEEL[0], "r": (190, 50, 40), "k": (40, 30, 26), "l": (140, 190, 90)}[key]
        if trim and (y == 11 or y == 7):
            return trim[1]
        if split and side in ("front", "back") and (x < 4) != (y > 8):
            return folds(split, x, y, h)
        return folds(main, x, y, h)
    return paint


def sleeve(upper, lower=None, hand=TAN, glove=None, cuff=None, at=5):
    def paint(side, x, y, w, h):
        if side == "bottom":
            return (glove or hand)[2]
        if side == "top":
            return upper[0]
        if y >= 10:
            return grain(glove or hand, x, y)
        if y == 9 and cuff:
            return cuff[1]
        return grain(upper if y < at or not lower else lower, x, y)
    return paint


def trousers(cloth, boots=LEATHER, *, at=8, cuff=None, skirt=None):
    def paint(side, x, y, w, h):
        if side == "bottom":
            return boots[2]
        if side != "top" and y >= at:
            return cuff[1] if y == at and cuff else grain(boots, x, y)
        if skirt and y < 3 and side != "top":
            return folds(skirt, x, y, 3)
        return grain(cloth, x, y)
    return paint


def hood(cloth, trim=None, deep=False):
    def paint(side, x, y, w, h):
        if side == "bottom":
            return None
        if side == "front":
            edge = x in (0, 7) or y == 0 or deep and (y == 1 or x in (1, 6) and y == 2)
            return (trim or cloth)[1] if edge else None
        if trim and (side == "right" and x == 7 or side == "left" and x == 0):
            return trim[1]
        return folds(cloth, x, y, h) if side != "top" else grain(cloth, x, y)
    return paint


def cape(cloth, trim=None, ragged=False, lining=None):
    def paint(side, x, y, w, h):
        if side in ("front", "back"):
            if ragged and y > h - 2 - (x * 5 + 3) % 5:
                return None
            if trim and (y == h - 1 or x in (0, w - 1)):
                return trim[1]
            return folds(lining or dark(cloth) if side == "front" else cloth, x, y, h)
        return None if ragged and side == "bottom" else (trim or cloth)[1]
    return paint


def metal(t, rim=None):
    return lambda side, x, y, w, h: rim[1] if rim and side not in ("top", "bottom") and y == h - 1 else plate(t, x, y, w, h)


def fur(t=FUR):
    return lambda side, x, y, w, h: None if side not in ("top", "bottom") and y == h - 1 and x % 3 == 1 else t[(x * 5 + y * 3 + x * y) % 3]


def full_beard(t, braid=None):
    def paint(side, x, y, w, h):
        if side in ("front", "back"):
            if y > 3 and (x in (0, 7) or y > 4 and x in (1, 2, 5, 6)):
                return None
            if braid and y == 4 and x in (3, 4):
                return braid[0]
        elif y > 3:
            return None
        return t[(x + y // 2) % 3]
    return paint


def quiver(side, x, y, w, h):
    if side == "top":
        return ((230, 226, 216), (190, 60, 50), (230, 226, 216))[x % 3]
    return GOLD[1] if y == 1 else grain(LEATHER, x, y)


def robe(cloth, trim):
    def paint(side, x, y, w, h):
        if side in ("top", "bottom"):
            return None if side == "bottom" else cloth[1]
        return trim[1] if y == h - 2 else folds(cloth, x, y, h)
    return paint


def person(skin, hair, eyes, *, body, arm, leg, **extra):
    s = Sheet()
    looks = {k: extra.pop(k) for k in ("beard", "long", "bald", "stripe", "brows") if k in extra}
    s.box(HEAD, head(skin, hair, eyes, **looks))
    s.box(NOSE, nose(skin))
    s.box(BODY, body)
    s.box(ARM, arm)
    s.box(LEG, leg)
    for part, paint in extra.items():
        s.box(globals()[part], paint)
    return s


def companions():
    blue = tones((46, 82, 146))
    brown = tones((92, 58, 34))
    person(SKIN, brown, (60, 92, 140), beard=True, body=tunic(blue, collar=STEEL, sides=STEEL, trim=GOLD, emblem=("...gg...", "...gg...", ".gggggg.", "...gg...", "...gg...")),
           arm=sleeve(blue, STEEL, glove=STEEL, at=3), leg=trousers(MAIL, STEEL, at=6, cuff=GOLD, skirt=blue), CAPE=cape(blue, GOLD), PADS=metal(STEEL, GOLD)).save("band/rowan.png")

    moss = tones((86, 98, 58))
    sand = tones((176, 134, 72))
    person(TAN, sand, (84, 120, 60), body=tunic(tones((132, 104, 66)), collar=moss, emblem=("..k.....", "...k....", "....k...", ".....k..", "......k.")),
           arm=sleeve(tones((150, 128, 92)), LEATHER, at=6), leg=trousers(tones((92, 82, 62)), LEATHER, at=7), HAT=hood(moss, deep=True), CAPE=cape(moss, ragged=True)).save("band/tolk.png")

    green = tones((58, 112, 62))
    red = tones((170, 74, 34))
    felt = tones((54, 84, 46))

    def crown(side, x, y, w, h):
        return GOLD[1] if side not in ("top", "bottom") and y == h - 1 else grain(felt, x, y)
    person(SKIN, red, (52, 128, 76), long=True, body=tunic(green, collar=WHITE, trim=LEATHER, emblem=("...ll...", "..llll..", ".ll.kll.", "...k....")),
           arm=sleeve(WHITE, LEATHER, hand=SKIN, at=6), leg=trousers(tones((110, 84, 56)), LEATHER, at=6, skirt=green), BRIM=lambda side, x, y, w, h: grain(felt, x, y), CROWN=crown,
           PLUME=lambda side, x, y, w, h: ((206, 58, 44), (170, 40, 34), (232, 96, 66))[(x + y) % 3] if side not in ("left", "right") or abs(y - 2) < 3 - x // 3 else None, QUIVER=quiver).save("band/wren.png")

    rose = tones((178, 74, 92))
    person(DARK, tones((62, 42, 34)), (94, 62, 34), long=True, body=tunic(WHITE, rose, collar=GOLD, buckle=GOLD[0], emblem=("..rr.rr.", ".rrrrrr.", "..rrrr..", "...rr...")),
           arm=sleeve(WHITE, hand=DARK, cuff=GOLD), leg=trousers(WHITE, LEATHER, at=10), HAT=hood(WHITE, GOLD), ROBE=robe(WHITE, GOLD), CAPE=cape(rose, GOLD)).save("band/maren.png")

    blond = tones((206, 162, 82))
    wool = tones((112, 62, 50))
    s = person(SKIN, blond, (70, 124, 160), beard=True, stripe=(58, 92, 132), body=tunic(wool, collar=FUR, trim=FUR, sides=LEATHER, emblem=("k......k", ".k....k.", "..k..k..", "...ss...", "...ss...")),
               arm=sleeve(FUR, SKIN, hand=SKIN, cuff=LEATHER, at=2), leg=trousers(tones((84, 74, 66)), FUR, at=6, cuff=LEATHER), BEARD=full_beard(blond, GOLD), PADS=fur(), CAPE=cape(FUR, ragged=True, lining=LEATHER))
    # Blue paint around his arms.
    for x in range(16):
        for y in (25, 27):
            s.im.putpixel((40 + x, y), (62, 98, 142, 255))
    s.save("band/bjorn.png")

    wine = tones((112, 30, 36))
    ash = tones((52, 42, 46))
    flame = ((255, 206, 92), (240, 130, 40), (190, 70, 26))
    s = person(TAN, tones((38, 30, 34)), (240, 140, 40), long=True, brows=ash, body=tunic(wine, ash, collar=flame, buckle=flame[0], emblem=("...g....", "..gG....", "..GGg...", ".GgGGG..", "..GGG...")),
               arm=sleeve(wine, ash, cuff=flame, at=7), leg=trousers(ash, ash), HAT=hood(wine, flame, deep=True), ROBE=robe(wine, flame), CAPE=cape(ash, flame))
    s.save("band/ember.png")
    lit = set(flame) | {(240, 140, 40)}
    glow = Image.new("RGBA", (128, 64))
    for y in range(64):
        for x in range(128):
            if s.im.getpixel((x, y))[:3] in lit:
                glow.putpixel((x, y), s.im.getpixel((x, y)))
    glow.save(ASSETS / "entity/band/ember_glow.png")


def soldiers():
    faces = ((SKIN, tones((74, 48, 30)), (70, 100, 130)), (DARK, tones((44, 36, 34)), (80, 54, 34)), (TAN, tones((156, 100, 46)), (74, 116, 62)))
    cloth = tones((150, 42, 36))
    pale = tones((206, 184, 138))
    for i, (skin, hair, eyes) in enumerate(faces):
        person(skin, hair, eyes, beard=i == 1, body=tunic(cloth, collar=MAIL, sides=MAIL, split=pale, emblem=("...gg...", "..gggg..", "..gggg..", "...gg...")),
               arm=sleeve(cloth, MAIL, glove=LEATHER, at=3), leg=trousers(MAIL, LEATHER, at=7, skirt=cloth), HAT=lambda side, x, y, w, h: None if side == "front" and 0 < x < 7 and y > 1 or side == "bottom" else grain(MAIL, x, y)).save(f"band/footman_{i}.png")
        person(skin, hair, eyes, long=i == 2, body=tunic(LEATHER, collar=cloth, sides=LEATHER, trim=cloth, emblem=("...gg...", "..gggg..", "..gggg..", "...gg...")),
               arm=sleeve(cloth, pale, glove=LEATHER, hand=skin, at=4), leg=trousers(tones((98, 86, 68)), LEATHER, at=7, skirt=cloth), HAT=hood(cloth, deep=False), QUIVER=quiver).save(f"band/archer_{i}.png")


# skin, eyes, clothes, metal, horn, what glows in cracks or None, sign on the banner
CLANS = {
    "thorn": (tones((86, 74, 50)), (196, 236, 96), tones((62, 92, 44)), tones((92, 78, 54)), tones((150, 134, 92)), None,
              ("....lll...", "...l..ll..", "..l....l..", "..ll...l..", "...ll.ll..", ".l..lll...", "..l..l....", "...ll.....")),
    "cinder": (tones((52, 42, 40)), (255, 190, 70), tones((124, 44, 28)), tones((74, 62, 60)), tones((44, 36, 36)), ((255, 176, 60), (232, 104, 32)),
               ("....l.....", "...ll..l..", "..lll.ll..", ".llllllll.", ".lll.llll.", ".ll...lll.", "..ll..ll..", "...llll...")),
    "hollow": (tones((150, 142, 128)), (206, 120, 255), tones((78, 52, 104)), tones((86, 82, 98)), tones((198, 188, 164)), None,
               ("..llllll..", ".llllllll.", ".l..ll..l.", ".l..ll..l.", ".lll..lll.", "..llllll..", "..l.ll.l..", "..l.ll.l..")),
    "frost": (tones((126, 162, 188)), (170, 244, 255), tones((64, 96, 132)), tones((148, 172, 190)), tones((214, 236, 246)), None,
              ("....ll....", ".l..ll..l.", "..l.ll.l..", "...llll...", "...llll...", "..l.ll.l..", ".l..ll..l.", "....ll....")),
}


def marauders():
    for name, (skin, eyes, cloth, armor, horn, cracks, sign) in CLANS.items():
        s = Sheet()
        glow = Image.new("RGBA", (128, 64))
        dim = dark(skin, 0.55)

        def face(side, x, y, w, h):
            if side == "front":
                if y in (3, 4) and x in (1, 2, 5, 6):
                    return eyes if y == 4 or x in (1, 6) else (20, 14, 16)
                if y == 2 and 0 < x < 7:
                    return dim[2]
                if y == 6 and 1 <= x <= 6:
                    return (232, 226, 206) if x % 2 else (26, 18, 18)
                if y == 5 and x in (0, 7) or y == 7:
                    return dim[1]
            if name == "thorn" and side != "front" and (x * 3 + y * 5) % 7 < 2:
                return cloth[1]
            return grain(skin, x, y)

        def helm(side, x, y, w, h):
            if name in ("thorn", "hollow"):  # A torn hood.
                if side == "bottom" or side == "front" and not (x in (0, 7) or y == 0) or side != "top" and y > 5 + (x * 3) % 3:
                    return None
                return folds(cloth, x, y, h)
            if side == "bottom" or side != "top" and y > (2 if side == "front" else 4) and not (side == "front" and x in (0, 7) and y < 6):
                return None
            return armor[0] if y == 2 and side == "front" else grain(armor, x, y)

        def chest(side, x, y, w, h):
            if y == 8 and side not in ("top", "bottom"):
                return (222, 214, 192) if side == "front" and x in (3, 4) else grain(LEATHER, x, y)
            if side in ("front", "back") and y < 6 and y < 3 + min(x, 7 - x):
                return plate(armor, x, y, w, 6)
            return folds(cloth, x, y, h) if y > 5 or name in ("hollow", "thorn") else grain(skin, x, y)

        def arm(side, x, y, w, h):
            if side in ("top", "bottom") or y >= 9:
                return grain(skin, x, y)
            return grain(armor, x, y) if 5 <= y < 9 else folds(cloth, x, y, h) if y < 3 + x % 2 else grain(skin, x, y)

        def leg(side, x, y, w, h):
            return grain(armor, x, y) if side == "bottom" or side != "top" and y > 7 else folds(cloth, x, y, h) if y < 4 + x % 3 else grain(dim, x, y)

        def banner(side, x, y, w, h):
            if side not in ("front", "back"):
                return cloth[2]
            if y > h - 2 - (4 - abs(x % 7 - 3)):
                return None
            i, j = x - 2, y - 4
            if 0 <= j < 8 and 0 <= i < 10 and sign[j][i if side == "front" else 9 - i] == "l":
                return eyes
            return (222, 214, 192) if y == 1 else folds(cloth, x, y, h)

        for part, paint in ((HEAD, face), (NOSE, nose(dim)), (HAT, helm), (BODY, chest), (ARM, arm), (LEG, leg), (CAPE, cape(cloth, ragged=True)), (PADS, metal(armor, horn)),
                            (BEARD, full_beard(horn if name == "frost" else dim)), (HORN, lambda side, x, y, w, h: horn[min(2, y // 2)]), (QUIVER, quiver), (POLE, lambda side, x, y, w, h: grain(LEATHER, x, y)), (CLOTH, banner)):
            s.box(part, paint)
        if cracks:
            for part in (HEAD, BODY, ARM, LEG):
                u, v, w, h, d = part
                for x in range(u, u + 2 * (w + d)):
                    for y in range(v + d + (5 if part is HEAD else 0), v + d + h):
                        if (x * 11 + y * 7 + x * y * 5) % 17 == 0 and s.im.getpixel((x, y))[:3] in skin:
                            s.im.putpixel((x, y), (*cracks[(x + y) % 2], 255))
                            glow.putpixel((x, y), (*cracks[(x + y) % 2], 255))
        for y in range(64):
            for x in range(128):
                if s.im.getpixel((x, y))[:3] == eyes:
                    # The sign on the banner only shimmers.
                    glow.putpixel((x, y), (*(eyes if x < 64 else tuple(int(c * 0.45) for c in eyes)), 255))
        s.save(f"marauder/{name}.png")
        glow.save(ASSETS / f"entity/marauder/{name}_glow.png")


HORN_ITEM = """
................
.............ss.
............shs.
...........shhs.
..........shhs..
.gg......shhds..
.gGg....shhds...
gGHgg.sshhds....
gGHHggghhds.....
.gGHhhhhds......
.gGHhhdds.......
..gGggds........
...ggsss........
..rr..r.........
..r..rr.........
.....r..........""".split()
OATH_ITEM = """
................
..eeeeeeeeee....
.eppppppppppe...
.eppppppppppe...
..epp#####pe....
..eppp###ppe....
..epp#####pe....
..eppp###ppe....
..epppp#pppe....
..eppppppppe.r..
..epiiiiippe.rR.
.epppppppprRRrR.
.eppppppprRwwRr.
..eeeeeeerRwwRr.
.........rrRRr..
..........rr.r..""".split()


def item(rows, colors, name):
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != ".":
                im.putpixel((x, y), (*colors[key], 255))
    im.save(ASSETS / "item" / f"{name}.png")


if __name__ == "__main__":
    companions()
    soldiers()
    marauders()
    item(HORN_ITEM, {"s": (62, 44, 34), "h": (232, 216, 182), "d": (190, 164, 122), "g": (146, 98, 30), "G": (240, 200, 96), "H": (92, 66, 44), "r": (176, 48, 40)}, "war_horn")
    for name, seal in (("footman_oath", (62, 96, 152)), ("archer_oath", (74, 128, 62))):
        paper = {"e": (120, 90, 50), "p": (232, 214, 170), "i": (84, 62, 44), "#": seal, "r": tuple(int(c * 0.7) for c in seal), "R": seal, "w": (240, 226, 190)}
        item(OATH_ITEM, paper, name)
