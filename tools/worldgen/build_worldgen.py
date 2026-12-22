#!/usr/bin/env python3
"""Builds the Living Worlds data pack (src/main/resources/resourcepacks/living_worlds).

The pack is generated from vanilla's own 26.4.1 world generation files so it stays close to
vanilla and is easy to regenerate after a Minecraft update:

    python3 tools/worldgen/build_worldgen.py <vanilla data dir> <biome_parameters/overworld.json>

<vanilla data dir> is the `data/minecraft` folder of the Minecraft jar. The biome parameter file
comes from the vanilla data generator:
    java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar --reports

Everything here is plain data (density functions, biomes, features, tags), so terrain generation
runs on vanilla's own multithreaded, cached chunk pipeline with no extra Java code per block.
"""
import copy
import json
import os
import shutil
import sys

NS = "livingseasons"
ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "compat", "26.4", "main", "resources", "resourcepacks", "living_worlds")

# World height: vanilla is -64..319. Tall mountains need room, so the top moves to 383.
MIN_Y = -64
HEIGHT = 448
TOP_SLIDE = (352, 380)          # vanilla slides terrain to air between y 240 and 256

# Mountains: everything above roughly y 100 is stretched upwards.
TALL_START = -0.22              # offset value for about y 100
TALL_GAIN = 1.5                # how much extra height above that

JAGGED_GAIN = 1.5              # sharper, higher peaks on top of the stretched mountains

# Rivers.
RIVER_DEAD_BAND = 0.015         # flat valley floor in ridge noise units
RIVER_FLOOR = -0.535            # offset of a river bed, just under sea level
RIVER_WALL = 12.0                # how steeply the valley walls climb out of the river
RIVER_WIDTH_MIN = 0.6            # 1.0 = vanilla width, lower = wider
RIVER_GATE = 0.0                # river noise below this: no river in that valley
RIVER_GATE_LIFT = 0.12          # how far such valleys are lifted out of river range

# Climate: lower scale = bigger biomes (vanilla 0.25).
TEMPERATURE_SCALE = 0.14
HUMIDITY_SCALE = 0.16
# Temperature terraces: values linger in the middle of each vanilla temperature band (slope 0.35) and cross the
# band edges quickly (slope 2). Biomes still go cold, cool, temperate, warm, hot in order, but each climate zone
# is broad and the change to the next one is short and clear.
TEMPERATURE_BANDS = [-1.0, -0.45, -0.15, 0.2, 0.55, 1.0]
BAND_CENTER_SLOPE = 0.35
BAND_EDGE_SLOPE = 2.0

# Caves: lower is bigger.
CHEESE_BIAS = 0.2               # vanilla 0.27
CAVE_LAYER_GAIN = 3.2           # vanilla 4.0

def ref(name):
    return f"{NS}:{name}"

def write(path, data):
    full = os.path.join(ROOT, "data", path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w") as f:
        json.dump(data, f, indent=1 if not path.endswith("world_preset/normal.json") else None)
        f.write("\n")

def load(vanilla, path):
    with open(os.path.join(vanilla, path)) as f:
        return json.load(f)

def walk(node, fn):
    """Applies fn to every dict in a JSON tree, depth first. fn may return a replacement."""
    if isinstance(node, dict):
        for k in list(node):
            node[k] = walk(node[k], fn)
        out = fn(node)
        return node if out is None else out
    if isinstance(node, list):
        return [walk(x, fn) for x in node]
    return node

# Minecraft 26.1 and 26.2 use the older worldgen file format: density functions take argument/argument1/argument2,
# the noise router and surface rules sit inside noise_settings, and configured features live in
# worldgen/configured_feature with a "config" object and block states as {"Name": ...}. Everything below is written
# in the 26.3+ format and translated on write when OLD is set, so every version gets the same settings.
OLD = False
# Set by build_worldgen_v2.py: also cache outside of chunk generation on 26.1 and 26.2, see ColumnCache.java there.
COLUMN_CACHE = False

def old_df(n):
    if not isinstance(n, dict) or "argument" in n or "argument1" in n:
        return n
    t = n.get("type")
    if t in ("minecraft:add", "minecraft:mul", "minecraft:min", "minecraft:max"):
        return {"type": t, "argument1": old_df(n["left"]), "argument2": old_df(n["right"])}
    if t == "minecraft:cache":
        inner = old_df(n["input"])
        if COLUMN_CACHE:
            inner = {"type": f"{NS}:column_cache", "argument": inner}
        return {"type": "minecraft:flat_cache", "argument": inner}
    if t == "minecraft:abs":
        return {"type": t, "argument": old_df(n["input"])}
    if t == "minecraft:clamp" and isinstance(n["input"], str):
        # The old clamp only takes an inline function, not a reference: wrap it in "0 + ref".
        return {**n, "input": {"type": "minecraft:add", "argument1": 0.0, "argument2": n["input"]}}
    if t == "minecraft:noise" and "shift_x" in n:
        return {**n, "type": "minecraft:shifted_noise", "shift_y": 0.0}
    return {k: old_df(v) if isinstance(v, dict) else v for k, v in n.items()}

def write_noise(path, first_octave, amplitudes):
    if OLD:
        write(path, {"firstOctave": first_octave, "amplitudes": amplitudes})
    else:
        write(path, {"base_octave": first_octave, "octave_count": len(amplitudes),
                     "amplitude_modifiers": amplitudes, "base_amplitude": 1.0})

def write_df(path, data):
    write(path, old_df(data) if OLD else data)

def arg(node, new_key, old_key):
    return node[old_key] if OLD else node[new_key]

def move_top_slide(node):
    if node.get("type") == "minecraft:gradient" and node.get("from_coordinate") == 240 and node.get("to_coordinate") == 256:
        node["from_coordinate"], node["to_coordinate"] = TOP_SLIDE
    if node.get("type") == "minecraft:y_clamped_gradient" and node.get("from_y") == 240 and node.get("to_y") == 256:
        node["from_y"], node["to_y"] = TOP_SLIDE

# ---------------------------------------------------------------- terrain

def terrain(vanilla):
    wg = "worldgen/density_function/overworld/"
    dim = load(vanilla, "dimension_type/overworld.json")
    dim["height"] = HEIGHT
    dim["logical_height"] = HEIGHT
    write("minecraft/dimension_type/overworld.json", dim)

    ns = load(vanilla, "worldgen/noise_settings/overworld.json")
    ns["noise"]["min_y"], ns["noise"]["height"] = MIN_Y, HEIGHT

    # Ridges: a flat dead band around 0 widens every valley, and a slow noise makes some
    # rivers much wider than others. Biome placement reads the same function, so river
    # biomes follow the carved channels exactly.
    write_noise(f"{NS}/worldgen/noise/river_width.json", -10, [1.0, 1.0, 0.5])
    raw = arg(load(vanilla, wg + "ridges.json"), "input", "argument")
    write_df(f"{NS}/{wg}ridges_raw.json", {"type": "minecraft:cache", "input": raw})
    # One slow noise decides both whether a valley carries a river and how wide it is:
    # below RIVER_GATE the valley is lifted away (no river), above it rivers get wider.
    noise = {"type": "minecraft:noise", "noise": ref("river_width"), "xz_scale": 1.0, "y_scale": 0.0}
    write_df(f"{NS}/{wg}river_noise.json", {"type": "minecraft:cache", "input": noise})
    n = ref("overworld/river_noise")
    width = {"type": "minecraft:add", "left": 1.0, "right": {"type": "minecraft:mul", "left": -(1 - RIVER_WIDTH_MIN), "right": {
        "type": "minecraft:clamp", "min": 0.0, "max": 1.0, "input": {"type": "minecraft:mul", "left": 1.6, "right": n}}}}
    gate = {"type": "minecraft:clamp", "min": 0.0, "max": RIVER_GATE_LIFT, "input": {
        "type": "minecraft:mul", "left": -0.5, "right": {"type": "minecraft:add", "left": n, "right": -RIVER_GATE}}}
    banded = {"type": "minecraft:mul", "right": width, "left": {
        "type": "minecraft:add", "left": ref("overworld/ridges_raw"), "right": {
            "type": "minecraft:mul", "left": -1.0, "right": {
                "type": "minecraft:clamp", "input": ref("overworld/ridges_raw"),
                "min": -RIVER_DEAD_BAND, "max": RIVER_DEAD_BAND}}}}
    write_df(f"{NS}/{wg}ridges_banded.json", {"type": "minecraft:cache", "input": banded})
    rb = ref("overworld/ridges_banded")
    write_df(f"minecraft/{wg}ridges.json", {"type": "minecraft:cache", "input": {
        "type": "minecraft:range_choice", "input": rb, "min_inclusive": 0.0, "max_exclusive": 1000000.0,
        "when_in_range": {"type": "minecraft:add", "left": rb, "right": gate},
        "when_out_of_range": {"type": "minecraft:add", "left": rb, "right": {"type": "minecraft:mul", "left": -1.0, "right": gate}}}})

    # Offset: vanilla's terrain height (the "-0.50375 + spline" term, inside vanilla's chunk blending),
    # then taller mountains, then rivers cut through.
    v = ref("overworld/offset_vanilla")
    tall = {"type": "minecraft:add", "left": v, "right": {"type": "minecraft:mul", "left": TALL_GAIN, "right": {
        "type": "minecraft:max", "left": 0.0, "right": {"type": "minecraft:add", "left": v, "right": -TALL_START}}}}
    carve = {"type": "minecraft:add", "left": RIVER_FLOOR, "right": {
        "type": "minecraft:mul", "left": RIVER_WALL, "right": {"type": "minecraft:abs", "input": "minecraft:overworld/ridges"}}}
    shaped = old_df({"type": "minecraft:min", "left": tall, "right": carve}) if OLD else {"type": "minecraft:min", "left": tall, "right": carve}
    found = []
    def reshape(node):
        first = node.get("argument1", node.get("left"))
        if node.get("type") == "minecraft:add" and isinstance(first, float) and abs(first + 0.50375) < 1e-6:
            found.append(node)
            return shaped
    offset = walk(load(vanilla, wg + "offset.json"), reshape)
    assert len(found) == 1, "vanilla offset changed shape"
    write_df(f"{NS}/{wg}offset_vanilla.json", {"type": "minecraft:cache", "input": found[0]})
    write(f"minecraft/{wg}offset.json", offset)

    climate(vanilla, ns)

    jag = load(vanilla, wg + "jaggedness.json")
    if OLD:
        jag = {"type": "minecraft:mul", "argument1": JAGGED_GAIN, "argument2": jag}
    else:
        jag["input"] = {"type": "minecraft:mul", "left": JAGGED_GAIN, "right": jag["input"]}
    write(f"minecraft/{wg}jaggedness.json", jag)

    # Taller world: move the top slide and the surface search limit up.
    for name in ("final_density", "preliminary_surface_level"):
        df = walk(ns["noise_router"][name] if OLD else load(vanilla, wg + name + ".json"), move_top_slide)
        if name == "preliminary_surface_level":
            df["upper_bound"]["max"] = float(MIN_Y + HEIGHT - 1)
        else:
            df = walk(df, bigger_caves)
        if OLD:
            ns["noise_router"][name] = df
        else:
            write(f"minecraft/{wg}{name}.json", df)
    if OLD:
        ns["surface_rule"] = walk(ns["surface_rule"], surface_like_adder())
    write("minecraft/worldgen/noise_settings/overworld.json", ns)

def climate(vanilla, ns):
    wg = "worldgen/density_function/overworld/"
    temp = ns["noise_router"]["temperature"] if OLD else load(vanilla, wg + "temperature.json")
    temp["xz_scale"] = TEMPERATURE_SCALE
    write(f"{NS}/{wg}temperature_raw.json", temp)
    points = []
    b = TEMPERATURE_BANDS
    for i, edge in enumerate(b):
        slope = 0.6 if i in (0, len(b) - 1) else BAND_EDGE_SLOPE
        points.append({"location": edge, "value": edge, "derivative": slope})
        if i < len(b) - 1:
            mid = (edge + b[i + 1]) / 2
            points.append({"location": mid, "value": mid, "derivative": BAND_CENTER_SLOPE})
    spline = {"type": "minecraft:spline", "spline": {"coordinate": ref("overworld/temperature_raw"), "points": points}}
    if OLD:
        ns["noise_router"]["temperature"] = spline
        ns["noise_router"]["vegetation"]["xz_scale"] = HUMIDITY_SCALE
    else:
        write(f"minecraft/{wg}temperature.json", spline)
        veg = load(vanilla, wg + "vegetation.json")
        veg["xz_scale"] = HUMIDITY_SCALE
        write(f"minecraft/{wg}vegetation.json", veg)

def bigger_caves(node):
    l, r = ("argument1", "argument2") if "argument1" in node else ("left", "right")
    if node.get("type") == "minecraft:add" and isinstance(node.get(l), dict) and node[l].get("noise") == "minecraft:cave_cheese" \
            and node.get(r) == 0.27:
        node[r] = CHEESE_BIAS
    if node.get("type") == "minecraft:add" and isinstance(node.get(r), dict) and node[r].get("noise") == "minecraft:cave_cheese" \
            and node.get(l) == 0.27:
        node[l] = CHEESE_BIAS
    for a, b in ((l, r), (r, l)):
        if node.get("type") == "minecraft:mul" and node.get(a) == 4.0 and isinstance(node.get(b), dict) \
                and node[b].get("type") == "minecraft:square":
            node[a] = CAVE_LAYER_GAIN

# ---------------------------------------------------------------- trees and features

def tree(trunk, leaves, trunk_placer, foliage_placer, size, decorators=()):
    return {"type": "minecraft:tree", "below_trunk_provider": "minecraft:soil_beneath_tree",
            "decorators": list(decorators), "foliage_placer": foliage_placer,
            "foliage_provider": {"id": leaves, "properties": {"distance": "7", "persistent": "false", "waterlogged": "false"}},
            "ignore_vines": True, "minimum_size": size, "trunk_placer": trunk_placer,
            "trunk_provider": {"id": trunk, "properties": {"axis": "y"}}}

def uniform(a, b):
    return {"type": "minecraft:uniform", "min_inclusive": a, "max_inclusive": b}

def block(state):
    """An inline feature placing one block; works on every version, unlike some vanilla feature ids."""
    return {"type": "minecraft:simple_block", "to_place": {"id": state}}

def checked(feature, sapling):
    return {"feature": feature, "placement": [{"type": "minecraft:block_predicate_filter",
            "predicate": {"type": "minecraft:would_survive", "state": {"Name": sapling} if OLD else sapling}}]}

def surface_trees(feature, count, extra_chance=0.1, extra=1):
    return {"feature": feature, "placement": [
        {"type": "minecraft:count", "count": {"type": "minecraft:weighted_list", "distribution": [
            {"data": count, "weight": int(round((1 - extra_chance) * 100))},
            {"data": count + extra, "weight": int(round(extra_chance * 100))}]}},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
        {"type": "minecraft:biome"}]}

def rare_trees(feature, chance):
    return {"feature": feature, "placement": [
        {"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]}

def boulders(feature, chance):
    return {"feature": feature, "placement": [
        {"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]}

def cave_floor(feature, count):
    return {"feature": feature, "placement": [
        {"type": "minecraft:count", "count": count}, {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
            "min_inclusive": {"above_bottom": 0}, "max_inclusive": {"absolute": 256}}},
        {"type": "minecraft:environment_scan", "direction_of_search": "down", "max_steps": 12,
            "allowed_search_condition": {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"},
            "target_condition": {"type": "minecraft:solid"}},
        {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": 1} if OLD else
        {"type": "minecraft:offset", "x": 0, "y": 1, "z": 0}, {"type": "minecraft:biome"}]}

def old_feature(cf):
    """Translates a configured feature (or a placed-feature holder around one) to the 26.1/26.2 format."""
    if isinstance(cf, str):
        return cf
    if "placement" in cf and "feature" in cf:
        return {"feature": old_feature(cf["feature"]), "placement": cf["placement"]}
    def state(v):
        if isinstance(v, str):
            return {"Name": v}
        out = {"Name": v["id"]}
        if v.get("properties"):
            out["Properties"] = v["properties"]
        return out
    def provider(v):
        if v == "minecraft:soil_beneath_tree":
            return {"type": "minecraft:rule_based_state_provider", "rules": [{"if_true": {"type": "minecraft:not", "predicate": {
                "type": "minecraft:matching_block_tag", "tag": "minecraft:cannot_replace_below_tree_trunk"}},
                "then": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:dirt"}}}]}
        if v == "minecraft:podzol_beneath_tree":
            return {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:podzol", "Properties": {"snowy": "false"}}}
        return {"type": "minecraft:simple_state_provider", "state": state(v)}
    config = {}
    for k, v in cf.items():
        if k == "type":
            continue
        if k in ("trunk_provider", "foliage_provider", "below_trunk_provider", "ground_state", "to_place"):
            v = provider(v)
        elif k == "state":
            v = state(v)
        elif k == "decorators":
            v = [{**d, "provider": provider(d["provider"])} if "provider" in d else d for d in v]
        elif k in ("default", "vegetation_feature"):
            v = old_feature(v)
        elif k == "features":
            v = [({**x, "feature": old_feature(x["feature"])} if "chance" in x else old_feature(x)) for x in v]
        config[k] = v
    return {"type": cf["type"], "config": config}

def write_feature(name, cf):
    if OLD:
        write(f"{NS}/worldgen/configured_feature/{name}.json", old_feature(cf))
    else:
        write(f"{NS}/worldgen/feature/{name}.json", cf)

def features():
    p = f"{NS}/worldgen/placed_feature/"
    # Tree shapes follow measured North American species (height, crown width, crown base, bark and leaves),
    # built with vanilla's tree placers so they stay fast and every tree comes out a little different.
    two = {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 2}
    big = {"type": "minecraft:two_layers_feature_size", "lower_size": 1, "upper_size": 2}
    fancy_size = {"type": "minecraft:two_layers_feature_size", "limit": 0, "min_clipped_height": 4, "upper_size": 0}
    def straight(base, a, b):
        return {"type": "minecraft:straight_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}
    def fancy_trunk(base, a, b):
        return {"type": "minecraft:fancy_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}
    trees = {
        # Douglas fir: 26-40 tall, 2x2 trunk, long narrow cone (pack: 33-99 tall, crown 7-16).
        "douglas_fir": tree("minecraft:spruce_log", "minecraft:spruce_leaves",
            {"type": "minecraft:giant_trunk_placer", "base_height": 24, "height_rand_a": 6, "height_rand_b": 10},
            {"type": "minecraft:mega_pine_foliage_placer", "crown_height": uniform(15, 22), "offset": 0, "radius": 0},
            big, [{"type": "minecraft:alter_ground", "provider": "minecraft:podzol_beneath_tree"}]),
        # White spruce: 16-26 tall, narrow, needles almost to the ground (pack: 18-32, crown 7).
        "alpine_spruce": tree("minecraft:spruce_log", "minecraft:spruce_leaves", straight(15, 6, 5),
            {"type": "minecraft:spruce_foliage_placer", "offset": uniform(0, 1), "radius": uniform(2, 3), "trunk_height": uniform(1, 4)}, two),
        # Subalpine fir: slim spire for high slopes (pack Abies: 8-33 tall, crown 5-9).
        "subalpine_fir": tree("minecraft:spruce_log", "minecraft:spruce_leaves", straight(10, 4, 2),
            {"type": "minecraft:spruce_foliage_placer", "offset": uniform(0, 2), "radius": uniform(2, 2), "trunk_height": uniform(1, 2)}, two),
        # Lodgepole pine: tall bare trunk with a small crown on top (pack: 41-50 tall, crown base 14-17).
        "lodgepole_pine": tree("minecraft:oak_log", "minecraft:spruce_leaves", straight(20, 6, 6),
            {"type": "minecraft:spruce_foliage_placer", "offset": uniform(0, 1), "radius": uniform(1, 2), "trunk_height": uniform(14, 18)}, two),
        # Ponderosa pine: tall orange-barked pine with an open crown high up (pack: up to 43 tall, crown 3-16).
        "ponderosa_pine": tree("minecraft:stripped_acacia_log", "minecraft:spruce_leaves", straight(16, 6, 4),
            {"type": "minecraft:spruce_foliage_placer", "offset": uniform(0, 1), "radius": uniform(2, 3), "trunk_height": uniform(9, 13)}, two),
        # Bigleaf maple: broad, dark-barked, crown starts low (pack: 17-22 tall, crown 15-18).
        "maple": tree("minecraft:spruce_log", "minecraft:oak_leaves", fancy_trunk(11, 6, 4),
            {"type": "minecraft:fancy_foliage_placer", "height": 5, "offset": 4, "radius": 3}, fancy_size),
        # Red maple: medium round crown (pack: 11-20 tall, crown 9-13).
        "red_maple": tree("minecraft:oak_log", "minecraft:oak_leaves", fancy_trunk(8, 5, 3),
            {"type": "minecraft:fancy_foliage_placer", "height": 4, "offset": 4, "radius": 2}, fancy_size),
        # Paper birch: tall white trunk, small crown (pack: 9-23 tall, crown 6-18).
        "paper_birch": tree("minecraft:birch_log", "minecraft:birch_leaves", fancy_trunk(10, 5, 3),
            {"type": "minecraft:fancy_foliage_placer", "height": 4, "offset": 4, "radius": 2}, fancy_size),
        # Quaking aspen: white trunk, oak-green leaves (pack: 12-20 tall, crown 6-13).
        "aspen": tree("minecraft:birch_log", "minecraft:oak_leaves", fancy_trunk(9, 5, 3),
            {"type": "minecraft:fancy_foliage_placer", "height": 4, "offset": 4, "radius": 2}, fancy_size),
        # Cottonwood: big spreading river tree (pack: 14-31 tall, crown 13-21).
        "cottonwood": tree("minecraft:oak_log", "minecraft:birch_leaves", fancy_trunk(14, 8, 4),
            {"type": "minecraft:fancy_foliage_placer", "height": 5, "offset": 4, "radius": 3}, fancy_size),
        # Valley oak: thick trunk, very wide low crown (pack Quercus: 10-25 tall, crown 9-29).
        "valley_oak": tree("minecraft:dark_oak_log", "minecraft:dark_oak_leaves", fancy_trunk(7, 5, 2),
            {"type": "minecraft:fancy_foliage_placer", "height": 4, "offset": 3, "radius": 3}, fancy_size),
        # Mesquite: low, wide, forked desert tree (pack: 6-10 tall, crown 10-11).
        "mesquite": tree("minecraft:acacia_log", "minecraft:acacia_leaves",
            {"type": "minecraft:forking_trunk_placer", "base_height": 3, "height_rand_a": 2, "height_rand_b": 1},
            {"type": "minecraft:acacia_foliage_placer", "offset": 0, "radius": 3}, two),
        # Canyon acacia: taller and twisted.
        "canyon_acacia": tree("minecraft:acacia_log", "minecraft:acacia_leaves",
            {"type": "minecraft:forking_trunk_placer", "base_height": 7, "height_rand_a": 3, "height_rand_b": 3},
            {"type": "minecraft:acacia_foliage_placer", "offset": 0, "radius": 3}, two),
    }
    saplings = {"spruce_log": "spruce", "oak_log": "oak", "birch_log": "birch", "dark_oak_log": "dark_oak", "acacia_log": "acacia"}
    for name, t in trees.items():
        write_feature(name, t)
        sap = "minecraft:" + saplings.get(t["trunk_provider"]["id"].split(":")[1].replace("stripped_", ""), "oak") + "_sapling"
        if name == "maple":
            sap = "minecraft:oak_sapling"
        write(p + name + "_checked.json", checked(ref(name), sap))

    def mix(default, *others):
        return {"type": "minecraft:random_selector", "default": ref(default + "_checked"),
                "features": [{"chance": c, "feature": ref(n + "_checked") if ":" not in n else n} for n, c in others]}
    write_feature("highland_taiga_trees", mix("alpine_spruce", ("douglas_fir", 0.4), ("lodgepole_pine", 0.3),
                                               ("minecraft:fallen_spruce_tree", 0.02)))
    write_feature("alpine_trees", mix("subalpine_fir", ("alpine_spruce", 0.4)))
    write_feature("maple_trees", mix("maple", ("red_maple", 0.45), ("paper_birch", 0.25), ("aspen", 0.2)))
    write_feature("steppe_trees", mix("cottonwood", ("valley_oak", 0.5), ("ponderosa_pine", 0.2)))
    write_feature("canyon_trees", mix("mesquite", ("canyon_acacia", 0.4)))
    write(p + "trees_alpine_meadow.json", rare_trees(ref("alpine_trees"), 5))
    write(p + "trees_maple_woods.json", surface_trees(ref("maple_trees"), 6))
    write(p + "trees_highland_taiga.json", surface_trees(ref("highland_taiga_trees"), 7))
    write(p + "trees_golden_steppe.json", rare_trees(ref("steppe_trees"), 30))
    write(p + "trees_red_canyons.json", rare_trees(ref("canyon_trees"), 4))

    # Boulders: each one is a cluster of stone spheres, with the stone type picked at random.
    for name, stones, sand in (
            ("mossy_boulder", ["minecraft:mossy_cobblestone", "minecraft:cobblestone"], False),
            ("mountain_boulder", ["minecraft:andesite", "minecraft:stone", "minecraft:granite"], False),
            ("cold_boulder", ["minecraft:stone", "minecraft:cobblestone", "minecraft:andesite"], False),
            ("desert_boulder", ["minecraft:sandstone", "minecraft:smooth_sandstone"], True)):
        on = ({"type": "minecraft:matching_blocks", "blocks": ["minecraft:sand", "minecraft:red_sand", "minecraft:sandstone"]} if sand
              else {"type": "minecraft:matching_block_tag", "tag": "minecraft:forest_rock_can_place_on"})
        write_feature(name, {"type": "minecraft:simple_random_selector", "features": [
            {"feature": {"type": "minecraft:block_blob", "can_place_on": on, "state": stone}, "placement": []} for stone in stones]})
    write(p + "boulders_forest.json", boulders(ref("mossy_boulder"), 3))
    write(p + "boulders_mountain.json", boulders(ref("mountain_boulder"), 2))
    write(p + "boulders_cold.json", boulders(ref("cold_boulder"), 3))
    write(p + "boulders_desert.json", boulders(ref("desert_boulder"), 6))

    # Cave floors.
    def patch(ground, vegetation, chance=0.6, radius=(4, 7), surface="floor", extra=0.3):
        return {"type": "minecraft:vegetation_patch", "depth": 1, "extra_bottom_block_chance": 0.0,
                "extra_edge_column_chance": extra, "ground_state": {"id": ground},
                "replaceable": "#minecraft:moss_replaceable", "surface": surface, "vegetation_chance": chance,
                "vegetation_feature": {"feature": vegetation, "placement": []}, "vertical_range": 5,
                "xz_radius": uniform(*radius)}
    write_feature("fungal_vegetation", {"type": "minecraft:random_selector", "default": {"feature": "minecraft:brown_mushroom", "placement": []},
        "features": [{"chance": 0.06, "feature": {"feature": "minecraft:huge_brown_mushroom", "placement": []}},
                     {"chance": 0.06, "feature": {"feature": "minecraft:huge_red_mushroom", "placement": []}},
                     {"chance": 0.4, "feature": {"feature": "minecraft:red_mushroom", "placement": []}}]})
    write_feature("fungal_patch", patch("minecraft:mycelium", ref("fungal_vegetation"), 0.5, (4, 8)))
    write_feature("frost_patch", patch("minecraft:packed_ice", block("minecraft:snow"), 0.7, (3, 7)))
    write_feature("frost_ceiling", patch("minecraft:snow_block", block("minecraft:packed_ice"), 0.0, (3, 6), "ceiling"))
    write_feature("underground_jungle_patch", patch("minecraft:moss_block", "minecraft:jungle_bush", 0.12, (4, 8)))
    write_feature("underground_mud", patch("minecraft:mud", "minecraft:grass_jungle", 0.5, (2, 5)))
    write(p + "fungal_caves_vegetation.json", cave_floor(ref("fungal_patch"), 90))
    write(p + "frost_caves_floor.json", cave_floor(ref("frost_patch"), 70))
    ceil = cave_floor(ref("frost_ceiling"), 50)
    ceil["placement"][3]["direction_of_search"] = "up"
    ceil["placement"][4]["y"] = -1
    write(p + "frost_caves_ceiling.json", ceil)
    write(p + "underground_jungle_vegetation.json", cave_floor(ref("underground_jungle_patch"), 110))
    write(p + "underground_jungle_mud.json", cave_floor(ref("underground_mud"), 40))

# ---------------------------------------------------------------- biomes

def tint(biome, grass=None, foliage=None, water=None, sky=None, fog=None):
    eff = biome.setdefault("effects", {})
    if grass: eff["grass_color"] = grass
    if foliage: eff["foliage_color"] = foliage
    if water: eff["water_color"] = water
    attrs = biome.setdefault("attributes", {})
    if sky: attrs["minecraft:visual/sky_color"] = sky
    if fog: attrs["minecraft:visual/fog_color"] = fog

def swap_feature(biome, old, new):
    for step in biome["features"]:
        for i, f in enumerate(step):
            if f == old:
                step[i] = new

def add_feature(biome, new, step=9, before=None):
    lst = biome["features"][step]
    if new in lst:
        return
    if before in lst:
        lst.insert(lst.index(before), new)
    else:
        lst.append(new)

def remove_feature(biome, old):
    for step in biome["features"]:
        if old in step:
            step.remove(old)

# name -> (base biome, surface rules copied from, change function)
SURFACE = {}
CAVES = {}

def biome(name, base, surface_like=None, cave=False):
    def deco(fn):
        (CAVES if cave else SURFACE)[name] = (base, surface_like or base, fn)
        return fn
    return deco

@biome("alpine_meadow", "minecraft:meadow")
def _(b):
    b["temperature"] = 0.4
    swap_feature(b, "minecraft:trees_meadow", ref("trees_alpine_meadow"))
    add_feature(b, "minecraft:flower_flower_forest")
    tint(b, grass="#7fbf5a")

@biome("maple_woods", "minecraft:forest")
def _(b):
    b["temperature"] = 0.6
    swap_feature(b, "minecraft:trees_birch_and_oak_leaf_litter", ref("trees_maple_woods"))
    tint(b, grass="#86b35a")

@biome("highland_taiga", "minecraft:taiga")
def _(b):
    b["temperature"] = 0.2
    swap_feature(b, "minecraft:trees_taiga", ref("trees_highland_taiga"))

@biome("golden_steppe", "minecraft:plains")
def _(b):
    b["temperature"] = 1.0
    b["downfall"] = 0.2
    swap_feature(b, "minecraft:trees_plains", ref("trees_golden_steppe"))
    add_feature(b, "minecraft:patch_dry_grass_badlands", before="minecraft:brown_mushroom_normal")
    tint(b, grass="#b8b25a", foliage="#a6a24a")

@biome("red_canyons", "minecraft:wooded_badlands")
def _(b):
    swap_feature(b, "minecraft:trees_badlands", ref("trees_red_canyons"))

@biome("glacier", "minecraft:frozen_peaks")
def _(b):
    b["temperature"] = -0.9
    tint(b, water="#3f76e4")

@biome("fungal_caves", "minecraft:lush_caves", "minecraft:dripstone_caves", cave=True)
def _(b):
    for f in ("minecraft:lush_caves_ceiling_vegetation", "minecraft:cave_vines", "minecraft:lush_caves_clay",
              "minecraft:lush_caves_vegetation", "minecraft:rooted_azalea_tree", "minecraft:spore_blossom",
              "minecraft:classic_vines_cave_feature", "minecraft:patch_tall_grass_2"):
        remove_feature(b, f)
    add_feature(b, ref("fungal_caves_vegetation"))
    tint(b, fog="#6b5a7a")

@biome("frost_caves", "minecraft:lush_caves", "minecraft:dripstone_caves", cave=True)
def _(b):
    b["temperature"] = -0.5
    for f in ("minecraft:lush_caves_ceiling_vegetation", "minecraft:cave_vines", "minecraft:lush_caves_clay",
              "minecraft:lush_caves_vegetation", "minecraft:rooted_azalea_tree", "minecraft:spore_blossom",
              "minecraft:classic_vines_cave_feature", "minecraft:patch_tall_grass_2"):
        remove_feature(b, f)
    add_feature(b, ref("frost_caves_floor"))
    add_feature(b, ref("frost_caves_ceiling"))
    tint(b, fog="#b9d6ee")

@biome("underground_jungle", "minecraft:lush_caves", cave=True)
def _(b):
    b["temperature"] = 0.95
    b["downfall"] = 0.9
    add_feature(b, ref("underground_jungle_vegetation"))
    add_feature(b, ref("underground_jungle_mud"))
    tint(b, fog="#7fa36b")

BOULDERS = {
    "boulders_forest": ["forest", "birch_forest", "old_growth_birch_forest", "dark_forest", "taiga", "old_growth_pine_taiga",
                        "old_growth_spruce_taiga", "windswept_forest", "flower_forest", "dappled_forest",
                        "maple_woods", "highland_taiga"],
    "boulders_mountain": ["meadow", "windswept_hills", "windswept_gravelly_hills", "stony_peaks", "jagged_peaks",
                          "cherry_grove", "alpine_meadow", "plains", "savanna", "savanna_plateau", "windswept_savanna",
                          "golden_steppe"],
    "boulders_cold": ["snowy_plains", "snowy_taiga", "grove", "snowy_slopes"],
    "boulders_desert": ["desert", "badlands", "wooded_badlands", "red_canyons"],
}

def add_boulders(name, b):
    for feature, biomes_with in BOULDERS.items():
        if name in biomes_with:
            add_feature(b, ref(feature), 2)

def biomes(vanilla):
    for name in sorted({n for names in BOULDERS.values() for n in names}):
        path = os.path.join(vanilla, f"worldgen/biome/{name}.json")
        if os.path.exists(path):
            b = load(vanilla, f"worldgen/biome/{name}.json")
            add_boulders(name, b)
            write(f"minecraft/worldgen/biome/{name}.json", b)
    for name, (base, _, fn) in {**SURFACE, **CAVES}.items():
        b = load(vanilla, f"worldgen/biome/{base.split(':')[1]}.json")
        fn(b)
        add_boulders(name, b)
        # Drop features that the base biome lists but the vanilla registry no longer ships.
        b["features"] = [[f for f in step if not f.startswith("minecraft:") or
                          os.path.exists(os.path.join(vanilla, "worldgen/placed_feature", f.split(":")[1] + ".json"))]
                         for step in b["features"]]
        write(f"{NS}/worldgen/biome/{name}.json", b)

# ---------------------------------------------------------------- biome placement

def overlaps(rng, lo, hi):
    a, b = (rng, rng) if isinstance(rng, (int, float)) else rng
    return a < hi and b > lo

def within(rng, lo, hi):
    a, b = (rng, rng) if isinstance(rng, (int, float)) else rng
    return a >= lo and b <= hi

OCEANS = ("ocean", "beach", "shore", "mushroom")

def placement(vanilla, report):
    entries = json.load(open(report))["biomes"]
    out = []
    for e in entries:
        e = copy.deepcopy(e)
        p, name = e["parameters"], e["biome"]
        surface = not isinstance(p["depth"], list)
        if surface:
            # Rivers run through every inland valley, mountains included.
            if within(p["weirdness"], -0.05, 0.05) and within(p["continentalness"], -0.19, 1.0) \
                    and not any(o in name for o in OCEANS) and "river" not in name and "swamp" not in name:
                e["biome"] = "minecraft:frozen_river" if within(p["temperature"], -1.0, -0.45) else "minecraft:river"
            # Our biomes take the positive-weirdness half of their base biome.
            elif p["weirdness"][0] >= 0 if isinstance(p["weirdness"], list) else False:
                for new, (base, _, _) in SURFACE.items():
                    if base == name or (new == "red_canyons" and name == "minecraft:badlands"):
                        e["biome"] = ref(new)
                        break
            # Golden steppe also takes dry, hot plains on the other half.
            if e["biome"] == "minecraft:plains" and within(p["humidity"], -1.0, -0.35) and within(p["temperature"], 0.2, 1.0):
                e["biome"] = ref("golden_steppe")
        out.append(e)

    def cave(name, **ranges):
        params = {"continentalness": [-0.19, 0.8], "depth": [0.2, 0.9], "erosion": [-1.0, 1.0],
                  "humidity": [-1.0, 1.0], "offset": 0.0, "temperature": [-1.0, 1.0], "weirdness": [-1.0, 1.0]}
        params.update(ranges)
        out.append({"biome": ref(name), "parameters": params})
    cave("fungal_caves", humidity=[0.3, 0.7], temperature=[-0.45, 0.55], weirdness=[-0.85, -0.2])
    cave("frost_caves", humidity=[-1.0, 0.3], temperature=[-1.0, -0.45], weirdness=[-0.5, 0.5])
    cave("underground_jungle", humidity=[0.3, 0.7], temperature=[0.2, 1.0], weirdness=[0.2, 0.85])

    preset = load(vanilla, "worldgen/world_preset/normal.json")
    preset["dimensions"]["minecraft:overworld"]["generator"]["biome_source"] = {"type": "minecraft:multi_noise", "biomes": out}
    write("minecraft/worldgen/world_preset/normal.json", preset)

# ---------------------------------------------------------------- surface rules and tags

def surface_like_adder(changed=None):
    """Adds each of our biomes wherever a surface rule names the vanilla biome it copies its surface from."""
    like = {}
    for name, (_, surf, _) in {**SURFACE, **CAVES}.items():
        like.setdefault(surf, []).append(ref(name))
    def add(node):
        if node.get("type") == "minecraft:biome" and isinstance(node.get("biome_is"), list):
            extra = [b for v in node["biome_is"] for b in like.get(v, []) if b not in node["biome_is"]]
            if extra:
                node["biome_is"] = node["biome_is"] + extra
                if changed is not None:
                    changed[0] = True
    return add

def surface_rules(vanilla):
    if OLD:
        return  # 26.1 and 26.2 keep surface rules inside noise_settings, handled in terrain()
    base = os.path.join(vanilla, "worldgen/material_rule")
    for dirpath, _, files in os.walk(base):
        for fn in files:
            rel = os.path.relpath(os.path.join(dirpath, fn), base)
            if not rel.startswith("overworld"):
                continue
            changed = [False]
            data = walk(load(vanilla, "worldgen/material_rule/" + rel), surface_like_adder(changed))
            if changed[0]:
                write("minecraft/worldgen/material_rule/" + rel, data)

def tags(vanilla):
    like = {}
    for name, (base, _, _) in {**SURFACE, **CAVES}.items():
        like.setdefault(base, []).append(ref(name))
    like.setdefault("minecraft:badlands", []).append(ref("red_canyons"))
    base = os.path.join(vanilla, "tags/worldgen/biome")
    for dirpath, _, files in os.walk(base):
        for fn in files:
            rel = os.path.relpath(os.path.join(dirpath, fn), base)
            values = load(vanilla, "tags/worldgen/biome/" + rel)["values"]
            extra = sorted({b for v in values if isinstance(v, str) for b in like.get(v, [])})
            if extra:
                write("minecraft/tags/worldgen/biome/" + rel, {"replace": False, "values": extra})

def check_feature_order(vanilla):
    """Minecraft refuses to generate if two biomes list the same features in different orders."""
    biomes = {}
    for fn in os.listdir(os.path.join(vanilla, "worldgen/biome")):
        biomes["minecraft:" + fn[:-5]] = load(vanilla, "worldgen/biome/" + fn)
    for ns in ("minecraft", NS):
        d = os.path.join(ROOT, "data", ns, "worldgen/biome")
        for fn in os.listdir(d) if os.path.isdir(d) else []:
            biomes[f"{ns}:{fn[:-5]}"] = json.load(open(os.path.join(d, fn)))
    edges, nodes = {}, set()
    for name, b in biomes.items():
        flat = [(i, f) for i, step in enumerate(b["features"]) for f in step]
        for (s1, a), (s2, c) in zip(flat, flat[1:]):
            edges.setdefault((s1, a), set()).add((s2, c))
            nodes |= {(s1, a), (s2, c)}
    state = {}
    def visit(n, path):
        state[n] = 1
        for m in edges.get(n, ()):
            if state.get(m) == 1:
                raise SystemExit(f"feature order cycle: {path + [n, m]}")
            if m not in state:
                visit(m, path + [n])
        state[n] = 2
    sys.setrecursionlimit(100000)
    for n in nodes:
        if n not in state:
            visit(n, [])

def main():
    global OLD, ROOT
    vanilla, report = sys.argv[1], sys.argv[2]
    if len(sys.argv) > 3:
        ROOT = sys.argv[3]
    OLD = not os.path.isdir(os.path.join(vanilla, "worldgen/feature"))
    pack_format = int(sys.argv[4]) if len(sys.argv) > 4 else 129
    os.makedirs(ROOT, exist_ok=True)
    if os.path.isdir(os.path.join(ROOT, "data")):
        shutil.rmtree(os.path.join(ROOT, "data"))
    with open(os.path.join(ROOT, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"description": "Living Worlds: tall mountains, wide rivers, new biomes and caves",
                            "min_format": [pack_format, 0], "max_format": [pack_format, 0]}}, f, indent=1)
    terrain(vanilla)
    features()
    biomes(vanilla)
    placement(vanilla, report)
    surface_rules(vanilla)
    tags(vanilla)
    check_feature_order(vanilla)

if __name__ == "__main__":
    main()
