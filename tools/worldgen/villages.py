#!/usr/bin/env python3
"""Writes the data of our own villages: where they may stand, that they are villages, and what their chests hold.

The houses themselves are drawn in Java (net.livingseasons.worldgen.villages). Chests are modest here, because
net.livingseasons.danger makes every chest richer the further it is from where the world begins.
"""
import json
import os
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
PACK = os.path.join(ROOT, "src/compat/26.4/main/resources/resourcepacks/living_worlds_v2/data")
MOD = os.path.join(ROOT, "src/main/resources/data")

VANILLA = """plains sunflower_plains snowy_plains ice_spikes desert swamp mangrove_swamp forest flower_forest birch_forest dark_forest pale_garden
old_growth_birch_forest old_growth_pine_taiga old_growth_spruce_taiga taiga snowy_taiga savanna savanna_plateau windswept_hills
windswept_gravelly_hills windswept_forest windswept_savanna jungle sparse_jungle bamboo_jungle badlands wooded_badlands
meadow cherry_grove grove mushroom_fields beach snowy_beach dappled_forest""".split()
# Not on peaks, in caves or on the cone of a volcano.
NOT_OURS = {"frost_caves", "fungal_caves", "underground_jungle", "volcano", "frozen_spires", "molten_sea", "ash_waste", "dusk_forest", "crystal_grove",
            "obsidian_crags", "frostfire_hollow",
            # In the End.
            "chorus_wilds", "starlit_meadows", "crystal_crags", "dragon_spires", "amber_grove", "drifting_isles"}
PLENTY = """auroral_garden bayou bog cold_desert coniferous_forest crag dead_forest dryland dune_beach field fir_clearing floodplain forested_field
fungal_jungle gravel_beach highland hot_springs jade_cliffs lavender_field lush_desert lush_savanna maple_woods marsh mediterranean_forest moor
muskeg mystic_grove old_growth_dead_forest old_growth_woodland ominous_woods orchard origin_valley overgrown_greens palm_beach pasture prairie
pumpkin_patch rainforest redwood_forest rocky_rainforest rocky_shrubland scrubland seasonal_forest shrubland snowblossom_grove snowy_coniferous_forest
snowy_fir_clearing snowy_maple_woods subtropics tropics tundra volcanic_plains wasteland wasteland_steppe wetland wintry_origin_valley woodland""".split()


def write(root, path, data):
    path = os.path.join(root, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=1)
        f.write("\n")


def item(name, weight, low=1, high=1, quality=0):
    entry = {"type": "minecraft:item", "name": "minecraft:" + name, "weight": weight}
    if high > 1:
        entry["modifier"] = {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}
    if quality:
        entry["quality"] = quality
    return entry


CHESTS = {
    "home": (3, 6, [item("bread", 14, 1, 3), item("apple", 10, 1, 3), item("potato", 8, 1, 4), item("stick", 6, 1, 4), item("candle", 6, 1, 2), item("string", 6, 1, 3),
                    item("leather", 6, 1, 3), item("paper", 5, 1, 4), item("white_wool", 5, 1, 2), item("glass_bottle", 4, 1, 2), item("feather", 4, 1, 3),
                    item("iron_nugget", 6, 1, 5), item("emerald", 3, 1, 2, 1), item("leather_boots", 2), item("leather_helmet", 2), item("clock", 1, quality=1)]),
    "smith": (3, 6, [item("coal", 14, 1, 5), item("iron_nugget", 10, 2, 8), item("iron_ingot", 8, 1, 3, 1), item("raw_iron", 6, 1, 3), item("raw_copper", 8, 1, 5), item("flint", 6, 1, 3),
                     item("bread", 5, 1, 2), item("stone_pickaxe", 4), item("stone_axe", 4), item("bucket", 2), item("iron_shovel", 2, quality=1), item("iron_sword", 1, quality=1),
                     item("iron_helmet", 1, quality=1), item("gold_nugget", 3, 1, 4), item("emerald", 2)]),
    "pantry": (3, 7, [item("bread", 14, 1, 4), item("wheat", 12, 2, 7), item("potato", 9, 1, 5), item("carrot", 9, 1, 5), item("beetroot", 6, 1, 4), item("apple", 8, 1, 4),
                      item("wheat_seeds", 6, 2, 6), item("pumpkin_seeds", 3, 1, 3), item("melon_seeds", 3, 1, 3), item("cooked_cod", 5, 1, 3), item("cooked_chicken", 4, 1, 2),
                      item("sugar", 4, 1, 3), item("honey_bottle", 2), item("golden_carrot", 1, quality=1)]),
    "workshop": (3, 6, [item("stick", 9, 2, 6), item("string", 9, 1, 4), item("leather", 8, 1, 4), item("flint", 6, 1, 4), item("feather", 7, 1, 5), item("arrow", 7, 2, 8), item("white_wool", 6, 1, 3),
                        item("clay_ball", 6, 2, 6), item("bricks", 5, 2, 6), item("shears", 3), item("lead", 3, 1, 2), item("fishing_rod", 3), item("bow", 1), item("iron_nugget", 5, 1, 5), item("emerald", 3, 1, 2, 1)]),
    "study": (3, 6, [item("paper", 13, 1, 6), item("book", 8, 1, 2), item("feather", 7, 1, 3), item("ink_sac", 7, 1, 3), item("candle", 6, 1, 3), item("glass_bottle", 5, 1, 3), item("bread", 5, 1, 2),
                     item("map", 4), item("compass", 2, quality=1), item("lapis_lazuli", 4, 1, 4, 1), item("redstone", 4, 1, 4), item("emerald", 4, 1, 2, 1), item("spyglass", 1, quality=1)]),
    # Where fishers work and boats land.
    "barrel": (2, 5, [item("cod", 14, 1, 4), item("salmon", 9, 1, 3), item("dried_kelp", 8, 2, 6), item("kelp", 6, 1, 4), item("string", 7, 1, 4), item("bone", 4, 1, 3), item("ink_sac", 5, 1, 3),
                      item("tropical_fish", 4, 1, 2), item("pufferfish", 2), item("lily_pad", 3, 1, 2), item("fishing_rod", 3), item("bucket", 1), item("prismarine_shard", 2, 1, 3, 1), item("emerald", 2, 1, 2, 1),
                      item("nautilus_shell", 1, quality=1)]),
    "hall": (4, 7, [item("emerald", 9, 1, 3, 1), item("bread", 9, 2, 4), item("iron_ingot", 8, 1, 4, 1), item("gold_ingot", 5, 1, 2, 1), item("book", 6, 1, 3), item("candle", 6, 1, 4), item("map", 4),
                    item("compass", 3), item("saddle", 2), item("name_tag", 2, quality=1), item("golden_apple", 1, quality=1), item("white_banner", 3), item("goat_horn", 1), item("cake", 2),
                    item("iron_chestplate", 1, quality=1)]),
}


POT = [item("wheat_seeds", 10, 2, 6), item("wheat", 10, 1, 5), item("potato", 7, 1, 3), item("carrot", 7, 1, 3), item("apple", 6, 1, 2), item("sugar", 5, 1, 3), item("clay_ball", 5, 1, 4),
       item("flower_pot", 3), item("string", 6, 1, 2), item("iron_nugget", 7, 1, 5), item("gold_nugget", 4, 1, 4), item("emerald", 5, 1, 2), item("brick", 4, 1, 3), item("amethyst_shard", 2, 1, 2),
       item("honey_bottle", 1), item("arms_up_pottery_sherd", 1), item("plenty_pottery_sherd", 1), item("angler_pottery_sherd", 1)]


def main(vanilla):
    known = {f[:-5] for f in os.listdir(os.path.join(vanilla, "worldgen/biome"))}
    ours = sorted(f[:-5] for f in os.listdir(os.path.join(PACK, "livingseasons/worldgen/biome")) if f[:-5] not in NOT_OURS)
    missing = [name for name in VANILLA if name not in known]
    if missing:
        raise SystemExit(f"not in the game: {missing}")
    write(PACK, "livingseasons/tags/worldgen/biome/has_village.json", {"values": ["minecraft:" + n for n in VANILLA] + ["livingseasons:" + n for n in ours]
          + [{"id": "biomesoplenty:" + n, "required": False} for n in PLENTY]})
    write(PACK, "livingseasons/worldgen/structure/village.json", {"type": "livingseasons:village", "biomes": "#livingseasons:has_village", "spawn_overrides": {}, "step": "surface_structures"})
    # The same places as the game's own villages, because other structures keep away from those by asking for the game's set.
    placement = json.load(open(os.path.join(vanilla, "worldgen/structure_set/villages.json")))["placement"]
    write(PACK, "livingseasons/worldgen/structure_set/villages.json", {"structures": [{"structure": "livingseasons:village", "weight": 1}], "placement": placement})
    write(PACK, "minecraft/tags/worldgen/structure/village.json", {"values": ["livingseasons:village"]})
    for name, (low, high, entries) in CHESTS.items():
        write(MOD, f"livingseasons/loot_table/chests/village/{name}.json", {"type": "minecraft:chest", "pools": [
            {"rolls": {"type": "minecraft:uniform", "min": low, "max": high}, "entries": entries}]})
    # A pot holds a single stack, so this table must never give more than one. Some are empty.
    write(MOD, "livingseasons/loot_table/pots/village.json", {"type": "minecraft:chest", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:empty", "weight": 12}] + POT}]})


if __name__ == "__main__":
    # The game's own data folder, data/minecraft from its jar.
    main(sys.argv[1])
