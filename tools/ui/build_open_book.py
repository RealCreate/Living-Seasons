#!/usr/bin/env python3
"""Draws the open book (B): its pages, the torn page, the cover, the bookmarks and small parts.

Run from anywhere: python3 tools/ui/build_open_book.py   (needs Pillow and numpy)
Drawn flat, at half size and doubled, like everything in build_ui.py. The game bends it, see client/book/Leaf.java.
Positions must match client/book/Art.java.
"""
import numpy as np
from PIL import Image, ImageDraw

from build_ui import (ASSETS, BLUE, BLUE_D, BLUE_L, FADED, GOLD, GOLD_D, GOLD_L, GREEN, GREEN_L, INK, LEATHER, PAPER, RED, RED_D, RED_L, STONE, STONE_D,
                      STONE_L, big, framed, paper, round_mask, stud)

OUT = ASSETS / "textures/gui/book"
OUT.mkdir(parents=True, exist_ok=True)
PW, PH = 91, 107


def frame(im, seed):
    """The painted frame of a page, with a jewel in every corner, a diamond above and room for a number below."""
    d = ImageDraw.Draw(im)
    l, t, r, b = 3, 3, PW - 4, PH - 4
    d.rectangle((l, t, r, b), outline=(186, 96, 66))
    for x, y in ((l, t), (r, t), (l, b), (r, b)):
        stud(d, x, y)
    m = PW // 2
    d.line((m - 3, t, m + 3, t), fill=GOLD_D)
    d.rectangle((m - 1, t - 1, m + 1, t + 1), fill=RED, outline=GOLD_D)
    d.point((m, t), fill=GOLD_L)
    d.rectangle((m - 7, b, m + 7, b), fill=im.getpixel((m - 9, b - 1)))
    for x in (m - 8, m + 8):
        d.point((x, b), fill=GOLD_D)


def page(left, seed):
    im = paper(PH, PW, seed, 4, "right" if left else "left").convert("RGBA")
    frame(im, seed)
    return im


def torn(left, seed):
    """What is left of a page that somebody tore out: a ragged strip along the spine, over a stained older page."""
    base = np.array(paper(PH, PW, seed + 40, 9, "right" if left else "left").convert("RGB")).astype(float)
    own = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:PH, 0:PW]
    stain = np.zeros((PH, PW))
    for _ in range(5):
        cx, cy, r = own.uniform(12, PW - 12), own.uniform(6, 54), own.uniform(5, 11)
        far = np.hypot(xx - cx, yy - cy)
        stain += 0.05 * (far < r) + 0.09 * (np.abs(far - r) < 0.7)
    base *= (1 - np.clip(stain, 0, 0.34))[..., None] * np.array((0.93, 0.89, 0.82))
    im = Image.fromarray(base.astype(np.uint8)).convert("RGBA")
    d = ImageDraw.Draw(im)
    # Lines of writing that ran and can no longer be read. Below them is room for where to look for the page.
    for y in range(12, 60, 5):
        x = 9
        while x < PW - 12:
            n = int(own.integers(2, 9))
            if own.random() < 0.5:
                d.line((x, y, min(PW - 10, x + n), y), fill=(150, 122, 84) if own.random() < 0.6 else (168, 142, 102))
            x += n + 2
    # The ragged strip.
    edge = 7.0
    for y in range(PH):
        edge = float(np.clip(edge + own.normal(0, 1.1), 4, 13))
        for k in range(int(edge) + 1):
            x = PW - 1 - k if left else k
            d.point((x, y), fill=PAPER[0] if k < edge - 1 else PAPER[4])
    return im


def board(left):
    """The inside of the cover: leather with a seam and gold corners. The spine is at the right of the left one."""
    w, h = 96, 114
    im = Image.new("RGBA", (w, h), (*LEATHER[1], 255))
    d = ImageDraw.Draw(im)
    own = np.random.default_rng(88 + left)
    for _ in range(300):
        x, y, n = int(own.integers(1, w - 4)), int(own.integers(1, h - 1)), int(own.integers(1, 4))
        d.line((x, y, x + n, y), fill=LEATHER[int(own.choice((0, 2)))])
    d.rectangle((0, 0, w - 1, h - 1), outline=LEATHER[3])
    d.line((1, 1, w - 2, 1), fill=LEATHER[0])
    for x in range(12, w - 4, 4):
        for y in (2, h - 3):
            d.line((x, y, x + 1, y), fill=(168, 112, 66))
    for cy, sy in ((0, 1), (h - 1, -1)):
        for a in range(9):
            for b in range(9 - a):
                rim = a == 0 or b == 0 or a + b == 8
                d.point((a, cy + sy * b), fill=GOLD_D if rim or (a, b) == (3, 3) else GOLD_L if a == 1 or b == 1 else GOLD)
    return im if left else im.transpose(Image.FLIP_LEFT_RIGHT)


def tab(color, dark, light, lit):
    """A bookmark of cloth that sticks out at the right."""
    im = Image.new("RGBA", (17, 13))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, 16, 12), fill=light if lit else color, outline=dark)
    d.line((0, 1, 15, 1), fill=tuple(min(255, c + 26) for c in (light if lit else color)))
    for x in range(1, 15, 3):
        d.point((x, 11), fill=GOLD_L)
    for y in (0, 12):
        im.putpixel((16, y), (0, 0, 0, 0))
    return im


def curl(left, lit):
    """The lower corner of a page, lifted: click it to turn."""
    n = 12
    im = Image.new("RGBA", (n, n))
    for y in range(n):
        for x in range(n):
            k = x + y - (n - 1)
            if 0 <= k:
                im.putpixel((x, y), (*(PAPER[3] if k > 7 else PAPER[4]), 255))
            if 0 <= k <= 7 and x <= n - 1 and y <= n - 1:
                im.putpixel((x, y), (*(PAPER[4] if k == 0 else (GOLD_L if lit else PAPER[0]) if k < 5 else PAPER[2]), 255))
    d = ImageDraw.Draw(im)
    d.line((5, 9, 9, 9), fill=RED if lit else FADED)
    d.line((8, 8, 8, 10), fill=RED if lit else FADED)
    d.point((10, 9), fill=RED if lit else FADED)
    return im if not left else im.transpose(Image.FLIP_LEFT_RIGHT)


def slot():
    im = Image.new("RGBA", (13, 13), (*PAPER[3], 255))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, 12, 12), outline=PAPER[4])
    d.line((1, 1, 11, 1), fill=(176, 146, 98))
    d.line((1, 1, 1, 11), fill=(176, 146, 98))
    d.line((1, 11, 11, 11), fill=PAPER[1])
    d.line((11, 1, 11, 11), fill=PAPER[1])
    return im


def arrow():
    im = Image.new("RGBA", (13, 9))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 3, 7, 5), fill=RED)
    for k in range(5):
        d.line((8 + k, k, 8 + k, 8 - k), fill=RED if k else RED_D)
    d.line((0, 5, 7, 5), fill=RED_D)
    return im


def main():
    pages = Image.new("RGBA", (512, 512))
    pages.paste(big(page(True, 6)), (0, 0))
    pages.paste(big(page(False, 5)), (184, 0))
    pages.paste(big(torn(True, 3)), (0, 216))
    pages.paste(big(torn(False, 4)), (184, 216))
    colors = ((RED, RED_D, RED_L), (BLUE, BLUE_D, BLUE_L), ((122, 82, 44), (74, 46, 24), (164, 118, 70)), (GREEN, (54, 82, 30), GREEN_L),
              ((36, 122, 122), (18, 70, 74), (88, 176, 170)), ((116, 62, 132), (66, 32, 80), (164, 108, 180)))
    for i, c in enumerate(colors):
        for lit in range(2):
            pages.paste(big(tab(*c, lit)), (370 + lit * 36, i * 28))
    for left in range(2):
        for lit in range(2):
            pages.paste(big(curl(left, lit)), (370 + left * 26 + lit * 52, 170))
    pages.paste(big(slot()), (370, 198))
    pages.paste(big(arrow()), (400, 200))
    pages.save(OUT / "pages.png")
    cover = Image.new("RGBA", (512, 256))
    cover.paste(big(board(True)), (0, 0))
    cover.paste(big(board(False)), (194, 0))
    cover.save(OUT / "cover.png")


if __name__ == "__main__":
    main()
