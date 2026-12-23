#!/usr/bin/env python3
"""Draws the guards and the guide, on the usual 64x64 sheet of a player, with the nose of a villager at 24,0. Run it from anywhere. The contracts too."""
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/guard"
SKIN = ((189, 139, 114), (171, 122, 99), (150, 104, 84))
STEEL = ((142, 142, 148), (118, 118, 126), (92, 92, 100))
LEATHER = ((116, 78, 46), (94, 62, 36), (72, 46, 26))
PANTS = ((92, 80, 66), (76, 66, 54), (60, 52, 42))
GOLD = (222, 178, 66)
# Tabard, its other half, hair.
LOOKS = (((158, 44, 38), (222, 206, 168), (74, 48, 30)), ((48, 82, 140), (222, 206, 168), (52, 42, 38)), ((66, 104, 48), (214, 178, 84), (150, 96, 44)))


def tone(tones, x, y):
    return tones[(x * 7 + y * 13 + x * y * 3) % 5 // 2]


def shade(color, x, y, by=0):
    k = 1 - 0.05 * ((x * 5 + y * 3) % 3) - by
    return tuple(int(c * k) for c in color)


def faces(u, v, w, h, d):
    """Where the sides of a box are on the sheet: right, front, left, back, top, bottom."""
    return {"right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
            "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d)}


def box(im, u, v, w, h, d, paint):
    for side, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
        for y in range(fh):
            for x in range(fw):
                im.putpixel((x0 + x, y0 + y), (*paint(side, x, y), 255))


def guard(main, other, hair):
    im = Image.new("RGBA", (64, 64))

    def head(side, x, y):
        if side == "top" or side != "bottom" and (y < 2 or side == "back" and y < 6 or side in ("left", "right") and y < 5 and (x < 5 if side == "right" else x > 2)):
            return shade(hair, x, y, 0.08 if y % 2 else 0)
        if side == "front":
            if y == 3 and 1 <= x <= 6:
                return shade(hair, x, y, 0.15)
            if y == 4 and x in (1, 6):
                return 236, 232, 224
            if y == 4 and x in (2, 5):
                return 58, 104, 62
            if y >= 6 and (y == 7 or x in (0, 1, 6, 7)):
                return shade(hair, x, y)
        return tone(SKIN, x, y)

    def body(side, x, y):
        if side == "top":
            return tone(STEEL, x, y)
        if y == 8 and side != "bottom":
            return GOLD if side == "front" and x in (3, 4) else tone(LEATHER, x, y)
        if side in ("left", "right"):
            return tone(STEEL, x, y)
        if y == 0 and x in (3, 4):
            return tone(STEEL, x, y)
        half = (x < 4) != (y > 8)
        return shade(main if half else other, x, y, 0.1 if y > 8 else 0)

    def arm(side, x, y):
        if side == "bottom" or side != "top" and y >= 10:
            return tone(LEATHER, x, y)
        if side != "top" and y == 9:
            return LEATHER[2]
        return shade(main, x, y) if side == "top" or y < 3 else shade(other, x, y) if y == 3 else tone(STEEL, x + y % 2, y)

    def leg(side, x, y):
        if side == "bottom" or side != "top" and y >= 8:
            return tone(LEATHER, x, y)
        if side in ("front", "back") and y < 2:
            return shade(main, x, y, 0.15)
        return tone(PANTS, x, y)

    box(im, 0, 0, 8, 8, 8, head)
    box(im, 16, 16, 8, 12, 4, body)
    box(im, 40, 16, 4, 12, 4, arm)
    box(im, 0, 16, 4, 12, 4, leg)
    box(im, 24, 0, 2, 4, 2, lambda side, x, y: SKIN[1] if side in ("front", "top") else SKIN[2])
    return im


def guide():
    """A traveller in a green hood and a brown cloak."""
    im = guard((92, 66, 42), (112, 84, 54), (70, 50, 34))
    hood = ((62, 92, 52), (52, 78, 44), (42, 64, 36))
    for side, (x0, y0, w, h) in faces(0, 0, 8, 8, 8).items():
        for y in range(h):
            for x in range(w):
                if side not in ("front", "bottom") or side == "front" and (y < 2 or x in (0, 7)):
                    im.putpixel((x0 + x, y0 + y), (*tone(hood, x, y), 255))
    for u, v, w, h, d, low in ((16, 16, 8, 12, 4, 3), (40, 16, 4, 12, 4, 2)):
        for side, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
            for y in range(fh):
                for x in range(fw):
                    if side in ("top",) or side != "bottom" and y < low:
                        im.putpixel((x0 + x, y0 + y), (*tone(hood, x, y), 255))
                    elif side != "bottom" and u == 40 and y < 9:
                        im.putpixel((x0 + x, y0 + y), (*shade((112, 84, 54), x, y), 255))
                    elif side in ("left", "right") and u == 16 and y != 8:
                        im.putpixel((x0 + x, y0 + y), (*shade((92, 66, 42), x, y), 255))
    # A strap for the map case.
    for y in range(3, 12):
        im.putpixel((20 + min(7, y * 2 // 3), 20 + y), (*LEATHER[2], 255))
    return im


CONTRACT = """
................
..eeeeeeeeeee...
.epppppppppppe..
.eppppppppppre..
..eppiiiiipppe..
..epppppppppe...
..eppiiiippppe..
...epppppppppe..
...eppiiiiippe..
...epppppppppe..
...eppiiippsse..
..epppppppsSSse.
.epppppppppsSs..
.erppppppppssse.
..eeeeeeeees.s..
................""".split()


def contract(seal):
    colors = {"e": (120, 90, 50), "p": (232, 214, 170), "r": (196, 172, 124), "i": (84, 62, 44), "s": tuple(int(c * 0.7) for c in seal), "S": seal}
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(CONTRACT):
        for x, key in enumerate(row):
            if key != ".":
                im.putpixel((x, y), (*colors[key], 255))
    return im


OUT.mkdir(parents=True, exist_ok=True)
for i, look in enumerate(LOOKS):
    guard(*look).save(OUT / f"guard_{i}.png")
guide().save(OUT / f"guard_{len(LOOKS)}.png")
ITEMS = OUT.parents[1] / "item"
contract((186, 48, 40)).save(ITEMS / "guard_contract.png")
contract((74, 128, 62)).save(ITEMS / "guide_contract.png")
