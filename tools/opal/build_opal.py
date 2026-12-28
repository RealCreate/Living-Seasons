#!/usr/bin/env python3
"""Draws the fire opal and its ore and writes their models, recipe, loot and tags.

Run from anywhere: python3 tools/opal/build_opal.py   (needs Pillow and numpy)
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS, DATA = RES / "assets/livingseasons", RES / "data"
ROCK = ((58, 50, 58), (46, 40, 48), (36, 31, 38), (26, 22, 28))
FIRE = ((255, 246, 200), (255, 196, 84), (250, 124, 40), (206, 52, 40), (122, 22, 48))
SHEEN = ((120, 236, 200), (120, 150, 255))
# Numbers are the tones of FIRE, a and b the green and blue sheen that opals have.
GEM = """
................
......4444......
....44112244....
...4110123334...
...41012a2334...
..4110122a3334..
..411122223b34..
..42122a223334..
..4222a2233b34..
..43222233b334..
..433b22333344..
...43b3333344...
...4433333444...
....44334444....
......4444......
................
"""
VEINS = """
................
...44...........
..4124....44....
..42a34..4214...
...434....43....
....4...........
..........44....
.........4134...
...44...412a34..
..4234..422b34..
...43....4334...
..........44....
....44..........
...4124.....44..
...4b34....423..
....44......4...
"""


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent="\t") + "\n")


def paint(im, rows):
    for y, row in enumerate(rows.split()):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), (*(SHEEN["ab".index(c)] if c in "ab" else FIRE[int(c)]), 255))
    return im


def rock():
    """Dark rock in rough layers that repeats without a seam."""
    rough = np.random.default_rng(5).random((16, 16))
    soft = sum(np.roll(rough, (dy, dx), (0, 1)) for dy, dx in ((0, 0), (0, 1), (0, 2), (1, 0), (1, 1))) / 5
    rank = soft.ravel().argsort().argsort().reshape(16, 16) / 256
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), (*ROCK[min(3, int(rank[y, x] * 4))], 255))
    return im


def tag(path, name):
    """Adds a name to a tag, which others also write to."""
    data = json.loads(path.read_text()) if path.exists() else {"values": []}
    if name not in data["values"]:
        data["values"].append(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data, indent=2) + "\n")


def main():
    for folder, name, im in (("item", "fire_opal", paint(Image.new("RGBA", (16, 16)), GEM)), ("block", "fire_opal_ore", paint(rock(), VEINS))):
        path = ASSETS / f"textures/{folder}/{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        im.save(path)
    write(ASSETS / "models/item/fire_opal.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "livingseasons:item/fire_opal"}})
    write(ASSETS / "models/block/fire_opal_ore.json", {"parent": "minecraft:block/cube_all", "textures": {"all": "livingseasons:block/fire_opal_ore"}})
    write(ASSETS / "blockstates/fire_opal_ore.json", {"variants": {"": {"model": "livingseasons:block/fire_opal_ore"}}})
    for name, model in (("fire_opal", "item/fire_opal"), ("fire_opal_ore", "block/fire_opal_ore")):
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:{model}"}})
    write(DATA / "livingseasons/recipe/set_fire_opal.json", {"type": "livingseasons:set_fire_opal", "base": "#minecraft:enchantable/durability", "addition": "livingseasons:fire_opal"})
    write(DATA / "livingseasons/loot_table/blocks/fire_opal_ore.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "condition": "minecraft:tool/can_silk_touch", "name": "livingseasons:fire_opal_ore"},
            {"type": "minecraft:item", "name": "livingseasons:fire_opal"}]}]}], "random_sequence": "livingseasons:blocks/fire_opal_ore"})
    tag(DATA / "minecraft/tags/block/mineable/pickaxe.json", "livingseasons:fire_opal_ore")
    tag(DATA / "minecraft/tags/block/needs_diamond_tool.json", "livingseasons:fire_opal_ore")
    tag(DATA / "c/tags/block/ores.json", "livingseasons:fire_opal_ore")


if __name__ == "__main__":
    main()
