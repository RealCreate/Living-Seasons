"""Draws the waking dragon egg and the seven morsels, and writes their models, block states and food lists.

Run from anywhere: python3 tools/dragon/build_items.py
The egg borrows the game's own dragon egg texture; the glowing cracks on top of it are drawn here and tinted in the game.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

from paint import KINDS, smooth

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
DATA = RES / "data"
READY = 4

# The steps of the game's dragon egg, from the top down: from, to.
EGG = [((6, 15, 6), (10, 16, 10)), ((5, 14, 5), (11, 15, 11)), ((4, 13, 4), (12, 14, 12)),
       ((3, 0, 3), (13, 13, 13)), ((2, 1, 2), (14, 11, 14)), ((1, 3, 1), (15, 8, 15))]

FOODS = {
    "void": ["minecraft:ender_pearl", "minecraft:ender_eye", "minecraft:chorus_fruit", "minecraft:popped_chorus_fruit", "?livingseasons:lumen_fruit"],
    "ember": ["minecraft:magma_cream", "minecraft:blaze_powder", "minecraft:blaze_rod", "minecraft:fire_charge"],
    "frost": ["minecraft:snowball", "minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice", "?livingseasons:star_shard"],
    "bloom": ["#minecraft:flowers", "minecraft:sweet_berries", "minecraft:glow_berries", "minecraft:honey_bottle", "minecraft:honeycomb"],
    "sun": ["minecraft:golden_apple", "minecraft:golden_carrot", "minecraft:glistering_melon_slice", "minecraft:gold_nugget"],
    "soul": ["minecraft:bone", "minecraft:soul_sand", "minecraft:soul_soil", "minecraft:wither_rose", "minecraft:ghast_tear"],
    "tide": ["#minecraft:fishes", "minecraft:kelp", "minecraft:dried_kelp", "minecraft:prismarine_shard", "minecraft:prismarine_crystals"],
}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


def cracks(level):
    """Bright veins that spread from the middle of a side: more of them, and longer, the closer it is to hatching."""
    rnd = random.Random(7)
    image = Image.new("RGBA", (16, 16))
    arms = [2, 3, 5, 7, 9][level]
    reach = [3, 5, 7, 9, 12][level]
    for arm in range(arms):
        x, y = 8 + rnd.uniform(-1, 1), 9 + rnd.uniform(-1, 1)
        way = arm * 2.4 + 0.6
        for step in range(reach):
            ix, iy = int(x), int(y)
            if not (0 <= ix < 16 and 0 <= iy < 16):
                break
            light = 255 - int(70 * step / 12) if step else 255
            image.putpixel((ix, iy), (light, light, light, 255))
            way += rnd.uniform(-0.7, 0.7)
            x += math.cos(way)
            y += math.sin(way)
    return image


def overlay(low, high):
    """The same step, a hair larger, that shows only the glowing cracks."""
    a, b = [v - 0.03 for v in low], [v + 0.03 for v in high]
    side = [low[0], 16 - high[1], high[0], 16 - low[1]]
    flat = [low[0], low[2], high[0], high[2]]
    faces = {f: {"uv": side, "texture": "#cracks", "tintindex": 0} for f in ("north", "east", "south", "west")}
    faces["up"] = {"uv": flat, "texture": "#cracks", "tintindex": 0}
    return {"from": a, "to": b, "light_emission": 15, "shade_direction_override": "up", "faces": faces}


def step(low, high):
    side = [low[0], 16 - high[1], high[0], 16 - low[1]]
    flat = [low[0], low[2], high[0], high[2]]
    faces = {f: {"uv": side, "texture": "#all"} for f in ("north", "east", "south", "west")}
    faces["up"] = {"uv": flat, "texture": "#all"}
    faces["down"] = {"uv": flat, "texture": "#all"}
    if low[1] == 0:
        faces["down"]["cullface"] = "down"
    return {"from": list(low), "to": list(high), "faces": faces}


def egg():
    folder = ASSETS / "textures/block/waking_dragon_egg"
    folder.mkdir(parents=True, exist_ok=True)
    # The turned faces of a mob or a held block look the same as those of the game's own egg.
    display = {
        "gui": {"rotation": [30, 225, 0], "scale": [0.625, 0.625, 0.625]},
        "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
        "fixed": {"scale": [0.5, 0.5, 0.5]},
    }
    write(ASSETS / "models/block/waking_dragon_egg.json", {
        "parent": "minecraft:block/block", "textures": {"particle": "minecraft:block/dragon_egg", "all": "minecraft:block/dragon_egg"},
        "elements": [step(*s) for s in EGG] + [overlay(*s) for s in EGG], "display": display})
    for level in range(READY + 1):
        cracks(level).save(folder / f"cracks_{level}.png")
        write(ASSETS / f"models/block/waking_dragon_egg_{level}.json", {
            "parent": "livingseasons:block/waking_dragon_egg", "textures": {"cracks": f"livingseasons:block/waking_dragon_egg/cracks_{level}"}})
    write(ASSETS / "blockstates/waking_dragon_egg.json", {
        "variants": {f"cracks={level}": {"model": f"livingseasons:block/waking_dragon_egg_{level}"} for level in range(READY + 1)}})
    write(ASSETS / "items/waking_dragon_egg.json", {"model": {
        "type": "minecraft:model", "model": "livingseasons:block/waking_dragon_egg_3", "tints": [{"type": "livingseasons:dragon"}]}})


# The outline of a morsel is the same round bite with a crust; the heart of each has its own shape.
HEARTS = {
    "void": ["..##..", ".#..#.", "#.##.#", "#.##.#", ".#..#.", "..##.."],
    "ember": ["..#...", "..##..", ".###..", ".####.", "##.###", ".####."],
    "frost": ["#.##.#", ".#..#.", "#.##.#", "#.##.#", ".#..#.", "#.##.#"],
    "bloom": [".#..#.", "######", ".#..#.", ".#..#.", "######", ".#..#."],
    "sun": ["..##..", "#.##.#", ".####.", ".####.", "#.##.#", "..##.."],
    "soul": [".####.", "######", "#.##.#", "######", ".####.", ".#..#."],
    "tide": ["..#...", "..##..", ".####.", ".####.", "######", ".####."],
}


def morsel(kind):
    look = KINDS[kind]
    hide, glow = look["hide"], look["glow"]
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 8
            far = math.hypot(dx, dy * 1.12) + 0.45 * math.sin(math.atan2(dy, dx) * 5 + len(kind))
            if far > 6.6:
                continue
            light = (-dx - dy) / 9
            if far > 5.6:
                color = hide[0]
            else:
                color = hide[max(1, min(5, round(2.6 + 2.2 * light)))]
            image.putpixel((x, y), (*color, 255))
    for y, row in enumerate(HEARTS[kind]):
        for x, c in enumerate(row):
            if c == "#":
                middle = math.hypot(x - 2.5, y - 2.5)
                image.putpixel((5 + x, 5 + y), (*glow[3 if middle < 1 else 2 if middle < 2.3 else 1], 255))
    for x, y in ((4, 4), (11, 11), (12, 6)):
        image.putpixel((x, y), (*glow[1], 255))
    folder = ASSETS / "textures/item"
    folder.mkdir(parents=True, exist_ok=True)
    name = kind + "_morsel"
    image.save(folder / (name + ".png"))
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"livingseasons:item/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}"}})


def foods():
    for kind, names in FOODS.items():
        write(DATA / f"livingseasons/tags/item/dragon_food/{kind}.json",
              {"values": [{"id": n[1:], "required": False} if n[0] == "?" else n for n in names]})


PUFFS = 8


def puffs():
    """A ragged cloud of white pixels that breaks up into scraps, for the breath. The game gives it its color.

    Pixels are full or empty: half clear ones would cut holes into the flame behind them.
    """
    folder = ASSETS / "textures/particle"
    folder.mkdir(parents=True, exist_ok=True)
    names = []
    for n in range(PUFFS):
        image = Image.new("RGBA", (16, 16))
        gone = n / PUFFS
        for y in range(16):
            for x in range(16):
                far = math.hypot(x - 7.5, y - 7.5) / 7
                rough = smooth(x / 3.1, y / 3.1, 7.3, 60)
                fine = smooth(x / 1.6 + 9, y / 1.6, 3.1, 61)
                if far + 0.6 * (rough - 0.45) + 0.3 * (fine - 0.5) < 1 and 0.6 * rough + 0.4 * fine > 0.2 + gone * 0.5:
                    light = round(255 - 75 * max(0, min(1, far - 0.2 + 0.5 * (fine - 0.5))))
                    image.putpixel((x, y), (light, light, light, 255))
        names.append(f"dragon_puff_{n}")
        image.save(folder / (names[-1] + ".png"))
    for kind in ("fire", "smoke"):
        write(ASSETS / f"particles/dragon_{kind}.json", {"textures": ["livingseasons:" + n for n in names]})
    write(ASSETS / "particles/dragon_spark.json", {"textures": ["livingseasons:rune_mote"]})


if __name__ == "__main__":
    puffs()
    egg()
    for k in KINDS:
        morsel(k)
    foods()
