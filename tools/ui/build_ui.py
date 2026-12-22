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
PAGE = (228, 207, 165)
STONE = (176, 156, 120)
STONE_D = (128, 106, 74)
STONE_L = (204, 186, 148)

rng = np.random.default_rng(1348)


def noise(h, w, cell):
    """Smooth noise from -1 to 1."""
    small = rng.random((h // cell + 2, w // cell + 2)).astype(np.float32)
    im = Image.fromarray((small * 255).astype(np.uint8)).resize(((w // cell + 2) * cell, (h // cell + 2) * cell), Image.BICUBIC)
    return np.asarray(im, np.float32)[:h, :w] / 127.5 - 1


def book():
    img = np.zeros((256, 512, 4), np.uint8)

    # Leather cover.
    n = noise(H, W, 5) * 6 + noise(H, W, 2) * 5
    cover = np.stack([np.clip(c + n, 0, 255) for c in (92, 50, 30)], -1)
    img[:H, :W, :3] = cover
    img[:H, :W, 3] = 255
    im = Image.fromarray(img)
    d = ImageDraw.Draw(im)
    for i, c in enumerate(((36, 18, 12), (128, 76, 44))):
        d.rectangle((i, i, W - 1 - i, H - 1 - i), outline=c)
    d.rectangle((3, 3, W - 4, H - 4), outline=(62, 32, 20))
    d.rectangle((W // 2 - 8, 0, W // 2 + 7, H - 1), fill=(70, 36, 22))
    d.line((W // 2 - 8, 0, W // 2 - 8, H), fill=(44, 22, 14))
    d.line((W // 2 + 7, 0, W // 2 + 7, H), fill=(44, 22, 14))
    img = np.array(im)

    # Page edges stacked under each page, then the parchment.
    top, bottom = 7, H - 8
    for left, right, inner_right in ((8, W // 2 - 1, True), (W // 2, W - 9, False)):
        for k, c in ((0, (150, 122, 82)), (1, (206, 184, 140)), (2, (168, 140, 98))):
            l, r = (left + k, right) if inner_right else (left, right - k)
            img[top + k:bottom + 1 - k + (2 - k), l:r + 1, :3] = c
        l, r = (left + 3, right) if inner_right else (left, right - 3)
        t, b = top + 2, bottom - 1
        h, w = b - t + 1, r - l + 1
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        shade = noise(h, w, 24) * 7 + noise(h, w, 7) * 4 + (rng.random((h, w)) - 0.5) * 5
        edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
        shade -= np.clip(9 - edge, 0, 9) ** 1.5 * 1.3
        gutter = (w - 1 - xx) if inner_right else xx
        shade -= 62 * np.exp(-gutter / 6.0)
        for c in range(3):
            img[t:b + 1, l:r + 1, c] = np.clip(PAGE[c] + shade * (1, 1.05, 1.2)[c], 0, 255)
    img[top:bottom + 1, W // 2 - 1:W // 2 + 1, :3] = (92, 66, 40)

    im = Image.fromarray(img)
    d = ImageDraw.Draw(im)

    # Gold corner fittings on the cover.
    for cx, cy, sx, sy in ((0, 0, 1, 1), (W - 1, 0, -1, 1), (0, H - 1, 1, -1), (W - 1, H - 1, -1, -1)):
        for a in range(17):
            for b in range(17 - a):
                edge = a == 0 or b == 0 or a + b == 16
                col = GOLD_D if edge else (GOLD_L if a == 1 or b == 1 else GOLD)
                if (a, b) in ((5, 5), (5, 4), (4, 5), (4, 4)):
                    col = GOLD_D if (a, b) != (4, 4) else (255, 240, 180)
                d.point((cx + sx * a, cy + sy * b), fill=col)

    # Illuminated frame on each page: a red rule, a thin gold rule, knots in the corners, vines on the outer margin.
    for l, r in ((15, W // 2 - 12), (W // 2 + 11, W - 16)):
        t, b = 13, H - 15
        d.rectangle((l, t, r, b), outline=(178, 92, 66))
        d.rectangle((l + 2, t + 2, r - 2, b - 2), outline=(202, 164, 96))
        for x, y in ((l, t), (r, t), (l, b), (r, b)):
            d.rectangle((x - 3, y - 3, x + 3, y + 3), fill=GOLD_D)
            d.rectangle((x - 2, y - 2, x + 2, y + 2), fill=BLUE)
            d.point([(x, y - 1), (x, y + 1), (x - 1, y), (x + 1, y)], fill=GOLD_L)
            d.point((x, y), fill=RED)
        for y in (t, b):
            m = (l + r) // 2
            d.polygon([(m - 4, y), (m, y - 3), (m + 4, y), (m, y + 3)], fill=RED, outline=GOLD_D)
            d.point((m, y), fill=GOLD_L)
    im.save(GUI / "book.png")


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
    s = shield_mask(22, 24)
    im.paste(framed(s, GOLD_D, GOLD_L, GOLD, (190, 134, 34), (232, 188, 84)), (0, 0))
    im.paste(framed(s, RED_D, GOLD_L, RED, (138, 34, 26), GOLD), (24, 0))
    im.paste(framed(s, STONE_D, STONE_L, STONE, (166, 146, 110), STONE), (48, 0))

    # y 26: perk medallions, 26x26: chosen, open to choose, locked, passed over.
    m = rounded(26, 26)
    im.paste(framed(m, GOLD_D, GOLD_L, (250, 232, 182), (246, 226, 172), GOLD), (0, 26))
    im.paste(framed(m, BLUE_D, BLUE_L, (214, 222, 226), (208, 216, 222), BLUE), (28, 26))
    im.paste(framed(m, STONE_D, STONE_L, (206, 186, 146), (202, 182, 142), STONE), (56, 26))
    im.paste(framed(m, STONE, PAGE, (218, 198, 158), (218, 198, 158), STONE_L), (84, 26))

    # y 54, x 100: illuminated initial box, 32x30, blue field with gold corners.
    im.paste(framed(np.ones((30, 32), bool), GOLD_D, GOLD_L, (34, 62, 118), (34, 62, 118), GOLD), (100, 54))
    for x, y in ((3, 3), (4, 3), (3, 4)):
        for px, py in ((x, y), (31 - x, y), (x, 29 - y), (31 - x, 29 - y)):
            im.putpixel((100 + px, 54 + py), (*GOLD, 255))
    # y 54, x 30: level medal, 26x26: a gold coin with a beaded edge.
    c = framed(round_mask(26), GOLD_D, GOLD_L, (226, 178, 74), (218, 168, 62), GOLD)
    im.paste(c, (30, 54), c)
    for k in range(20):
        a = k * np.pi / 10
        im.putpixel((30 + int(round(12.5 + 9.8 * np.cos(a))), 54 + int(round(12.5 + 9.8 * np.sin(a)))), (*GOLD_D, 255))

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

    # y 86: selected row, 164x23: a ribbon of darker parchment with a gold rule and a pointed end.
    for y in range(23):
        for x in range(164):
            tip = 163 - abs(11 - y) // 2
            if x > tip:
                continue
            edge = y in (0, 22) or x == 0 or x == tip
            im.putpixel((x, 86 + y), (*GOLD_D, 255) if edge else ((*GOLD_L, 255) if y == 1 else (238, 212, 146, 255)))
    # y 110: hovered row.
    d.rectangle((0, 110, 163, 132), fill=(120, 80, 30, 34), outline=(150, 112, 60, 120))

    # y 134: ribbon bookmark with a cross for closing, 15x24, and its hovered look.
    for i, (a, b) in enumerate(((RED, RED_D), (RED_L, RED))):
        x0 = i * 17
        for x in range(15):
            for y in range(24 - max(0, 5 - abs(x - 7))):
                im.putpixel((x0 + x, 134 + y), (*(b if x in (0, 14) else a), 255))
        for k in range(5):
            for px in (x0 + 5 + k, x0 + 9 - k):
                im.putpixel((px, 141 + k), (*GOLD_L, 255))
    # x 36: round "?" button, 13x13, and hovered.
    for i, f in enumerate((STONE_L, GOLD_L)):
        c = framed(round_mask(13), GOLD_D, GOLD_L, f, f, STONE_L)
        im.paste(c, (36 + i * 15, 134), c)

    # y 160: divider, 160x7: a tapering rule with a diamond.
    for x in range(160):
        t = 1 - abs(x - 79.5) / 80
        im.putpixel((x, 163), (*RED, int(230 * min(1, t * 2.5))))
    d.polygon([(76, 163), (79, 160), (80, 160), (83, 163), (80, 166), (79, 166)], fill=GOLD, outline=GOLD_D)
    im.save(GUI / "parts.png")


def tooltip():
    """Leather tooltip with a gold frame, in the 100x100 nine-slice layout that vanilla tooltips use."""
    out = ASSETS / "textures/gui/sprites/tooltip"
    out.mkdir(parents=True, exist_ok=True)
    back, frame = Image.new("RGBA", (100, 100)), Image.new("RGBA", (100, 100))
    d = ImageDraw.Draw(back)
    d.rectangle((9, 8, 90, 91), fill=(38, 22, 14, 244))
    d.rectangle((8, 9, 91, 90), fill=(38, 22, 14, 244))
    d = ImageDraw.Draw(frame)
    d.rectangle((9, 9, 90, 90), outline=(*GOLD_D, 255))
    for x in (9, 90):
        for y in (9, 90):
            d.rectangle((x - 1, y - 1, x + 1, y + 1), fill=(*GOLD, 255))
            d.point((x, y), fill=(*GOLD_L, 255))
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


def star_mask(s, points=8, depth=0.2):
    """A round seal with a scalloped edge."""
    yy, xx = np.mgrid[0:s, 0:s] - (s - 1) / 2
    r = np.hypot(xx, yy)
    a = np.arctan2(yy, xx)
    return r <= (s / 2) * (1 - depth / 2 + depth / 2 * np.cos(points * a))


BRONZE, BRONZE_L, BRONZE_D = (178, 112, 62), (226, 166, 112), (104, 58, 28)
SILVER, SILVER_L, SILVER_D = (152, 168, 184), (222, 232, 240), (82, 96, 112)


def parchment(d_im, box, seed, tint=PAGE):
    """Fills a box with aged paper that is darker toward its edges."""
    l, t, r, b = box
    h, w = b - t, r - l
    own = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    grain = (own.random((h, w)) - 0.5) * 9
    small = Image.fromarray((own.random((h // 8 + 2, w // 8 + 2)) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)
    grain += (np.asarray(small, np.float32) / 127.5 - 1) * 8
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    grain -= np.clip(6 - edge, 0, 6) ** 1.5 * 2
    a = np.stack([np.clip(tint[c] + grain * (1, 1.05, 1.2)[c], 0, 255) for c in range(3)] + [np.full((h, w), 255)], -1)
    d_im.paste(Image.fromarray(a.astype(np.uint8)), (l, t))


def roller(d, box, upright):
    """A turned wooden rod with gold knobs, which the parchment is wound around."""
    l, t, r, b = box
    shades = [(54, 30, 18), (110, 68, 38), (150, 98, 56), (128, 80, 46), (88, 52, 30), (44, 24, 14)]
    if upright:
        for i, c in enumerate(shades):
            d.line((l + i, t + 4, l + i, b - 5), fill=c)
        for y in (t, b - 5):
            d.rectangle((l, y, l + 5, y + 4), fill=GOLD, outline=GOLD_D)
            d.line((l + 1, y + 1, l + 1, y + 3), fill=GOLD_L)
    else:
        for i, c in enumerate(shades):
            d.line((l + 4, t + i, r - 5, t + i), fill=c)
        for x in (l, r - 5):
            d.rectangle((x, t, x + 4, t + 5), fill=GOLD, outline=GOLD_D)
            d.line((x + 1, t + 1, x + 3, t + 1), fill=GOLD_L)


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

    # y 0: pop-up, 208x46: parchment stretched between two upright rods.
    parchment(im, (4, 4, 204, 42), 7)
    d.rectangle((9, 7, 198, 38), outline=(178, 92, 66))
    for x, y in ((9, 7), (198, 7), (9, 38), (198, 38)):
        d.rectangle((x - 1, y - 1, x + 1, y + 1), fill=GOLD, outline=GOLD_D)
    # A torn lower edge.
    own = np.random.default_rng(3)
    for x in range(10, 198):
        if own.random() < 0.35:
            im.putpixel((x, 41), (0, 0, 0, 0))
        if own.random() < 0.35:
            im.putpixel((x, 4), (0, 0, 0, 0))
    roller(d, (0, 0, 6, 46), True)
    roller(d, (202, 0, 208, 46), True)

    # y 48: leaderboard, 132 wide: top with its rod (12), a strip of paper to repeat (16), bottom with its rod (14).
    parchment(im, (5, 52, 127, 90), 11)
    for x in (9, 122):
        d.line((x, 54, x, 89), fill=(178, 92, 66))
    roller(d, (0, 48, 132, 54), False)
    roller(d, (0, 84, 132, 90), False)

    # y 92: seals, 26x26. Rows: deed (coin), feat (shield), legend (star). Columns: earned, under way, not yet.
    shapes = (round_mask(26), shield_mask(26, 26), star_mask(26))
    metals = ((BRONZE_D, BRONZE_L, (222, 178, 138), (214, 168, 126), BRONZE),
              (SILVER_D, SILVER_L, (206, 216, 226), (194, 206, 218), SILVER),
              (GOLD_D, GOLD_L, (244, 206, 104), (236, 192, 84), GOLD))
    for row, (mask, metal) in enumerate(zip(shapes, metals)):
        dull = tuple(tuple(int(a * 0.35 + b * 0.65) for a, b in zip(m, s)) for m, s in zip(metal, (STONE_D, STONE_L, (212, 192, 152), (208, 188, 148), STONE)))
        for column, look in enumerate((metal, dull, (STONE, PAGE, (216, 196, 156), (214, 194, 154), STONE_L))):
            seal = framed(mask, *look)
            im.paste(seal, (column * 28, 92 + row * 28), seal)

    # x 84, y 92: medals with striped ribbons for the first three places, 13x14 each.
    for i, (metal, ribbon) in enumerate(((((110, 66, 16), (255, 246, 196), (250, 212, 104), (222, 162, 46), (178, 116, 30), (146, 88, 22)), ((112, 22, 20), RED, RED_L)),
                                         (((58, 70, 88), (250, 253, 255), (212, 224, 236), (164, 178, 196), (122, 138, 160), (96, 110, 132)), (BLUE_D, BLUE, BLUE_L)),
                                         (((84, 42, 22), (255, 218, 176), (230, 158, 104), (192, 114, 62), (150, 82, 42), (120, 62, 32)), ((44, 74, 28), GREEN, GREEN_L)))):
        medal(im, 84 + i * 14, 92, i + 1, metal, ribbon)
    # x 84, y 110: page arrows, 14x11, left and right, plain and hovered.
    for i, f in enumerate((RED, RED_L)):
        y = 110 + i * 13
        d.polygon([(84, y + 5), (90, y), (90, y + 3), (97, y + 3), (97, y + 7), (90, y + 7), (90, y + 10)], fill=f, outline=RED_D)
        d.polygon([(113, y + 5), (107, y), (107, y + 3), (100, y + 3), (100, y + 7), (107, y + 7), (107, y + 10)], fill=f, outline=RED_D)
    # x 84, y 138: pin, 11x11: out and in.
    for i, f in enumerate((STONE, RED)):
        x = 84 + i * 13
        c = framed(round_mask(11), GOLD_D, GOLD_L, f, f, GOLD)
        im.paste(c, (x, 138), c)
        d.rectangle((x + 4, 142, x + 6, 144), fill=GOLD_L)
    im.save(GUI / "scroll.png")


book()
parts()
chronicle()
font("heading", "jacquard-12.ttf", 21, 10)
font("initial", "jacquard-24.ttf", 43, 20)
tooltip()
licence = ASSETS.parents[1] / "META-INF/licenses/jacquard-font-OFL.txt"
licence.parent.mkdir(parents=True, exist_ok=True)
licence.write_text((HERE / "fonts/OFL.txt").read_text())
