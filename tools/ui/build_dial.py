#!/usr/bin/env python3
"""Draws the season dial at the top of the screen: the wheel, the gold ring with its small parts, and the day numbers.

Run from anywhere: python3 tools/ui/build_dial.py   (needs Pillow and numpy)
Sizes and positions must match SeasonDial.java.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from build_ui import BAYER, GOLD, GOLD_D, GOLD_L, LEATHER, RED, big, paper

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"
GUI = ASSETS / "textures/gui/dial"
GUI.mkdir(parents=True, exist_ok=True)

# Radii in GUI pixels, from the middle of the wheel, which is CENTER_Y pixels above the top of the screen.
SKY, BAND, TRACK, RING, OUTER = 91, 95, 110, 119, 129
CENTER_Y = 73
RING_W, RING_H = 216, 56
OUTLINE = LEATHER[3]

rng = np.random.default_rng(1410)

# Tiles of each season, from spring to winter. Dark enough for light letters on top.
SEASONS = (
    ((104, 156, 66), (126, 174, 78), (88, 140, 62), (146, 186, 92), (206, 134, 160), (112, 164, 84)),
    ((52, 118, 44), (70, 136, 46), (96, 150, 48), (44, 104, 48), (190, 160, 52), (80, 144, 52)),
    ((190, 92, 32), (168, 58, 30), (206, 126, 40), (142, 48, 30), (176, 104, 44), (120, 66, 34)),
    ((108, 146, 186), (128, 164, 200), (92, 128, 172), (150, 184, 212), (178, 204, 224), (100, 138, 180)),
)


def wheel():
    """Three years around, four times as fine as the GUI so that it stays sharp while it turns."""
    fine = 4
    size = 1024
    c = size / 2
    yy, xx = np.mgrid[0:size, 0:size] + 0.5
    r = np.hypot(xx - c, yy - c) / fine
    # From straight down, growing to the right: the future comes from the right.
    angle = np.degrees(np.arctan2(xx - c, yy - c)) % 360

    across, rows = 225, 5
    colors = np.zeros((rows, across, 3))
    for row in range(rows):
        for cell in range(across):
            at = (cell + 0.5) / across * 12 % 4
            # The season of a tile is drawn by lot near a border, so the colors run into each other.
            spread = rng.normal(0, 0.17)
            season = int(np.floor((at + spread) % 4)) % 4
            other = int(np.floor((at + 0.5) % 4)) if at % 1 >= 0.5 else (int(at) - 1) % 4
            near = max(0, 0.5 - min(at % 1, 1 - at % 1)) * 0.7
            a = np.array(SEASONS[season][rng.integers(6)], float)
            b = np.array(SEASONS[other][rng.integers(6)], float)
            colors[row, cell] = a * (1 - near) + b * near
    row = np.clip(((r - BAND) / (TRACK - BAND) * rows).astype(int), 0, rows - 1)
    cell = (angle / 360 * across).astype(int) % across
    out = np.zeros((size, size, 4))
    band = (r >= BAND - 1.5) & (r < TRACK)
    out[band, :3] = colors[row, cell][band]
    # The dark track for the day numbers.
    track = (r >= TRACK) & (r <= RING + 1.5)
    out[track, :3] = OUTLINE
    out[(r >= TRACK - 0.5) & (r < TRACK + 0.5), :3] = GOLD_D
    # A gold spoke where one season ends and the next begins.
    spoke = np.abs((angle + 15) % 30 - 15) * np.pi / 180 * r
    out[(spoke < 1) & (band | track), :3] = OUTLINE
    out[(spoke < 0.5) & (band | track), :3] = GOLD_L
    out[band | track, 3] = 255
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8)).save(GUI / "wheel.png", optimize=True)


def ring():
    # The big parts are drawn at half size and doubled, like the books and banners.
    half = Image.new("RGBA", (128, 64))
    px = half.load()
    d = ImageDraw.Draw(half)
    mid = RING_W // 4
    for y in range(RING_H // 2):
        for x in range(RING_W // 2):
            dx, dy = x + 0.5 - mid, y + 0.5 + CENTER_Y / 2
            r = float(np.hypot(dx, dy)) * 2
            mark = int(np.degrees(np.arctan2(dx, dy)) // 4) % 2
            if RING <= r < OUTER:
                # Lit from above: dark, light, engraved gold, dark.
                px[x, y] = (*(OUTLINE, GOLD_L, GOLD_D if mark else GOLD, GOLD, OUTLINE)[int((r - RING) / 2)], 255)
            elif SKY <= r < BAND:
                px[x, y] = (*(GOLD_L, GOLD_D)[int((r - SKY) / 2)], 255)
    for side in (-1, 1):
        x = mid + side * 20 - (side > 0)
        d.rectangle((x - 1, 21, x + 1, 24), fill=GOLD_L)
        d.rectangle((x - 1, 22, x + 1, 23), fill=RED)
    # The fixed hand, which shows today.
    d.line((mid - 1, 22, mid, 22), fill=GOLD_L)
    d.line((mid - 2, 23, mid + 1, 23), fill=GOLD_L)

    # y 64: the plaque, 160x16. The game takes as much of both ends as it needs.
    d.rectangle((0, 32, 79, 39), fill=GOLD)
    d.line((0, 39, 79, 39), fill=GOLD_D)
    half.paste(paper(6, 78, 5, 2), (1, 33))
    for x in (0, 79):
        for y in (32, 39):
            d.point((x, y), fill=GOLD_L)
    im = big(half)
    px = im.load()

    # y 82: sun and moon, 13x13.
    for y in range(13):
        for x in range(13):
            r = np.hypot(x - 6, y - 6)
            ray = r <= 6.4 and (x == 6 or y == 6 or abs(x - 6) == abs(y - 6)) and r > 4.6
            if r <= 4.3:
                px[x, 82 + y] = (*((255, 244, 176) if np.hypot(x - 5, y - 5) < 2.3 else (255, 214, 84) if r < 3.4 else (240, 160, 44)), 255)
            elif ray:
                px[x, 82 + y] = (250, 190, 70, 255)
            if r <= 4.6 and np.hypot(x - 8.6, y - 4.6) > 3.7:
                px[14 + x, 82 + y] = (*((250, 250, 236) if r < 3.7 else (196, 204, 222)), 255)

    # x 28, y 82: a medallion for each season, 17x17.
    for i, (rows, field, colors) in enumerate(EMBLEMS):
        left = 28 + i * 18
        for y in range(17):
            for x in range(17):
                r = np.hypot(x - 8, y - 8)
                if r <= 8.4:
                    c = OUTLINE if r > 7.5 else (GOLD_L if x + y < 15 else GOLD_D) if r > 6.4 else field
                    px[left + x, 82 + y] = (*c, 255)
        for y, line in enumerate(rows.split()):
            for x, key in enumerate(line):
                if key != ".":
                    px[left + 3 + x, 85 + y] = (*colors[key], 255)
    im.save(GUI / "ring.png", optimize=True)


# A blossom, a sun, a maple leaf and a snowflake.
EMBLEMS = (
    ("""
...........
....aaa....
....aba....
.aa.aaa.aa.
.abaacaaba.
.aaaccc aaa.
...aacaa...
..aaa.aaa..
..aba.aba..
..aaa.aaa..
...........
""".replace(" ", ""), (58, 104, 46), {"a": (244, 178, 200), "b": (214, 112, 150), "c": (250, 220, 110)}),
    ("""
.....a.....
.a...a...a.
..a.....a..
....bbb....
...bcccb...
aa.bcccb.aa
...bcccb...
....bbb....
..a.....a..
.a...a...a.
.....a.....
""", (40, 96, 150), {"a": (250, 200, 80), "b": (240, 160, 44), "c": (255, 236, 150)}),
    ("""
.....a.....
....aaa....
.a..aba..a.
.aaaabaaaa.
..aababaa..
aaaabbbaaaa
.aaaababaa.
..aaabaaa..
...aabaa...
.....b.....
.....b.....
""", (74, 38, 26), {"a": (226, 108, 36), "b": (250, 190, 84)}),
    ("""
.....a.....
...a.a.a...
.a..aaa..a.
..a..a..a..
.a.a.a.a.a.
aaaaabaaaaa
.a.a.a.a.a.
..a..a..a..
.a..aaa..a.
...a.a.a...
.....a.....
""", (50, 84, 138), {"a": (226, 240, 250), "b": (255, 255, 255)}),
)

DIGITS = """
### .#. ### ### #.# ### ### ### ### ###
#.# ##. ..# ..# #.# #.. #.. ..# #.# #.#
#.# .#. ### .## ### ### ### .#. ### ###
#.# .#. #.. ..# ..# ..# #.# .#. #.# ..#
### ### ### ### ..# ### ### .#. ### ###
""".split()


def digits():
    im = Image.new("RGBA", (40, 5))
    for i, glyph in enumerate(DIGITS):
        for x, key in enumerate(glyph):
            if key == "#":
                im.putpixel((i % 10 * 4 + x, i // 10), (255, 255, 255, 255))
    im.save(ASSETS / "textures/font/dial.png")
    (ASSETS / "font/dial.json").write_text(json.dumps({"providers": [
        {"type": "bitmap", "file": "livingseasons:font/dial.png", "height": 5, "ascent": 5, "chars": ["0123456789"]}]}, indent=1) + "\n")


def compass():
    """The frame of the compass ring, around the season dial. The game draws the winds and numbers, which turn."""
    width, height = 292, 90
    gap, rim, band, edge, outer = 128, 140, 144, 156, 162
    half = Image.new("RGBA", (256, 64))
    px = half.load()
    mid = width // 4
    night = ((22, 32, 66), (28, 42, 82))
    for y in range(height // 2):
        for x in range(width // 2):
            dx, dy = x + 0.5 - mid, y + 0.5 + CENTER_Y / 2
            r = float(np.hypot(dx, dy)) * 2
            angle = np.degrees(np.arctan2(dx, dy))
            if gap <= r < rim:
                # Leather, with a gold stud here and there.
                stud = abs((angle + 6) % 12 - 6) * np.pi / 180 * r < 1.4 and abs(r - 135) < 1.5
                c = GOLD if stud else LEATHER[2] if BAYER[y % 4][x % 4] < 0.3 else LEATHER[1]
            elif rim <= r < band:
                c = (OUTLINE, GOLD)[int((r - rim) / 2)]
            elif band <= r < edge:
                c = night[int(BAYER[y % 4][x % 4] < (r - band) / (edge - band))]
            elif edge <= r < outer:
                c = (GOLD_L, GOLD_D if int(angle // 4) % 2 else GOLD, OUTLINE)[int((r - edge) / 2)]
            else:
                continue
            px[x, y] = (*c, 255)
    d = ImageDraw.Draw(half)
    # The hand, which shows where you look.
    foot = (edge - CENTER_Y) // 2
    d.line((mid - 1, foot - 1, mid, foot - 1), fill=GOLD_L)
    d.line((mid - 2, foot, mid + 1, foot), fill=GOLD_L)
    d.rectangle((mid - 2, foot + 1, mid + 1, foot + 2), fill=RED)
    big(half).save(GUI / "compass.png", optimize=True)


wheel()
ring()
digits()
compass()
