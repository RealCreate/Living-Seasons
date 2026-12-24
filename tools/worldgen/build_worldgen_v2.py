#!/usr/bin/env python3
"""Builds the Living Worlds 2 data pack for one Minecraft version group. See build_all.sh for how it is run.

    build_worldgen_v2.py <vanilla data/minecraft> <biome_parameters/overworld.json> <output pack> <data format>

Worlds created with 1.2.0 keep the older living_worlds pack, which build_worldgen.py wrote. That pack is frozen.
"""
import copy
import json
import os
import shutil
import sys

import biomes_v2 as b2
import build_worldgen as v1
import nether
import terrain_v2 as t2
from build_worldgen import NS, ref, walk

MIN_Y = -64
HEIGHT = 576                    # up to y 511
WG = "worldgen/density_function/overworld/"
V2 = f"{NS}/{WG}v2/"

def move_top(node):
    """Vanilla fades terrain to air just under its build limit and stops its depth gradient at y 320. Do both at our limit."""
    top = MIN_Y + HEIGHT
    if node.get("from_value") == 1.5 and node.get("to_value") == -1.5:
        node["to_coordinate" if "to_coordinate" in node else "to_y"] = top
        node["to_value"] = 1.5 - 3.0 * (top - MIN_Y) / 384
    if node.get("type") == "minecraft:gradient" and node.get("from_coordinate") == 240 and node.get("to_coordinate") == 256:
        node["from_coordinate"], node["to_coordinate"] = top - 40, top - 16
    if node.get("type") == "minecraft:y_clamped_gradient" and node.get("from_y") == 240 and node.get("to_y") == 256:
        node["from_y"], node["to_y"] = top - 40, top - 16

def terrain(vanilla):
    load, write, write_df, arg = v1.load, v1.write, v1.write_df, v1.arg
    dim = load(vanilla, "dimension_type/overworld.json")
    dim["height"] = dim["logical_height"] = HEIGHT
    write("minecraft/dimension_type/overworld.json", dim)

    for name, (octave, amplitudes) in t2.NOISES.items():
        v1.write_noise(f"{NS}/worldgen/noise/{name}.json", octave, amplitudes)

    # Vanilla's continents, erosion and valley lines, stretched so continents, ranges and valleys are larger.
    stretched = {}
    for name in ("continents", "erosion", "ridges"):
        df = load(vanilla, WG + name + ".json")
        inner = arg(df, "input", "argument")
        vanilla_scale = inner["xz_scale"]
        inner["xz_scale"] = {"continents": t2.CONTINENT_SCALE, "erosion": t2.EROSION_SCALE, "ridges": t2.VALLEY_SCALE}[name]
        # Vanilla wobbles these noises by a fixed amount, which would turn ragged when they are stretched. Shrink it too.
        for shift in ("shift_x", "shift_z"):
            wobble = t2.mul(round(inner["xz_scale"] / vanilla_scale, 3), inner[shift])
            inner[shift] = v1.old_df(wobble) if v1.OLD else wobble
        stretched[name] = df
        if name == "ridges":
            v1.write(V2 + "ridges_raw.json", df)
        else:
            v1.write(f"minecraft/{WG}{name}.json", df)

    # The land height, inside vanilla's blending with chunks from older versions.
    found = []
    def reshape(node):
        first = node.get("argument1", node.get("left"))
        if node.get("type") == "minecraft:add" and isinstance(first, float) and abs(first + 0.50375) < 1e-6:
            found.append(node)
            return ref("overworld/v2/offset")
    offset = walk(load(vanilla, WG + "offset.json"), reshape)
    assert len(found) == 1, "vanilla offset changed shape"
    write(f"minecraft/{WG}offset.json", offset)
    write_df(V2 + "offset_vanilla.json", {"type": "minecraft:cache", "input": found[0]})
    ns = load(vanilla, "worldgen/noise_settings/overworld.json")
    ns["noise"]["min_y"], ns["noise"]["height"] = MIN_Y, HEIGHT

    zones = climate(vanilla, ns)
    fns = t2.functions(None)
    fns["temperature_zones"] = zones
    for name, value in t2.SETTINGS.items():
        write(V2 + f"setting/{name}.json", value)
    for name, df in fns.items():
        write_df(V2 + name + ".json", df)
    for name, df in t2.gentle_functions(stretched["continents"], stretched["ridges"]).items():
        write_df(V2 + f"gentle/{name}.json", df)
    for name, df in t2.river_functions().items():
        write_df(V2 + f"rivers/{name}.json", df)
    for name, df in t2.peak_functions().items():
        write_df(V2 + f"peaks/{name}.json", df)
    for name, df in t2.relief_functions().items():
        write_df(V2 + f"relief/{name}.json", df)
    write_df(f"minecraft/{WG}ridges.json", {"type": "minecraft:cache", "input": ref("overworld/v2/ridges")})

    # Biomes read the altitude-aware climate; terrain keeps reading the plain noises.
    router = ns["noise_router"]
    router["temperature"] = ref("overworld/v2/temperature")
    router["erosion"] = ref("overworld/v2/erosion")
    router["ridges"] = ref("overworld/v2/weirdness")

    # How closely the ground follows the land height. Vanilla lets go of it in hilly land, which tears tall mountains
    # into loose pieces and fills river valleys, so there is a lower limit, and a higher one along the rivers.
    factor = load(vanilla, WG + "factor.json")
    write_df(V2 + "factor_vanilla.json", factor["argument" if v1.OLD else "input"])
    write_df(f"minecraft/{WG}factor.json", t2.cache(t2.volcano("firmness", t2.high(ref("overworld/v2/factor_vanilla"), t2.spline(
        ref("overworld/v2/valley"), (0.0, 7.0), (0.05, 6.5), (0.16, 4.5))))))

    jag = load(vanilla, WG + "jaggedness.json")
    if v1.OLD:
        jag = {"type": "minecraft:mul", "argument1": 0.25, "argument2": jag}
    else:
        jag["input"] = {"type": "minecraft:mul", "left": 0.25, "right": jag["input"]}
        jag = t2.volcano("jaggedness", jag)
    write(f"minecraft/{WG}jaggedness.json", jag)

    write(f"minecraft/{WG}depth.json", walk(load(vanilla, WG + "depth.json"), move_top))
    for name in ("final_density", "preliminary_surface_level"):
        df = walk(router[name] if v1.OLD else load(vanilla, WG + name + ".json"), move_top)
        if name == "preliminary_surface_level":
            df["upper_bound"]["max"] = float(MIN_Y + HEIGHT - 1)
        else:
            df = walk(df, bigger_caves)
        if v1.OLD:
            router[name] = df
        else:
            write(f"minecraft/{WG}{name}.json", df)
    b2.surface(vanilla, ns)
    write("minecraft/worldgen/noise_settings/overworld.json", ns)

def bigger_caves(node):
    v1.bigger_caves(node)
    for a, b in (("left", "right"), ("right", "left"), ("argument1", "argument2"), ("argument2", "argument1")):
        if isinstance(node.get(a), dict) and node[a].get("noise") == "minecraft:cave_cheese" and node.get(b) == v1.CHEESE_BIAS:
            node[b] = ref("overworld/v2/setting/cave_bias")

def climate(vanilla, ns):
    """Broad climate zones in order (cold, cool, temperate, warm, hot) with short changes between them."""
    router = ns["noise_router"]
    temp = router["temperature"] if v1.OLD else v1.load(vanilla, WG + "temperature.json")
    temp["xz_scale"] = v1.TEMPERATURE_SCALE
    v1.write(V2 + "temperature_raw.json", temp)
    if v1.OLD:
        router["vegetation"]["xz_scale"] = v1.HUMIDITY_SCALE
    else:
        veg = v1.load(vanilla, WG + "vegetation.json")
        veg["xz_scale"] = v1.HUMIDITY_SCALE
        v1.write(f"minecraft/{WG}vegetation.json", veg)
    points, b = [], v1.TEMPERATURE_BANDS
    for i, edge in enumerate(b):
        points.append({"location": edge, "value": edge, "derivative": 0.6 if i in (0, len(b) - 1) else v1.BAND_EDGE_SLOPE})
        if i < len(b) - 1:
            mid = (edge + b[i + 1]) / 2
            points.append({"location": mid, "value": mid, "derivative": v1.BAND_CENTER_SLOPE})
    return {"type": "minecraft:spline", "spline": {"coordinate": ref("overworld/v2/temperature_raw"), "points": points}}

def main():
    vanilla, report, out, pack_format = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4])
    v1.ROOT = out
    v1.COLUMN_CACHE = True
    v1.OLD = not os.path.isdir(os.path.join(vanilla, "worldgen/feature"))
    if os.path.isdir(os.path.join(out, "data")):
        shutil.rmtree(os.path.join(out, "data"))
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"description": "Living Worlds 2: great mountain ranges, river valleys, new forests and giant trees",
                            "min_format": [pack_format, 0], "max_format": [pack_format, 0]}}, f, indent=1)
    terrain(vanilla)
    v1.features()               # only its cave floors are used; the rest is removed below
    drop_old_features()
    b2.features(vanilla)
    b2.biomes(vanilla)
    b2.placement(vanilla, report)
    b2.giants()
    b2.tags(vanilla)
    if not v1.OLD:
        nether.build(vanilla)
    v1.check_feature_order(vanilla)

def drop_old_features():
    """build_worldgen.py writes the trees and boulders of 1.2.0 along with the cave floors. Keep the caves."""
    for folder in ("feature", "configured_feature", "placed_feature"):
        path = os.path.join(v1.ROOT, "data", NS, "worldgen", folder)
        for fn in os.listdir(path) if os.path.isdir(path) else []:
            if not fn.startswith(("fungal_", "frost_", "underground_")):
                os.remove(os.path.join(path, fn))

if __name__ == "__main__":
    main()
