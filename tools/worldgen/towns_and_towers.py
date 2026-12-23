#!/usr/bin/env python3
"""Builds the add-on pack that gives our biomes villages and outposts of Towns and Towers.

    towns_and_towers.py <pack of Living Worlds 2> <output pack>

Towns and Towers lists the biomes of each of its villages by name, so it leaves every biome it has never heard of empty.
This pack only adds our biomes to those lists; the mod itself has to be installed, and nothing of it is in here. New worlds
only: more villages would also mean other roads in a world that exists.
"""
import json
import os
import shutil
import sys

# Village -> (its outpost, our biomes that suit it). A biome may have more than one kind.
KINDS = {
    "village_forest_ruins": ("pillager_outpost_forest", "beech_forest bluebell_wood elder_grove cloudwood"),
    "village_birch_forest_romanian": ("pillager_outpost_birch_forest", "birch_taiga aspen_glade"),
    "village_flower_forest_japanese": ("pillager_outpost_flower_forest", "sakura_valley bamboo_highlands blossom_heights"),
    "village_meadow_swiss": ("pillager_outpost_meadow", "alpine_meadow poppy_meadows"),
    "village_sunflower_plains_farm": ("pillager_outpost_sunflower_plains", "golden_steppe chalk_downs poppy_meadows"),
    "village_old_growth_taiga_polish": ("pillager_outpost_old_growth_taiga", "redwood_forest highland_taiga larch_forest"),
    "village_snowy_taiga_viking": ("pillager_outpost_snowy_taiga", "frost_fir_forest red_tundra"),
    "village_snowy_slopes_inn": ("pillager_outpost_snowy_slopes", "frozen_spires"),
    "village_grove_villager_outpost": ("pillager_outpost_grove", "frost_fir_forest"),
    "village_swamp_boat": ("pillager_outpost_swamp", "cypress_swamp willow_marsh peat_bog"),
    "village_jungle_tribal": ("pillager_outpost_jungle", "kapok_jungle karst_jungle cloud_forest"),
    "village_sparse_jungle_polynesian": ("pillager_outpost_sparse_jungle", "palm_grove palm_beach"),
    "village_savanna_plateau_ramshackled": ("pillager_outpost_savanna_plateau", "baobab_savanna volcanic_fields"),
    "village_badlands_pueblo": ("pillager_outpost_badlands", "red_canyons painted_dunes"),
    "village_wooded_badlands_tipi": ("pillager_outpost_wooded_badlands", "red_canyons"),
    "village_mushroom_fields_fantasy": ("pillager_outpost_mushroom_fields", "mushroom_woods moonglow_grove amethyst_vale"),
    # The mod's extra villages, which no biome of the game itself gets.
    "exclusives/village_swedish": ("exclusives/pillager_outpost_swedish", "maple_woods granite_shield"),
    "exclusives/village_rustic": ("exclusives/pillager_outpost_rustic", "maple_woods beech_forest"),
    "exclusives/village_tudor": ("exclusives/pillager_outpost_tudor", "heather_moor chalk_downs"),
    "exclusives/village_mediterranean": ("exclusives/pillager_outpost_mediterranean", "olive_grove stone_pine_hills lavender_fields"),
    "exclusives/village_iberian": ("exclusives/pillager_outpost_iberian", "cypress_hills"),
    "exclusives/village_nilotic": ("exclusives/pillager_outpost_nilotic", "palm_grove"),
    "exclusives/village_oriental": ("exclusives/pillager_outpost_oriental", "painted_dunes salt_flats"),
}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=1)


def main(terrain, out):
    ours = {f[:-5] for f in os.listdir(f"{terrain}/data/livingseasons/worldgen/biome")}
    shutil.rmtree(out, ignore_errors=True)
    meta = json.load(open(f"{terrain}/pack.mcmeta"))
    meta["pack"]["description"] = "Villages and outposts of Towns and Towers in the biomes of Living Worlds 2"
    write(f"{out}/pack.mcmeta", meta)
    for village, (outpost, biomes) in KINDS.items():
        unknown = set(biomes.split()) - ours
        if unknown:
            raise SystemExit(f"{village}: no such biome {unknown}")
        for name in (village, outpost):
            write(f"{out}/data/towns_and_towers/tags/worldgen/biome/has_structure/{name}.json",
                  {"replace": False, "values": [f"livingseasons:{b}" for b in sorted(biomes.split())]})
    print("no village:", " ".join(sorted(ours - {b for _, bs in KINDS.values() for b in bs.split()})))


if __name__ == "__main__":
    main(*sys.argv[1:])
