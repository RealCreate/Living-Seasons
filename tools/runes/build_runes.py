#!/usr/bin/env python3
"""Builds everything about carving runes that is not code: the rune stones, dust, the rune table, the rune mill, recipes and the
enchantments that get something else above their old limit.

Run from anywhere: python3 tools/runes/build_runes.py   (needs Pillow and numpy)
The order of GLYPHS must match RuneLook.java.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
VANILLA = RES / "assets/minecraft"
DATA = RES / "data"

# The 24 runes of the elder futhark, five wide and seven high.
GLYPHS = [g.split("/") for g in (
    "#..#./#.#.#/##.#./#.#../##.../#..../#....",  # fehu
    "##.../#.#../#..#./#...#/#...#/#...#/#...#",  # uruz
    "#..../##.../#.#../#..#./#.#../##.../#....",  # thurisaz
    "##.../#.#../##.#./#.#../#..#./#..../#....",  # ansuz
    "###../#..#./#..#./###../##.../#.#../#..#.",  # raidho
    "...#./..#../.#.../#..../.#.../..#../...#.",  # kenaz
    "#...#/#...#/.#.#./..#../.#.#./#...#/#...#",  # gebo
    "##.../#.#../#..#./#.#../##.../#..../#....",  # wunjo
    "#...#/#...#/##..#/#.#.#/#..##/#...#/#...#",  # hagalaz
    "..#../..#../#.#../.##../..##./..#.#/..#..",  # nauthiz
    "..#../..#../..#../..#../..#../..#../..#..",  # isa
    "..#../.#.../#..#./.#..#/..#.#/...#./..#..",  # jera
    "..##./..#.#/..#../..#../..#../#.#../.##..",  # eihwaz
    "#...#/##.##/#.#.#/#..../#.#.#/##.##/#...#",  # perthro
    "#.#.#/#.#.#/.###./..#../..#../..#../..#..",  # algiz
    "#..../#..#./#.##./##.#./#..#./...#./...#.",  # sowilo
    "..#../.###./#.#.#/..#../..#../..#../..#..",  # tiwaz
    "##.../#.#../#..#./###../#..#./#.#../##...",  # berkano
    "#...#/##.##/#.#.#/#...#/#...#/#...#/#...#",  # ehwaz
    "#...#/##.##/#.#.#/##.##/#...#/#...#/#...#",  # mannaz
    "#..../##.../#.#../#..#./#..../#..../#....",  # laguz
    "..#../.#.#./#...#/.#.#./#.#.#/.#.#./#...#",  # ingwaz
    "#...#/##.##/#.#.#/#.#.#/##.##/#...#/#...#",  # dagaz
    "..#../.#.#./#...#/#...#/.#.#./..#../.#.#.",  # othala
)]

SLATE = ((112, 114, 122), (88, 90, 99), (68, 69, 78), (50, 50, 59), (34, 33, 41))
NIGHT = ((92, 84, 112), (68, 60, 88), (50, 43, 68), (36, 30, 52), (22, 18, 34))
GOLD = ((255, 232, 150), (232, 178, 60), (170, 112, 30), (104, 64, 18))
WOOD = ((132, 80, 46), (104, 58, 34), (80, 42, 26))


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent="\t") + "\n")


def save(path, im):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def pebble(tones, rim):
    """A rounded stone, lit from the top left. A greater one has a golden rim."""
    im = Image.new("RGBA", (16, 16))
    rows = [(5, 10), (3, 12), (2, 13), (2, 13), (1, 14), (1, 14), (1, 14), (1, 14), (1, 14), (1, 14), (2, 14), (2, 13), (3, 13), (4, 11)]
    own = np.random.default_rng(7)
    inside = {(x, y + 1) for y, (a, b) in enumerate(rows) for x in range(a, b + 1)}
    for x, y in inside:
        edge = any((x + dx, y + dy) not in inside for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        light = (x + y) / 30
        if edge:
            col = (rim[0] if light < 0.35 else rim[1] if light < 0.6 else rim[2]) if rim else tones[4]
        else:
            col = tones[1 if light < 0.36 else 2 if light < 0.72 else 3]
            if own.random() < 0.1:
                col = tones[0 if light < 0.36 else 1 if light < 0.72 else 2]
        im.putpixel((x, y), (*col, 255))
    return im


def glyph(rows, greater):
    """White, tinted by the game. A greater rune also glows."""
    im = Image.new("RGBA", (16, 16))
    lit = {(x + 5, y + 5) for y, row in enumerate(rows) for x, c in enumerate(row) if c == "#"}
    if greater:
        for x, y in lit:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (x + dx, y + dy) not in lit:
                    im.putpixel((x + dx, y + dy), (255, 255, 255, 70))
    for x, y in lit:
        im.putpixel((x, y), (255, 255, 255, 255))
    return im


def dust(tones, sparks):
    im = Image.new("RGBA", (16, 16))
    own = np.random.default_rng(11)
    for y in range(6, 14):
        half = [1, 2, 4, 5, 6, 6, 5, 3][y - 6]
        for x in range(8 - half, 8 + half):
            tone = min(4, max(0, (y - 6) // 2 + int(own.integers(0, 2))))
            im.putpixel((x, y), (*tones[tone], 255))
    for x, y in ((8, 6), (5, 9), (10, 8), (7, 11), (11, 11), (4, 11), (3, 5), (12, 4), (8, 3)):
        im.putpixel((x, y), (*sparks[int(own.integers(0, 2))], 255))
    return im


def stone(tones, seed, w=16, h=16):
    own = np.random.default_rng(seed)
    noise = own.random((h, w))
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            im.putpixel((x, y), (*tones[1 if noise[y, x] < 0.18 else 3 if noise[y, x] > 0.85 else 2], 255))
    return im


def table():
    glow = ((214, 184, 255), (156, 104, 232))
    # Top: a dark slab in a golden frame, with a ring of runes around the place where the gear lies.
    top = stone(SLATE, 3)
    for i in range(16):
        for x, y, c in ((i, 0, SLATE[0]), (0, i, SLATE[0]), (i, 15, SLATE[4]), (15, i, SLATE[4])):
            top.putpixel((x, y), (*c, 255))
    for x in (0, 1, 14, 15):
        for y in (0, 1, 14, 15):
            top.putpixel((x, y), (*GOLD[0 if x + y < 14 else 1 if x + y < 24 else 2], 255))
    ring = [(5, 2), (6, 2), (9, 2), (10, 2), (12, 4), (13, 5), (13, 6), (13, 9), (13, 10), (12, 11), (10, 13), (9, 13), (6, 13), (5, 13), (3, 11), (2, 10), (2, 9), (2, 6), (2, 5), (3, 4),
            (7, 3), (12, 7), (8, 12), (3, 8)]
    for k, (x, y) in enumerate(ring):
        top.putpixel((x, y), (*glow[k % 2], 255))
    for y in range(5, 11):
        for x in range(5, 11):
            top.putpixel((x, y), (*(SLATE[4] if x in (5, 10) or y in (5, 10) else NIGHT[3 if (x + y) % 2 else 2]), 255))
    save(VANILLA / "textures/block/enchanting_table_top.png", top)

    # Side: the model shows rows 4 to 15. A slab on a carved foot.
    side = stone(SLATE, 5)
    for x in range(16):
        side.putpixel((x, 4), (*SLATE[0], 255))
        side.putpixel((x, 7), (*SLATE[4], 255))
        side.putpixel((x, 15), (*SLATE[4], 255))
        for y in range(8, 15):
            edge = x in (0, 15)
            r, g, b, _ = side.getpixel((x, y))
            side.putpixel((x, y), (*(SLATE[4] if edge else (r * 4 // 5, g * 4 // 5, b * 4 // 5)), 255))
    for x in (0, 1, 14, 15):
        for y in (4, 5, 6):
            side.putpixel((x, y), (*GOLD[y - 4], 255))
    for k, rows in enumerate((("#..", "##.", "#.#", "#..", "#.."), (".#.", "###", ".#.", ".#.", ".#."), ("#.#", ".#.", "#.#", "#.#", "#.#"))):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c == "#":
                    side.putpixel((2 + k * 5 - (k > 1) + x, 9 + y), (*glow[(y + k) % 2], 255))
    save(VANILLA / "textures/block/enchanting_table_side.png", side)
    save(VANILLA / "textures/block/enchanting_table_bottom.png", stone(SLATE, 9))


def items():
    save(ASSETS / "textures/item/rune.png", pebble(SLATE, None))
    save(ASSETS / "textures/item/greater_rune.png", pebble(NIGHT, GOLD))
    save(ASSETS / "textures/item/rune_dust.png", dust(SLATE, ((214, 184, 255), (156, 104, 232))))
    save(ASSETS / "textures/item/greater_rune_dust.png", dust(NIGHT, GOLD))
    for name in ("rune_dust", "greater_rune_dust"):
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"livingseasons:item/{name}"}})
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}"}})
    for name, greater in (("rune", False), ("greater_rune", True)):
        entries = []
        for i, rows in enumerate(GLYPHS):
            mark = f"{name}_mark_{i}"
            save(ASSETS / f"textures/item/runes/{mark}.png", glyph(rows, greater))
            write(ASSETS / f"models/item/runes/{name}_{i}.json", {"parent": "minecraft:item/generated", "textures": {
                "layer0": f"livingseasons:item/{name}", "layer1": f"livingseasons:item/runes/{mark}"}})
            entries.append({"threshold": i, "model": {"type": "minecraft:model", "model": f"livingseasons:item/runes/{name}_{i}",
                "tints": [{"type": "minecraft:constant", "value": -1}, {"type": "livingseasons:rune"}]}})
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:range_dispatch", "property": "livingseasons:rune", "entries": entries,
            "fallback": entries[0]["model"]}})


def mill():
    """Two round millstones on a carved foot, with runes that glow in the lower one and a golden pin through both."""
    glow = ((214, 240, 255), (120, 190, 246), (62, 116, 190))
    foot = stone(SLATE, 21)
    for i in range(16):
        for x, y, c in ((i, 0, SLATE[0]), (0, i, SLATE[1]), (i, 15, SLATE[4]), (15, i, SLATE[4])):
            foot.putpixel((x, y), (*c, 255))
    side = stone(SLATE, 22)
    for x in range(16):
        for y, c in ((9, SLATE[0]), (15, SLATE[4]), (10, GOLD[1 if x % 4 else 0]), (11, GOLD[3])):
            side.putpixel((x, y), (*c, 255))
    # The upper stone, seen from above: furrows that lead what is ground to its edge.
    light = ((186, 184, 178), (160, 157, 152), (136, 133, 130), (112, 109, 108), (84, 81, 84))
    top = stone(light, 23)
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            far = float(np.hypot(dx, dy))
            turn = (np.arctan2(dy, dx) / (2 * np.pi) * 8 + far * 0.09) % 1
            if far > 2.4 and turn < 0.2:
                top.putpixel((x, y), (*light[4], 255))
            elif far > 2.4 and turn < 0.36:
                top.putpixel((x, y), (*light[0], 255))
            if far < 2.4:
                top.putpixel((x, y), (*GOLD[0 if dx + dy < -1 else 1 if dx + dy < 1 else 2], 255))
            if far < 1:
                top.putpixel((x, y), (*GOLD[3], 255))
    rim = stone(light, 24)
    for x in range(16):
        rim.putpixel((x, 0), (*light[0], 255))
        for y in range(16):
            if x % 4 == 1:
                rim.putpixel((x, y), (*light[4], 255))
    marks = Image.new("RGBA", (16, 16))
    for k, rows in enumerate((("#.", "##", "#."), (".#", "##", "#."), ("##", ".#", "##"), ("#.", "##", ".#"))):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c == "#":
                    marks.putpixel((1 + k * 4 + x, 12 + y), (*glow[(x + y + k) % 2], 255))
    for name, im in (("foot", foot), ("side", side), ("top", top), ("rim", rim), ("runes", marks)):
        save(ASSETS / f"textures/block/rune_mill_{name}.png", im)

    def box(a, b, up, sides, down="#foot", light_=0, only=None):
        (x0, y0, z0), (x1, y1, z1) = a, b
        uvs = {"up": (x0, z0, x1, z1), "down": (x0, z0, x1, z1), "north": (x0, 16 - y1, x1, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
               "east": (z0, 16 - y1, z1, 16 - y0), "west": (z0, 16 - y1, z1, 16 - y0)}
        out = {"from": list(a), "to": list(b), "faces": {f: {"uv": [min(16, max(0, v)) for v in uv], "texture": up if f == "up" else down if f == "down" else sides}
            for f, uv in uvs.items() if only is None or f in only}}
        return out | ({"light_emission": light_} if light_ else {})

    around = ("north", "south", "east", "west")
    elements = [box((1, 0, 1), (15, 7, 15), "#foot", "#side"), box((0.95, 0, 0.95), (15.05, 4, 15.05), "#runes", "#runes", light_=12, only=around)]
    # Round stones: two boxes across each other.
    elements += [box((2, 7, 4), (14, 12, 12), "#top", "#rim", "#rim"), box((4, 7, 2), (12, 11.98, 14), "#top", "#rim", "#rim"),
                 box((3, 7, 3), (13, 11.96, 13), "#top", "#rim", "#rim"), box((7, 11, 7), (9, 14, 9), "#pin", "#pin", "#pin"),
                 # The handle.
                 box((11, 12, 3.5), (12.5, 16, 5), "#wood", "#wood", "#wood")]
    write(ASSETS / "models/block/rune_mill.json", {"parent": "minecraft:block/block", "textures": {"particle": "livingseasons:block/rune_mill_foot", "pin": "minecraft:block/gold_block",
        "wood": "minecraft:block/spruce_planks", **{k: f"livingseasons:block/rune_mill_{k}" for k in ("foot", "side", "top", "rim", "runes")}}, "elements": elements})
    write(ASSETS / "blockstates/rune_mill.json", {"variants": {f"facing={f}": {"model": "livingseasons:block/rune_mill"} | ({"y": y} if y else {})
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    write(ASSETS / "items/rune_mill.json", {"model": {"type": "minecraft:model", "model": "livingseasons:block/rune_mill"}})
    write(DATA / "livingseasons/loot_table/blocks/rune_mill.json", {"type": "minecraft:block", "pools": [{"condition": {"type": "minecraft:survives_explosion"},
        "entries": [{"type": "minecraft:item", "name": "livingseasons:rune_mill"}], "rolls": 1}], "random_sequence": "livingseasons:blocks/rune_mill"})
    write(DATA / "livingseasons/recipe/rune_mill.json", {"type": "minecraft:crafting_shaped", "category": "misc",
        "key": {"I": "minecraft:iron_ingot", "G": "minecraft:grindstone", "D": "livingseasons:rune_dust", "S": "minecraft:stone_bricks"},
        "pattern": ["IGI", "SDS", "SSS"], "result": {"id": "livingseasons:rune_mill"}})
    write(DATA / "livingseasons/advancement/recipes/rune_mill.json", {"parent": "minecraft:recipes/root", "criteria": {
        "has_part": {"conditions": {"items": [{"items": ["livingseasons:rune_dust", "livingseasons:rune", "minecraft:grindstone"]}]}, "trigger": "minecraft:inventory_changed"},
        "has_the_recipe": {"conditions": {"recipes": "livingseasons:rune_mill"}, "trigger": "minecraft:recipe_unlocked"}},
        "requirements": [["has_the_recipe", "has_part"]], "rewards": {"recipes": ["livingseasons:rune_mill"]}})
    tag = DATA / "minecraft/tags/block/mineable/pickaxe.json"
    values = json.loads(tag.read_text())["values"]
    if "livingseasons:rune_mill" not in values:
        tag.write_text(json.dumps({"replace": False, "values": values + ["livingseasons:rune_mill"]}, indent=2) + "\n")


def recipes():
    for rune, dust_ in (("rune", "rune_dust"), ("greater_rune", "greater_rune_dust")):
        write(DATA / f"livingseasons/recipe/{dust_}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": [f"livingseasons:{rune}"], "result": {"id": f"livingseasons:{dust_}"}})


def clamped(linear, low, high):
    return {"type": "minecraft:clamped", "value": linear, "min": low, "max": high}


def linear(base, step):
    return {"type": "minecraft:linear", "base": base, "per_level_above_first": step}


def enchantments():
    """Protection and Efficiency as in Minecraft up to their old limit. Above it Protection gives health and Efficiency gives reach."""
    write(DATA / "minecraft/enchantment/protection.json", {
        "anvil_cost": 1, "description": {"translate": "enchantment.minecraft.protection"},
        "effects": {
            "minecraft:damage_protection": [{
                "effect": {"type": "minecraft:add", "value": clamped(linear(1.0, 1.0), 0.0, 4.0)},
                "requirements": {"type": "minecraft:damage_source_properties", "predicate": {"tags": [{"expected": False, "id": "#minecraft:bypasses_invulnerability"}]}}}],
            "minecraft:attributes": [{"id": "livingseasons:enchantment.protection_health", "attribute": "minecraft:max_health", "operation": "add_value",
                "amount": clamped(linear(-1.5, 0.5), 0.0, 3.0)}]},
        "exclusive_set": "#minecraft:exclusive_set/armor", "max_cost": {"base": 12, "per_level_above_first": 11}, "max_level": 4,
        "min_cost": {"base": 1, "per_level_above_first": 11}, "slots": ["armor"], "supported_items": "#minecraft:enchantable/armor", "weight": 10})
    write(DATA / "minecraft/enchantment/efficiency.json", {
        "anvil_cost": 1, "description": {"translate": "enchantment.minecraft.efficiency"},
        "effects": {"minecraft:attributes": [
            {"id": "minecraft:enchantment.efficiency", "attribute": "minecraft:mining_efficiency", "operation": "add_value",
                "amount": clamped({"type": "minecraft:levels_squared", "added": 1.0}, 0.0, 26.0)},
            {"id": "livingseasons:enchantment.efficiency_reach", "attribute": "minecraft:block_interaction_range", "operation": "add_value",
                "amount": clamped(linear(-1.6, 0.4), 0.0, 2.0)}]},
        "max_cost": {"base": 51, "per_level_above_first": 10}, "max_level": 5, "min_cost": {"base": 1, "per_level_above_first": 10},
        "slots": ["mainhand"], "supported_items": "#minecraft:enchantable/mining", "weight": 10})


def names():
    roman = "XI XII XIII XIV XV XVI XVII XVIII XIX XX".split()
    write(VANILLA / "lang/en_us.json", {"block.minecraft.enchanting_table": "Rune Table", **{f"enchantment.level.{11 + i}": r for i, r in enumerate(roman)}})


items()
table()
mill()
recipes()
enchantments()
names()
print(f"{len(GLYPHS)} runes")
