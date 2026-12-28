#!/usr/bin/env python3
"""Draws the trophy hall, the screen of the advancements: a case of dark wood and green velvet with pennants above it.

Run from anywhere: python3 tools/ui/build_trophies.py   (needs Pillow and numpy)
It looks unlike the parchment of the skills book on purpose, so that nobody takes one for the other.
Drawn at half size and doubled, like everything in build_ui.py. Positions must match client/deeds/DeedsScreen.java.
"""
import numpy as np
from PIL import Image, ImageDraw

from build_ui import ASSETS, BAYER, BRONZE, GOLD, GOLD_D, GOLD_L, SILVER, big, framed, round_mask, shield_mask, star_mask

OUT = ASSETS / "textures/gui/deeds"
OUT.mkdir(parents=True, exist_ok=True)

W, H = 200, 114
EBONY = ((92, 74, 66), (62, 48, 44), (44, 34, 33), (30, 23, 24), (17, 13, 15))
VELVET = ((46, 104, 78), (34, 82, 62), (26, 65, 50), (20, 51, 41), (14, 38, 32))
SHELF = 178, 3


def planks(im, box, seed):
    """Dark wood with long grain."""
    l, t, r, b = box
    d = ImageDraw.Draw(im)
    d.rectangle(box, fill=EBONY[2])
    own = np.random.default_rng(seed)
    for _ in range((r - l + 1) * (b - t + 1) // 9):
        x, y, n = int(own.integers(l, r + 1)), int(own.integers(t, b + 1)), int(own.integers(3, 12))
        line = (x, y, min(r, x + n), y) if r - l > b - t else (x, y, x, min(b, y + n))
        d.line(line, fill=EBONY[int(own.choice((1, 3)))])


def velvet(h, w, seed):
    """Green cloth, lit from above in the middle and dark at the edges, in dithered steps."""
    yy, xx = np.mgrid[0:h, 0:w]
    far = np.hypot((xx - w / 2) / (w / 2), (yy - h * 0.35) / (h * 0.8))
    tone = np.clip(np.floor(0.7 + far * 2.7 + BAYER[yy % 4, xx % 4] * 0.99), 0, 4).astype(int)
    own = np.random.default_rng(seed)
    for _ in range(h * w // 110):  # Flecks where the cloth was brushed the other way.
        y, x = own.integers(0, h), own.integers(0, w)
        tone[y, x:x + 2] = np.clip(tone[y, x:x + 2] + 1, 0, 4)
    return Image.fromarray(np.array(VELVET, np.uint8)[tone])


def stud(d, x, y):
    d.rectangle((x - 1, y - 1, x + 1, y + 1), fill=GOLD, outline=GOLD_D)
    d.point((x, y), fill=GOLD_L)


def case():
    """case.png: the hall, 400x228, and below it a shelf, 356x6, at y 232."""
    im = Image.new("RGBA", (256, 128))
    planks(im, (0, 0, W - 1, H - 1), 3)
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, W - 1, H - 1), outline=EBONY[4])
    d.line((1, 1, W - 2, 1), fill=EBONY[0])
    d.line((1, 1, 1, H - 2), fill=EBONY[1])
    # The cloth, in a sunken field with a thin brass rim.
    l, t, r, b = 5, 13, W - 6, H - 6
    d.rectangle((l - 1, t - 1, r + 1, b + 1), fill=EBONY[4])
    d.rectangle((l, t, r, b), fill=GOLD_D)
    im.paste(velvet(b - t - 1, r - l - 1, 8), (l + 1, t + 1))
    # A shadow below the beam, and the brass rod for the pennants with its holders.
    for x in range(l + 1, r):
        for y in range(3):
            if BAYER[y % 4, x % 4] > y * 0.3:
                d.point((x, t + 1 + y), fill=VELVET[4])
    d.line((l + 3, 16, r - 3, 16), fill=GOLD)
    d.line((l + 3, 17, r - 3, 17), fill=GOLD_D)
    for x in (l + 2, r - 3):
        d.rectangle((x, 15, x + 1, 18), fill=GOLD_L, outline=GOLD_D)
    # The nameplate on the beam.
    d.rectangle((58, 1, 141, 11), fill=EBONY[4], outline=GOLD_D)
    d.line((59, 1, 140, 1), fill=GOLD)
    for x in (61, 138):
        stud(d, x, 6)
    for x, y in ((3, 3), (W - 4, 3), (3, H - 4), (W - 4, H - 4)):
        stud(d, x, y)
    # A shelf: a lit edge, its front, and the shadow that it throws on the cloth.
    y = 116
    d.line((0, y, SHELF[0] - 1, y), fill=(150, 112, 78))
    d.line((0, y + 1, SHELF[0] - 1, y + 1), fill=(104, 74, 54))
    for x in range(SHELF[0]):
        if BAYER[1, x % 4] > 0.3:
            d.point((x, y + 2), fill=(10, 26, 24, 200))
    big(im).save(OUT / "case.png")


# The cloth of the pennants: field, its darker half, edge.
CLOTHS = (((158, 42, 40), (132, 32, 34), (84, 18, 24)), ((44, 82, 150), (34, 66, 126), (20, 38, 82)), ((196, 142, 44), (170, 118, 32), (108, 70, 18)),
          ((112, 62, 140), (92, 48, 118), (54, 26, 74)), ((196, 190, 174), (172, 164, 148), (110, 102, 92)))


def parts():
    """parts.png. y 0: pennants, 26x44, one for each cloth. y 46: the same with a gold hem, for the chosen one."""
    im = Image.new("RGBA", (256, 128))
    for row in range(2):
        for i, (a, b, edge) in enumerate(CLOTHS):
            c = Image.new("RGBA", (13, 22))
            for y in range(22):
                for x in range(13):
                    cut = 21 - max(0, 5 - abs(x - 6))  # The swallowtail.
                    if y > cut:
                        continue
                    hem = x in (0, 12) or y == cut
                    tone = (GOLD if row else edge) if hem else (GOLD_L if row else edge) if y == 0 else a if x < 6 else b
                    if not hem and y == 1:
                        tone = tuple(max(0, v - 30) for v in tone)
                    c.putpixel((x, y), (*tone, 255))
            im.paste(big(c), (i * 28, row * 46))
    # x 144: seals on the velvet, 26x26, for coin, shield and star: under way, and not yet.
    for row, (mask, metal) in enumerate(zip((round_mask(13), shield_mask(13, 13), star_mask()), (BRONZE, SILVER, GOLD))):
        rim = tuple(int(v * 0.8) for v in metal)
        for column, look in enumerate(((VELVET[4], metal, VELVET[3], VELVET[3], rim), (VELVET[4], VELVET[1], VELVET[3], VELVET[4], VELVET[2]))):
            im.paste(big(framed(mask, *look)), (144 + column * 28, row * 28))
    # x 204: arrows, 14x18, back and on, plain and lit.
    for row, c1 in enumerate((GOLD, GOLD_L)):
        c = Image.new("RGBA", (7, 9))
        for y in range(9):
            for x in range(abs(y - 4), 7):
                if x < abs(y - 4) + 4 and x < 6:
                    c.putpixel((x, y), (*(GOLD_D if x == abs(y - 4) else c1), 255))
        im.paste(big(c), (204, row * 20))
        im.paste(big(c.transpose(Image.FLIP_LEFT_RIGHT)), (220, row * 20))
    im.save(OUT / "parts.png")


if __name__ == "__main__":
    case()
    parts()
