#!/usr/bin/env python3
"""Draws the guide's pictures of the season bosses' recipes and items: recipe_pictures.py <folder with Minecraft's assets>"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_items import BOSSES  # noqa: E402

MC, OURS, OUT = Path(sys.argv[1]), ROOT / "src/main/resources/assets", ROOT / "docs/pictures"
CELL, INK = 68, (143, 32, 26)


def texture(name, folder):
    space, name = name.split(":") if ":" in name else ("minecraft", name)
    path = (MC if space == "minecraft" else OURS) / space / f"textures/{folder}/{name}.png"
    if not path.exists():
        return None
    im = Image.open(path).convert("RGBA")
    return im.crop((0, 0, im.width, im.width))


def block(top, side, front):
    """A cube as it lies in the inventory."""
    out = Image.new("RGBA", (64, 64))
    for im, light, m in ((top, 1, (0.25, 0.5, -8, -0.25, 0.5, 8)), (side, 0.8, (0.5, 0, 0, -0.25, 0.5, -8)), (front, 0.6, (0.5, 0, -16, 0.25, 0.5, -24))):
        a = np.array(im.resize((16, 16), 0)).astype(float)
        a[..., :3] *= light
        part = Image.fromarray(a.astype("uint8")).transform((64, 64), Image.AFFINE, m, 0)
        out.alpha_composite(part)
    return out


BLOCKS = {"moss_block": "moss_block", "gold_block": "gold_block", "blue_ice": "blue_ice", "snow_block": "snow", "soul_soil": "soul_soil", "hay_block": ("hay_block_top", "hay_block_side"),
          "pumpkin": ("pumpkin_top", "pumpkin_side"), "flowering_azalea": ("flowering_azalea_top", "flowering_azalea_side")}
FLAT = {"pink_petals": "pink_petals", "sunflower": "sunflower_front", "lily_of_the_valley": "lily_of_the_valley", "pink_tulip": "pink_tulip", "cherry_sapling": "cherry_sapling"}


def icon(name):
    plain = name.removeprefix("minecraft:")
    if plain in BLOCKS:
        b = BLOCKS[plain]
        top, side = b if isinstance(b, tuple) else (b, b)
        return block(texture(top, "block"), texture(side, "block"), texture(side, "block"))
    im = texture(name, "item") or texture(FLAT.get(plain, plain), "block")
    assert im, name
    if plain.endswith("leaf_pile"):  # gray, the game colors it by season
        a = np.array(im).astype(float)
        a[..., :3] *= np.array((235, 130, 45)) / 200
        im = Image.fromarray(np.clip(a, 0, 255).astype("uint8"))
    return im


def cell(im, x, y, what, size=CELL):
    d = ImageDraw.Draw(im)
    d.rectangle((x, y, x + size + 3, y + size + 3), (247, 232, 200))
    d.rectangle((x, y, x + size, y + size), (152, 116, 72))
    d.rectangle((x + 4, y + 4, x + size, y + size), (203, 174, 122))
    if what is not None:
        s = 48
        im.paste(what.resize((s, s), 0), (x + (size + 4 - s) // 2, y + (size + 4 - s) // 2), what.resize((s, s), 0))


def panel(w, h):
    im = Image.new("RGB", (w, h), (92, 50, 24))
    d = ImageDraw.Draw(im)
    d.rectangle((4, 4, w - 5, h - 5), (222, 168, 80))
    d.rectangle((8, 8, w - 9, h - 9), (92, 50, 24))
    d.rectangle((12, 12, w - 13, h - 13), (231, 211, 166))
    return im


def arrow(im, x, y):
    d = ImageDraw.Draw(im)
    d.rectangle((x, y - 6, x + 32, y + 6), INK)
    for i in range(5):
        d.rectangle((x + 32 + i * 4, y - 20 + i * 4, x + 35 + i * 4, y + 20 - i * 4), INK)


def save(im, name):
    im.save(OUT / name, optimize=True)


for boss, (_, material, heart, offering, weapon, *_rest) in BOSSES.items():
    recipe = json.loads((ROOT / f"src/main/resources/data/livingseasons/recipe/{offering}.json").read_text())
    im = panel(452, 272)
    for i in range(9):
        parts = recipe["ingredients"]
        cell(im, 20 + i % 3 * 76, 20 + i // 3 * 76, icon(parts[i]) if i < len(parts) else None)
    arrow(im, 260, 134)
    cell(im, 324, 90, icon("livingseasons:" + offering), 84)
    save(im, f"recipes/{offering}.png")
    recipe = json.loads((ROOT / f"src/main/resources/data/livingseasons/recipe/{weapon}.json").read_text())
    im = panel(452, 128)
    for i, key in enumerate(("template", "base", "addition")):
        cell(im, 20 + i * 76, 28, icon(recipe[key]))
    arrow(im, 260, 64)
    cell(im, 324, 22, icon("livingseasons:" + weapon), 84)
    save(im, f"recipes/{weapon}.png")
    for name in (material, heart):
        icon("livingseasons:" + name).resize((96, 96), 0).save(OUT / f"items/{name}.png", optimize=True)

# A step of netherite armor at the dragon forge.
im = panel(508, 128)
for i, (what, n) in enumerate((("netherite_chestplate", 1), ("livingseasons:battle_scrap", 1), ("livingseasons:rune_dust", 10), ("livingseasons:dragon_scale", 1))):
    cell(im, 20 + i * 76, 28, icon(what))
    if n > 1:
        ImageDraw.Draw(im).text((52 + i * 76, 72), str(n), (255, 255, 255), font_size=22, stroke_width=2, stroke_fill=(40, 30, 24))
arrow(im, 332, 64)
cell(im, 396, 20, icon("netherite_chestplate"), 84)
save(im, "recipes/forge_step.png")
