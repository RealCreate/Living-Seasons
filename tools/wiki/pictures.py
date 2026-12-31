#!/usr/bin/env python3
"""Draws the recipe page's smithing recipes without a template, and the things of the seven dragons: pictures.py <folder with Minecraft's assets>

Draws the pictures of the season bosses again too, whose parts it uses.
"""
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "boss"))
from recipe_pictures import BOSSES, OUT, arrow, cell, icon, panel, save  # noqa: E402

KINDS = ("void", "ember", "frost", "bloom", "sun", "soul", "tide")
WEAPONS = {"thornlance": "thornheart", "cinder_axe": "cinderheart", "reaper_scythe": "hollowheart", "frost_tusk": "frostheart"}


def smithing(name, gear, addition):
    im = panel(352, 128)
    for i, what in enumerate((gear, addition)):
        cell(im, 20 + i * 76, 28, icon(what))
    arrow(im, 184, 64)
    cell(im, 248, 22, icon(gear), 84)
    save(im, f"recipes/{name}.png")


def framed(name):
    """An item in the frame that the guide's items have."""
    im = Image.open(OUT / "items/dragon_scroll.png").convert("RGBA")
    im.paste((203, 176, 124, 255), (16, 16, 80, 80))
    im.alpha_composite(icon("livingseasons:" + name).resize((64, 64), 0), (16, 16))
    im.save(OUT / f"items/{name}.png", optimize=True)


def main():
    for weapon, heart in WEAPONS.items():
        smithing(f"{weapon}_tempering", "livingseasons:" + weapon, "livingseasons:" + heart)
    smithing("set_fire_opal", "netherite_chestplate", "livingseasons:fire_opal")
    for thing in ("battle_scrap", "feast_turkey", "feast_pie", "feast_corn"):
        framed(thing)
    for kind in KINDS:
        for thing in ("scale", "shard", "dust", "morsel", "memory"):
            framed(f"{kind}_{thing}")
    for _, material, heart, *_rest in BOSSES.values():
        framed(material)
        framed(heart)


if __name__ == "__main__":
    main()
