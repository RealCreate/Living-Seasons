#!/usr/bin/env python3
"""Draws the screens of the dragon forge, the rune table and the rune mill: their backgrounds, the fire, and the parts they share.

Run from anywhere: python3 tools/ui/build_workshops.py   (needs Pillow and numpy)
Drawn at half size and doubled, like everything in build_ui.py. Positions must match client/workshop/*.java,
DragonForgeScreen.java, CarvingScreen.java and MillScreen.java.
"""
import math

import numpy as np
from PIL import Image, ImageDraw

from build_ui import ASSETS, BAYER, GOLD, GOLD_D, GOLD_L, PAPER, big, framed, paper, round_mask, rounded

OUT = ASSETS / "textures/gui/workshop"
OUT.mkdir(parents=True, exist_ok=True)

W, H = 200, 114
RACK = (5, 7, 49, 106)
MIDDLE = (52, 7, 122, 106)
SHEET = (126, 7, 194, 106)
IRON = ((112, 108, 128), (72, 68, 86), (48, 44, 60), (28, 25, 37), (14, 12, 20))
SCALES = ((96, 58, 136), (66, 38, 98), (44, 26, 68), (24, 14, 38))
SLATE = ((124, 138, 160), (88, 100, 122), (64, 74, 94), (44, 52, 70), (26, 31, 45))
RUNE = ((214, 240, 255), (120, 190, 246), (62, 116, 190), (40, 66, 118))
HORN = ((246, 234, 204), (216, 194, 150), (164, 134, 96), (92, 68, 52))
FIRE = ((255, 246, 196), (255, 206, 84), (255, 140, 32), (206, 66, 20), (112, 28, 22))


def plate(d, box, tones, fill):
    """A sunken plate with a rim: dark above and light below."""
    l, t, r, b = box
    d.rectangle(box, fill=fill, outline=tones[4])
    d.line((l + 1, t + 1, r - 1, t + 1), fill=tones[3])
    d.line((l + 1, t + 1, l + 1, b - 1), fill=tones[3])
    d.line((l + 1, b - 1, r - 1, b - 1), fill=tones[1])
    d.line((r - 1, t + 1, r - 1, b - 1), fill=tones[1])


def sheet(im, box, seed, nail):
    """The parchment on the right, nailed onto the wall."""
    l, t, r, b = box
    d = ImageDraw.Draw(im)
    d.rectangle((l + 1, t + 1, r + 1, b + 1), fill=(10, 8, 14))
    d.rectangle(box, fill=PAPER[4])
    im.paste(paper(b - t - 1, r - l - 1, seed, 4), (l + 1, t + 1))
    own = np.random.default_rng(seed)
    for x in range(l, r + 1):  # A worn lower edge.
        if own.random() < 0.3:
            d.point((x, b), fill=im.getpixel((x, b + 1)))
    for x in (l + 3, r - 3):
        d.rectangle((x - 1, t + 2, x + 1, t + 4), fill=nail[2], outline=nail[3])
        d.point((x, t + 3), fill=nail[0])


def scale_wall(im, seed):
    """A wall of dragon scales, each over the one below."""
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, W - 1, H - 1), fill=SCALES[3])
    own = np.random.default_rng(seed)
    for row in range(-1, H // 4 + 1):
        for col in range(-1, W // 8 + 2):
            x, y = col * 8 + (row % 2) * 4, row * 4
            main = SCALES[2] if own.random() < 0.75 else SCALES[1]
            d.polygon(((x, y), (x + 6, y), (x + 6, y + 3), (x + 3, y + 6), (x, y + 3)), fill=main, outline=SCALES[3])
            d.line((x + 1, y + 2, x + 1, y + 3), fill=SCALES[1])
            d.point((x + 2, y + 1), fill=SCALES[0])


def horn(im, x, y, sx, sy):
    """A curved horn in a corner of the frame, on an iron cap."""
    d = ImageDraw.Draw(im)
    for i in range(26):
        t = i / 25
        # It leaves the corner, dips over the frame, and its point turns back up.
        mid, w = 4 + 2.4 * math.sin(t * math.pi * 1.1), 2.6 * (1 - t) + 0.5
        for k in range(math.floor(mid - w), math.ceil(mid + w) + 1):
            edge = k <= mid - w + 0.2 or k >= mid + w - 0.2
            tone = 3 if edge and t < 0.9 else 0 if k < mid - w * 0.2 else 1 if k < mid + w * 0.4 else 2
            if i % 5 == 4 and tone < 2:
                tone += 1
            d.point((x + sx * (3 + i), y + sy * k), fill=HORN[tone])
    for a in range(9):
        for b in range(9 - a):
            edge = a == 0 or b == 0 or a + b == 8
            d.point((x + sx * a, y + sy * b), fill=IRON[4] if edge else IRON[0] if 1 in (a, b) else IRON[1])
    d.rectangle(sorted_box(x + sx * 2, y + sy * 2, x + sx * 3, y + sy * 3), fill=(206, 112, 255))


def sorted_box(a, b, c, d):
    return min(a, c), min(b, d), max(a, c), max(b, d)


def forge():
    im = Image.new("RGB", (256, 128))
    scale_wall(im, 77)
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, W - 1, H - 1), outline=IRON[4])
    d.rectangle((1, 1, W - 2, H - 2), outline=IRON[1])
    d.line((1, 1, W - 2, 1), fill=IRON[0])
    d.rectangle((2, 2, W - 3, H - 3), outline=IRON[3])
    for x, y, sx, sy in ((0, 0, 1, 1), (W - 1, 0, -1, 1), (0, H - 1, 1, -1), (W - 1, H - 1, -1, -1)):
        horn(im, x, y, sx, sy)
    plate(d, RACK, IRON, IRON[3])
    own = np.random.default_rng(9)
    for _ in range(130):  # hammer marks
        x, y = int(own.integers(RACK[0] + 2, RACK[2] - 3)), int(own.integers(RACK[1] + 2, RACK[3] - 2))
        d.line((x, y, x + int(own.integers(0, 3)), y), fill=IRON[2])
    plate(d, MIDDLE, IRON, (18, 13, 22))
    hearth(im)
    sheet(im, SHEET, 21, IRON)
    finish(im, "forge")


def finish(im, name):
    out = Image.new("RGBA", im.size)
    out.paste(im.crop((0, 0, W, H)), (0, 0))
    big(out).save(OUT / f"{name}.png")


def hearth(im):
    """The inside of the forge: a dark stone arch over the coals, and an anvil on which the gear lies."""
    l, t, r, b = MIDDLE
    d = ImageDraw.Draw(im)
    stone = ((60, 52, 66), (46, 39, 52), (34, 28, 40), (22, 17, 27))
    own = np.random.default_rng(5)
    for row, y in enumerate(range(t + 2, b - 1, 6)):
        for x in range(l + 2 - (row % 2) * 5, r - 1, 10):
            a, c = max(l + 2, x), min(r - 2, x + 8)
            if a < c:
                d.rectangle((a, y, c, min(b - 2, y + 4)), fill=stone[int(own.choice((1, 2, 2)))])
                d.line((a, y, c, y), fill=stone[0 if own.random() < 0.3 else 1])
    cx, cy = (l + r) / 2, 50
    yy, xx = np.mgrid[0:im.height, 0:im.width]
    # Dark within the arch, and a glow that comes up from the coals.
    px = np.array(im)
    inside = ((np.hypot(xx - cx, (yy - cy)) < 25.5) & (yy <= cy)) | ((abs(xx - cx) < 25.5) & (yy > cy))
    inside &= (yy > t + 1) & (yy < b - 1) & (xx > l + 1) & (xx < r - 1)
    heat = np.clip((np.hypot((xx - cx) / 1.3, yy - (b + 4)) - 14) / 46, 0, 1)
    level = np.clip(np.floor(heat * 5 + BAYER[yy % 4, xx % 4] * 0.99), 0, 5).astype(int)
    glow = np.array(((112, 42, 24), (84, 30, 24), (60, 22, 26), (40, 17, 28), (26, 13, 26), (16, 10, 20)), np.uint8)
    px[inside] = glow[level[inside]]
    # Light behind the gear, so that dark iron can be seen as well.
    far = np.hypot(xx - cx, yy - 50) / 17 + BAYER[yy % 4, xx % 4] * 0.35
    for reach, tone in ((1.15, (40, 28, 46)), (0.85, (58, 42, 62)), (0.5, (78, 58, 80))):
        px[inside & (far < reach) & (yy < 62)] = tone
    im.paste(Image.fromarray(px), (0, 0))
    d = ImageDraw.Draw(im)
    # The anvil: dark iron with a horn on its left.
    y = 62
    x = int(cx)
    for i, (a, c) in enumerate(((-17, 15), (-19, 15), (-15, 14), (-9, 12), (-6, 9), (-5, 7), (-5, 7), (-6, 8), (-9, 11), (-10, 12))):
        d.line((x + a, y + i, x + c, y + i), fill=IRON[0] if i == 0 else IRON[1] if i < 3 else IRON[2] if i < 8 else IRON[1])
        d.point((x + a, y + i), fill=IRON[4])
        d.point((x + c, y + i), fill=IRON[4])
    d.line((x - 10, y + 10, x + 12, y + 10), fill=IRON[4])
    # Coals at the bottom.
    for k in range(l + 3, r - 2):
        for h in range(2 + int(own.integers(0, 3))):
            d.point((k, b - 2 - h), fill=FIRE[int(own.choice((2, 3, 4, 4)))] if own.random() < 0.55 else (30, 18, 22))


def fire():
    """Eight frames of flames, each 134 by 40 on the screen, below each other."""
    w, h, n = 67, 20, 8
    im = Image.new("RGBA", (128, h * n))
    own = np.random.default_rng(3)
    tongues = [(own.uniform(3, w - 4), own.uniform(5, 13), own.uniform(2, 4), own.uniform(0, 1)) for _ in range(17)]
    for f in range(n):
        for y in range(h):
            for x in range(w):
                up = h - 1 - y
                heat = 0
                for at, tall, wide, late in tongues:
                    p = 2 * math.pi * (f / n + late)
                    top = tall * (0.72 + 0.28 * math.sin(p))
                    if up <= top:
                        sway = math.sin(p + up * 0.45) * up * 0.12
                        k = 1 - abs(x - at - sway) / (wide * (1 - up / (top + 1)) + 0.3)
                        heat = max(heat, k * (1.25 - up / (top + 2)))
                if heat > 0.08:
                    tone = 0 if heat > 0.82 else 1 if heat > 0.6 else 2 if heat > 0.36 else 3
                    im.putpixel((x, y + f * h), (*FIRE[tone], 235 if tone < 3 else 170))
    big(im).save(OUT / "fire.png")


GLYPHS = ("101 111 101", "110 101 110", "010 111 010", "011 010 110", "111 010 010", "100 111 001", "101 010 101", "110 010 011", "010 101 111", "101 111 001", "111 101 100", "001 111 100")


def glyph(d, x, y, i, color):
    for r, row in enumerate(GLYPHS[i % len(GLYPHS)].split()):
        for c, on in enumerate(row):
            if on == "1":
                d.point((x + c, y + r), fill=color)


def slate_wall():
    """What the rune table and the rune mill share: a wall of slate in a golden frame, with the rack on its left."""
    im = Image.new("RGB", (256, 128))
    d = ImageDraw.Draw(im)
    own = np.random.default_rng(12)
    d.rectangle((0, 0, W - 1, H - 1), fill=SLATE[4])
    # A wall of slate blocks, and small runes on some of them.
    for row, y in enumerate(range(0, H, 8)):
        x = -int(own.integers(0, 8))
        while x < W:
            w = int(own.integers(9, 17))
            tone = int(own.choice((2, 2, 3)))
            d.rectangle((x, y, min(W - 1, x + w - 2), min(H - 1, y + 6)), fill=SLATE[tone])
            d.line((x, y, min(W - 1, x + w - 2), y), fill=SLATE[tone - 1])
            x += w
    d.rectangle((0, 0, W - 1, H - 1), outline=SLATE[4])
    d.rectangle((1, 1, W - 2, H - 2), outline=GOLD_D)
    d.line((1, 1, W - 2, 1), fill=GOLD)
    d.rectangle((2, 2, W - 3, H - 3), outline=SLATE[4])
    for i, x in enumerate(range(14, W - 14, 8)):
        glyph(d, x, 3, i * 5, RUNE[2])
        glyph(d, x, H - 6, i * 7 + 3, RUNE[2])
    for cx, cy, sx, sy in ((0, 0, 1, 1), (W - 1, 0, -1, 1), (0, H - 1, 1, -1), (W - 1, H - 1, -1, -1)):
        for a in range(10):
            for b in range(10 - a):
                edge = a == 0 or b == 0 or a + b == 9
                d.point((cx + sx * a, cy + sy * b), fill=GOLD_D if edge else GOLD_L if 1 in (a, b) else GOLD)
        d.rectangle(sorted_box(cx + sx * 2, cy + sy * 2, cx + sx * 4, cy + sy * 4), fill=RUNE[2], outline=GOLD_D)
        d.point((cx + sx * 3, cy + sy * 3), fill=RUNE[0])
    plate(d, RACK, SLATE, SLATE[4])
    for _ in range(130):
        x, y = int(own.integers(RACK[0] + 2, RACK[2] - 3)), int(own.integers(RACK[1] + 2, RACK[3] - 2))
        d.line((x, y, x + int(own.integers(0, 3)), y), fill=SLATE[3])
    return im, d


def rune_table():
    im, d = slate_wall()
    plate(d, MIDDLE, SLATE, (20, 24, 38))
    circle(im)
    sheet(im, SHEET, 33, (GOLD_L, GOLD, GOLD, GOLD_D))
    finish(im, "rune_table")


def circle(im):
    """A circle carved in dark stone, with runes between its rings and a star within."""
    l, t, r, b = MIDDLE
    cx, cy = (l + r) / 2, 55.0
    yy, xx = np.mgrid[0:im.height, 0:im.width]
    far = np.hypot(xx - cx, yy - cy)
    px = np.array(im)
    box = (yy > t + 1) & (yy < b - 1) & (xx > l + 1) & (xx < r - 1)
    # Night in the middle, and stone toward the edge, in dithered steps.
    level = np.clip(np.floor(far / 11 + BAYER[yy % 4, xx % 4] * 0.99), 0, 4).astype(int)
    tones = np.array(((44, 74, 128), (32, 52, 96), (26, 38, 68), (25, 32, 52), (28, 34, 50)), np.uint8)
    px[box] = tones[level[box]]
    own = np.random.default_rng(4)
    im.paste(Image.fromarray(px), (0, 0))
    d = ImageDraw.Draw(im)
    for _ in range(70):
        x, y = int(own.integers(l + 3, r - 4)), int(own.integers(t + 3, b - 3))
        if math.hypot(x - cx, y - cy) > 36:
            d.line((x, y, x + 1, y), fill=SLATE[3])
    # A square and a diamond in the middle, which make a star, as on the rune stones.
    for turn in (0, math.pi / 4):
        p = [(cx + 17.5 * math.cos(turn + k * math.pi / 2 + math.pi / 4), cy + 17.5 * math.sin(turn + k * math.pi / 2 + math.pi / 4)) for k in range(5)]
        for a, c in zip(p, p[1:]):
            d.line((round(a[0]), round(a[1]), round(c[0]), round(c[1])), fill=RUNE[3])
    px = np.array(im)
    for ring, tone in ((34.4, GOLD_D), (33.4, GOLD), (21.2, GOLD_D), (20.2, RUNE[2])):
        px[box & (abs(far - ring) < 0.5)] = tone
    im.paste(Image.fromarray(px), (0, 0))
    d = ImageDraw.Draw(im)
    for i in range(24):
        a = 2 * math.pi * (i + 0.5) / 24
        glyph(d, round(cx + 27 * math.cos(a)) - 1, round(cy + 27 * math.sin(a)) - 1, i * 5, RUNE[2] if i % 2 else RUNE[3])


STONE = ((196, 192, 184), (164, 160, 154), (138, 134, 130), (112, 108, 108), (80, 77, 82), (52, 50, 58))


def mill():
    im, d = slate_wall()
    plate(d, MIDDLE, SLATE, (24, 28, 42))
    millstone(im)
    sheet(im, SHEET, 47, (GOLD_L, GOLD, GOLD, GOLD_D))
    finish(im, "mill")


def millstone(im):
    """A great millstone seen from above. Its furrows glow toward the middle, where the armor lies."""
    l, t, r, b = MIDDLE
    cx, cy = (l + r) / 2, 52.0
    yy, xx = np.mgrid[0:im.height, 0:im.width]
    dx, dy = xx - cx, yy - cy
    far = np.hypot(dx, dy)
    turn = (np.arctan2(dy, dx) / (2 * math.pi) * 10 + far * 0.035) % 1
    dither = BAYER[yy % 4, xx % 4]
    own = np.random.default_rng(8)
    px = np.array(im)
    box = (yy > t + 1) & (yy < b - 1) & (xx > l + 1) & (xx < r - 1)
    # Lit from the top left.
    light = np.clip(np.floor(2.1 + (dx + dy) / 42 + dither * 0.9 - 0.2 + own.random(far.shape) * 0.5), 1, 4).astype(int)
    tones = np.array(STONE, np.uint8)
    body = box & (far < 32.5)
    px[body] = tones[light[body]]
    width = 1.6 / np.maximum(far, 1) * 10 / (2 * math.pi)
    groove = body & (far > 17) & (far < 30) & (turn < width)
    edge = body & (far > 17) & (far < 30) & (turn >= width) & (turn < width * 1.7)
    px[edge] = tones[0]
    near = groove & (far + dither * 5 < 25)
    px[groove] = tones[5]
    px[near] = RUNE[2]
    px[body & (far > 31.2)] = tones[5]
    px[body & (abs(far - 30.4) < 0.6)] = tones[1]
    # The eye of the stone: dark, in a ring of gold.
    px[box & (far < 16.8)] = GOLD_D
    px[box & (far < 16) & (dx + dy < 6)] = GOLD
    px[box & (far < 15)] = (26, 34, 56)
    px[box & (far < 13) & (dither < 0.5)] = (38, 54, 90)
    px[box & (far < 10)] = (44, 64, 108)
    im.paste(Image.fromarray(px), (0, 0))
    d = ImageDraw.Draw(im)
    # Grit that has fallen out below it.
    for _ in range(60):
        x = int(cx + own.normal(0, 15))
        y = int(own.integers(87, 92))
        if l + 2 < x < r - 2:
            d.point((x, y), fill=STONE[int(own.integers(1, 4))] if own.random() < 0.7 else RUNE[1])


def parts():
    im = Image.new("RGBA", (256, 256))
    # y 0: places for gear, 26x26: iron and slate, each plain and chosen.
    m = rounded(13, 13)
    im.paste(big(framed(m, IRON[4], IRON[1], (38, 34, 48), (38, 34, 48), IRON[2])), (0, 0))
    im.paste(big(framed(m, GOLD_D, GOLD_L, (74, 56, 58), (74, 56, 58), GOLD)), (28, 0))
    im.paste(big(framed(m, SLATE[4], SLATE[1], (38, 46, 66), (38, 46, 66), SLATE[2])), (56, 0))
    im.paste(big(framed(m, GOLD_D, GOLD_L, (52, 70, 112), (52, 70, 112), GOLD)), (84, 0))
    # y 28: sockets, 24x24: empty, filled, and what lights up around the chosen one, which takes the color of the kind.
    s = round_mask(12)
    for i, c in enumerate((framed(s, IRON[4], IRON[2], (24, 19, 30), (24, 19, 30), IRON[1]), framed(s, GOLD_D, GOLD_L, (52, 38, 46), (52, 38, 46), GOLD))):
        c = big(c)
        im.paste(c, (i * 26, 28), c)
    ring = np.zeros((14, 14, 4), np.uint8)
    yy, xx = np.mgrid[0:14, 0:14] - 6.5
    far = np.hypot(xx, yy)
    ring[(far > 5.6) & (far <= 7)] = (255, 255, 255, 255)
    im.paste(big(Image.fromarray(ring)), (52, 28))
    # y 58: a diamond socket for the elder dragon, 32x32: empty and filled, and its ring.
    yy, xx = np.abs(np.mgrid[0:16, 0:16] - 7.5)
    dm = xx + yy <= 8
    for i, c in enumerate((framed(dm, IRON[4], IRON[1], (66, 52, 74), (66, 52, 74), IRON[2]), framed(dm, GOLD_D, GOLD_L, (112, 84, 96), (112, 84, 96), GOLD))):
        c = big(c)
        im.paste(c, (i * 34, 58), c)
    ring = np.zeros((18, 18, 4), np.uint8)
    yy, xx = np.abs(np.mgrid[0:18, 0:18] - 8.5)
    ring[(xx + yy <= 9) & (xx + yy > 7.5)] = (255, 255, 255, 255)
    im.paste(big(Image.fromarray(ring)), (68, 58))
    # y 96: buttons of iron and of slate, 44x18: plain, lit, chosen, and one that can't be pressed.
    for row, tones in enumerate((IRON, SLATE)):
        for i in range(4):
            c = Image.new("RGBA", (22, 9))
            d = ImageDraw.Draw(c)
            d.rectangle((0, 0, 21, 8), fill=tones[1 if i == 1 else 3 if i == 3 else 2], outline=tones[4])
            top, low = (GOLD_L, GOLD_D) if i == 2 else (tones[0], tones[3]) if i < 2 else (tones[2], tones[4])
            d.line((1, 1, 20, 1), fill=top)
            d.line((1, 7, 20, 7), fill=low)
            if i == 2:
                d.line((1, 1, 1, 7), fill=GOLD)
                d.line((20, 1, 20, 7), fill=GOLD)
            for x in (2, 19):
                d.point((x, 4), fill=tones[4])
            im.paste(big(c), (i * 46, 96 + row * 20))
    # y 138: an arrow that turns one thing into the next, 20x14: plain, lit, and one that can't be used.
    for i, c in enumerate(((206, 112, 255), GOLD_L, IRON[1])):
        a = Image.new("RGBA", (10, 7))
        d = ImageDraw.Draw(a)
        d.polygon(((0, 2), (5, 2), (5, 0), (9, 3), (5, 6), (5, 4), (0, 4)), fill=c)
        im.paste(big(a), (i * 22, 138))
    im.save(OUT / "parts.png")


if __name__ == "__main__":
    forge()
    rune_table()
    mill()
    fire()
    parts()
