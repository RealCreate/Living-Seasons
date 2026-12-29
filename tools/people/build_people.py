#!/usr/bin/env python3
"""Draws the people of the villages: skins, clothes and hair for men, women and children, 64x64 each, and the settlers' banner.
Run it from anywhere. Skins and clothes lie on the sheet of the game's villager, hair and hem on our own, see PersonModels.java."""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures"
SKINS = [((236, 194, 166), (224, 178, 150), (200, 150, 124)), ((218, 170, 138), (204, 154, 122), (178, 128, 100)), ((192, 142, 108), (176, 126, 94), (150, 102, 74)),
         ((150, 104, 74), (134, 90, 62), (108, 70, 48)), ((108, 74, 54), (94, 62, 46), (72, 46, 34))]
EYES = [(74, 124, 172), (84, 134, 78), (104, 70, 42), (60, 48, 44)]
HAIRS = [(222, 184, 106), (186, 92, 42), (156, 112, 66), (112, 74, 44), (74, 48, 32), (40, 34, 38), (176, 172, 168)]
CLOTHS = [(158, 58, 52), (62, 96, 148), (84, 122, 66), (196, 152, 64), (122, 76, 136), (72, 132, 134), (176, 104, 58), (134, 100, 72), (70, 78, 104), (170, 96, 116), (106, 114, 74), (102, 60, 48)]
LINEN = ((240, 232, 214), (226, 216, 194), (200, 188, 164))
LEATHER = ((116, 78, 46), (94, 62, 36), (68, 44, 26))
TROUSERS = [((112, 94, 72), (96, 80, 60), (76, 62, 46)), ((84, 86, 94), (70, 72, 80), (54, 56, 64)), ((96, 76, 58), (80, 62, 46), (60, 46, 34))]
GOLD = (222, 178, 84)

# u, v, w, h, d on the sheet of the villager.
HEAD, NOSE, BODY, JACKET = (0, 0, 8, 10, 8), (24, 0, 2, 4, 2), (16, 20, 8, 12, 6), (0, 38, 8, 20, 6)
ARM, CROSSED, LEG = (44, 22, 4, 8, 4), (40, 38, 8, 4, 4), (0, 22, 4, 12, 4)
HEM = (0, 0, 10, 5, 8)
B_HEAD, B_NOSE, B_BODY, B_SHIRT = (0, 0, 8, 8, 7), (23, 0, 2, 2, 1), (0, 15, 4, 5, 3), (16, 21, 4, 6, 3)
B_HANDS, B_MIDDLE, B_LEGS = ((36, 15, 2, 4, 2), (16, 15, 2, 4, 2)), (24, 17, 4, 2, 2), ((8, 23, 2, 3, 2), (0, 23, 2, 3, 2))
# On the sheet of the hair.
CAP_W, CAP_M, BACK, LOCK, BRAID, BUN = (0, 0, 8, 10, 8), (32, 0, 8, 10, 8), (0, 18, 9, 9, 2), (22, 18, 1, 8, 4), (32, 18, 2, 10, 2), (40, 18, 4, 4, 3)
LONG_BEARD, SHORT_BEARD, MOUSTACHE, TAIL = (0, 30, 7, 6, 1), (16, 30, 8, 3, 6), (44, 30, 6, 1, 1), (54, 18, 2, 6, 2)
CAP_G, CAP_B, PIGTAIL = (0, 44, 8, 8, 7), (30, 44, 8, 8, 7), (44, 33, 2, 5, 2)


def tones(base):
    return tuple(min(255, int(c * 1.14 + 8)) for c in base), base, tuple(int(c * 0.76) for c in base)


def darker(c, k=0.7):
    return tuple(int(v * k) for v in c)


def noise(x, y):
    return ((x * 7 + y * 13 + x * y * 3) % 5) // 2


class Sheet:
    def __init__(self):
        self.im = Image.new("RGBA", (64, 64))

    def box(self, part, paint):
        """paint(side, x, y, w, h) gives a color, or None for nothing there."""
        u, v, w, h, d = part
        for side, (x0, y0, fw, fh) in {"right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
                                       "back": (u + 2 * d + w, v + d, w, h), "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d)}.items():
            for y in range(fh):
                for x in range(fw):
                    c = paint(side, x, y, fw, fh)
                    if c is not None:
                        self.im.putpixel((x0 + x, y0 + y), (*c[:3], 255))

    def save(self, name):
        path = ASSETS / "entity/people" / (name + ".png")
        path.parent.mkdir(parents=True, exist_ok=True)
        self.im.save(path)


def skin_tone(s):
    return lambda side, x, y, w, h: s[2] if side == "bottom" or y == h - 1 and h > 4 else s[0] if noise(x, y) == 0 and side == "front" else s[1]


def skin(woman, tone, eye):
    s, iris = SKINS[tone], EYES[eye]
    sheet = Sheet()
    plain = skin_tone(s)
    lips = tuple((a * 2 + b) // 3 for a, b in zip(s[2], (176, 64, 66)))
    blush = tuple((a * 3 + b) // 4 for a, b in zip(s[1], (214, 92, 86)))

    def head(side, x, y, w, h):
        if side != "front":
            return s[2] if side in ("left", "right") and y == h - 1 else plain(side, x, y, w, h)
        # Eyes left and right of the nose, two wide: the white outside.
        if y == 5 and x in (1, 6):
            return (244, 242, 238)
        if y == 5 and x in (2, 5):
            return iris
        if woman:
            if y == 4 and x in (1, 2, 5, 6):
                return darker(s[2], 0.45)  # lashes
            if y == 3 and x in (2, 5):
                return darker(s[2], 0.8)
            if y == 7 and x in (0, 7) or y == 7 and x in (1, 6):
                return blush
            if y == 9 and 2 <= x <= 5:
                return lips
        else:
            if y == 4 and x in (1, 2, 5, 6):
                return darker(s[2], 0.55)  # heavy brows
            if y == 9 and 2 <= x <= 5:
                return darker(s[2], 0.85)
            if y >= 7 and noise(x, y) == 2:
                return s[2]
        return plain(side, x, y, w, h)

    sheet.box(HEAD, head)
    sheet.box(NOSE, lambda side, x, y, w, h: s[2] if side in ("bottom", "left") or y == h - 1 else s[0] if side == "front" and y < 2 else s[1])
    sheet.box(BODY, plain)
    t = TROUSERS[eye % 3]
    if woman:
        t = LINEN

    def leg(side, x, y, w, h):
        if y >= 9 and side not in ("top", "bottom") or side == "bottom":
            return LEATHER[0 if y == 9 else 2 if y == 11 else 1]
        return t[noise(x, y)]

    sheet.box(LEG, leg)
    # The hands, in the sleeves.
    sheet.box(CROSSED, lambda side, x, y, w, h: s[noise(x, y) // 2 + 1] if side in ("front", "bottom", "top") and 2 <= x <= 5 else s[1])
    sheet.box(ARM, plain)
    sheet.save(f"skin_{'w' if woman else 'm'}_{tone}_{eye}")


def small_skin(girl, tone, eye):
    s, iris = SKINS[tone], EYES[eye]
    sheet = Sheet()
    plain = skin_tone(s)
    blush = tuple((a * 3 + b) // 4 for a, b in zip(s[1], (220, 96, 90)))

    def head(side, x, y, w, h):
        if side == "front":
            if y in (4, 5) and x in (1, 6):
                return (246, 244, 240) if y == 5 else iris
            if y in (4, 5) and x in (2, 5):
                return iris if y == 5 else darker(iris, 0.6)
            if y == 3 and x in (1, 2, 5, 6):
                return darker(s[2], 0.55 if girl else 0.75)
            if y == 6 and x in (0, 1, 6, 7):
                return blush
        return plain(side, x, y, w, h)

    sheet.box(B_HEAD, head)
    sheet.box(B_NOSE, lambda side, x, y, w, h: s[0] if side == "front" else s[2])
    sheet.box(B_BODY, plain)
    for part in (*B_HANDS, B_MIDDLE):
        sheet.box(part, plain)
    for part in B_LEGS:
        sheet.box(part, lambda side, x, y, w, h: LEATHER[1] if side == "bottom" or y >= 2 else LINEN[1] if girl else TROUSERS[eye % 3][1])
    sheet.save(f"skin_{'g' if girl else 'b'}_{tone}_{eye}")


def folds(t, side, x, y):
    if side in ("top", "bottom"):
        return t[1]
    return t[0] if x % 4 == 1 else t[2] if x % 4 == 3 else t[1]


def dress(n):
    """A bodice laced in front over a blouse, and a long skirt with an apron and a border."""
    t, sheet = tones(CLOTHS[n]), Sheet()
    border = CLOTHS[(n + 5) % len(CLOTHS)]

    def jacket(side, x, y, w, h):
        if side in ("top", "bottom"):
            return LINEN[1] if side == "top" else t[2]
        if y < 2:
            return LINEN[0 if y == 0 else 1] if side in ("front", "back") or y == 0 else t[1]
        if y < 9:  # bodice
            if side == "front" and x in (3, 4):
                return LEATHER[1] if (x + y) % 2 else LINEN[1]
            return t[2] if y == 8 else t[0] if side == "front" and x in (1, 6) else t[1]
        if y == 9:
            return LEATHER[0] if side != "front" or x not in (3, 4) else GOLD
        if side == "front" and 1 <= x <= 6 and y < 19:  # apron
            return LINEN[2] if x in (1, 6) or y == 18 else LINEN[noise(x, y) // 2]
        return folds(t, side, x, y)

    sheet.box(JACKET, jacket)
    sheet.box(BODY, lambda side, x, y, w, h: LINEN[1])
    sheet.box(ARM, lambda side, x, y, w, h: LINEN[2] if side == "bottom" or x == 0 else t[1] if y < 2 and side != "bottom" else LINEN[noise(x, y) // 2])
    sheet.box(CROSSED, lambda side, x, y, w, h: LINEN[noise(x, y) // 2] if side in ("left", "right") or x < 2 or x > 5 else None)

    def hem(side, x, y, w, h):
        if side == "top":
            return t[2]
        if side == "bottom":
            return darker(t[2], 0.7)
        return border if y == h - 2 else t[2] if y == h - 1 else folds(t, side, x, y)

    sheet.box(HEM, hem)
    sheet.save(f"cloth_w_{n}")


def tunic(n):
    """A tunic to the hips with a belt, over trousers."""
    t, sheet = tones(CLOTHS[n]), Sheet()
    trim = tones(CLOTHS[(n + 3) % len(CLOTHS)])

    def jacket(side, x, y, w, h):
        if side == "bottom":
            return None
        if side == "top":
            return t[1]
        if y > 13 or y == 13 and x % 4 == 3:
            return None
        if side == "front" and x in (3, 4) and y < 4:
            return LINEN[1] if x + y != 6 else LEATHER[1]
        if y == 0:
            return trim[1]
        if y in (9, 10):
            return GOLD if side == "front" and x in (3, 4) else LEATHER[0 if y == 9 else 1]
        if y >= 12:
            return trim[1] if y == 12 else t[2]
        return folds(t, side, x, y) if y > 10 else t[2] if side != "front" and x in (0, w - 1) else t[0] if noise(x, y) == 0 else t[1]

    sheet.box(JACKET, jacket)
    sheet.box(BODY, lambda side, x, y, w, h: t[1])
    sheet.box(ARM, lambda side, x, y, w, h: trim[1] if y == h - 1 and side not in ("top", "bottom") else t[2] if side == "bottom" or x == 0 else t[noise(x, y) // 2])
    sheet.box(CROSSED, lambda side, x, y, w, h: (trim[1] if x in (1, 6) and side not in ("left", "right") else t[noise(x, y) // 2]) if side in ("left", "right") or x < 2 or x > 5 else None)
    sheet.save(f"cloth_m_{n}")


def small_clothes(n, girl):
    t, sheet = tones(CLOTHS[n]), Sheet()

    def shirt(side, x, y, w, h):
        if side == "top":
            return LINEN[1]
        if girl:
            return LINEN[0] if y == 0 else CLOTHS[(n + 5) % 12] if y == h - 1 else LEATHER[0] if y == 2 else folds(t, side, x, y)
        return LINEN[1] if y == 0 and side == "front" else LEATHER[1] if y == 3 else t[2] if y == h - 1 else t[noise(x, y) // 2]

    sheet.box(B_SHIRT, shirt)
    sheet.box(B_BODY, lambda side, x, y, w, h: t[1])
    for part in B_HANDS:
        sheet.box(part, lambda side, x, y, w, h: (LINEN[1] if girl else t[1]) if y < 3 or side == "top" else None)
    sheet.save(f"cloth_{'g' if girl else 'b'}_{n}")


def hair(n):
    t, sheet = tones(HAIRS[n]), Sheet()

    def strands(side, x, y, w, h):
        return t[0] if (x * 5 + y // 3) % 7 == 1 else t[2] if (x * 3 + y // 4) % 5 == 2 or y == h - 1 and h > 3 else t[1]

    def cap(woman, high):
        """high: rows of the forehead that hair covers at the sides."""
        def paint(side, x, y, w, h):
            if side == "top":
                return t[2] if woman and x == w // 2 - 1 else strands(side, x, y, w, 99)
            if side == "bottom":
                return None
            if side == "front":
                if woman:
                    over = 3 if x in (0, w - 1) else 2 if x in (1, w - 2) else 1 if x in (2, w - 3) else 1
                    return strands(side, x, y, w, 99) if y < over or x in (0, w - 1) and y < h - 3 else None
                over = 2 if x in (0, w - 1, 1) else 1
                return strands(side, x, y, w, 99) if y < over or x in (0, w - 1) and y < 4 else None
            if side == "back":
                return strands(side, x, y, w, 99) if y < (h if woman else h - 2) else None
            back = x if side == "left" else w - 1 - x  # 0 at the face
            lowest = h - 1 if woman else (h - 5 if back < 3 else h - 2)
            if not woman and back == 2 and y in (5, 6):
                return None  # an ear
            return strands(side, x, y, w, 99) if y < lowest else None
        return paint

    sheet.box(CAP_W, cap(True, 3))
    sheet.box(CAP_M, cap(False, 2))
    sheet.box(CAP_G, cap(True, 3))
    sheet.box(CAP_B, cap(False, 2))
    sheet.box(BACK, lambda side, x, y, w, h: None if y == h - 1 and side in ("front", "back") and x % 3 == 1 else strands(side, x, y, w, h))
    sheet.box(LOCK, strands)

    def braid(side, x, y, w, h):
        if side in ("top", "bottom"):
            return t[1]
        return (190, 60, 56) if y == h - 2 else t[(x + y) % 2 * 2] if y < h - 1 else t[1]

    sheet.box(BRAID, braid)
    sheet.box(BUN, lambda side, x, y, w, h: t[2] if x in (0, w - 1) and y in (0, h - 1) else t[0] if (x + y) % 3 == 0 else t[1])
    sheet.box(TAIL, lambda side, x, y, w, h: (94, 62, 36) if y == 0 and side not in ("top", "bottom") else strands(side, x, y, w, h))
    sheet.box(PIGTAIL, lambda side, x, y, w, h: (206, 80, 92) if y == 0 and side not in ("top", "bottom") else strands(side, x, y, w, h))
    sheet.box(LONG_BEARD, lambda side, x, y, w, h: None if side == "front" and (y == 0 and x in (2, 3, 4) or y == h - 1 and x in (0, 1, 5, 6) or y == h - 2 and x in (0, 6)) else strands(side, x, y, w, h))

    def short(side, x, y, w, h):
        if side == "top" or side == "back":
            return None
        if side in ("left", "right"):
            back = x if side == "left" else w - 1 - x
            return strands(side, x, y, w, 99) if back < 5 else None
        return None if side == "front" and y == 0 and 1 <= x <= 6 or side == "front" and y == 1 and 3 <= x <= 4 else strands(side, x, y, w, 99)

    sheet.box(SHORT_BEARD, short)
    sheet.box(MOUSTACHE, lambda side, x, y, w, h: t[2] if x in (0, w - 1) else t[0])
    sheet.save(f"hair_{n}")


def banner():
    art = """
...gg...........
...ss.rrrrrrr...
...ssrRRRRRRRr..
...ssrRRwwRRRRr.
...ssrRwwwwRRRr.
...ssrwwwwwwRr..
...ssrRwbbwRRr..
...ssrRwbbwRRRr.
...ssrRRRRRRRr..
...ss.rrrrrrr...
...ss...........
...ss...........
..dssd..........
.dGssGd.........
.dGGGGd.........
..dddd..........
"""
    colors = {"g": (240, 200, 96), "s": (124, 86, 52), "r": (118, 34, 34), "R": (182, 58, 50), "w": (240, 230, 206), "b": (104, 68, 40), "d": (62, 84, 40), "G": (104, 142, 62)}
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(art.strip("\n").split("\n")):
        for x, c in enumerate(row):
            if c in colors:
                im.putpixel((x, y), (*colors[c], 255))
    im.save(ASSETS / "item/settlers_banner.png")


def bubble():
    """The speech bubble beside the trades, plain and lit, and the small signs of moods."""
    art = """
..eeeeeeeeeeeeeeeeeeee..
.epppppppppppppppppppPe.
eppppppppppppppppppppPPe
eppppppppppppppppppppPPe
eppiiiiiiiiiiiiippppppPe
eppppppppppppppppppppPPe
eppiiiiiiiiiiiiiiiipppPe
eppppppppppppppppppppPPe
eppiiiiiiiiiiippppppppPe
eppppppppppppppppppppPPe
epppppppppppppppppppPPPe
.ePPPPPPPPPPPPPPPPPPPPe.
..eeeeepppeeeeeeeeeeee..
......eppe..............
......epe...............
......ee................
"""
    im = Image.new("RGBA", (64, 64))
    for lit in (0, 1):
        colors = {"e": (80, 52, 26), "p": (255, 244, 210) if lit else (240, 222, 184), "P": (222, 196, 146), "i": (158, 42, 30) if lit else (110, 80, 50)}
        for y, row in enumerate(art.strip("\n").split("\n")):
            for x, c in enumerate(row):
                if c in colors:
                    im.putpixel((x, y + lit * 16), (*colors[c], 255))
    # Faces from miserable to very happy, nine pixels each.
    mouths = [[(3, 7), (4, 6), (5, 7)], [(3, 7), (4, 6), (5, 6)], [(3, 6), (4, 6), (5, 6)], [(3, 6), (4, 7), (5, 6)], [(2, 5), (3, 6), (4, 7), (5, 6), (6, 5), (3, 5), (4, 6), (5, 5), (4, 5)]]
    fills = [(150, 74, 60), (206, 140, 84), (226, 198, 120), (166, 196, 98), (110, 172, 74)]
    for n, (mouth, fill) in enumerate(zip(mouths, fills)):
        for y in range(9):
            for x in range(9):
                r = (x - 4) ** 2 + (y - 4) ** 2
                if r <= 18:
                    im.putpixel((n * 10 + x, 34 + y), (*((80, 52, 26) if r > 12 else fill), 255))
        for x, y in mouth + [(3, 3), (5, 3)]:
            im.putpixel((n * 10 + x, 34 + y), (60, 36, 20, 255))
    path = ASSETS / "gui/people/parts.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


for tone in range(len(SKINS)):
    for eye in range(len(EYES)):
        for kind in (True, False):
            skin(kind, tone, eye)
            small_skin(kind, tone, eye)
for n in range(len(CLOTHS)):
    dress(n)
    tunic(n)
    small_clothes(n, True)
    small_clothes(n, False)
for n in range(len(HAIRS)):
    hair(n)
banner()
bubble()
mark = Image.new("RGBA", (32, 16))
for y in range(11):
    for x in range(24):
        mark.putpixel((x, y), (*((176, 118, 34) if x % 3 == 2 else (255, 238, 160) if x % 3 == 0 else (244, 198, 74)), 255))
mark.save(ASSETS / "entity/band/mark.png")
