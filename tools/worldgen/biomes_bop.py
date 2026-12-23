#!/usr/bin/env python3
"""Builds the add-on pack that gives the biomes of Biomes O' Plenty a place in Living Worlds 2.

    biomes_bop.py <vanilla data/minecraft> <biome_parameters/overworld.json> <output pack> <data format>

The pack only names Biomes O' Plenty's biomes; the mod itself has to be installed, and nothing of it is in here. Left alone it
adds its biomes through TerraBlender, which cuts the world into patches that each have their own biome map, so two climates
can meet at a patch's edge. Here they take turns with ours on one map: every step of temperature, humidity and height that
changes the biome is a step of our own climate, and a valley has ours on one side and theirs on the other.
"""
import json
import os
import shutil
import sys

import biomes_v2 as b2
import build_worldgen as v1

BOP = "biomesoplenty:"

# Laid out like the tables in biomes_v2.py: rows run from frozen to hot, columns from dry to wet.
# Neighbouring cells often share a biome: each border between cells is a border in the world.
FLAT_A = """
cold_desert  snowy_fir_clearing    snowy_coniferous_forest  snowy_coniferous_forest  muskeg
tundra       field                 field                    seasonal_forest          seasonal_forest
prairie      prairie               orchard                  woodland                 wetland
scrubland    mediterranean_forest  mediterranean_forest     subtropics               rainforest
dryland      dryland               lush_desert              lush_savanna             fungal_jungle
"""
FLAT_B = """
cold_desert  cold_desert     auroral_garden    auroral_garden       snowy_maple_woods
dead_forest  pumpkin_patch   maple_woods       coniferous_forest    coniferous_forest
pasture      lavender_field  overgrown_greens  old_growth_woodland  mystic_grove
shrubland    lush_savanna    tropics           tropics              floodplain
wasteland    wasteland       volcanic_plains   lush_desert          tropics
"""
HILLY_A = """
cold_desert      snowy_fir_clearing  snowblossom_grove     snowblossom_grove  snowy_coniferous_forest
moor             moor                forested_field        fir_clearing       ominous_woods
rocky_shrubland  highland            highland              woodland           jade_cliffs
scrubland        scrubland           mediterranean_forest  rocky_rainforest   rainforest
dryland          wasteland_steppe    lush_desert           lush_savanna       rainforest
"""
HILLY_B = """
snowy_fir_clearing      wintry_origin_valley  wintry_origin_valley  auroral_garden     snowy_maple_woods
old_growth_dead_forest  hot_springs           maple_woods           coniferous_forest  coniferous_forest
highland                origin_valley         redwood_forest        redwood_forest     redwood_forest
rocky_shrubland         lush_savanna          tropics               jade_cliffs        rocky_rainforest
wasteland               volcano               volcanic_plains       lush_desert        tropics
"""
# (inland, hilly) -> table
TABLES = {(0, 0): b2.rows(FLAT_A), (1, 0): b2.rows(FLAT_B), (0, 1): b2.rows(HILLY_A), (1, 1): b2.rows(HILLY_B)}

def lowland(p):
    """Biomes O' Plenty has one side of each valley: the one above the line near the coast, the one below it inland."""
    continent, hilly, side, t, h = b2.situation(p)
    inland = int(continent > 0)
    return BOP + TABLES[inland, hilly][t][h] if side != inland else b2.pick(p)

def swamp(p):
    _, _, side, t, h = b2.situation(p)
    if side:
        return b2.swamp(p)
    return BOP + ("bog" if t < 2 else "marsh") if h < 2 else b2.swamp(p)

def mangroves(p):
    return BOP + "bayou" if b2.situation(p)[2] else "minecraft:mangrove_swamp"

def beach(p):
    _, _, side, t, _ = b2.situation(p)
    if side:
        return BOP + ("gravel_beach" if t < 2 else "dune_beach")
    return b2.ref("palm_beach") if t > 2 else "minecraft:beach"

def windy(p):
    return "minecraft:windswept_hills" if b2.situation(p)[2] == 0 else BOP + "crag"

OTHER = {"swamp": swamp, "mangrove_swamp": mangroves, "beach": beach, "windswept_hills": windy}
CAVES = [
    (BOP + "glowing_grotto", dict(temperature=[-0.15, 0.55], humidity=[-0.3, 0.1], weirdness=[0.4, 0.9])),
    (BOP + "spider_nest", dict(temperature=[-0.45, 0.55], humidity=[-0.6, -0.3], weirdness=[-0.85, -0.5])),
]

def main():
    vanilla, report, out, pack_format = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4])
    v1.ROOT, v1.OLD = out, False
    if os.path.isdir(os.path.join(out, "data")):
        shutil.rmtree(os.path.join(out, "data"))
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"description": "Living Worlds 2 with the biomes of Biomes O' Plenty",
                            "min_format": [pack_format, 0], "max_format": [pack_format, 0]}}, f, indent=1)
    b2.placement(vanilla, report, lowland, OTHER, CAVES, BOP + "volcanic_plains")

if __name__ == "__main__":
    main()
