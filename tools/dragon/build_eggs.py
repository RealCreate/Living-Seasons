"""Draws the spawn eggs of the seven dragons and the elder dragon, and writes their models and names.

Run from anywhere: python3 tools/dragon/build_eggs.py
Each egg wears the hide, horns, eyes and glow of its dragon, see paint.py. The outline is that of the game's own eggs.
"""
import json
import re
from pathlib import Path

from PIL import Image

from paint import KINDS, hash3

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"

# First and last column of the egg in every row, from row 1 down.
ROWS = [(6, 9), (5, 10), (4, 11), (3, 12), (3, 12), (2, 13), (2, 13), (1, 14), (1, 14), (1, 14), (1, 14), (1, 14), (2, 13), (3, 12), (5, 10)]
TOP = 1

# Left horn or fin of each kind, mirrored to the right: x, y and which step of the horn's colors.
HORNS = {
    "void": [(4, 2, 1), (3, 1, 2), (3, 2, 1), (2, 0, 3), (2, 1, 2), (1, 0, 3)],
    "ember": [(4, 2, 1), (4, 1, 2), (3, 2, 1), (3, 1, 2), (3, 0, 3), (2, 3, 1), (1, 3, 2), (1, 2, 3)],
    "frost": [(6, 0, 3), (4, 1, 3), (4, 2, 2), (3, 2, 2), (2, 2, 3), (2, 3, 2), (1, 4, 3), (1, 5, 1)],
    "bloom": [(4, 2, 1), (3, 1, 2), (3, 2, 1), (2, 1, 2), (3, 0, 3), (1, 0, 3), (1, 2, 3), (2, 2, 1)],
    "sun": [(7, 0, 3), (5, 0, 3), (5, 1, 2), (4, 2, 2), (3, 1, 3), (3, 2, 2), (2, 4, 2), (1, 3, 3)],
    "soul": [(4, 2, 2), (3, 2, 3), (2, 2, 3), (1, 3, 2), (1, 4, 2), (1, 5, 1), (0, 4, 1), (2, 3, 1)],
    "tide": [(4, 1, 2), (3, 2, 2), (2, 3, 3), (2, 4, 2), (1, 4, 3), (1, 5, 2), (0, 5, 3), (1, 6, 1)],
    "elder": [(6, 0, 3), (4, 0, 3), (4, 1, 2), (4, 2, 1), (3, 1, 2), (3, 2, 1), (2, 1, 3), (2, 2, 2), (1, 2, 3), (2, 4, 1), (1, 4, 2), (0, 3, 3)],
}
# Glowing marks: x, y and how bright.
MARKS = {
    "void": [(7, 4, 1), (8, 3, 2), (4, 11, 1), (5, 12, 0), (11, 10, 1), (12, 11, 0), (3, 9, 0)],
    "ember": [(4, 11, 1), (5, 12, 2), (5, 13, 1), (10, 12, 2), (11, 11, 1), (11, 13, 0), (7, 4, 2), (8, 5, 1), (12, 9, 0)],
    "frost": [(7, 3, 2), (8, 3, 2), (7, 5, 0), (3, 10, 1), (4, 12, 0), (11, 12, 1), (12, 10, 0)],
    "bloom": [(3, 9, 1), (4, 10, 2), (5, 13, 1), (11, 11, 2), (12, 10, 1), (7, 3, 1), (8, 4, 2), (10, 13, 0)],
    "sun": [(7, 3, 2), (8, 3, 2), (7, 4, 1), (8, 4, 1), (3, 10, 1), (12, 10, 1), (4, 12, 0), (11, 12, 0)],
    "soul": [(7, 4, 1), (8, 4, 1), (4, 10, 1), (3, 11, 0), (11, 10, 1), (12, 11, 0), (5, 13, 0), (10, 13, 0)],
    "tide": [(4, 10, 1), (3, 9, 0), (4, 12, 1), (11, 10, 1), (12, 9, 0), (11, 12, 1), (7, 4, 2), (8, 4, 2)],
}
# The elder wears one gem of each of the seven, as in its crown.
GEMS = [("ember", 3, 9), ("sun", 4, 11), ("soul", 6, 4), ("frost", 9, 4), ("tide", 12, 9), ("void", 11, 11), ("bloom", 5, 13)]
ELDER = dict(hide=KINDS["void"]["hide"], belly=[(38, 30, 52), (56, 44, 74), (78, 62, 98), (106, 86, 128)],
             horn=[(58, 37, 8), (111, 76, 20), (168, 122, 40), (232, 196, 98)], eye="fff2c8")


def shade(color, by):
    return tuple(max(0, min(255, round(c * by))) for c in color)


def egg(kind, seed):
    look = ELDER if kind == "elder" else KINDS[kind]
    hide, belly, horn = look["hide"], look["belly"], look["horn"]
    eye = tuple(int(look["eye"][i:i + 2], 16) for i in (0, 2, 4))
    image = Image.new("RGBA", (16, 16))

    def put(x, y, color):
        image.putpixel((x, y), tuple(color[:3]) + (255,))

    for x, y, step in HORNS[kind]:
        put(x, y, horn[step])
        put(15 - x, y, shade(horn[step], 0.82))  # the light comes from the left
    for row, (first, last) in enumerate(ROWS):
        y = row + TOP
        for x in range(first, last + 1):
            edge = x in (first, last) or row in (0, len(ROWS) - 1) or not ROWS[row + 1][0] <= x <= ROWS[row + 1][1] or not ROWS[row - 1][0] <= x <= ROWS[row - 1][1]
            if edge:
                put(x, y, shade(hide[0], 0.72 if y > 8 else 0.9))
                continue
            light = 3.9 - 0.27 * abs(x - 5.6) - 0.24 * abs(y - 5)
            # Scales three wide in rows that are half a scale apart: a bright rim, and shadow where the next begins.
            along = (x + (y // 2 % 2) * 2) % 4
            light += (0.75 if y % 2 == 0 else -0.35) - (0.9 if along == 3 else 0) + (hash3(x, y, 3, seed) - 0.5) * 0.7
            put(x, y, hide[max(1, min(5, round(light)))])
    # Plates of the belly.
    for y, (first, last) in {11: (6, 9), 12: (6, 9), 13: (6, 9), 14: (7, 8), 10: (7, 8)}.items():
        for x in range(first, last + 1):
            put(x, y, belly[max(0, min(3, (3 if y % 2 == 0 else 1) - (x > 8)))])
    # Two slanted eyes with a dark lid.
    for x, y in ((4, 7), (5, 7), (6, 8)):
        put(x, y - 1, shade(hide[0], 0.8))
        put(15 - x, y - 1, shade(hide[0], 0.8))
    for x, y, by in ((4, 7, 0.75), (5, 7, 1), (5, 8, 0.8), (6, 8, 1)):
        put(x, y, shade(eye, by))
        put(15 - x, y, shade(eye, by))
    if kind == "elder":
        for gem, x, y in GEMS:
            put(x, y, KINDS[gem]["glow"][1])
    else:
        for x, y, step in MARKS[kind]:
            put(x, y, look["glow"][step])
    return image


def main():
    names = {}
    for seed, kind in enumerate(HORNS):
        name = kind + "_dragon_spawn_egg"
        egg(kind, seed).save(ASSETS / f"textures/item/{name}.png")
        for folder, value in (("items", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}"}}),
                              ("models/item", {"parent": "minecraft:item/generated", "textures": {"layer0": f"livingseasons:item/{name}"}})):
            (ASSETS / folder / f"{name}.json").write_text(json.dumps(value, indent=2) + "\n")
        names[f"item.livingseasons.{name}"] = kind.capitalize() + " Dragon Spawn Egg"
    names["livingseasons.dragon.spawn_egg.yours"] = "A grown one with a saddle. It is yours."
    names["livingseasons.dragon.spawn_egg.wild"] = "Sneak: a wild one that attacks"
    names["livingseasons.dragon.spawn_egg.small"] = "On a dragon: a hatchling"
    names["livingseasons.dragon.spawn_egg.elder"] = "Tame, and yours. Not the one that sleeps in this world."
    names["livingseasons.dragon.spawn_egg.no_room"] = "There is no room for this dragon here"
    # Only new lines are added, behind the name of the dragon, so that the rest of the file stays as it is.
    lang = ASSETS / "lang/en_us.json"
    text = lang.read_text()
    for key in names:
        text = re.sub(rf'  "{re.escape(key)}": .*\n', "", text)
    after = '  "entity.livingseasons.dragon": "Dragon",\n'
    assert after in text
    text = text.replace(after, after + "".join(f"  {json.dumps(k)}: {json.dumps(v)},\n" for k, v in names.items()))
    json.loads(text)
    lang.write_text(text)


if __name__ == "__main__":
    main()
