#!/usr/bin/env python3
"""Draws the wreaths and the strings of lights, and writes their models, recipes and names. Run it from anywhere."""
import json
import math
import random
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS, DATA = RES / "assets/livingseasons", RES / "data/livingseasons"
GREENS = ((30, 58, 36), (40, 76, 44), (52, 94, 52), (68, 114, 62), (88, 134, 74))
BULBS = ((255, 74, 61), (255, 196, 71), (79, 214, 90), (76, 155, 255), (230, 107, 255))


def write(path, what):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(what, indent=2) + "\n")


def save(im, path):
    path = ASSETS / "textures" / (path + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def needles():
    """Dense spruce twigs for the ring, and a loose fringe that stands out behind and before it."""
    rng = random.Random(12)
    dense = Image.new("RGBA", (16, 16), (*GREENS[1], 255))
    for _ in range(80):
        x, y, way, tone = rng.randrange(16), rng.randrange(16), rng.choice((-1, 1)), rng.choice(GREENS)
        for i in range(3):
            dense.putpixel(((x + i * way) % 16, (y + i) % 16), (*tone, 255))
    save(dense, "block/wreath_needles")
    fringe = Image.new("RGBA", (32, 32))
    for i in range(150):
        a, r = i / 150 * math.tau + rng.uniform(-0.05, 0.05), rng.uniform(8.5, 13)
        lean = a + rng.choice((-0.7, 0.7, 0.4, -0.4))
        for k in range(rng.randint(2, 4)):
            x, y = 15.5 + math.cos(a) * r + math.cos(lean) * k, 15.5 + math.sin(a) * r + math.sin(lean) * k
            if 0 <= x < 32 and 0 <= y < 32:
                fringe.putpixel((int(x), int(y)), (*GREENS[min(4, 1 + k)], 255))
    save(fringe, "block/wreath_fringe")
    trim = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            red = ((158, 24, 30), (190, 34, 38), (214, 52, 50))[(x * 3 + y * 5 + x * y) % 7 % 3]
            berry = ((196, 32, 36), (224, 58, 52), (246, 120, 104))[2 if (x % 4, y % 4) == (0, 0) else (x + y) % 2]
            trim.putpixel((x, y), (*(red if x < 8 else berry), 255))
    save(trim, "block/wreath_trim")


def box(a, b, texture, uv, turn=0, origin=(8, 8, 8), shade=True):
    out = {"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b],
           "faces": {f: {"texture": texture, "uv": uv} for f in ("north", "south", "east", "west", "up", "down")}}
    if turn:
        out["rotation"] = {"origin": list(origin), "axis": "z", "angle": turn}
    return out if shade else out | {"shade": False}


def wreath(name, bow):
    rng = random.Random(5)
    ring = []
    # Sixteen clumps in a circle, each turned a little and not all as thick.
    for i in range(16):
        a = i / 16 * math.tau
        x, y = 8 + math.cos(a) * 4.7, 8 + math.sin(a) * 4.7
        h, d = 1.35 + rng.uniform(-0.1, 0.2), 1.05 + (i % 2) * 0.25
        u = rng.randrange(12)
        turn = ((math.degrees(a) + rng.choice((-14, 14)) + 45) % 90) - 45
        ring.append(box((x - h, y - h, 8 - d), (x + h, y + h, 8 + d), "#needles", [u, u, u + 4, u + 4], round(turn, 1), (round(x, 3), round(y, 3), 8)))
    for z in (6.9, 8.6, 9.4):
        ring.append({"from": [0, 0, z], "to": [16, 16, z], "shade": False, "faces": {"north": {"texture": "#fringe", "uv": [16, 0, 0, 16]}, "south": {"texture": "#fringe", "uv": [0, 0, 16, 16]}}})
    for k in range(5 if bow else 7):
        a = math.radians((-40 + k * 65) if bow else k * 360 / 7 + 20)
        for da, r in ((0, 4.5), (0.2, 5.1), (0.03, 5.5))[:3 if k % 2 else 2]:
            x, y = 8 + math.cos(a + da) * r, 8 + math.sin(a + da) * r
            ring.append(box((x - 0.42, y - 0.42, 9.0), (x + 0.42, y + 0.42, 9.9), "#trim", [8, 0, 12, 4]))
    if bow:
        for side in (-1, 1):
            # A loop to the side and a ribbon hanging down.
            x = 8 + side * 1.75
            ring.append(box((x - 1.5, 2.3, 9.0), (x + 1.5, 4.3, 10.2), "#trim", [0, 0, 6, 4], side * 18, (8, 3.3, 9)))
            ring.append(box((x - 0.75 - side * 0.6, -0.6, 9.0), (x + 0.75 - side * 0.6, 3, 9.6), "#trim", [0, 4, 3, 11], side * 16, (8, 3.3, 9)))
        ring.append(box((7.25, 2.5, 9.1), (8.75, 4.1, 10.6), "#trim", [2, 2, 5, 5]))
    write(ASSETS / f"models/item/{name}.json", {
        "gui_light": "front",
        "textures": {"particle": "livingseasons:block/wreath_needles", **{k: f"livingseasons:block/wreath_{k}" for k in ("needles", "fringe", "trim")}},
        "display": {"gui": {"rotation": [8, 14, 0], "scale": [1, 1, 1]}, "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                    "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]}, "on_shelf": {"scale": [1, 1, 1]},
                    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
                    "firstperson_righthand": {"rotation": [0, -20, 5], "translation": [1.1, 3.2, 1.1], "scale": [0.6, 0.6, 0.6]}},
        "elements": ring})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}"}})


def lights():
    cord = Image.new("RGBA", (16, 16), (255, 255, 255, 255))
    for y in range(16):
        for x in range(8):
            cord.putpixel((x, y), (*((34, 52, 38), (44, 66, 46))[(x + y) // 2 % 2], 255))
        for x in range(8, 16):
            # Bulbs are a little darker towards the cord.
            k = 255 - max(0, y - 11) * 9
            cord.putpixel((x, y), (k, k, k, 255))
    save(cord, "entity/festive/cord")
    glow = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            far = min(1, math.hypot(x - 15.5, y - 15.5) / 15.5)
            k = int(255 * 0.42 * (1 - far) ** 2.2)
            glow.putpixel((x, y), (k, k, k, 255))
    save(glow, "entity/festive/glow")
    for name, colors in (("warm_lights", ((255, 206, 112),)), ("colored_lights", BULBS)):
        im = Image.new("RGBA", (16, 16))
        # A coil that hangs down in two bows.
        path = [(x, 3 + round(4.4 * math.sin(math.pi * (x - 1) / 13))) for x in range(1, 15)] + [(x, 7 + round(4.4 * math.sin(math.pi * (x - 1) / 13))) for x in range(1, 15)]
        for x, y in path:
            im.putpixel((x, y), (46, 72, 50, 255))
            im.putpixel((x, y + 1), (28, 44, 32, 255))
        for i, k in enumerate((1, 5, 9, 12, 15, 18, 22, 26)):
            x, y = path[k]
            c = colors[i % len(colors)]
            for dx, dy, f in ((0, 1, 1.0), (1, 1, 0.86), (0, 2, 0.92), (1, 2, 0.7)):
                if x + dx < 16 and y + dy < 16:
                    im.putpixel((x + dx, y + dy), (*(int(v * f) for v in c), 255))
            im.putpixel((x, y + 1), tuple(min(255, v + 60) for v in c) + (255,))
        save(im, "item/" + name)
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "livingseasons:item/" + name}})
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}"}})


def recipe(name, what, needs):
    write(DATA / f"recipe/{name}.json", {"category": "misc", **what})
    write(DATA / f"advancement/recipes/{name}.json", {"parent": "minecraft:recipes/root", "criteria": {
        "has_part": {"conditions": {"items": [{"items": needs}]}, "trigger": "minecraft:inventory_changed"},
        "has_the_recipe": {"conditions": {"recipes": f"livingseasons:{name}"}, "trigger": "minecraft:recipe_unlocked"}},
        "requirements": [["has_the_recipe", "has_part"]], "rewards": {"recipes": [f"livingseasons:{name}"]}})


def names():
    path = ASSETS / "lang/en_us.json"
    lang = json.loads(path.read_text())
    lang |= {
        "entity.livingseasons.wreath": "Wreath", "entity.livingseasons.light_string": "Christmas Lights",
        "item.livingseasons.wreath": "Wreath", "item.livingseasons.bow_wreath": "Wreath with a Bow",
        "item.livingseasons.warm_lights": "Christmas Lights", "item.livingseasons.colored_lights": "Colored Christmas Lights",
        "livingseasons.festive.tip.wreath": "Hang it on a wall or a door. Sneak and click a door, or it opens. Hit it to take it down.",
        "livingseasons.festive.tip.lights": "Click two spots up to %s blocks apart to hang it between them. Hit one end to take it down.",
        "livingseasons.festive.say.start": "Now click where the other end goes, up to %s blocks away.",
        "livingseasons.festive.say.long": "That is too far. The string is %s blocks long.",
        "livingseasons.festive.say.short": "Click a bit further away for the other end.",
        "livingseasons.festive.say.moves": "Lights can't hang on something that opens.",
        "livingseasons.guide.festive": "Lights and Wreaths",
        "livingseasons.guide.festive.1": "Craft a wreath from spruce leaves and berries. Sneak and click a door.",
        "livingseasons.guide.festive.2": "Click two spots to hang a string of lights between them.",
        "livingseasons.guide.festive.3": "In winter, both near their beds make your villagers happier.",
        "livingseasons.guide.festive.4": "They hang wreaths themselves when winter comes.",
    }
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")


needles()
wreath("wreath", False)
wreath("bow_wreath", True)
lights()
recipe("wreath", {"type": "minecraft:crafting_shaped", "key": {"L": "minecraft:spruce_leaves", "B": "minecraft:sweet_berries"}, "pattern": ["LBL", "L L", "LBL"],
                  "result": {"id": "livingseasons:wreath", "count": 2}}, ["minecraft:spruce_leaves", "minecraft:sweet_berries"])
recipe("bow_wreath", {"type": "minecraft:crafting_shapeless", "ingredients": ["livingseasons:wreath", "minecraft:string", "minecraft:red_dye"],
                      "result": {"id": "livingseasons:bow_wreath"}}, ["livingseasons:wreath"])
recipe("warm_lights", {"type": "minecraft:crafting_shaped", "key": {"S": "minecraft:string", "T": "minecraft:torch", "G": "minecraft:glass_pane"}, "pattern": ["SSS", "TGT"],
                       "result": {"id": "livingseasons:warm_lights", "count": 4}}, ["minecraft:string"])
recipe("colored_lights", {"type": "minecraft:crafting_shapeless", "ingredients": ["livingseasons:warm_lights"] * 4 + [f"minecraft:{c}_dye" for c in ("red", "yellow", "green", "blue")],
                          "result": {"id": "livingseasons:colored_lights", "count": 4}}, ["livingseasons:warm_lights"])
names()
