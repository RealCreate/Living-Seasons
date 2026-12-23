#!/usr/bin/env python3
"""Writes the data of our own End into the Living Worlds 2 pack: its noise, biomes, features and places.

    end.py <vanilla data/minecraft> <output pack> [more packs whose world preset gets this End too]

The shape of the islands is in Java (net.livingseasons.worldgen.end.EndLand), and so are the plants, trees and buildings.
The game's own files for the End stay as they are, because older worlds still use them. Only the world preset, which is read
when a world is made, points new worlds to the files from here. Runs after build_worldgen_v2.py and
biomes_bop.py, whose presets it changes.
"""
import copy
import json
import os
import sys

import build_worldgen as v1
from build_worldgen import NS

MC = "minecraft"
# The order is that of EndLand.Region.
LANDS = ["minecraft:end_highlands"] + [f"{NS}:{n}" for n in ("chorus_wilds", "starlit_meadows", "crystal_crags", "dragon_spires", "amber_grove", "drifting_isles")]


def particle(kind, chance):
    return {"particle": {"type": f"{MC}:{kind}"}, "probability": chance}


ENDERMAN = ("minecraft:enderman", 10, 1, 4)


def skyrays(weight):
    return [("livingseasons:skyray", weight, 1, 2)]


BIOMES = {
    "chorus_wilds": dict(fog="#2a1238", sky="#1a0a24", light="#5a4560", particles=[particle("witch", 0.0006), particle("crimson_spore", 0.004)],
                         mobs=[ENDERMAN], calm=skyrays(4)),
    "starlit_meadows": dict(fog="#10253a", sky="#081422", light="#4a5a6c", particles=[particle("end_rod", 0.0007)], mobs=[ENDERMAN], calm=skyrays(10)),
    "crystal_crags": dict(fog="#2b1d44", sky="#140c26", light="#55506c", particles=[particle("glow", 0.0008)],
                          mobs=[ENDERMAN, ("livingseasons:shardling", 4, 1, 3)], calm=[]),
    "dragon_spires": dict(fog="#1c0f16", sky="#0d0609", light="#4a3f46", particles=[particle("ash", 0.02), particle("portal", 0.003)],
                          mobs=[ENDERMAN, ("livingseasons:void_stalker", 3, 1, 1)], calm=[]),
    "amber_grove": dict(fog="#38220f", sky="#1c1006", light="#645040", particles=[particle("wax_on", 0.0012)],
                        mobs=[ENDERMAN, ("livingseasons:void_stalker", 1, 1, 1)], calm=skyrays(3)),
    "drifting_isles": dict(fog="#1d3440", sky="#0c1a22", light="#506068", particles=[particle("end_rod", 0.0012)], mobs=[ENDERMAN], calm=skyrays(12)),
}

# name: biomes, chunks between two of them, the least distance, and a number that keeps them apart from other places
PLACES = {
    "end_village": (["starlit_meadows", "amber_grove", "chorus_wilds"], 26, 9, 71830111),
    "star_observatory": (["starlit_meadows", "amber_grove", "crystal_crags"], 30, 10, 71830112),
    "dragon_bones": (["dragon_spires", "starlit_meadows", "chorus_wilds"], 24, 8, 71830113),
    "crystal_sanctum": (["crystal_crags"], 22, 8, 71830114),
    "dragon_nest": (["dragon_spires"], 14, 5, 71830115),
    "sky_ruins": (["drifting_isles", "crystal_crags", "chorus_wilds"], 20, 7, 71830116),
    "wayside_shrine": (list(BIOMES), 18, 6, 71830117),
}


def biome(b):
    def spawns(mobs):
        return [{"type": n, "count": hi if lo == hi else {"type": f"{MC}:uniform", "min_inclusive": lo, "max_inclusive": hi}, "weight": w} for n, w, lo, hi in mobs]
    groups = {"monster": spawns(b["mobs"])}
    if b["calm"]:
        groups["ambient"] = spawns(b["calm"])
    return {
        "attributes": {
            f"{MC}:gameplay/natural_mob_spawns": {"argument": {"spawn_costs": {}, "spawns_by_category": groups}, "modifier": "overlay"},
            f"{MC}:visual/fog_color": b["fog"],
            f"{MC}:visual/sky_color": b["sky"],
            f"{MC}:visual/ambient_light_color": b["light"],
            f"{MC}:visual/ambient_particles": {"argument": b["particles"], "modifier": "append"},
        },
        "carvers": [], "downfall": 0.5, "effects": {"water_color": "#3f76e4"},
        "features": [[f"{NS}:end_ground"], [], [], [], [f"{MC}:end_gateway_return"], [], [], [], [], [f"{NS}:end_garden"]],
        "has_precipitation": False, "temperature": 0.5,
    }


def noise_settings(vanilla):
    s = v1.load(vanilla, "worldgen/noise_settings/end.json")
    s.pop("debug_functions", None)
    s["noise"]["height"] = 256
    # The game's own shape moves into ours, which hands it on in the middle of the End.
    squeeze = s["noise_router"]["final_density"]["left"]
    cell = {"cell_size": 4, "mode": "interpolate_linear"}
    squeeze["input"] = {"type": f"{MC}:upscale", "input": {"type": f"{NS}:end_land", "part": "rock", "middle": copy.deepcopy(squeeze["input"])}, "x": cell, "y": cell, "z": cell}
    s["noise_router"]["temperature"] = {"type": f"{NS}:end_land", "part": "land", "middle": 0.0}
    v1.write(f"{NS}/worldgen/noise_settings/end.json", s)


def preset(pack):
    path = os.path.join(pack, "data/minecraft/worldgen/world_preset/normal.json")
    with open(path) as f:
        data = json.load(f)

    def point(name, t):
        return {"biome": name, "parameters": {"temperature": t, "humidity": 0.0, "continentalness": 0.0, "erosion": 0.0, "weirdness": 0.0, "depth": 0.0, "offset": 0.0}}
    biomes = [point("minecraft:the_end", -1.0)] + [point(n, round(i * 0.1, 1)) for i, n in enumerate(LANDS)]
    data["dimensions"]["minecraft:the_end"]["generator"].update(biome_source={"type": "minecraft:multi_noise", "biomes": biomes}, settings=f"{NS}:end")
    with open(path, "w") as f:
        json.dump(data, f)
        f.write("\n")


def main():
    vanilla, v1.ROOT = sys.argv[1], sys.argv[2]
    noise_settings(vanilla)
    for pack in sys.argv[2:]:
        preset(pack)
    for name, b in BIOMES.items():
        v1.write(f"{NS}/worldgen/biome/{name}.json", biome(b))
    for name in ("end_ground", "end_garden"):
        v1.write(f"{NS}/worldgen/feature/{name}.json", {"type": f"{NS}:{name}"})
        v1.write(f"{NS}/worldgen/placed_feature/{name}.json", {"feature": f"{NS}:{name}", "placement": []})
    v1.write("minecraft/tags/worldgen/biome/is_end.json", {"replace": False, "values": LANDS[1:]})
    v1.write("minecraft/tags/worldgen/biome/has_structure/end_city.json", {"replace": False, "values": [f"{NS}:starlit_meadows", f"{NS}:chorus_wilds"]})
    for name, (biomes, spacing, separation, salt) in PLACES.items():
        v1.write(f"{NS}/tags/worldgen/biome/has_structure/{name}.json", {"values": [f"{NS}:{b}" for b in biomes]})
        v1.write(f"{NS}/worldgen/structure/{name}.json", {
            "type": f"{NS}:end_place", "place": name, "biomes": f"#{NS}:has_structure/{name}", "spawn_overrides": {}, "step": "surface_structures"})
        v1.write(f"{NS}/worldgen/structure_set/{name}.json", {
            "structures": [{"structure": f"{NS}:{name}", "weight": 1}],
            "placement": {"type": "minecraft:random_spread", "spacing": spacing, "separation": separation, "salt": salt}})
    v1.write(f"{NS}/tags/worldgen/structure/end_places.json", {"values": [f"{NS}:{n}" for n in PLACES] + ["minecraft:end_city"]})
    v1.check_feature_order(vanilla)


if __name__ == "__main__":
    main()
