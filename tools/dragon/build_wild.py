#!/usr/bin/env python3
"""Everything about the wild dragons that is only a list: what they eat, where they live, who can ride them, what grows on a
mossback, their spawn eggs and their names. Run from anywhere: python3 tools/dragon/build_wild.py"""
import json
import re
from pathlib import Path

import build_eggs
import species_paint as sp

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS, DATA = RES / "assets/livingseasons", RES / "data"
NS = "livingseasons"

# food, lands, what a rider needs (riding, strength, toughness, luck), horns of the egg as in build_eggs.py
WILD = {
    "galewing": (["cod", "salmon", "tropical_fish"], ["windswept_hills", "windswept_forest", "windswept_gravelly_hills", "meadow", "cherry_grove", "stony_shore", "beach"],
                 (24, 14, 10, 8), [(7, 0, 3), (7, 1, 2), (4, 2, 2), (3, 1, 3), (2, 0, 3)]),
    "rimefeather": (["rabbit", "chicken", "mutton"], ["snowy_plains", "ice_spikes", "snowy_taiga", "grove", "snowy_slopes", "frozen_peaks", "jagged_peaks"],
                    (22, 12, 14, 6), [(4, 1, 3), (4, 2, 2), (3, 0, 3), (3, 1, 2)]),
    "ashmane": (["beef", "porkchop", "magma_cream"], ["badlands", "eroded_badlands", "wooded_badlands", "windswept_savanna", "stony_peaks"],
                (30, 28, 26, 10), [(4, 2, 1), (3, 1, 2), (3, 2, 1), (2, 2, 1), (1, 3, 2), (1, 4, 3), (2, 0, 3)]),
    "dunestrider": (["melon_slice", "cactus", "cactus_flower"], ["desert", "savanna", "savanna_plateau"],
                    (16, 8, 8, 6), [(5, 0, 3), (5, 1, 2), (4, 2, 1), (2, 3, 2), (1, 4, 3)]),
    "mossback": (["sweet_berries", "glow_berries", "pumpkin", "moss_block"], ["forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "dark_forest", "taiga", "old_growth_pine_taiga",
                 "old_growth_spruce_taiga", "swamp", "mangrove_swamp", "jungle", "sparse_jungle", "bamboo_jungle"], (12, 14, 12, 5), [(4, 2, 1), (3, 1, 2), (2, 0, 3), (4, 0, 3), (2, 2, 2)]),
    "duskveil": (["rabbit", "glow_berries", "spider_eye"], ["dark_forest", "pale_garden", "old_growth_pine_taiga", "old_growth_spruce_taiga", "old_growth_birch_forest"],
                 (22, 12, 10, 12), [(4, 0, 3), (4, 1, 3), (3, 0, 2), (3, 2, 2)]),
    "quillcrest": (["carrot", "potato", "apple", "beetroot"], ["savanna", "savanna_plateau", "wooded_badlands", "plains", "sunflower_plains"],
                   (18, 16, 16, 6), [(6, 0, 3), (5, 1, 2), (4, 1, 3), (3, 2, 2), (2, 1, 3)]),
    "emberlash": (["magma_cream", "chicken", "blaze_powder"], ["badlands", "eroded_badlands", "stony_peaks", "windswept_savanna"],
                  (28, 24, 24, 10), [(4, 2, 2), (3, 2, 3), (2, 1, 3)]),
    "cragback": (["brown_mushroom", "red_mushroom", "amethyst_shard", "beetroot"], ["stony_peaks", "windswept_hills", "windswept_gravelly_hills", "stony_shore", "windswept_forest"],
                 (16, 20, 18, 8), [(4, 1, 1), (3, 1, 1), (2, 1, 2)]),
    "twinreed": (["cod", "salmon", "seagrass", "kelp"], ["swamp", "mangrove_swamp", "river", "beach", "lush_caves"],
                 (20, 12, 12, 8), [(5, 0, 3), (5, 1, 2), (3, 0, 3), (3, 1, 2)]),
}
GARDEN = {
    "spring": [(("dandelion", "poppy", "azure_bluet", "red_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "allium"), 4, 7), (("oak_sapling", "birch_sapling", "cherry_sapling"), 1, 2), (("moss_block",), 1, 3)],
    "summer": [(("sweet_berries",), 4, 8), (("glow_berries",), 2, 5), (("melon_slice",), 3, 7), (("sunflower", "peony", "rose_bush", "lilac"), 1, 3)],
    "fall": [(("brown_mushroom", "red_mushroom"), 3, 7), (("apple",), 2, 5), (("pumpkin",), 1, 3), (("beetroot_seeds", "pumpkin_seeds"), 1, 3)],
    "winter": [(("sweet_berries",), 2, 4), (("fern", "glow_lichen"), 2, 4), (("spruce_sapling", "azalea"), 1, 2), (("moss_carpet",), 2, 5)],
}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


def join(path, ids):
    """Adds to a list that others write too."""
    tag = json.loads(path.read_text())
    tag["values"] += [i for i in ids if i not in tag["values"]]
    write(path, tag)


def main():
    ids = [f"{NS}:{n}" for n in WILD]
    lang = {}
    for seed, (name, (food, lands, demand, horns)) in enumerate(WILD.items()):
        mc = lambda row: {"values": [f"minecraft:{v}" for v in row]}
        write(DATA / NS / f"tags/item/wild_dragon_food/{name}.json", mc(food))
        write(DATA / NS / f"tags/worldgen/biome/wild_dragon_home/{name}.json", mc(lands))
        write(DATA / NS / NS / f"mount_demands/{name}.json", {"mount": f"{NS}:{name}"} | dict(zip(("riding", "strength", "toughness", "luck"), demand)))
        write(DATA / NS / NS / f"beasts/{name}.json", {"beast": f"{NS}:{name}", "length": 2.2, "lifts": 0.5})
        c = sp.COATS[name][0]
        hexes = lambda row: [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) for h in row]
        build_eggs.KINDS[name] = dict(hide=hexes(c["hide"]), belly=hexes(c["belly"]), horn=hexes(c["horn"]), glow=hexes(c["glow"]), eye=c["eye"])
        build_eggs.HORNS[name], build_eggs.MARKS[name] = horns, [(4, 11, 1), (5, 12, 0), (11, 10, 1), (12, 11, 0), (10, 13, 0)]
        egg = f"{name}_spawn_egg"
        build_eggs.egg(name, 20 + seed).save(ASSETS / f"textures/item/{egg}.png")
        write(ASSETS / f"items/{egg}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{egg}"}})
        write(ASSETS / f"models/item/{egg}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{egg}"}})
        title = name.capitalize()
        lang[f"entity.{NS}.{name}"] = title
        lang[f"item.{NS}.{egg}"] = f"{title} Spawn Egg"
        for coat in sp.COATS[name]:
            lang[f"{NS}.dragon.coat.{coat['name']}"] = coat["name"].capitalize()
        for what, text in (("call", "calls"), ("cry", "cries out"), ("roar", "roars")):
            lang[f"subtitles.{NS}.wild_dragon.{name}.{what}"] = f"{title} {text}"
    join(DATA / "minecraft/tags/entity_type/can_equip_saddle.json", ids)
    join(DATA / NS / "tags/entity_type/keeps_own_strength.json", ids)
    join(DATA / "carryon/tags/entity_type/entity_blacklist.json", ids)
    for season, pools in GARDEN.items():
        write(DATA / NS / f"loot_table/gameplay/mossback_garden/{season}.json", {"type": "minecraft:gift", "pools": [
            {"rolls": {"type": "minecraft:uniform", "min": a, "max": b}, "entries": [{"type": "minecraft:item", "name": f"minecraft:{i}"} for i in items]} for items, a, b in pools]})
    d = f"{NS}.dragon.wild."
    lang |= {d + "eats": "%1$s eats from your hand (%2$s of %3$s)", d + "chews": "%s is still chewing", d + "proud": "%s takes nothing from someone who has not beaten it",
             d + "beaten": "%s bows its head. Offer it food before it gets up again.", d + "won": "A %s trusts you now!", d + "bare": "The garden on its back has to grow again",
             f"{NS}.settings.wildDragons": "Wild Dragons", f"{NS}.settings.wildDragons.tip": "Dragons live in the wild, each kind in its own land. Seldom more than one is near you.",
             f"{NS}.dragon.card.food.galewing": "Fish heals it", f"{NS}.dragon.card.food.rimefeather": "Raw rabbit, chicken and mutton heal it", f"{NS}.dragon.card.food.ashmane": "Raw beef and pork heal it",
             f"{NS}.dragon.card.food.dunestrider": "Melon and cactus heal it", f"{NS}.dragon.card.food.mossback": "Berries, pumpkins and moss heal it",
             f"{NS}.dragon.card.food.duskveil": "Raw rabbit and glow berries heal it", f"{NS}.dragon.card.food.quillcrest": "Carrots, potatoes and apples heal it",
             f"{NS}.dragon.card.food.emberlash": "Magma cream and raw chicken heal it", f"{NS}.dragon.card.food.cragback": "Mushrooms, beetroot and amethyst heal it",
             f"{NS}.dragon.card.food.twinreed": "Fish and water plants heal it", d + "hot": "Its fire has to gather again"}
    path = ASSETS / "lang/en_us.json"
    text = path.read_text()
    for key in lang:
        text = re.sub(rf'  "{re.escape(key)}": .*\n', "", text)
    after = f'  "entity.{NS}.dragon": "Dragon",\n'
    assert after in text
    text = text.replace(after, after + "".join(f"  {json.dumps(k)}: {json.dumps(v)},\n" for k, v in lang.items()))
    json.loads(text)
    path.write_text(text)


if __name__ == "__main__":
    main()
