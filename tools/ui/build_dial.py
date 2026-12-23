#!/usr/bin/env python3
"""Draws the season dial at the top of the screen: the wheel, the gold ring with its small parts, and the day numbers.

Run from anywhere: python3 tools/ui/build_dial.py   (needs Pillow and numpy)
Sizes and positions must match SeasonDial.java.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"
GUI = ASSETS / "textures/gui/dial"
GUI.mkdir(parents=True, exist_ok=True)

# Radii in GUI pixels, from the middle of the wheel, which is CENTER_Y pixels above the top of the screen.
SKY, BAND, TRACK, RING, OUTER = 92, 95, 110, 119, 127
CENTER_Y = 73
RING_W, RING_H = 212, 60

GOLD, GOLD_L, GOLD_D = (206, 152, 44), (246, 214, 118), (128, 84, 22)
GOLD_S, OUTLINE = (170, 116, 30), (58, 34, 12)
RED, RED_L, RED_D = (158, 42, 30), (224, 104, 80), (96, 22, 18)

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
            colors[row, cell] = a * (1 - near) + b * near + rng.normal(0, 5)
    row = np.clip(((r - BAND) / (TRACK - BAND) * rows).astype(int), 0, rows - 1)
    cell = (angle / 360 * across).astype(int) % across
    out = np.zeros((size, size, 4))
    band = (r >= BAND - 1.5) & (r < TRACK)
    out[band, :3] = colors[row, cell][band]
    # Joints between the tiles, and a soft shade from both rings.
    joint = np.minimum((r - BAND) / (TRACK - BAND) * rows % 1 * 3, angle / 360 * across % 1 * 3)
    shade = 1 - 0.13 * (joint < 0.5) - 0.3 * np.clip(1 - (r - BAND) / 3, 0, 1)
    out[..., :3] *= np.where(band, shade, 1)[..., None]
    # The dark track for the day numbers.
    track = (r >= TRACK) & (r <= RING + 1.5)
    out[track, :3] = (50, 30, 20)
    out[track & (r > RING - 2), :3] = (36, 20, 14)
    out[(r >= TRACK - 0.5) & (r < TRACK + 0.5), :3] = GOLD_S
    # A gold spoke where one season ends and the next begins.
    spoke = np.abs((angle + 15) % 30 - 15) * np.pi / 180 * r
    out[(spoke < 1) & (band | track), :3] = OUTLINE
    out[(spoke < 0.5) & (band | track), :3] = GOLD_L
    out[band | track, 3] = 255
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8)).save(GUI / "wheel.png", optimize=True)


def ring_color(r, x, y, angle):
    """The solid outer ring: a rounded golden rim with a groove, lit from the upper left."""
    light = -(x * 0.6 + y * 0.8) / max(r, 1)
    d = r - RING
    if d < 1 or d >= OUTER - RING - 1:
        return OUTLINE
    if d < 2:
        return GOLD_D
    if d < 3:
        return GOLD_L if light < -0.75 else GOLD
    if d < 4.5:
        # Engraved marks in the groove.
        return GOLD_D if angle * 1.25 % 1 < 0.5 else GOLD_S
    if d < 5.5:
        return GOLD_L if light > -0.95 else GOLD
    return GOLD if light > -0.7 else GOLD_S


def framed_disc(d, x, y, s, fill, light, dark):
    d.ellipse((x - s, y - s, x + s, y + s), fill=GOLD, outline=OUTLINE)
    d.ellipse((x - s + 2, y - s + 2, x + s - 2, y + s - 2), fill=fill, outline=dark)
    d.point((x - 1, y - 1), fill=light)


def ring():
    im = Image.new("RGBA", (256, 128))
    px = im.load()
    mid = RING_W / 2
    for y in range(RING_H):
        for x in range(RING_W):
            dx, dy = x + 0.5 - mid, y + 0.5 + CENTER_Y
            r = float(np.hypot(dx, dy))
            angle = float(np.degrees(np.arctan2(dx, dy))) + 90
            if RING <= r < OUTER:
                px[x, y] = (*ring_color(r, dx, dy, angle), 255)
            elif OUTER <= r < OUTER + 3:
                px[x, y] = (0, 0, 0, int(80 * (1 - (r - OUTER) / 3)))
            elif SKY <= r < BAND:
                px[x, y] = (*((OUTLINE, GOLD_L, GOLD_D)[int(r - SKY)]), 255)
            elif RING - 3 <= r < RING:
                px[x, y] = (0, 0, 0, int(90 * (r - RING + 3) / 3))
    d = ImageDraw.Draw(im)
    for degrees in (-18, 18):
        a = np.radians(degrees)
        x, y = int(mid + 123 * np.sin(a)), int(123 * np.cos(a) - CENTER_Y)
        framed_disc(d, x, y, 4, RED, RED_L, RED_D)

    # The fixed hands: one below the sky, one above the plaque. They show today.
    m = int(mid)
    for y, half in ((22, 3), (23, 2), (24, 1)):
        d.line((m - half - 1, y, m + half, y), fill=OUTLINE)
        if half > 1:
            d.line((m - half, y, m + half - 1, y), fill=GOLD_L)
    for y, half in ((43, 0), (44, 1), (45, 2), (46, 3)):
        d.line((m - half - 1, y, m + half, y), fill=OUTLINE)
        if half:
            d.line((m - half, y, m + half - 1, y), fill=GOLD_L)

    # y 64: the plaque, 160x15. The game takes as much of both ends as it needs.
    own = np.random.default_rng(5)
    for y in range(15):
        for x in range(160):
            edge = min(x, 159 - x, y, 14 - y)
            corner = min(x, 159 - x) + min(y, 14 - y)
            if corner < 2:
                continue
            if edge == 0 or corner == 2:
                c = OUTLINE
            elif edge == 1:
                c = GOLD_L if y == 1 or x == 1 else GOLD
            elif edge == 2:
                c = GOLD_D
            else:
                c = tuple(int(v + own.integers(-5, 6) - (6 if y > 9 else 0)) for v in (228, 207, 165))
            px[x, 64 + y] = (*c, 255)
    for x in (5, 154):
        d.rectangle((x - 1, 70, x, 72), fill=GOLD_D)
        d.point((x - 1, 70), fill=GOLD_L)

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
                    c = OUTLINE if r > 7.5 else (GOLD_L if x + y < 15 else GOLD_S) if r > 6.4 else field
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


wheel()
ring()
digits()
