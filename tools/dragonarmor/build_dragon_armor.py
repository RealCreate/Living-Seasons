#!/usr/bin/env python3
"""Builds everything about dragon armor that is not code: the skin of the scales and the wings, the items, the dragon forge,
its recipe and drops, and all names and texts.

Run from anywhere: python3 tools/dragonarmor/build_dragon_armor.py   (needs Pillow and numpy)
The places in dragon_armor.png must match DragonShape.java.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
DATA = RES / "data"

# From light to dark.
SCALE = ((150, 112, 190), (104, 70, 142), (70, 45, 102), (46, 29, 70), (28, 17, 44))
SKIN = ((132, 62, 150), (106, 44, 126), (82, 32, 102), (60, 23, 78), (40, 15, 54))
HORN = ((232, 220, 206), (200, 182, 172), (158, 136, 138), (112, 92, 104), (70, 54, 72))
SHARD = ((255, 232, 255), (240, 170, 255), (204, 108, 244), (142, 60, 196), (80, 28, 124))
STONE = ((92, 84, 112), (68, 60, 88), (50, 43, 68), (36, 30, 52), (22, 18, 34))
GOLD = ((255, 232, 150), (232, 178, 60), (170, 112, 30), (104, 64, 18))
PAPER = ((240, 222, 184), (226, 204, 160), (206, 180, 132), (158, 126, 82))


# The colors of the seven kinds, as in DragonKind.java, and their names.
KINDS = {"void": (0xb23cf5, "Void"), "ember": (0xff6a12, "Ember"), "frost": (0x66ccff, "Frost"), "bloom": (0xff6cb4, "Bloom"),
         "sun": (0xffc83a, "Sun"), "soul": (0x24dccb, "Soul"), "tide": (0x1c8cff, "Tide")}
# The deep colors that flow over the elder dragon, as in ElderDragon.java.
WHEEL = ((255, 60, 8), (255, 154, 16), (12, 194, 164), (70, 180, 255), (20, 80, 255), (122, 30, 240), (216, 42, 134))


def rgb(color):
    return color >> 16 & 255, color >> 8 & 255, color & 255


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def tones(kind, dark=0.0):
    """Five steps of a kind's color, from a light one to nearly black."""
    c = rgb(KINDS[kind][0])
    night = mix((18, 12, 30), c, 0.12)
    return tuple(mix(x, night, dark) for x in (mix(c, (255, 255, 255), 0.55), c, mix(c, night, 0.35), mix(c, night, 0.62), mix(c, night, 0.86)))


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent="\t") + "\n")


def save(path, im):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def scales(w, h, tones, seed):
    """Rows of round scales, eight wide, each hanging over the row below it, lit in the middle and dark at the rim."""
    own = np.random.default_rng(seed)
    lift = own.choice((0, 0, 0, 1), (h // 4 + 1, w // 8))
    hang = (0, 2, 3, 4, 4, 3, 2, 0)
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        row, b = y // 4, y % 4
        for x in range(w):
            above = row - 1
            at = (x + 4 * (above % 2)) % w
            if b < hang[at % 8]:
                tone = 4 if b == hang[at % 8] - 1 else (1 if at % 8 in (3, 4) and b < 2 else 2) - lift[above % (h // 4), at // 8]
            else:
                at = (x + 4 * (row % 2)) % w
                tone = 4 if at % 8 in (0, 7) else 3
            im.putpixel((x, y), (*tones[max(0, tone)], 255))
    return im


def streaks(w, h, tones, seed, dark_end=True):
    """Horn or bone: long fibers, lighter toward the top."""
    own = np.random.default_rng(seed)
    column = own.integers(0, 2, w)
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            tone = int(column[x] + (y / h * 2.2 if dark_end else 1) + (own.random() < 0.15) + (0.8 if y % 5 == 4 else 0))
            im.putpixel((x, y), (*tones[min(4, tone)], 255))
    return im


def crystal(w, h):
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            facet = (x * 3 + y) // 5 % 3
            im.putpixel((x, y), (*SHARD[min(4, (facet == 2) + (1 if y > 0 else 0) + (1 if y > 2 else 0) + (1 if y > 9 else 0))], 255))
    return im


def membrane(seed, veins):
    """Skin of the wing, 32 by 32: the wrist is at the top and the free edge, a little torn, at the bottom. Returns it and its glow."""
    own = np.random.default_rng(seed)
    im, glow = Image.new("RGBA", (32, 32)), Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    noise = own.random((32, 32))
    for y in range(32):
        for x in range(32):
            side = min(x, 31 - x)
            tone = 1.2 + y / 32 * 1.7 + (1.3 if side < 2 else 0.5 if side < 4 else 0) + (noise[y, x] - 0.5) * 0.7 + (0.9 if y > 28 else 0)
            im.putpixel((x, y), (*SKIN[int(min(4, max(0, tone)))], 255))
    for start, sway, length in veins:
        x = float(start)
        for y in range(1, length):
            x += sway + (own.random() - 0.5) * 0.9
            at = int(min(30, max(1, round(x))))
            im.putpixel((at, y), (*SKIN[0], 255))
            fade = 1 - y / length
            glow.putpixel((at, y), (int(120 * fade + 26), int(34 * fade + 6), int(150 * fade + 36), 255))
            if y % 7 == 3 and y < length - 4:
                turn = 1 if own.random() < 0.5 else -1
                for k in range(1, 4):
                    if 0 < at + turn * k < 31:
                        im.putpixel((at + turn * k, y + k), (*SKIN[1], 255))
                        glow.putpixel((at + turn * k, y + k), (int(60 * fade + 14), 6, int(76 * fade + 20), 255))
    for x in range(32):
        for y in range(32 - int(own.choice((0, 0, 1, 1, 2)) if 2 < x < 29 else 0), 32):
            im.putpixel((x, y), (0, 0, 0, 0))
            glow.putpixel((x, y), (0, 0, 0, 0))
    return im, glow


def skin():
    im, glow = Image.new("RGBA", (64, 128)), Image.new("RGBA", (64, 128), (0, 0, 0, 0))
    # Below: scales, horn and light without a color, which the game tints in those of the seven kinds.
    im.paste(scales(32, 32, ((255, 255, 255), (222, 222, 226), (176, 176, 184), (122, 122, 134), (66, 66, 80)), 4), (0, 64))
    im.paste(streaks(16, 16, ((255, 255, 255), (226, 226, 230), (184, 184, 192), (136, 136, 148), (88, 88, 102)), 5), (32, 64))
    for x in range(16):
        for y in range(16):
            light = 255 if (x + y) % 5 == 0 else 224
            im.putpixel((48 + x, 64 + y), (light, light, light, 255))
            glow.putpixel((48 + x, 64 + y), (light, light, light, 255))
    im.paste(scales(32, 32, SCALE, 4), (0, 0))
    im.paste(streaks(16, 16, HORN, 5), (32, 0))
    im.paste(crystal(16, 16), (48, 0))
    im.paste(streaks(16, 16, SCALE, 6, False), (32, 16))
    light = Image.new("RGBA", (16, 16), (*SHARD[2], 255))
    im.paste(light, (48, 16))
    for x in range(16):
        for y in range(16):
            r, g, b = SHARD[1 if (x + y) % 5 == 0 else 2]
            glow.putpixel((48 + x, 16 + y), (r, g, b, 255))
            r, g, b, _ = im.getpixel((48 + x, y))
            glow.putpixel((48 + x, y), (r // 2, g // 2, b // 2, 255))
    for x, (seed, veins) in ((0, (7, ((8, -0.1, 29), (17, 0.05, 30), (24, 0.12, 26)))), (32, (8, ((6, 0.1, 28), (15, 0.15, 30), (23, 0.1, 24), (28, -0.05, 18))))):
        a, b = membrane(seed, veins)
        im.paste(a, (x, 32))
        glow.paste(b, (x, 32))
    save(ASSETS / "textures/entity/dragon_armor.png", im)
    save(ASSETS / "textures/entity/dragon_armor_glow.png", glow)


def drawn(rows, colors):
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), (*colors[c], 255))
    return im


SCALE_SHAPE = (
    "................", "......4444......", "....44111144....", "...4111001124...", "..411100011124..", "..411000011224..", "..411001112224..", "..41111h122234..",
    "..41112g222334..", "...4122g22334...", "...4122g23334...", "....422g3334....", ".....423334.....", "......4334......", ".......44.......", "................")
SHARD_SHAPE = (
    "................", "...........44...", "..........4014..", ".........40014..", "........400124..", ".......4001124..", "......40011234..", "......4011234...",
    ".....40112234...", ".....4011234....", "....40112234....", "....4112234.....", "...4112344......", "...412344.......", "...4444.........", "................")
DUST_SHAPE = (
    "................", "................", ".........0......", "................", "......0.....0...", "................", "....0...1.......", ".......101......",
    "......41114..0..", "....441021144...", "...41102111234..", "..4111120112334.", ".411201112123334", ".412112212322334", "..4444222333444.", "......444444....")
# The largest of all: a scale with a crest, black, with one seam of light that flows through the colors.
ELDER_SHAPE = (
    ".......44.......", "....4.4114.4....", "...4141111414...", "...4110001124...", "..411000011224..", "..41100h011234..", ".4110001h112234.", ".411001h1122334.",
    ".41101g11222334.", ".411121g2223334.", "..41122g223334..", "..4112g2233334..", "...412g233334...", "....42233334....", ".....444444.....", "................")


def seven():
    """What the seven kinds of dragons give, whole, split and ground, and the scale of the elder dragon."""
    pictures = {}
    for kind in KINDS:
        t = tones(kind, 0.12)
        glow = mix(rgb(KINDS[kind][0]), (255, 255, 255), 0.75)
        pictures[f"{kind}_scale"] = drawn(SCALE_SHAPE, dict(zip("01234", (mix(t[1], t[0], 0.35), *tones(kind, 0.3)[1:]))) | {"g": mix(rgb(KINDS[kind][0]), (255, 255, 255), 0.45), "h": glow})
        pictures[f"{kind}_shard"] = drawn(SHARD_SHAPE, dict(zip("01234", (glow, *t[:3], t[4]))))
        pictures[f"{kind}_dust"] = drawn(DUST_SHAPE, dict(zip("01234", (glow, *t[:3], t[4]))))
    frames = 28
    strip = Image.new("RGBA", (16, 16 * frames))
    for f in range(frames):
        at = f / frames * len(WHEEL)
        def wheel(shift):
            a = (at + shift) % len(WHEEL)
            return mix(WHEEL[int(a)], WHEEL[(int(a) + 1) % len(WHEEL)], a % 1)
        light = wheel(0)
        im = drawn(ELDER_SHAPE, {"0": mix((86, 80, 108), wheel(0.6), 0.3), "1": mix((52, 47, 68), wheel(0.3), 0.14), "2": (34, 30, 46), "3": (22, 19, 31), "4": (9, 7, 14), "g": light, "h": mix(light, (255, 255, 255), 0.5)})
        strip.paste(im, (0, 16 * f))
    pictures["elder_scale"] = strip
    write(ASSETS / "textures/item/elder_scale.png.mcmeta", {"animation": {"frametime": 5, "interpolate": True}})
    # A plain light, for the edges of tools with dust in them.
    pictures["essence_light"] = Image.new("RGBA", (16, 16), (255, 255, 255, 255))
    return pictures


def flames():
    """The flames around armor, see ArmorFlames.java: 12 moments in a row, a line for each kind and two for the elder dragon."""
    size, frames = 16, 12
    fires = {"void": (0x5A18B8, 0x9A3CFF, 0xE4C0FF), "ember": (0xE03208, 0xFF7A1C, 0xFFE05A), "frost": (0x2F6FE0, 0x7FD8FF, 0xF0FCFF),
             "bloom": (0xC0307E, 0xFF6FB0, 0xFFD8EC), "sun": (0xF08A10, 0xFFC83C, 0xFFF8C8), "soul": (0x0F8F88, 0x34E0C0, 0xD8FFF4),
             "tide": (0x1450D0, 0x2A9CFF, 0xBFEAFF)}
    im = Image.new("RGBA", (size * frames, size * (len(fires) + 2)))
    for row, name in enumerate([*fires, "elder"]):
        spots = np.random.default_rng(40 + row).random((8, 4))

        def noise(x, y):
            """Smooth, and the same again after 16 pixels to the side and 32 up."""
            x, y = x / 4, y / 4
            i, j = int(np.floor(x)), int(np.floor(y))
            f, g = x - i, y - j
            f, g = f * f * (3 - 2 * f), g * g * (3 - 2 * g)
            at = lambda a, b: spots[b % 8, a % 4]
            return (at(i, j) * (1 - f) + at(i + 1, j) * f) * (1 - g) + (at(i, j + 1) * (1 - f) + at(i + 1, j + 1) * f) * g

        for frame in range(frames):
            heat = np.zeros((size, size))
            for y in range(size):
                for x in range(size):
                    up = size - 1 - y
                    sway = np.sin(up * 0.45 - 2 * np.pi * frame / frames) * up * 0.08
                    # Tongues are higher than wide, and rise twice as far as they are seen until they start over.
                    heat[y, x] = noise(x + sway, up * 0.55 - 32 * frame / frames) * 1.1 + 0.14 - up / size * 1.0 - (0.12 if up == 0 else 0)
            for y in range(size):
                for x in range(size):
                    if heat[y, x] <= 0.08:
                        continue
                    if name != "elder":
                        part = 2 if heat[y, x] > 0.68 else 1 if heat[y, x] > 0.36 else 0
                        im.putpixel((frame * size + x, row * size + y), rgb(fires[name][part]) + ((185, 215, 235)[part],))
                        continue
                    around = [heat[max(0, y - 1), x], heat[min(size - 1, y + 1), x], heat[y, (x + 1) % size], heat[y, x - 1]]
                    rim = min(around) <= 0.08
                    im.putpixel((frame * size + x, (row + rim) * size + y), (255, 255, 255, 235) if rim else (18, 10, 32, 190))
    save(ASSETS / "textures/entity/dragon_flames.png", im)


def items():
    s = dict(zip("01234", SCALE)) | {"g": SHARD[2], "h": SHARD[1]}
    pictures = {
        "dragon_scale": drawn(SCALE_SHAPE, s),
        "dragon_shard": drawn(SHARD_SHAPE, dict(zip("01234", SHARD))),
        "dragon_scroll": drawn((
            "................", "..DDDDDDDDDDDD..", ".DabbbbbbbbbbcD.", ".DabbbbbbbbbbcD.", "..DDDDDDDDDDDD..", "...DabbbbbbcD...", "...DabgbbgbcD...", "...DaggbbggcD...",
            "...DabggggbcD...", "...DabbggbbcD...", "...DabbgbbbcD...", "...DabbbbbbcD...", "..DDDDDDDDDDDD..", ".DabbbbbbbbbbcD.", ".DabbbbbbbbbbcD.", "..DDDDDDDDDDDD.."),
            {"D": (92, 62, 34), "a": PAPER[0], "b": PAPER[1], "c": PAPER[2], "g": (142, 60, 196)}),
    }
    half = ("........", "......3.", "...3323.", "..322123", ".32m2112", "32mm1m21", "3mmm2mm2", "3mmn2mm2", "3mn3mmn2", "3n33mmn3", "33.3mn33", "3..3mn3.", "...3n3..", "...33...", "...3....", "........")
    wings = drawn([r + r[::-1] for r in half], dict(zip("0123", (SCALE[0], SCALE[0], SCALE[1], SCALE[4]))) | {"m": SKIN[0], "n": SKIN[2]})
    pictures["dragon_wings"] = wings
    for name, im in (pictures | seven()).items():
        save(ASSETS / f"textures/item/{name}.png", im)
        if name == "essence_light":
            continue
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"livingseasons:item/{name}"}})
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}"}})


def stone(seed):
    own = np.random.default_rng(seed)
    n = own.random((16, 16))
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), (*STONE[1 if n[y, x] < 0.14 else 3 if n[y, x] > 0.8 else 2], 255))
    return im


def framed(im):
    for i in range(16):
        for x, y, c in ((i, 0, STONE[0]), (0, i, STONE[1]), (i, 15, STONE[4]), (15, i, STONE[4])):
            im.putpixel((x, y), (*c, 255))
    return im


def forge():
    """An anvil of dark stone with scales, held by four claws, with a pool of dragon's breath in its middle."""
    top = framed(stone(21))
    for y in range(16):
        for x in range(16):
            far = max(abs(x - 7.5), abs(y - 7.5)) + 0.35 * min(abs(x - 7.5), abs(y - 7.5))
            if far < 4.4:
                top.putpixel((x, y), (*SHARD[int(min(4, max(0, far + ((x * 5 + y * 3) % 7) / 5 - 0.2)))], 255))
            elif far < 5.8:
                top.putpixel((x, y), (*GOLD[1 if x + y < 14 else 2], 255))
    side = framed(scales(16, 16, STONE, 9))
    for x in range(16):
        side.putpixel((x, 1), (*GOLD[1 if x % 3 else 0], 255))
        side.putpixel((x, 2), (*GOLD[3], 255))
    base = framed(stone(22))
    for i in range(16):
        base.putpixel((i, 13), (*GOLD[2], 255))
    save(ASSETS / "textures/block/dragon_forge_top.png", top)
    save(ASSETS / "textures/block/dragon_forge_side.png", side)
    save(ASSETS / "textures/block/dragon_forge_base.png", base)
    save(ASSETS / "textures/block/dragon_forge_horn.png", streaks(16, 16, HORN, 12))

    def box(a, b, top_, side_, bottom="#base", light=0):
        def uv(face):
            (x0, y0, z0), (x1, y1, z1) = a, b
            u = {"up": (x0, z0, x1, z1), "down": (x0, z0, x1, z1), "north": (x0, 16 - y1, x1, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                 "east": (z0, 16 - y1, z1, 16 - y0), "west": (z0, 16 - y1, z1, 16 - y0)}[face]
            return [min(16, max(0, v)) for v in u]
        out = {"from": list(a), "to": list(b), "faces": {f: {"uv": uv(f), "texture": top_ if f == "up" else bottom if f == "down" else side_} for f in ("up", "down", "north", "south", "east", "west")}}
        if light:
            out["light_emission"] = light
        return out

    def horn(x, z):
        """A claw that grows from the table's corner and bends inward."""
        out = [box((x, 9.5, z), (x + 2, 17, z + 2), "#horn", "#horn", "#horn")]
        ix, iz = (0.8 if x < 8 else -0.8), (0.8 if z < 8 else -0.8)
        out.append(box((x + 0.3 + ix, 16.5, z + 0.3 + iz), (x + 1.7 + ix, 19, z + 1.7 + iz), "#horn", "#horn", "#horn"))
        out.append(box((x + 0.6 + ix * 2.1, 18.6, z + 0.6 + iz * 2.1), (x + 1.4 + ix * 2.1, 20.4, z + 1.4 + iz * 2.1), "#horn", "#horn", "#horn"))
        return out

    elements = [box((1, 0, 1), (15, 2, 15), "#base", "#base"), box((2, 2, 2), (14, 4, 14), "#base", "#base"), box((4, 4, 4), (12, 9, 12), "#side", "#side"),
                box((0.5, 9, 0.5), (15.5, 15, 15.5), "#top", "#side"), box((4, 14.9, 4), (12, 15.2, 12), "#top", "#top", light=12)]
    for x, z in ((-0.6, -0.6), (14.6, -0.6), (-0.6, 14.6), (14.6, 14.6)):
        elements += horn(x, z)
    write(ASSETS / "models/block/dragon_forge.json", {"parent": "minecraft:block/block", "textures": {
        "particle": "livingseasons:block/dragon_forge_base", **{k: f"livingseasons:block/dragon_forge_{k}" for k in ("top", "side", "base", "horn")}}, "elements": elements})
    write(ASSETS / "blockstates/dragon_forge.json", {"variants": {f"facing={f}": {"model": "livingseasons:block/dragon_forge"} | ({"y": y} if y else {})
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    write(ASSETS / "items/dragon_forge.json", {"model": {"type": "minecraft:model", "model": "livingseasons:block/dragon_forge"}})
    write(DATA / "livingseasons/loot_table/blocks/dragon_forge.json", {"type": "minecraft:block", "pools": [{"condition": {"type": "minecraft:survives_explosion"},
        "entries": [{"type": "minecraft:item", "name": "livingseasons:dragon_forge"}], "rolls": 1}], "random_sequence": "livingseasons:blocks/dragon_forge"})
    write(DATA / "livingseasons/recipe/dragon_forge.json", {"type": "minecraft:crafting_shaped", "category": "misc",
        "key": {"R": "minecraft:end_rod", "B": "minecraft:dragon_breath", "E": "minecraft:end_stone_bricks", "A": "minecraft:anvil", "O": "minecraft:obsidian"},
        "pattern": ["RBR", "EAE", "OOO"], "result": {"id": "livingseasons:dragon_forge"}})
    tag = DATA / "minecraft/tags/block/mineable/pickaxe.json"
    values = json.loads(tag.read_text())["values"]
    if "livingseasons:dragon_forge" not in values:
        tag.write_text(json.dumps({"values": values + ["livingseasons:dragon_forge"]}, indent=2) + "\n")


TEXTS = {
    "block.livingseasons.dragon_forge": "Dragon Forge",
    "block.livingseasons.dragon_forge.about": "Works dragon scales into armor and their dust into tools",
    "item.livingseasons.dragon_scale": "Dragon Scale",
    "item.livingseasons.dragon_scale.about": "Goes on armor at a dragon forge",
    "item.livingseasons.dragon_shard": "Dragon Shard",
    "item.livingseasons.dragon_shard.about": "Goes on dragon wings at a dragon forge",
    "item.livingseasons.dragon_wings": "Dragon Wings",
    "item.livingseasons.dragon_wings.about": "Go on a chestplate with dragon scales, and on nothing else",
    "item.livingseasons.dragon_scroll": "Dragonsmith's Scroll",
    "item.livingseasons.dragon_scroll.about": "Read it in the End to learn Dragoncraft",
    "livingseasons.dragoncraft.learned": "You have learned Dragoncraft",
    "livingseasons.dragoncraft.learned.how": "Craft a dragon forge and bring armor, dragon scales and glue from the End. See the skills book for more.",
    "livingseasons.dragoncraft.known": "You know Dragoncraft already",
    "livingseasons.dragoncraft.not_here": "The signs only glow in the End",
    "livingseasons.dragoncraft.unknown": "Learn Dragoncraft in the End first",
    "livingseasons.dragoncraft.hint": "A Dragonsmith's Scroll teaches what to do with it. Look for one in the villages and cities of the End.",
    "livingseasons.dragon_armor.spoils": "Your share of the dragon: %s scales",
    "livingseasons.dragon_armor.spoils.wings": "And its wings!",
    "livingseasons.dragon_armor.roar": "Your armor roars",
    "livingseasons.dragon_armor.scales": "Dragon scales %s",
    "livingseasons.dragon_armor.head.1": "Endermen stay calm when you look at them",
    "livingseasons.dragon_armor.head.2": "You see in the dark",
    "livingseasons.dragon_armor.head.3": "Sneak to see monsters through walls",
    "livingseasons.dragon_armor.chest.1": "+1 heart",
    "livingseasons.dragon_armor.chest.2": "+2 hearts",
    "livingseasons.dragon_armor.chest.3": "+3 hearts",
    "livingseasons.dragon_armor.legs.1": "30% less harm from fire and lava",
    "livingseasons.dragon_armor.legs.2": "60% less harm from fire and lava",
    "livingseasons.dragon_armor.legs.3": "90% less harm from fire and lava",
    "livingseasons.dragon_armor.feet.1": "30% less harm from falls",
    "livingseasons.dragon_armor.feet.2": "60% less harm from falls",
    "livingseasons.dragon_armor.feet.3": "No harm from falls, and landing throws monsters back",
    "livingseasons.dragon_armor.wings": "Dragon wings",
    "livingseasons.dragon_armor.wings.shards": "Dragon wings with shards %s",
    "livingseasons.dragon_armor.wings.beat": "Jump in flight to beat them",
    "livingseasons.dragon_armor.wings.take_off": "Look up, sneak and jump to take off",
    "livingseasons.dragon_armor.wings.1": "Glide, and jump in flight to beat them",
    "livingseasons.dragon_armor.wings.2": "Look up, sneak and jump to take off",
    "livingseasons.dragon_armor.wings.3": "Stop arrows from behind, or from all sides if you sneak",
    "livingseasons.dragon_armor.shards.1": "Stop %s arrows in a row and soften blows by 15%%",
    "livingseasons.dragon_armor.shards.2": "Stop %s arrows in a row and soften blows by 30%%",
    "livingseasons.dragon_armor.shards.3": "Stop %s arrows, throw them back, soften blows by 45%%",
    "livingseasons.dragon_forge.scales": "Scales onto armor",
    "livingseasons.dragon_forge.scales.about": "Dragon scales make armor stronger and give each piece its own abilities, in three levels.",
    "livingseasons.dragon_forge.split": "Shards",
    "livingseasons.dragon_forge.split.about": "Split a dragon scale into %s shards.",
    "livingseasons.dragon_forge.wings": "Wings onto armor",
    "livingseasons.dragon_forge.wings.about": "Dragon wings go on a chestplate that has dragon scales.",
    "livingseasons.dragon_forge.shards": "Shards onto wings",
    "livingseasons.dragon_forge.shards.about": "Shards make the wings a better guard, in three levels.",
    "livingseasons.dragon_forge.tab.scales": "Scales",
    "livingseasons.dragon_forge.tab.wings": "Wings",
    "livingseasons.dragon_forge.tab.shards": "Shards",
    "livingseasons.dragon_forge.do.scales": "Add scales %s",
    "livingseasons.dragon_forge.do.wings": "Add the wings",
    "livingseasons.dragon_forge.do.shards": "Add shards %s",
    "livingseasons.dragon_forge.do.element": "Add %s Scales",
    "livingseasons.dragon_forge.do.elder": "Add Elder Scales",
    "livingseasons.dragon_forge.do.infuse": "Forge in %s",
    "livingseasons.dragon_forge.do.split": "Split a scale",
    "livingseasons.dragon_forge.do.grind": "Grind a shard",
}

# What the seven kinds do: on a piece of armor, on all four pieces, in a weapon and in a tool.
POWERS = {
    "void": ("arrows and other missiles", 10, "One blow in eight goes right through you", "Strikes the hardest of all", "What you dig comes straight to you, and from II on you reach further"),
    "ember": ("fire and lava", 20, "You never burn for long", "Sets enemies on fire", "Smelts ores and sand as it digs them"),
    "frost": ("cold", 25, "No cold can touch you", "Slows enemies down", "Lava around what you dig turns to stone"),
    "bloom": ("magic, thorns and poison", 20, "Poison can't hold you, and you heal out of a fight", "Poisons enemies, and mends itself", "Mends itself"),
    "sun": ("explosions, and heat", 15, "Heat, blindness and darkness can't touch you", "Weakens enemies, twice as strong on the undead", "Digs faster"),
    "soul": ("wither and sonic booms", 25, "Wither can't touch you, and kills heal you", "Withers enemies, and kills leave more experience", "Ores leave more experience"),
    "tide": ("drowning and lightning", 25, "You breathe under water and swim freely", "Throws enemies back, twice as strong in water and rain", "Digs well under water"),
}
FUSIONS = {
    "void_ember": "Dark Star", "void_frost": "Deep Winter", "void_bloom": "Nightshade", "void_sun": "Eclipse", "void_soul": "Oblivion", "void_tide": "Abyss",
    "ember_frost": "Frostfire", "ember_bloom": "Wildfire", "ember_sun": "Solar Flare", "ember_soul": "Hellfire", "ember_tide": "Scalding Steam",
    "frost_bloom": "Snowdrop", "frost_sun": "Northern Lights", "frost_soul": "Dead of Winter", "frost_tide": "Iceberg",
    "bloom_sun": "Midsummer", "bloom_soul": "Grave Rose", "bloom_tide": "Monsoon", "sun_soul": "Last Light", "sun_tide": "Golden Shore", "soul_tide": "Ghost Ship",
}
for kind, (_, name) in KINDS.items():
    guard, percent, whole, weapon, tool = POWERS[kind]
    TEXTS |= {
        f"item.livingseasons.{kind}_scale": f"{name} Scale", f"item.livingseasons.{kind}_scale.about": f"From {'an' if name[0] in 'E' else 'a'} {name} dragon that you raised. Goes on armor with dragon scales III",
        f"item.livingseasons.{kind}_shard": f"{name} Shard", f"item.livingseasons.{kind}_shard.about": "Grind it to dust at a dragon forge",
        f"item.livingseasons.{kind}_dust": f"{name} Dust", f"item.livingseasons.{kind}_dust.about": "Goes into tools and weapons at a dragon forge",
        f"livingseasons.essence.kind.{kind}": name, f"livingseasons.essence.guard.{kind}": f"%s%% less harm from {guard}", f"livingseasons.essence.whole.{kind}": whole,
        f"livingseasons.essence.weapon.{kind}": weapon, f"livingseasons.essence.tool.{kind}": tool,
    }
TEXTS |= {f"livingseasons.essence.fusion.{k}": v for k, v in FUSIONS.items()} | {
    "item.livingseasons.elder_scale": "Elder Scale",
    "item.livingseasons.elder_scale.about": "Goes on armor, tools and weapons that have all seven kinds. The elder dragon gives them to its friends: brush it now and then",
    "livingseasons.essence.fusion": "Two dragons in one: %s",
    "livingseasons.essence.burst": "Every fifth hit bursts over all monsters around",
    "livingseasons.essence.many.3": "Threefold Fang",
    "livingseasons.essence.many.4": "Four Winds",
    "livingseasons.essence.many.5": "Fivefold Wrath",
    "livingseasons.essence.many.6": "Six Fates",
    "livingseasons.essence.many.7": "Seven in One",
    "livingseasons.essence.elder.tool": "Elder",
    "livingseasons.essence.elder.weapon": "Strikes a quarter harder, and every third hit bursts far around",
    "livingseasons.essence.elder.wide": "Digs three blocks wide and high. Sneak to dig one",
    "livingseasons.essence.elder.fast": "Digs much faster",
    "livingseasons.essence.elder.forever": "Never breaks",
    "livingseasons.essence.elder": "Scales of the elder dragon",
    "livingseasons.essence.elder.1": "10% less harm from anything, +1 heart, never breaks",
    "livingseasons.essence.elder.2": "All four: you rise again instead of dying, once in 10 minutes",
    "livingseasons.essence.all": "All seven kinds",
    "livingseasons.dragon_armor.rise": "The elder dragon does not let you fall",
    "livingseasons.dragon_armor.spoils.elder": "It leaves you %s of its own scales",
    "livingseasons.dragon.brush.small": "%s still needs all its scales. Wait until it is grown",
    "livingseasons.dragon.brush.wait": "%s has no loose scales yet. Come back in about %s min",
}


def texts():
    path = ASSETS / "lang/en_us.json"
    old = json.loads(path.read_text())
    path.write_text(json.dumps({k: v for k, v in old.items() if k not in TEXTS} | TEXTS, indent=2, ensure_ascii=False) + "\n")


skin()
flames()
items()
forge()
texts()
