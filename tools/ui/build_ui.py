#!/usr/bin/env python3
"""Draws the skills book: page texture, small parts, and the two blackletter bitmap fonts.

Run from anywhere: python3 tools/ui/build_ui.py   (needs Pillow and numpy)
Everything is drawn here from code, except the letters, which come from Jacquard 12 and 24 (SIL OFL, see fonts/OFL.txt).
Positions of the parts in parts.png must match SkillsScreen.java.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parents[1] / "src/main/resources/assets/livingseasons"
GUI = ASSETS / "textures/gui/skills"
FONT_TEX = ASSETS / "textures/font"
FONT = ASSETS / "font"
for d in (GUI, FONT_TEX, FONT):
    d.mkdir(parents=True, exist_ok=True)

W, H = 400, 228

INK = (59, 39, 22)
FADED = (138, 112, 78)
RED = (158, 42, 30)
RED_D = (104, 24, 20)
RED_L = (204, 82, 58)
GOLD = (206, 152, 44)
GOLD_L = (246, 214, 118)
GOLD_D = (128, 84, 22)
BLUE = (44, 78, 142)
BLUE_L = (98, 142, 204)
BLUE_D = (24, 44, 92)
GREEN = (92, 132, 52)
GREEN_L = (142, 178, 84)
PAGE = (230, 209, 167)
STONE = (176, 156, 120)
STONE_D = (128, 106, 74)
STONE_L = (204, 186, 148)

# Parchment and leather in a few flat tones. No gradients: shade is made of whole pixels, like Minecraft's own textures.
PAPER = ((240, 222, 184), (230, 209, 167), (216, 192, 147), (194, 166, 118), (158, 126, 82))
LEATHER = ((132, 80, 46), (104, 58, 34), (80, 42, 26), (52, 26, 16))
BAYER = np.array(((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))) / 16


def big(im):
    """Everything is drawn at half size and doubled, so that one drawn pixel is a clear block of two by two."""
    return im.resize((im.width * 2, im.height * 2), Image.NEAREST)


def paper(h, w, seed, wear=5, gutter=None):
    """Parchment, h by w: flat, with a few flecks, and worn darker toward its edges in dithered steps."""
    own = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:h, 0:w]
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    depth = 1 + np.clip(wear - edge, 0, None) / wear * 1.9
    if gutter is not None:
        depth += 2.6 * np.exp(-(xx if gutter == "left" else w - 1 - xx) / 2.6)
    if gutter is not None:  # Thumbed corners.
        depth += 1.5 * np.exp(-np.hypot(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy)) / 7)
    tone = np.clip(np.floor(depth + BAYER[yy % 4, xx % 4] * 0.99), 1, 4).astype(int)
    for _ in range(h * w // 90):
        y, x, n = own.integers(0, h), own.integers(0, w), own.integers(1, 4)
        spot = tone[y, x:x + n]
        spot[spot == 1] = 0 if own.random() < 0.6 else 2
    return Image.fromarray(np.array(PAPER, np.uint8)[tone])


def stud(d, x, y, fill=BLUE):
    """A small jewel in a gold setting."""
    d.rectangle((x - 1, y - 1, x + 1, y + 1), fill=GOLD, outline=GOLD_D)
    d.point((x, y), fill=fill)


def book():
    w, h = W // 2, H // 2
    im = Image.new("RGBA", (256, 128))
    d = ImageDraw.Draw(im)

    # Leather cover with a grain of short strokes.
    d.rectangle((0, 0, w - 1, h - 1), fill=LEATHER[1])
    own = np.random.default_rng(1348)
    for _ in range(420):
        x, y, n = int(own.integers(1, w - 4)), int(own.integers(1, h - 1)), int(own.integers(1, 4))
        d.line((x, y, x + n, y), fill=LEATHER[int(own.choice((0, 2)))])
    d.rectangle((0, 0, w - 1, h - 1), outline=LEATHER[3])
    d.line((1, 1, w - 2, 1), fill=LEATHER[0])
    d.line((1, 1, 1, h - 2), fill=LEATHER[0])
    d.rectangle((w // 2 - 4, 0, w // 2 + 3, h - 1), fill=LEATHER[2], outline=LEATHER[3])

    # A seam along the edge of the leather.
    for x in range(12, w - 12, 4):
        for y in (2, h - 3):
            d.line((x, y, x + 1, y), fill=(168, 112, 66))
    for y in range(12, h - 12, 4):
        for x in (2, w - 3):
            d.line((x, y, x, y + 1), fill=(168, 112, 66))

    # The pages, on a stack of others that peek out below and at the side.
    top, bottom = 4, h - 5
    for left in (True, False):
        l, r = (4, w // 2 - 1) if left else (w // 2, w - 5)
        d.rectangle((l, top, r, bottom), fill=PAPER[4])
        a, b = (l + 1, r) if left else (l, r - 1)
        d.rectangle((a, top, b, bottom - 1), fill=PAPER[2])
        a, b = (l + 2, r) if left else (l, r - 2)
        d.line((a - left, bottom - 1, b + (not left), bottom - 1), fill=PAPER[3])
        im.paste(paper(bottom - 1 - top, b - a + 1, 5 + left, 4, "right" if left else "left"), (a, top))

    # Gold corner fittings with a rivet.
    for cx, cy, sx, sy in ((0, 0, 1, 1), (w - 1, 0, -1, 1), (0, h - 1, 1, -1), (w - 1, h - 1, -1, -1)):
        for a in range(9):
            for b in range(9 - a):
                edge = a == 0 or b == 0 or a + b == 8
                col = GOLD_D if edge else GOLD_L if a == 1 or b == 1 else GOLD
                if (a, b) == (3, 3):
                    col = GOLD_D
                d.point((cx + sx * a, cy + sy * b), fill=col)

    # A painted frame on each page, with a jewel in every corner and a diamond above and below.
    for l, r in ((7, w // 2 - 6), (w // 2 + 5, w - 8)):
        t, b = 6, h - 8
        d.rectangle((l, t, r, b), outline=(186, 96, 66))
        for x, y in ((l, t), (r, t), (l, b), (r, b)):
            stud(d, x, y)
        for y in (t, b):
            m = (l + r) // 2
            d.line((m - 2, y, m + 3, y), fill=GOLD_D)
            d.rectangle((m - 1, y - 1, m + 2, y + 1), fill=GOLD_D)
            d.rectangle((m, y - 1, m + 1, y + 1), fill=RED)
            d.line((m, y, m + 1, y), fill=GOLD_L)
    big(im).save(GUI / "book.png")


def shield_mask(w, h):
    m = np.zeros((h, w), bool)
    for y in range(h):
        f = y / (h - 1)
        inset = 0 if f < 0.5 else round((w / 2) * ((f - 0.5) / 0.5) ** 2.1)
        m[y, inset:w - inset] = True
    m[0, 0] = m[0, w - 1] = False
    return m


def framed(mask, border, light, fill, fill2, rim):
    """A shape with a dark outline, a bright rim and a two-tone (party per pale) field."""
    h, w = mask.shape
    pad = np.pad(mask, 1)
    inner = pad[1:-1, 1:-1] & pad[:-2, 1:-1] & pad[2:, 1:-1] & pad[1:-1, :-2] & pad[1:-1, 2:]
    pad2 = np.pad(inner, 1)
    core = pad2[1:-1, 1:-1] & pad2[:-2, 1:-1] & pad2[2:, 1:-1] & pad2[1:-1, :-2] & pad2[1:-1, 2:]
    out = np.zeros((h, w, 4), np.uint8)
    out[mask] = (*border, 255)
    out[inner] = (*rim, 255)
    top = inner & ~core
    top[h // 2:, :] = False
    out[top] = (*light, 255)
    xx = np.mgrid[0:h, 0:w][1]
    out[core & (xx < w // 2)] = (*fill, 255)
    out[core & (xx >= w // 2)] = (*fill2, 255)
    return Image.fromarray(out)


def round_mask(s):
    yy, xx = np.mgrid[0:s, 0:s] - (s - 1) / 2
    return xx ** 2 + yy ** 2 <= (s / 2) ** 2


def rounded(w, h):
    m = np.ones((h, w), bool)
    for y, x in ((0, 0), (0, 1), (1, 0)):
        for yy in (y, h - 1 - y):
            for xx in (x, w - 1 - x):
                m[yy, xx] = False
    return m


def parts():
    im = Image.new("RGBA", (256, 256))
    d = ImageDraw.Draw(im)

    # y 0: road shields, 22x24: earned, current, locked.
    s = shield_mask(11, 12)
    im.paste(big(framed(s, GOLD_D, GOLD_L, GOLD, (190, 134, 34), (232, 188, 84))), (0, 0))
    im.paste(big(framed(s, RED_D, GOLD_L, RED, (138, 34, 26), GOLD)), (24, 0))
    im.paste(big(framed(s, STONE_D, STONE_L, STONE, (166, 146, 110), STONE)), (48, 0))

    # y 26: perk medallions, 26x26: chosen, open to choose, locked, passed over.
    m = rounded(13, 13)
    im.paste(big(framed(m, GOLD_D, GOLD_L, (250, 232, 182), (246, 226, 172), GOLD)), (0, 26))
    im.paste(big(framed(m, BLUE_D, BLUE_L, (214, 222, 226), (208, 216, 222), BLUE)), (28, 26))
    im.paste(big(framed(m, STONE_D, STONE_L, (206, 186, 146), (202, 182, 142), STONE)), (56, 26))
    im.paste(big(framed(m, STONE, PAGE, (218, 198, 158), (218, 198, 158), STONE_L)), (84, 26))

    # y 54, x 100: illuminated initial box, 32x30, blue field with gold corners.
    c = framed(np.ones((15, 16), bool), GOLD_D, GOLD_L, (34, 62, 118), (34, 62, 118), GOLD)
    for x, y in ((2, 2), (13, 2), (2, 12), (13, 12)):
        c.putpixel((x, y), (*GOLD, 255))
    im.paste(big(c), (100, 54))
    # y 54, x 30: level medal, 26x26: a gold coin with a beaded edge.
    c = framed(round_mask(13), GOLD_D, GOLD_L, (232, 186, 84), (220, 170, 66), GOLD)
    for x, y in ((6, 1), (6, 11), (1, 6), (11, 6), (2, 3), (3, 2), (9, 2), (10, 3), (2, 9), (3, 10), (10, 9), (9, 10)):
        c.putpixel((x, y), (*GOLD_D, 255))
    c = big(c)
    im.paste(c, (30, 54), c)

    # y 54, x 62: wax seal, 11x11, for "something waits for you here".
    c = framed(round_mask(11), BLUE_D, BLUE_L, BLUE, (36, 66, 124), BLUE)
    im.paste(c, (62, 54), c)
    d.line((67, 57, 67, 60), fill=(255, 255, 255))
    d.point((67, 62), fill=(255, 255, 255))
    # x 74: small padlock, 9x10.
    d.rectangle((76, 54, 80, 58), outline=STONE_D)
    d.rectangle((74, 58, 82, 63), fill=(150, 126, 90), outline=(98, 78, 50))
    d.line((78, 60, 78, 61), fill=(70, 54, 34))
    # x 84: check mark in a gold disc, 9x9.
    c = framed(round_mask(9), GOLD_D, GOLD_L, GOLD, GOLD, GOLD_L)
    im.paste(c, (84, 54), c)
    d.line((86, 58, 87, 59), fill=INK)
    d.line((87, 59, 90, 56), fill=INK)

    # y 86: selected row, 164x22: a ribbon of golden parchment with a pointed end.
    c = Image.new("RGBA", (82, 11))
    for y in range(11):
        tip = 81 - abs(5 - y) // 2
        for x in range(tip + 1):
            edge = y in (0, 10) or x == 0 or x == tip
            c.putpixel((x, y), (*(GOLD_D if edge else GOLD_L if y == 1 else (226, 192, 118) if y == 9 else (240, 212, 144)), 255))
    im.paste(big(c), (0, 86))
    # y 110: hovered row.
    d.rectangle((0, 110, 163, 131), fill=(120, 80, 30, 34))
    for k in range(2):
        d.rectangle((k, 110 + k, 163 - k, 131 - k), outline=(150, 112, 60, 110))

    # y 134: ribbon bookmark with a cross for closing, 14x24, and its hovered look.
    for i, (a, b) in enumerate(((RED, RED_D), (RED_L, RED))):
        c = Image.new("RGBA", (7, 12))
        for x in range(7):
            for y in range(12 - max(0, 3 - abs(x - 3))):
                c.putpixel((x, y), (*(b if x in (0, 6) else a), 255))
        for k in range(3):
            c.putpixel((2 + k, 4 + k), (*GOLD_L, 255))
            c.putpixel((4 - k, 4 + k), (*GOLD_L, 255))
        im.paste(big(c), (i * 17, 134))
    # x 36: round "?" button, 13x13, and hovered.
    for i, f in enumerate((STONE_L, GOLD_L)):
        c = framed(round_mask(13), GOLD_D, GOLD_L, f, f, STONE_L)
        im.paste(c, (36 + i * 15, 134), c)

    # y 160: divider, 160x6: a rule that breaks up toward its ends, with a diamond.
    c = Image.new("RGBA", (80, 3))
    for x in range(80):
        out = max(0, abs(x - 39.5) - 26) / 14
        if out <= BAYER[x % 4, 1] + 0.25:
            c.putpixel((x, 1), (*RED, 255))
    for x, y, col in ((38, 1, GOLD_D), (39, 0, GOLD_D), (40, 0, GOLD_D), (41, 1, GOLD_D), (39, 2, GOLD_D), (40, 2, GOLD_D), (39, 1, GOLD_L), (40, 1, GOLD)):
        c.putpixel((x, y), (*col, 255))
    im.paste(big(c), (0, 161))
    im.save(GUI / "parts.png")


def tooltip():
    """Leather tooltip with a gold frame, in the 100x100 nine-slice layout that vanilla tooltips use."""
    out = ASSETS / "textures/gui/sprites/tooltip"
    out.mkdir(parents=True, exist_ok=True)
    back, frame = Image.new("RGBA", (100, 100)), Image.new("RGBA", (100, 100))
    d = ImageDraw.Draw(back)
    d.rectangle((8, 6, 91, 93), fill=(38, 22, 14, 246))
    d.rectangle((6, 8, 93, 91), fill=(38, 22, 14, 246))
    d = ImageDraw.Draw(frame)
    for k in (8, 9):
        d.rectangle((k, k, 99 - k, 99 - k), outline=(*GOLD_D, 255))
    for x in (8, 90):
        for y in (8, 90):
            d.rectangle((x, y, x + 1, y + 1), fill=(*GOLD_L, 255))
    for name, im, border in (("background", back, 9), ("frame", frame, 11)):
        im.save(out / f"skills_{name}.png")
        (out / f"skills_{name}.png.mcmeta").write_text(json.dumps({"gui": {"scaling": {
            "type": "nine_slice", "width": 100, "height": 100, "border": border}}}, indent=1) + "\n")


def font(name, ttf, size, ascent):
    """Bakes a pixel font at its native size, so it stays sharp and looks the same on every Minecraft version."""
    f = ImageFont.truetype(str(HERE / "fonts" / ttf), size)
    chars = [chr(c) for c in range(33, 127)]
    boxes = [f.getbbox(c, anchor="ls", mode="1") for c in chars]
    up, down = max(-b[1] for b in boxes), max(b[3] for b in boxes)
    cell_w, cell_h = max(b[2] - b[0] for b in boxes) + 1, up + down
    cols = 16
    rows = -(-len(chars) // cols)
    im = Image.new("RGBA", (cols * cell_w, rows * cell_h))
    for i, (c, b) in enumerate(zip(chars, boxes)):
        glyph = Image.new("1", (cell_w, cell_h))
        g = ImageDraw.Draw(glyph)
        g.fontmode = "1"
        g.text((-b[0], up), c, font=f, fill=1, anchor="ls")
        im.paste((255, 255, 255, 255), ((i % cols) * cell_w, (i // cols) * cell_h), glyph)
    im.save(FONT_TEX / f"{name}.png")
    lines = ["".join(chars[r * cols:(r + 1) * cols]).ljust(cols, "\0") for r in range(rows)]
    (FONT / f"{name}.json").write_text(json.dumps({"providers": [
        {"type": "space", "advances": {" ": max(3, size // 5)}},
        {"type": "bitmap", "file": f"livingseasons:font/{name}.png", "height": cell_h, "ascent": ascent, "chars": lines},
        {"type": "reference", "id": "minecraft:default"}]}, indent=1) + "\n")
    print(name, "cell", cell_w, cell_h, "up", up, "down", down, "A", f.getbbox("A", anchor="ls"))


def star_mask():
    """An eight-pointed star, 13x13: a square and a diamond on top of each other."""
    yy, xx = np.abs(np.mgrid[0:13, 0:13] - 6)
    return ((xx <= 4) & (yy <= 4)) | (xx + yy <= 6)


BRONZE, BRONZE_L, BRONZE_D = (178, 112, 62), (226, 166, 112), (104, 58, 28)
SILVER, SILVER_L, SILVER_D = (152, 168, 184), (222, 232, 240), (82, 96, 112)


def roller(d, l, t, length, upright):
    """A turned wooden rod, 3 thick, with gold knobs, which the parchment is wound around."""
    for i, c in enumerate(((150, 96, 54), (112, 66, 36), (62, 34, 20))):
        d.line((l + i, t + 2, l + i, t + length - 3) if upright else (l + 2, t + i, l + length - 3, t + i), fill=c)
    for at in (0, length - 2):
        for a in range(3):
            for b in range(2):
                c = GOLD_L if a == 0 else GOLD if a == 1 else GOLD_D
                d.point((l + a, t + at + b) if upright else (l + at + b, t + a), fill=c)


def banner(w, h, seed, inset=4):
    """Parchment stretched between two upright rods, w by h, with a painted frame and frayed edges."""
    im = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(im)
    im.paste(paper(h - 4, w - 4, seed, 3), (2, 2))
    own = np.random.default_rng(seed)
    for y in (2, h - 3):
        x = 5
        while x < w - 7:
            n = int(own.integers(1, 4))
            d.line((x, y, x + n - 1, y), fill=(0, 0, 0, 0))
            x += n + int(own.integers(3, 9))
    d.rectangle((4, inset, w - 5, h - 1 - inset), outline=(186, 96, 66))
    for x, y in ((4, inset), (w - 5, inset), (4, h - 1 - inset), (w - 5, h - 1 - inset)):
        d.point((x, y), fill=GOLD_D)
    roller(d, 0, 0, h, True)
    roller(d, w - 3, 0, h, True)
    return im


# o rim, h glint, L lit, M metal, D shade, d deep shade; q r R ribbon from dark to light, w its stripe.
MEDAL = """
qRwrq...qrwRq
.qRwrq.qrwRq.
..qRwrqrwRq..
....ooooo....
..oohLLLMoo..
..ohLLMMMDo..
.ohLMMMMMMDo.
.oLLMMMMMDDo.
.oLMMMMMMDDo.
.oLMMMMMDDdo.
.oMMMMMDDDdo.
..oMMDDDDdo..
..ooDDdddoo..
....ooooo....
""".split()


def medal(im, x, y, place, metal, ribbon):
    """A coin lit from the top left, with its place cut into it as a Roman numeral."""
    colors = dict(zip("ohLMDd", metal)) | dict(zip("qrR", ribbon)) | {"w": (240, 226, 190)}
    for dy, row in enumerate(MEDAL):
        for dx, key in enumerate(row):
            if key != ".":
                im.putpixel((x + dx, y + dy), (*colors[key], 255))
    strokes = {1: (6,), 2: (5, 7), 3: (4, 6, 8)}[place]
    for dx in range(strokes[0] - 1, strokes[-1] + 2):
        for dy in (6, 10):
            im.putpixel((x + dx, y + dy), (*metal[0], 255))
    for dx in strokes:
        for dy in range(7, 10):
            im.putpixel((x + dx, y + dy), (*metal[0], 255))
            if dx + 1 not in strokes:
                im.putpixel((x + dx + 1, y + dy), (*metal[2], 255))


def chronicle():
    """scroll.png: the advancement pop-up, the leaderboard and the seals. Positions must match Seals.java."""
    im = Image.new("RGBA", (256, 256))
    d = ImageDraw.Draw(im)

    # y 0: pop-up for an advancement, 208x46. y 180: the smaller one for recipes, 176x36.
    im.paste(big(banner(104, 23, 7)), (0, 0))
    im.paste(big(banner(88, 18, 12, 3)), (0, 180))

    # y 48: leaderboard, 132 wide: a rod (6), a strip of paper to repeat (30), and the rod below (6).
    c = Image.new("RGBA", (66, 21))
    cd = ImageDraw.Draw(c)
    strip = np.array(paper(40, 60, 11, 3))
    c.paste(Image.fromarray(strip[10:31]), (3, 0))
    for x in (5, 60):
        cd.line((x, 3, x, 17), fill=(186, 96, 66))
    roller(cd, 0, 0, 66, False)
    roller(cd, 0, 18, 66, False)
    im.paste(big(c), (0, 48))

    # y 92: seals, 26x26. Rows: deed (coin), feat (shield), legend (star). Columns: earned, under way, not yet.
    shapes = (round_mask(13), shield_mask(13, 13), star_mask())
    metals = ((BRONZE_D, BRONZE_L, (222, 178, 138), (214, 168, 126), BRONZE),
              (SILVER_D, SILVER_L, (206, 216, 226), (194, 206, 218), SILVER),
              (GOLD_D, GOLD_L, (244, 206, 104), (236, 192, 84), GOLD))
    for row, (mask, metal) in enumerate(zip(shapes, metals)):
        dull = tuple(tuple(int(a * 0.35 + b * 0.65) for a, b in zip(m, s)) for m, s in zip(metal, (STONE_D, STONE_L, (212, 192, 152), (208, 188, 148), STONE)))
        for column, look in enumerate((metal, dull, (STONE, PAGE, (216, 196, 156), (214, 194, 154), STONE_L))):
            seal = big(framed(mask, *look))
            im.paste(seal, (column * 28, 92 + row * 28), seal)

    # x 84, y 92: medals with striped ribbons for the first three places, 13x14 each.
    for i, (metal, ribbon) in enumerate(((((110, 66, 16), (255, 246, 196), (250, 212, 104), (222, 162, 46), (178, 116, 30), (146, 88, 22)), ((112, 22, 20), RED, RED_L)),
                                         (((58, 70, 88), (250, 253, 255), (212, 224, 236), (164, 178, 196), (122, 138, 160), (96, 110, 132)), (BLUE_D, BLUE, BLUE_L)),
                                         (((84, 42, 22), (255, 218, 176), (230, 158, 104), (192, 114, 62), (150, 82, 42), (120, 62, 32)), ((44, 74, 28), GREEN, GREEN_L)))):
        medal(im, 84 + i * 14, 92, i + 1, metal, ribbon)
    # x 84, y 110: page arrows, 14x10, left and right, plain and hovered.
    arrow = ("..#....", ".#o####", "#oooooo", ".#o####", "..#....")
    for i, f in enumerate((RED, RED_L)):
        c = Image.new("RGBA", (7, 5))
        for y, row in enumerate(arrow):
            for x, key in enumerate(row):
                if key != ".":
                    c.putpixel((x, y), (*(f if key == "o" else RED_D), 255))
        im.paste(big(c), (84, 110 + i * 13))
        im.paste(big(c.transpose(Image.FLIP_LEFT_RIGHT)), (100, 110 + i * 13))
    # x 84, y 138: pin, 11x11: out and in.
    for i, f in enumerate((STONE, RED)):
        x = 84 + i * 13
        c = framed(round_mask(11), GOLD_D, GOLD_L, f, f, GOLD)
        im.paste(c, (x, 138), c)
        d.rectangle((x + 4, 142, x + 6, 144), fill=GOLD_L)
    im.save(GUI / "scroll.png")


# What stands for each kind of runestone on the travel map: # outline, l lit, o stone, d shade, r rune.
PINS = {
    "runestone": """
.#.#.#.
.#o#o#.
.#llo#.
..#r#..
..#r#..
.#ldd#.
#llood#
#######""".split(),
    "great": """
#.#.#.#
#l#o#d#
#lllod#
.#lod#.
.#rrr#.
.#lrd#.
#llood#
#######""".split(),
    "shrine": """
...#...
..#l#..
.#lod#.
#######
..#r#..
..#o#..
.#lod#.
.#####.""".split()}


def travel_map():
    """map.png: the travel map of the runestones. Positions must match TravelMapScreen.java."""
    im = Image.new("RGBA", (512, 256))
    d = ImageDraw.Draw(im)
    sheet = banner(200, 114, 21)
    sd = ImageDraw.Draw(sheet)
    # The map lies in a painted frame, 244x168 at 22, 30, with a jewel in every corner.
    sd.rectangle((10, 14, 133, 99), outline=(120, 66, 44))
    for x, y in ((10, 14), (133, 14), (10, 99), (133, 99)):
        stud(sd, x, y)
    im.paste(big(sheet), (0, 0))

    # x 402: pins, 14x16: plain and lit, one row for each kind.
    for row, art in enumerate(PINS.values()):
        for column, colors in enumerate(({"#": INK, "l": (196, 192, 180), "o": (160, 156, 146), "d": (118, 112, 104), "r": (60, 116, 120)},
                                         {"#": RED_D, "l": (255, 244, 206), "o": GOLD_L, "d": GOLD, "r": RED})):
            c = Image.new("RGBA", (7, 8))
            for y, line in enumerate(art):
                for x, key in enumerate(line):
                    if key != ".":
                        c.putpixel((x, y), (*colors[key], 255))
            im.paste(big(c), (402 + column * 16, row * 18))
    # x 436: where you are, 10x10: a red cross. x 448: a compass rose, 22x22.
    c = Image.new("RGBA", (5, 5))
    for k in range(5):
        for x in (k, 4 - k):
            c.putpixel((x, k), (*(RED_L if k == 2 else RED), 255))
    im.paste(big(c), (436, 0))
    c = Image.new("RGBA", (11, 11))
    for k in range(1, 5):
        for x, y in ((5 - k, 5), (5 + k, 5), (5, 5 + k)):
            c.putpixel((x, y), (*INK, 255))
        c.putpixel((5, 5 - k), (*RED, 255))
        if k < 3:
            for x, y in ((5 - k, 5 - k), (5 + k, 5 - k), (5 - k, 5 + k), (5 + k, 5 + k)):
                c.putpixel((x, y), (*FADED, 255))
    for x, y in ((4, 2), (6, 2), (5, 0)):
        c.putpixel((x, y), (*RED, 255))
    c.putpixel((5, 5), (*GOLD, 255))
    im.paste(big(c), (448, 0))
    # y 56: round buttons, 13x13, plain and lit: plus, minus, quill.
    for row, sign in enumerate((((6, 4), (6, 5), (6, 6), (6, 7), (6, 8), (4, 6), (5, 6), (7, 6), (8, 6)), ((4, 6), (5, 6), (6, 6), (7, 6), (8, 6)),
                                ((4, 8), (5, 7), (6, 6), (7, 5), (8, 4), (8, 5), (7, 4), (3, 9)))):
        for column, f in enumerate((STONE_L, GOLD_L)):
            c = framed(round_mask(13), GOLD_D, GOLD_L, f, f, STONE_L)
            for x, y in sign:
                c.putpixel((x, y), (*INK, 255))
            im.paste(c, (402 + column * 15, 56 + row * 15), c)
    # y 104: the travel button, 104x18: ready, lit, not possible.
    for row, (a, b, l) in enumerate(((RED, RED_D, RED_L), (RED_L, RED, (236, 130, 96)), (STONE, STONE_D, STONE_L))):
        c = Image.new("RGBA", (52, 9))
        cd = ImageDraw.Draw(c)
        cd.rectangle((0, 0, 51, 8), fill=a, outline=b)
        cd.line((1, 1, 50, 1), fill=l)
        for x in (0, 51):
            for y in (0, 8):
                c.putpixel((x, y), (0, 0, 0, 0))
        for x in (3, 48):
            stud(cd, x, 4, a)
        im.paste(big(c), (402, 104 + row * 20))
    folder = ASSETS / "textures/gui/runes"
    folder.mkdir(parents=True, exist_ok=True)
    im.save(folder / "map.png")


def cart_book():
    """carts/book.png: the book of a cart, 196x232, and its bookmarks. Positions must match CartScreen.java."""
    w, h = 98, 116
    im = Image.new("RGBA", (128, 128))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, w - 1, h - 1), fill=LEATHER[1], outline=LEATHER[3])
    own = np.random.default_rng(77)
    for _ in range(150):
        x, y, n = int(own.integers(1, w - 4)), int(own.integers(1, h - 1)), int(own.integers(1, 4))
        d.line((x, y, x + n, y), fill=LEATHER[int(own.choice((0, 2)))])
    d.rectangle((0, 0, w - 1, h - 1), outline=LEATHER[3])
    d.line((1, 1, w - 2, 1), fill=LEATHER[0])
    d.line((1, 1, 1, h - 2), fill=LEATHER[0])
    d.rectangle((3, 3, w - 4, h - 4), fill=PAPER[4])
    im.paste(paper(h - 8, w - 8, 78, 3), (4, 4))
    d.rectangle((5, 5, w - 6, h - 6), outline=(186, 96, 66))
    for x, y in ((5, 5), (w - 6, 5), (5, h - 6), (w - 6, h - 6)):
        stud(d, x, y)
    # x 200: a bookmark, 26x25, open and closed. It goes under the edge of the book.
    for row, tones in enumerate(((PAPER[1], PAPER[0], PAPER[3]), (LEATHER[0], (164, 104, 62), LEATHER[2]))):
        x, y = 100, row * 13
        d.rectangle((x, y, x + 12, y + 11), fill=tones[0], outline=LEATHER[3])
        d.line((x + 1, y + 1, x + 11, y + 1), fill=tones[1])
        d.line((x + 1, y + 10, x + 11, y + 10), fill=tones[2])
        for corner in (y, y + 11):
            im.putpixel((x, corner), (0, 0, 0, 0))
    folder = ASSETS / "textures/gui/carts"
    folder.mkdir(parents=True, exist_ok=True)
    big(im).save(folder / "book.png")


CART = """
................
................
.....wwwwww.....
...wwrrwwrrww...
..wwwrrwwrrwww..
..wwwrrwwrrwww..
..wwwrrwwrrwww..
..wwwrrwwrrwww..
.bbbbbbbbbbbbbb.
.oooooooooooooo.
.bbbbbbbbbbbbbbd
..dkkkd..dkkkd..
..kd.dk..kd.dk..
..k.i.k..k.i.k..
..kd.dk..kd.dk..
...kkk....kkk...""".split()


def cart_item():
    colors = {"w": (232, 224, 208), "r": (176, 58, 46), "b": (120, 84, 48), "o": (164, 122, 74), "d": (88, 58, 34), "k": (62, 42, 28), "i": (196, 196, 200)}
    im = Image.new("RGBA", (16, 16))
    for y, line in enumerate(CART):
        for x, key in enumerate(line):
            if key != ".":
                r, g, b = colors[key]
                shade = 1 - 0.05 * ((x * 3 + y * 5) % 3) - (0.12 if key in "wr" and (x < 4 or y == 7) else 0)
                im.putpixel((x, y), (int(r * shade), int(g * shade), int(b * shade), 255))
    im.save(ASSETS / "textures/item/cart.png")

SHIP = """
.......m........
.......mrr......
......ym........
..wwwwwymrr.....
..wwrrwwmrrww...
..wwrrwwmrrww...
..wwrrwwmrrww...
...wwrrwmwrrw...
...wwrrwmwrrw...
.h.....km.....h.
.bb....km....bb.
.obb...km...bbo.
.bobbbbbbbbbbob.
..boooooooooob..
...bbbbbbbbbb...
.aaadaaaadaaaad.""".split()


def ship_item():
    colors = {"w": (232, 224, 208), "r": (176, 58, 46), "b": (120, 84, 48), "o": (164, 122, 74), "m": (92, 62, 36), "k": (70, 46, 28), "y": (140, 100, 58), "h": (214, 180, 72), "a": (62, 110, 186), "d": (120, 168, 222)}
    im = Image.new("RGBA", (16, 16))
    for y, line in enumerate(SHIP):
        for x, key in enumerate(line):
            if key != ".":
                shade = 1 - 0.05 * ((x * 3 + y * 5) % 3) - (0.1 if key in "wr" and (x < 4 or y == 8) else 0)
                im.putpixel((x, y), tuple(int(c * shade) for c in colors[key]) + (255,))
    im.save(ASSETS / "textures/item/ship.png")


CAGE = """
.......rr.......
......r..r......
.bbbbbbrrbbbbbb.
.dkdddkddkdddkd.
.b.i..i..i..i.b.
.b.i..i..i..i.b.
.b.i..i..i..i.b.
.b.i..i..i..i.b.
.biiiiillliiiib.
.b.i..illli.i.b.
.b.i..i..i..i.b.
.b.i..i..i..i.b.
.bhihhihhihhihb.
.bbbbbbbbbbbbbb.
.dkddddkdddddkd.
................""".split()


def cage_item():
    colors = {"r": (190, 150, 92), "b": (112, 80, 48), "d": (84, 58, 34), "k": (150, 150, 158), "i": (138, 138, 148), "l": (92, 92, 102), "h": (214, 180, 72)}
    im = Image.new("RGBA", (16, 16))
    for y, line in enumerate(CAGE):
        for x, key in enumerate(line):
            if key != ".":
                shade = 1 - 0.06 * ((x * 3 + y * 5) % 3)
                im.putpixel((x, y), tuple(int(c * shade) for c in colors[key]) + (255,))
    im.save(ASSETS / "textures/item/cage.png")


# What a village thinks of you: a coat of arms for each level. # outline, l lit, m middle, d dark.
ARMS = {
    "outlaw": ("""
.........
.l.....l.
.ml...lm.
..ml.lm..
...mlm...
..dmldm..
.dd...dd.
.........""", (58, 40, 40), (44, 30, 30), RED_D, RED),
    "distrusted": ("""
.........
..lllll..
.l.###.l.
l.##l##.l
l.#####.l
.l.###.l.
..lllll..
.........""", (150, 84, 48), (130, 70, 40), BRONZE_D, BRONZE),
    "stranger": ("""
....l....
...lml...
..lmmml..
.lmmmmml.
..m#mmm..
..m#mdd..
..m#mdd..
.........""", (104, 116, 128), (90, 102, 114), SILVER_D, SILVER),
    "friend": ("""
.........
.ll...ll.
lmml.lmml
lmmmlmmmd
.lmmmmmd.
..lmmmd..
...lmd...
....d....""", (72, 112, 44), (60, 96, 38), (34, 58, 22), GREEN_L),
    "hero": ("""
.........
.l..l..l.
.m.mlm.m.
.mmmlmmd.
.mmmmmmd.
.mmmmmmd.
.........
.........""", (44, 78, 142), (36, 64, 120), GOLD_D, GOLD)}
INKS = {"outlaw": ((236, 232, 220), (190, 186, 176), RED), "distrusted": ((250, 226, 184), (220, 180, 130), (160, 110, 70)),
        "stranger": ((240, 226, 196), (206, 186, 148), (150, 124, 90)), "friend": ((255, 176, 150), (214, 72, 60), (140, 32, 32)),
        "hero": (GOLD_L, GOLD, GOLD_D)}


WAGON = """
..wrwrw..
.wwrwrww.
.wwrwrww.
.wwrwrww.
bbbbbbbbb
bgbbbbbgb
.k.k.k.k.
..k...k.."""


# The signs of the quest line: a road to a star, a laurel, two who shake hands, and an army.
SIGNS = (("""
....l....
...lll...
....l....
....m....
...mm....
...mm....
..mmmm...
.mmmmmm..""", BLUE, (36, 64, 120), GOLD_D, GOLD), ("""
.........
.l..d..l.
ll.dd..ll
l..ddd..l
ll.ddd.ll
.l..d..l.
.ll...ll.
...lll...""", (92, 132, 52), (76, 112, 42), GOLD_D, GOLD), ("""
..l...m..
.lll.mmm.
..l...m..
.lll.mmm.
lllllmmmm
llllmmmmm
.lll.mmm.
.........""", (116, 66, 38), (98, 54, 32), GOLD_D, GOLD), ("""
..lllll..
.lllllll.
.l##l##l.
.l##l##l.
.lll#lll.
..lllll..
..l.l.l..
.........""", (58, 30, 30), (44, 22, 24), RED_D, RED))


def village():
    """village.png: coats of arms, 26x30, and the ribbon that leads to a master's quests. Positions must match VillageArt.java."""
    im = Image.new("RGBA", (256, 64))
    for i, (name, (art, fill, fill2, border, rim)) in enumerate(ARMS.items()):
        c = framed(shield_mask(13, 15), border, tuple(min(255, a + 60) for a in rim), fill, fill2, rim)
        light, middle, dark = INKS[name]
        for y, row in enumerate(art.split()):
            for x, key in enumerate(row):
                if key != "." and c.getpixel((x + 2, y + 3))[3]:
                    c.putpixel((x + 2, y + 3), (*{"l": light, "m": middle, "d": dark, "#": INK}[key], 255))
        im.paste(big(c), (i * 28, 0))
        # Under it the same without its colors, for levels that are not yours.
        px = np.array(c).astype(float)
        grey = px[..., :3].mean(axis=2, keepdims=True)
        px[..., :3] = grey * 0.35 + np.array(STONE_L) * 0.65
        im.paste(big(Image.fromarray(px.astype(np.uint8))), (i * 28, 32))
    # x 144: a scroll on a tag that sticks out of the trading window, 28x24, plain and lit.
    for i, (a, b) in enumerate(((RED, RED_D), (RED_L, RED))):
        c = Image.new("RGBA", (14, 12))
        d = ImageDraw.Draw(c)
        d.rectangle((0, 0, 11, 11), fill=a, outline=b)
        d.polygon(((11, 0), (13, 2), (13, 9), (11, 11)), fill=a, outline=b)
        d.rectangle((3, 2, 9, 9), fill=PAPER[0], outline=PAPER[4])
        d.line((2, 2, 10, 2), fill=PAPER[3])
        d.line((2, 9, 10, 9), fill=PAPER[3])
        for y in (4, 6):
            d.line((5, y, 7, y), fill=INK)
        im.paste(big(c), (144, i * 26))
    # x 176: a wagon on a shield of leather, for the caravans.
    c = framed(shield_mask(13, 15), GOLD_D, GOLD_L, (150, 84, 48), (130, 70, 40), GOLD)
    for y, row in enumerate(WAGON.split()):
        for x, key in enumerate(row):
            if key != ".":
                c.putpixel((x + 2, y + 3), (*{"w": PAPER[0], "r": RED_L, "b": LEATHER[3], "k": INK, "g": GOLD_L}[key], 255))
    im.paste(big(c), (176, 0))
    for i, (art, fill, fill2, border, rim) in enumerate(SIGNS):
        c = framed(shield_mask(13, 15), border, tuple(min(255, a + 60) for a in rim), fill, fill2, rim)
        for y, row in enumerate(art.split()):
            for x, key in enumerate(row):
                if key != ".":
                    c.putpixel((x + 2, y + 3), (*{"l": GOLD_L if i < 2 else PAPER[0], "m": PAPER[2], "d": PAPER[0], "#": INK}[key], 255))
        im.paste(big(c), (202 + i // 2 * 26, i % 2 * 32))
    folder = ASSETS / "textures/gui/villages"
    folder.mkdir(parents=True, exist_ok=True)
    im.save(folder / "village.png")


def trading():
    """trading.png: the page of the trading screen, 296x210, and its parts. Positions must match TradingPage.java, and the slots those of the game."""
    w, h = 148, 105
    im = Image.new("RGBA", (256, 128))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, w - 1, h - 1), fill=LEATHER[1])
    own = np.random.default_rng(77)
    for _ in range(300):
        x, y, n = int(own.integers(1, w - 4)), int(own.integers(1, h - 1)), int(own.integers(1, 4))
        d.line((x, y, x + n, y), fill=LEATHER[int(own.choice((0, 2)))])
    d.rectangle((0, 0, w - 1, h - 1), outline=LEATHER[3])
    d.line((1, 1, w - 2, 1), fill=LEATHER[0])
    d.line((1, 1, 1, h - 2), fill=LEATHER[0])
    spine = 56
    for left in (True, False):
        l, r = (3, spine - 1) if left else (spine, w - 4)
        d.rectangle((l, 3, r, h - 4), fill=PAPER[4])
        im.paste(paper(h - 8, r - l, 21 + left, 3, "right" if left else "left"), (l + left, 3))
    d.line((spine - 1, 3, spine - 1, h - 4), fill=PAPER[4])
    for cx, cy, sx, sy in ((0, 0, 1, 1), (w - 1, 0, -1, 1), (0, h - 1, 1, -1), (w - 1, h - 1, -1, -1)):
        for a in range(7):
            for b in range(7 - a):
                edge = a == 0 or b == 0 or a + b == 6
                d.point((cx + sx * a, cy + sy * b), fill=GOLD_D if edge else GOLD_L if a == 1 or b == 1 else GOLD)
    im = big(im)
    d = ImageDraw.Draw(im)

    def slot(x, y, grow=0, edge=PAPER[4]):
        """Around the 16x16 of an item, given as the game counts: from the corner of its own window."""
        l, t, r, b = x + 9 - grow, y + 33 - grow, x + 26 + grow, y + 50 + grow
        d.rectangle((l, t, r, b), fill=(196, 170, 124), outline=edge)
        d.line((l + 1, t + 1, r - 1, t + 1), fill=(172, 142, 96))
        d.line((l + 1, t + 1, l + 1, b - 1), fill=(172, 142, 96))
        d.line((l + 1, b, r, b), fill=PAPER[0])
        d.line((r, t + 1, r, b), fill=PAPER[0])

    slot(136, 37)
    slot(162, 37)
    d.rectangle((220 + 3, 37 + 27, 220 + 32, 37 + 56), fill=GOLD_L, outline=GOLD_D)
    d.rectangle((220 + 4, 37 + 28, 220 + 31, 37 + 55), outline=GOLD)
    d.rectangle((220 + 6, 37 + 30, 220 + 29, 37 + 53), fill=(214, 190, 142), outline=GOLD_D)
    for row in range(4):
        for col in range(9):
            slot(108 + col * 18, 84 + row * 18 + (4 if row == 3 else 0))

    # x 300: the rows of the trades, 88x20: plain, under the mouse, chosen, sold out.
    for i, (fill, top, edge) in enumerate((((222, 199, 154), PAPER[0], (176, 146, 98)), ((240, 222, 184), (250, 238, 208), GOLD_D),
                                           ((240, 212, 144), GOLD_L, GOLD_D), ((204, 184, 144), (212, 194, 156), (180, 156, 114)))):
        c = Image.new("RGBA", (44, 10))
        e = ImageDraw.Draw(c)
        e.rectangle((0, 0, 43, 9), fill=fill, outline=edge)
        e.line((1, 1, 42, 1), fill=top)
        for x, y in ((0, 0), (43, 0), (0, 9), (43, 9)):
            c.putpixel((x, y), (0, 0, 0, 0))
        im.paste(big(c), (300, i * 22))
    # y 90: the arrow to what you get, 28x18, and crossed out. y 112: the small ones of the rows, 12x10.
    for i, (a, b) in enumerate(((INK, (96, 68, 40)), (STONE_D, STONE))):
        c = Image.new("RGBA", (14, 9))
        e = ImageDraw.Draw(c)
        e.rectangle((0, 3, 8, 5), fill=a)
        e.line((1, 4, 8, 4), fill=b)
        for k in range(5):
            e.line((8 + k, k, 8 + k, 8 - k), fill=a)
        if i:
            for k in range(7):
                e.line((3 + k, 1 + k, 4 + k, 1 + k), fill=RED)
                e.line((9 - k, 1 + k, 10 - k, 1 + k), fill=RED)
        im.paste(big(c), (300 + i * 30, 90))
        c = Image.new("RGBA", (6, 5))
        e = ImageDraw.Draw(c)
        e.line((0, 2, 3, 2), fill=RED if i else INK)
        for k in range(3):
            e.line((3 + k, k, 3 + k, 4 - k), fill=RED if i else INK)
        im.paste(big(c), (300 + i * 14, 112))
    # y 126: a leaf for goods of the season, 10x10.
    leaf = Image.new("RGBA", (5, 5))
    for y, row in enumerate((".##..", "####.", "####.", ".####", "...#.")):
        for x, key in enumerate(row):
            if key == "#":
                leaf.putpixel((x, y), (*(GREEN_L if y < 2 else GREEN), 255))
    leaf.putpixel((3, 4), (*INK, 255))
    im.paste(big(leaf), (300, 126))
    im.save(ASSETS / "textures/gui/villages/trading.png")

    # The handle of the list, 6x27, and the same for a list that is short enough.
    folder = ASSETS / "textures/gui/sprites/trading"
    folder.mkdir(parents=True, exist_ok=True)
    for name, (light, middle, dark) in (("scroller", (LEATHER[0], LEATHER[1], LEATHER[3])), ("scroller_disabled", (PAPER[2], PAPER[3], PAPER[4]))):
        c = Image.new("RGBA", (6, 27), (*middle, 255))
        e = ImageDraw.Draw(c)
        e.rectangle((0, 0, 5, 26), outline=dark)
        e.line((1, 1, 4, 1), fill=light)
        e.line((1, 1, 1, 25), fill=light)
        for y in (11, 13, 15):
            e.line((2, y, 3, y), fill=GOLD_L if name == "scroller" else PAPER[4])
        c.save(folder / f"{name}.png")


if __name__ == "__main__":
    book()
    parts()
    chronicle()
    travel_map()
    cart_book()
    cart_item()
    cage_item()
    ship_item()
    village()
    trading()
    font("heading", "jacquard-12.ttf", 21, 10)
    font("initial", "jacquard-24.ttf", 43, 20)
    tooltip()
    licence = ASSETS.parents[1] / "META-INF/licenses/jacquard-font-OFL.txt"
    licence.parent.mkdir(parents=True, exist_ok=True)
    licence.write_text((HERE / "fonts/OFL.txt").read_text())
