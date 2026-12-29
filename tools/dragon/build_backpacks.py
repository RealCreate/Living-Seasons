#!/usr/bin/env python3
"""Makes the backpacks: their shapes (assets/livingseasons/dragon/backpack.json), one set of textures for all six, and the items.

Run from anywhere: python3 tools/dragon/build_backpacks.py
Needs Pillow. Everything is drawn by this file; there is no other source for the pictures.

Every level has a bone of its own with everything that belongs to it. The cloth is painted in gray on a texture of its own,
because the game gives it the color that it was dyed in, and so is what glows on the last one, whose colors flow. Places are
those of the body of a player: 16 to a block, y down from the neck to the hips at 12, and the back at z = 2.
"""
import json
import math

from PIL import Image

import build_dragon as bd
import build_saddles as saddles
from build_dragon import bone, box, pair
from build_saddles import ASSETS, DATA, clamp, noise, write
from paint import hash3, pick, ramp, smooth

SIZE, HEIGHT = 128, 192
AMBER = ramp("d8700f", "ffa42e", "ffd471", "fff8dc")
LOOKS = {
    "traveler": saddles.LOOKS["traveler"],
    "ironbound": dict(saddles.LOOKS["northern"], bag=ramp("2c1d13", "46301f", "61452d", "7c5c3f", "987454", "b38f6d"), trim=ramp("8a6a3a", "c7a566", "eedba4")),
    "royal": saddles.LOOKS["royal"],
    "blackforged": dict(leather=ramp("0b0a0c", "151316", "211e22", "2f2b31", "403b43", "565059"), metal=ramp("1d1b20", "35313a", "534d5a", "7b7484", "aaa3b3"),
                        bag=ramp("100e11", "1d1a1f", "2c282f", "3e3942", "524c57", "6a636f"), trim=ramp("b8380c", "ff7a1f", "ffc24a"), wood=ramp("120d1e", "1e1732", "2e2549", "413563"),
                        glow=ramp("c22a06", "ff5a10", "ff9a2b", "ffe08a")),
    "dragonscale": dict(leather=ramp("0d0a14", "17111f", "251a35", "37264f", "4f3870", "6d5196"), metal=ramp("2a1f45", "483670", "7258a3", "a78cd8", "e6d8ff"),
                        bag=ramp("0e0a18", "1a1429", "2a2140", "3c3058", "524474", "6e5e95"), trim=ramp("c46a10", "ffb03a", "fff0b0"), wood=ramp("120d1e", "1e1732", "2e2549", "413563"), glow=AMBER),
    "elder": dict(leather=ramp("09090d", "14131a", "211f2a", "322f3e", "484456", "656073"), metal=ramp("6b4a12", "a87a22", "dcae48", "ffe08c", "fffbe2"),
                  bag=ramp("0b0a10", "17151e", "25222f", "363243", "4b465b", "655f77"), trim=ramp("a87a22", "ffd76a", "fff6cf"), wood=ramp("120d1e", "1e1732", "2e2549", "413563"),
                  glow=ramp("8c8c8c", "bababa", "e2e2e2", "ffffff")),
}
CLOTH = {"traveler": 0xA8432F, "ironbound": 0x4F6E8C, "royal": 0x7A1FA0, "blackforged": 0x8C2A1C, "dragonscale": 0x4B2A8C, "elder": 0x2A2438}
NAMES = {"traveler": "Traveler's Backpack", "ironbound": "Ironbound Backpack", "royal": "Royal Backpack", "blackforged": "Blackforged Backpack", "dragonscale": "Dragonscale Backpack", "elder": "Elder Backpack"}


def level(name):
    b = bone(name, "pack", (0, 0, 0))
    pair(name + "_strap_*", name, (0, 0, 0), (0, 0, 0), [((1.6, -0.4, -2.6), (2, 10, 1), "strap"), ((1.6, -0.6, -2.6), (2, 1, 5), "strap")])
    return b


def roll(name, y, z, wide, thick=3):
    box(bone(name + "_roll", name, (0, y, z)), (-wide / 2, -thick / 2, -thick / 2), (wide, thick, thick), "roll")


def shape():
    bone("pack", None, (0, 0, 0))
    t = level("traveler")
    box(t, (-4, 1, 2), (8, 9, 4), "bag")
    box(t, (-4.5, 0.4, 1.9), (9, 4, 5), "flap")
    box(t, (-3, 6, 5.6), (6, 4, 1), "bag")
    box(t, (-1, 3.6, 6.3), (2, 2, 1), "metal")
    roll("traveler", -1.1, 4, 11)

    i = level("ironbound")
    box(i, (-4, 0.5, 2), (8, 10, 5), "bag")
    box(i, (-4.5, 0, 1.9), (9, 4, 6), "flap")
    pair("ironbound_side_*", "ironbound", (0, 0, 0), (0, 0, 0), [((4, 4.5, 2.6), (2, 5, 3), "bag"), ((3.9, 4, 2.4), (3, 2, 4), "flap"), ((1.6, 3.6, 6.7), (1, 7, 1), "metal"), ((3.3, 9, 6.3), (1, 2, 1), "metal"), ((3.3, 9, 1.8), (1, 2, 1), "metal")])
    roll("ironbound", -1.5, 4.4, 12)
    lamp = bone("ironbound_lamp", "ironbound", (6.6, -0.6, 4.4))
    box(lamp, (-1, 0, -1), (2, 1, 2), "metal")
    box(lamp, (-1, 1, -1), (2, 2, 2), "lamp")
    box(lamp, (-1, 3, -1), (2, 1, 2), "metal")

    r = level("royal")
    box(r, (-4, 0.5, 2), (8, 11, 5), "bag")
    box(r, (-4.5, 0, 1.9), (9, 5, 6), "blanket")
    pair("royal_side_*", "royal", (0, 0, 0), (0, 0, 0), [((4, 4.5, 2.6), (2, 6, 3), "bag"), ((3.9, 3.8, 2.4), (3, 2, 4), "flap"), ((3.6, 5, 6.3), (1, 7, 1), "metal"), ((5.4, -2.6, 3.4), (2, 2, 2), "metal")])
    box(r, (-3.6, 11, 6.3), (7, 1, 1), "metal")
    box(r, (-2, 3, 7), (4, 4, 1), "metal")
    box(r, (-1, 4, 7.4), (2, 2, 1), "jewel")
    roll("royal", -1.5, 4.4, 11)

    b = level("blackforged")
    box(b, (-4.5, 0.5, 2), (9, 11, 5), "plate")
    box(b, (-5, 0, 1.9), (10, 5, 6), "plate")
    pair("blackforged_side_*", "blackforged", (0, 0, 0), (0, 0, 0), [((4.5, 4, 2.4), (2, 7, 4), "plate"), ((4.3, 3.4, 2.2), (3, 2, 4), "metal"), ((2.4, 4.4, 7), (1, 6, 1), "metal"), ((5, -2.7, 3.2), (1, 3, 3), "metal")])
    box(b, (-1.5, 3.4, 7.3), (3, 3, 1), "clasp")
    box(b, (-3, 8, 6.4), (6, 3, 1), "grate")
    roll("blackforged", -1.6, 4.6, 10)

    d = level("dragonscale")
    box(d, (-4.5, 0.5, 2), (9, 12, 5), "scales")
    box(d, (-5, -0.2, 1.9), (10, 5, 6), "scales")
    pair("dragonscale_side_*", "dragonscale", (0, 0, 0), (0, 0, 0), [((4.5, 4.5, 2.4), (2, 7, 4), "scales"), ((4.3, 3.8, 2.2), (3, 2, 4), "metal")])
    box(d, (-1.5, 4, 7.3), (3, 3, 1), "clasp")
    for n, (y, z, h, w) in enumerate(((7.4, 6.8, 3, 2), (9.6, 6.8, 3, 2), (11.4, 6.6, 2, 1))):
        spike = bone(f"dragonscale_spike_{n}", "dragonscale", (0, y, z))
        spike["rot"][0] = -0.75
        box(spike, (-w / 2, -0.5, 0), (w, 1, h), "horn")
    horns("dragonscale", 4.2, 0.4, 5.4, 4, 3)
    roll("dragonscale", -1.7, 3.8, 9)

    e = level("elder")
    box(e, (-5, 0, 2), (10, 13, 6), "scales")
    box(e, (-5.5, -0.7, 1.9), (11, 6, 7), "scales")
    pair("elder_side_*", "elder", (0, 0, 0), (0, 0, 0), [((5, 4.5, 2.4), (2, 8, 5), "scales"), ((4.8, 3.8, 2.2), (3, 2, 5), "metal"), ((4.4, 5.4, 7.4), (1, 8, 1), "metal"), ((5, -0.9, 8.2), (1, 6, 1), "metal")])
    box(e, (-4.4, 12.4, 7.4), (9, 1, 1), "metal")
    box(e, (-5, 5, 8.2), (10, 1, 1), "metal")
    box(e, (-2, 4.2, 8.6), (4, 4, 1), "clasp")
    for n, (y, h, w) in enumerate(((9, 4, 2), (11.2, 3, 2))):
        spike = bone(f"elder_spike_{n}", "elder", (0, y, 7.6))
        spike["rot"][0] = -0.75
        box(spike, (-w / 2, -0.5, 0), (w, 1, h), "horn")
    horns("elder", 4.6, 0, 6, 5, 5)
    pair("elder_crystal_*", "elder", (6.4, 4.4, 4.6), (0, 0, 0.5), [((-0.5, -5, -0.5), (1, 5, 1), "crystal")])
    roll("elder", -2.2, 4, 10)


def horns(name, x, y, z, first, second):
    pair(name + "_horn_*", name, (x, y, z), (-0.5, 0, 0.7), [((-1, -first, -1), (2, first, 2), "horn")])
    pair(name + "_tip_*", name + "_horn_*", (0, -first, 0), (0.5, 0, -0.75), [((-0.5, -second, -0.5), (1, second, 1), "horn")])


# --- Painting ---

def paint(look, skin, face, p, here):
    """Gives the plain color, the light, and the gray of the cloth."""
    k = LOOKS[look]
    x, y, z = p
    i, j, w, h = here
    rim = min(i, w - 1 - i, j, h - 1 - j)
    fine = noise(p, 7)
    side = face not in ("top", "belly")
    light = 0.9 if face == "top" else -0.9 if face == "belly" else 0.8 if j == 0 else -0.7 if j == h - 1 else 0
    if skin == "scales":
        # Rows of round scales, each over the one below, with a dark gap between them.
        row = j // 2
        at = (i + (row % 2) * 2) % 4
        t = 1.1 + 1.7 * smooth(x / 4, y / 4, z / 4, 17) + 0.6 * fine + light * 0.7 + (1.5 if j % 2 == 0 and at in (1, 2) else 0.5 if j % 2 == 0 else -0.4 if at in (1, 2) else -1.3)
        glint = hash3(i // 4 + row * 7, row, w + h, 31) > 0.86 and at in (1, 2) and j % 2 == 1
        if rim == 0 and w > 3 and h > 3:
            return pick(k["metal"], 0.7 + fine + light * 0.8), None, None
        c = pick(k["glow"], 0.4 + 1.6 * fine)
        return pick(k["leather"], t), (*c, 150 if look == "elder" else 110) if glint else None, None
    if skin == "clasp":
        if rim == 0:
            return pick(k["metal"], 1.8 + fine + light), None, None
        c = pick(k["glow"], 1.2 + 1.8 * fine + (0.8 if j <= h // 2 else 0))
        return c, (*c, 255), None
    if skin == "grate":
        if rim == 0 or i % 2 == 0:
            return pick(k["metal"], 1 + fine + light * 0.6), None, None
        c = pick(k["glow"], 0.8 + 2 * fine)
        return c, (*c, 255), None
    if skin == "horn":
        # Along the horn it gets lighter towards the tip.
        far = 1 - (j + 0.5) / h if side and h > 1 else (j + 0.5) / h if not side else 0.5
        ring = (j if side else i) % 3 == 2
        return pick(ramp("3a3140", "5d5164", "8d8092", "c1b5c2", "f0e8ee") if look != "elder" else k["metal"], 0.7 + 2.8 * far + 0.5 * fine - (0.8 if ring else 0)), None, None
    return saddles.paint(look, skin, face, p, here)


def textures(spots):
    folder = ASSETS / "textures/entity/backpack"
    folder.mkdir(parents=True, exist_ok=True)
    plain, tinted, shine = (Image.new("RGBA", (SIZE, HEIGHT)) for _ in range(3))
    for group in spots:
        b, _, c = group[0]
        at, look = bd.flat(b["name"]), b["name"].split("_")[0]
        for face, px, py, p, here in bd.texels(c):
            color, light, gray = paint(look, c["skin"], face, tuple(a + q for a, q in zip(at, p)), here)
            if color:
                plain.putpixel((px, py), (*color, 255))
            if light:
                shine.putpixel((px, py), light)
            if gray is not None:
                tinted.putpixel((px, py), (gray, gray, gray, 255))
    plain.save(folder / "backpack.png")
    tinted.save(folder / "backpack_cloth.png")
    shine.save(folder / "backpack_glow.png")


# --- Items ---

# o edge, b bag, f flap, m metal, s side bag, c cloth, g what is in the clasp
ICON = [
    "................",
    "...oooooooooo...",
    "..occcccccccco..",
    "..oCcCCCCCCcCo..",
    "...oooooooooo...",
    "...offffffffo...",
    "..offFFFFFFffo..",
    "..offFFFFFFffo..",
    ".oofffFggFfffoo.",
    "osoooomggmooooso",
    "osSobBBmmBBboSso",
    "osSobooooooboSso",
    "osSoboBBBBoboSso",
    "ossoboBBBBobosso",
    ".oo.obbbbbbo.oo.",
    ".....oooooo.....",
]
# Pixels that only this level has.
EXTRA = {
    "traveler": [],
    "ironbound": [(5, 10, "e4eef5"), (5, 11, "aab6c1"), (5, 12, "aab6c1"), (5, 13, "78838e"), (10, 10, "e4eef5"), (10, 11, "aab6c1"), (10, 12, "aab6c1"), (10, 13, "78838e"),
                  (14, 3, "78838e"), (14, 4, "ffe08a"), (14, 5, "ffb03a"), (14, 6, "4a525b")],
    "royal": [(2, 2, "ffdf70"), (13, 2, "ffdf70"), (2, 3, "b07a1a"), (13, 3, "b07a1a"), (4, 10, "ffdf70"), (4, 11, "e6b335"), (4, 12, "e6b335"), (4, 13, "b07a1a"), (11, 10, "ffdf70"), (11, 11, "e6b335"),
              (11, 12, "e6b335"), (11, 13, "b07a1a")],
    "blackforged": [(6, 12, "ff9a2b"), (7, 12, "ffe08a"), (8, 12, "ff9a2b"), (9, 12, "ff5a10"), (4, 7, "ff5a10"), (11, 6, "ff7a1f"), (2, 11, "ff5a10"), (13, 12, "ff5a10")],
    "dragonscale": [(2, 1, "c1b5c2"), (1, 0, "f0e8ee"), (3, 2, "8d8092"), (13, 1, "c1b5c2"), (14, 0, "f0e8ee"), (12, 2, "8d8092"), (4, 6, "ff6a12"), (5, 7, "66ccff"), (6, 7, "ff6cb4"), (9, 7, "24dccb"), (10, 7, "1cc4ff"), (11, 6, "b23cf5")],
    "elder": [(2, 2, "dcae48"), (1, 1, "ffe08c"), (1, 0, "fffbe2"), (13, 2, "dcae48"), (14, 1, "ffe08c"), (14, 0, "fffbe2"), (3, 5, "dcae48"), (12, 5, "dcae48"), (4, 6, "ff3c08"), (5, 7, "ff9a10"), (6, 7, "0cc2a4"), (9, 7, "46b4ff"), (10, 7, "7a1ef0"),
              (11, 6, "d82a86"), (4, 10, "ffe08c"), (4, 12, "dcae48"), (11, 10, "ffe08c"), (11, 12, "dcae48")],
}


def icon(look):
    k = LOOKS[look]
    plain, tinted = Image.new("RGBA", (16, 16)), Image.new("RGBA", (16, 16))
    skin = k["leather"] if look in ("dragonscale", "elder", "blackforged") else k["bag"]
    gem = {"traveler": k["metal"], "ironbound": k["metal"], "royal": ramp("8a0f2a", "d8214a", "ff6b86", "ffd6dd"), "elder": ramp("ff9a10", "ffd76a", "fff6cf", "ffffff")}.get(look, k["glow"])
    for y, row in enumerate(ICON):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            fine = hash3(x, y, 3, 77)
            lit = 0.7 if y and ICON[y - 1][x] != ch else 0
            if ch in "cC":
                g = clamp((215 if ch == "c" else 165) + 30 * fine)
                tinted.putpixel((x, y), (g, g, g, 255))
                continue
            scaly = (1 if (x + y * 2) % 4 < 2 else 0) if look in ("dragonscale", "elder") else fine
            color = {"o": lambda: pick(skin, 0.2 + 0.4 * fine), "b": lambda: pick(skin, 1.6 + scaly), "B": lambda: pick(skin, 2.4 + 1.2 * scaly + lit), "f": lambda: pick(skin, 2 + scaly), "F": lambda: pick(skin, 3 + 1.4 * scaly + lit),
                     "s": lambda: pick(skin, 1.5 + fine), "S": lambda: pick(skin, 2.8 + fine), "m": lambda: pick(k["metal"], 1.5 + fine), "g": lambda: pick(gem, 2.2 if y == 8 else 1.2)}[ch]()
            plain.putpixel((x, y), (*color, 255))
    for x, y, c in EXTRA[look]:
        plain.putpixel((x, y), (*ramp(c)[0], 255))
        tinted.putpixel((x, y), (0, 0, 0, 0))
    return plain, tinted


def items():
    ids = {look: f"livingseasons:{look}_backpack" for look in LOOKS}
    write(DATA / "livingseasons/tags/item/backpacks.json", {"values": list(ids.values())})
    recipes = {"traveler_backpack": {
        "type": "minecraft:crafting_shaped", "category": "equipment", "key": {"L": "minecraft:leather", "S": "minecraft:string", "C": "minecraft:chest", "W": "#minecraft:wool"},
        "pattern": ["SWS", "LCL", "LLL"], "result": {"id": ids["traveler"]}}}
    for look, id in ids.items():
        name = f"{look}_backpack"
        plain, tinted = icon(look)
        folder = ASSETS / "textures/item"
        plain.save(folder / f"{name}.png")
        tinted.save(folder / f"{name}_cloth.png")
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"livingseasons:item/{name}_cloth", "layer1": f"livingseasons:item/{name}"}})
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}", "tints": [{"type": "minecraft:dye", "default": CLOTH[look] - 0x1000000}]}})
        recipes[f"{name}_dyed"] = {"type": "minecraft:crafting_dye", "dye": "#minecraft:dyes", "group": "dyed_backpack", "result": {"id": id}, "target": id}
    for name, recipe in recipes.items():
        write(DATA / f"livingseasons/recipe/{name}.json", recipe)
        part = {"items": "minecraft:leather"} if name == "traveler_backpack" else {"items": "#livingseasons:backpacks"}
        write(DATA / f"livingseasons/advancement/recipes/{name}.json", {
            "parent": "minecraft:recipes/root",
            "criteria": {"has_part": {"conditions": {"items": [part]}, "trigger": "minecraft:inventory_changed"},
                         "has_the_recipe": {"conditions": {"recipes": f"livingseasons:{name}"}, "trigger": "minecraft:recipe_unlocked"}},
            "requirements": [["has_the_recipe", "has_part"]], "rewards": {"recipes": [f"livingseasons:{name}"]}})
    path = ASSETS / "lang/en_us.json"
    lang = json.loads(path.read_text())
    lang.update({f"item.livingseasons.{look}_backpack": name for look, name in NAMES.items()})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    saddles.LOOKS = dict(LOOKS)
    saddles.LOOKS["voidforged"] = LOOKS["blackforged"]
    bd.BONES.clear()
    bd.SIZE, bd.HEIGHT = SIZE, HEIGHT
    shape()
    spots = bd.layout()
    bd.write_shape("dragon/backpack.json")
    textures(spots)
    items()
