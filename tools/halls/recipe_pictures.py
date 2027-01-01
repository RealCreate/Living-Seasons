#!/usr/bin/env python3
"""Draws the guide's pictures of what is crafted from the halls, and of what one finds there: recipe_pictures.py <folder with Minecraft's assets>"""
import json
import sys
from pathlib import Path

from PIL import Image

T = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(T / "boss"), str(T / "wiki")]
from pictures import framed  # noqa: E402
from recipe_pictures import BLOCKS, OUT, ROOT, arrow, block, cell, icon, panel, save, texture  # noqa: E402

HOUSES = ("thorn", "cinder", "hollow", "frost", "closed")
RECIPES = ROOT / "src/main/resources/data/livingseasons/recipe"
for name in ("mossy_stone_bricks", "polished_blackstone_bricks", "deepslate_bricks", "packed_ice", "deepslate_tiles"):
    BLOCKS[name] = name
SIDES = {"rune_mural": "rune_mural_0"} | {f"carved_{h}_stone": f"carved_{h}_stone" for h in HOUSES}


def shown(name):
    plain = name.removeprefix("livingseasons:")
    if plain in SIDES:
        im = texture("livingseasons:" + SIDES[plain], "block")
        return block(im, im, im)
    if plain != "icicle":
        return icon(name)
    ice = texture("livingseasons:icicle", "block").convert("RGBA").resize((16, 16), 0)
    out = Image.new("RGBA", (16, 16))
    for y, width in enumerate((6, 6, 6, 6, 6, 4, 4, 4, 4, 4, 4, 2, 2, 2, 2, 2)):
        x = 8 - width // 2
        out.paste(ice.crop((x, y, x + width, y + 1)), (x, y))
    return out.resize((64, 64), 0)


def crafting(name):
    recipe = json.loads((RECIPES / f"{name}.json").read_text())
    if "pattern" in recipe:
        parts = [recipe["key"].get(c) for row in recipe["pattern"] for c in row.ljust(3)]
    else:
        parts = recipe.get("ingredients", [])
    im = panel(452, 272)
    for i in range(9):
        cell(im, 20 + i % 3 * 76, 20 + i // 3 * 76, shown(parts[i]) if i < len(parts) and parts[i] else None)
    arrow(im, 260, 134)
    cell(im, 324, 90, shown("livingseasons:" + name), 84)
    save(im, f"recipes/{name}.png")


for house in HOUSES:
    crafting(f"carved_{house}_stone")
    crafting(f"{house}_banner_pattern")
crafting("fourfold_seal")
crafting("rune_mural")
im = panel(276, 128)
cell(im, 20, 28, icon("minecraft:packed_ice"))
arrow(im, 108, 64)
cell(im, 172, 22, shown("livingseasons:icicle"), 84)
save(im, "recipes/icicle.png")
for name in ("hall_chart", "thorn_seal", "cinder_seal", "hollow_seal", "frost_seal", "vine_hook", "forge_hammer", "seeing_lantern", "frost_horn", "waymakers_key"):
    framed(name)
