"""Our Nether: noise settings, ground, biomes and biome map. The land itself is Java (worldgen/nether/NetherLand.java).

Nothing here changes the land of the game's own Nether, only how far its fog lets one see. Worlds that were made with that one name its settings and keep it; new
worlds name ours in their preset. Once released, all of this is frozen for the worlds that use it.
"""
import copy

import build_worldgen as v1
from build_worldgen import NS, ref

BOP = "biomesoplenty:"

# ---------------------------------------------------------------- biome map

LOW, MID, HIGH, ALL = [-1.0, -0.25], [-0.25, 0.25], [0.25, 1.0], [-1.0, 1.0]
ODD, EVEN = [-1.0, 0.0], [0.0, 1.0]
COMMON, RARE = [-1.0, 0.3], [0.3, 1.0]
SEA = 0.6

# heat, damp, strange, biome, and what Biomes O' Plenty puts in a part of the same land. NetherKind.java has the same rules.
# Its fifth Nether biome, of flesh and blood, is left out on purpose: Filip does not want it.
LAND = [
    (LOW, LOW, ODD, "livingseasons:frostfire_hollow", None),
    (LOW, LOW, EVEN, "minecraft:soul_sand_valley", None),
    (LOW, MID, ALL, "minecraft:soul_sand_valley", "crystalline_chasm"),
    (LOW, HIGH, ALL, "minecraft:warped_forest", None),
    (MID, LOW, ODD, "livingseasons:ash_waste", None),
    (MID, LOW, EVEN, "minecraft:nether_wastes", "withered_abyss"),
    (MID, MID, ALL, "minecraft:nether_wastes", None),
    (MID, HIGH, ODD, "livingseasons:dusk_forest", "undergrowth"),
    (MID, HIGH, EVEN, "livingseasons:crystal_grove", "undergrowth"),
    (HIGH, LOW, ALL, "minecraft:basalt_deltas", "erupting_inferno"),
    (HIGH, MID, ODD, "livingseasons:obsidian_crags", None),
    (HIGH, MID, EVEN, "minecraft:nether_wastes", None),
    (HIGH, HIGH, ALL, "minecraft:crimson_forest", None),
]

def generator(plenty):
    out = []
    def put(biome, heat, damp, strange, rare, lake):
        out.append({"biome": biome, "parameters": {"temperature": heat, "humidity": damp, "continentalness": lake, "erosion": rare,
                                                   "weirdness": strange, "depth": 0.0, "offset": 0.0}})
    put(ref("molten_sea"), ALL, ALL, ALL, ALL, [SEA, 1.0])
    for heat, damp, strange, biome, guest in LAND:
        if plenty and guest:
            put(biome, heat, damp, strange, COMMON, [0.0, SEA])
            put(BOP + guest, heat, damp, strange, RARE, [0.0, SEA])
        else:
            put(biome, heat, damp, strange, ALL, [0.0, SEA])
    return {"type": "minecraft:noise", "biome_source": {"type": "minecraft:multi_noise", "biomes": out}, "settings": ref("nether")}

# ---------------------------------------------------------------- ground

def state(name):
    return {"type": "minecraft:block", "result_state": f"minecraft:{name}"}

def when(condition, then):
    return {"type": "minecraft:condition", "if_true": condition, "then_run": then}

def seq(*rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}

def above(noise, low):
    return {"type": "minecraft:noise_threshold", "noise": noise, "min_threshold": low, "max_threshold": 1.7976931348623157e+308}

def higher(y, depth=False):
    return {"type": "minecraft:y_above", "add_stone_depth": depth, "anchor": {"absolute": y}, "surface_depth_multiplier": 0}

def no(condition):
    return {"type": "minecraft:not", "invert": condition}

def on(biome, *rules):
    return when({"type": "minecraft:biome", "biome_is": ref(biome)}, seq(*rules))

# Deep enough that steep slopes do not show the netherrack below.
FLOOR, UNDER, CEILING = "minecraft:on_floor", "minecraft:deep_under_floor", "minecraft:under_ceiling"
PATCH, SELECT, WART, RACK = "minecraft:patch", "minecraft:nether_state_selector", "minecraft:nether_wart", "minecraft:netherrack"

def shore(*blocks):
    """The strip beside the lava."""
    return when(higher(28), when(no(higher(34)), seq(*blocks)))

def nylium(biome):
    return seq(when(above(WART, 1.0), state("warped_wart_block" if biome == "warped" else "nether_wart_block")), state(f"{biome}_nylium"))

def ground():
    """Runs after the bedrock of floor and roof. Everything it does not name gets the game's own rules."""
    rules = [
        on("molten_sea", when(CEILING, seq(when(above(SELECT, 0.0), state("blackstone")), state("basalt"))),
           when(UNDER, seq(shore(when(above(PATCH, 0.1), state("magma_block"))), when(above(SELECT, 0.15), state("smooth_basalt")), when(above(SELECT, -0.3), state("basalt")), state("blackstone")))),
        # Powder would fall out of a ceiling and into every cave, so it only lies on top.
        on("ash_waste", when(CEILING, seq(when(above(SELECT, 0.1), state("tuff")), state("basalt"))),
           when(FLOOR, when(higher(33), seq(when(above(PATCH, 0.35), state("gravel")), when(above(SELECT, 0.2), state("gray_concrete_powder")), state("light_gray_concrete_powder")))),
           when(UNDER, seq(when(above(SELECT, 0.0), state("tuff")), state("basalt")))),
        on("dusk_forest", when(FLOOR, when(no(above(RACK, 0.6)), when(higher(31), seq(when(above(SELECT, 0.0), nylium("warped")), nylium("crimson")))))),
        on("crystal_grove", when(CEILING, seq(when(above(PATCH, 0.3), state("amethyst_block")), when(above(SELECT, 0.0), state("calcite")), state("smooth_basalt"))),
           when(UNDER, seq(when(above(PATCH, 0.25), state("amethyst_block")), when(above(SELECT, 0.12), state("calcite")), state("smooth_basalt")))),
        on("obsidian_crags", when(CEILING, state("blackstone")),
           when(UNDER, seq(shore(when(above(PATCH, 0.0), state("magma_block"))), when(above(PATCH, 0.4), state("obsidian")), when(above(SELECT, 0.32), state("magma_block")), state("blackstone")))),
        on("frostfire_hollow", when(CEILING, seq(when(above(SELECT, 0.2), state("blue_ice")), state("packed_ice"))),
           when(FLOOR, when(higher(33), seq(when(above(PATCH, 0.3), state("soul_soil")), when(above(SELECT, 0.25), state("packed_ice")), state("snow_block")))),
           when(UNDER, when(higher(33), seq(when(above(SELECT, 0.0), state("packed_ice")), state("blue_ice"))))),
    ]
    roof = when({"type": "minecraft:y_above", "add_stone_depth": False, "anchor": {"below_top": 5}, "surface_depth_multiplier": 0}, state("netherrack"))
    return seq("minecraft:bedrock_floor", "minecraft:bedrock_roof", roof, *rules, "minecraft:nether")

def view(vanilla):
    """The game's biomes follow the dimension, so this is what lets one see across a hall there too. It is only fog."""
    nether = v1.load(vanilla, "dimension_type/the_nether.json")
    nether["attributes"]["minecraft:visual/fog_end_distance"] = VIEW
    v1.write("minecraft/dimension_type/the_nether.json", nether)

def settings(vanilla):
    ns = v1.load(vanilla, "worldgen/noise_settings/nether.json")
    def part(name):
        return {"type": ref("nether"), "part": name}
    cell = {"mode": "interpolate_linear", "cell_size": 4}
    router = ns["noise_router"]
    router["final_density"] = {"type": "minecraft:add", "right": {"type": "minecraft:beardifier"}, "left": {
        "type": "minecraft:squeeze", "input": {"type": "minecraft:upscale", "input": part("density"), "x": cell, "y": cell, "z": cell}}}
    for theirs, ours in (("temperature", "heat"), ("vegetation", "damp"), ("continents", "lake"), ("erosion", "rare"), ("ridges", "strange")):
        router[theirs] = {"type": "minecraft:cache", "input": part(ours)}
    ns["debug_functions"] = []
    ns["legacy_random_source"] = False
    ns["material_rule"] = ref("nether")
    v1.write(f"{NS}/worldgen/noise_settings/nether.json", ns)
    v1.write(f"{NS}/worldgen/material_rule/nether.json", ground())

# ---------------------------------------------------------------- biomes

def mob(name, weight, low, high=None):
    return {"type": f"minecraft:{name}", "weight": weight, "count": low if high is None else {"type": "minecraft:uniform", "min_inclusive": low, "max_inclusive": high}}

def drift(*particles):
    return {"modifier": "append", "argument": [{"particle": {"type": f"minecraft:{p}"}, "probability": chance} for p, chance in particles]}

# Zombified piglins live in all of them, so gold farms work wherever one stands.
BIOMES = {
    "molten_sea": dict(base="basalt_deltas", fog="#5c1f08", air=drift(("ash", 0.02), ("white_ash", 0.01)), drop=("delta", "columns", "blobs"),
                       mobs=[mob("ghast", 40, 1), mob("magma_cube", 60, 2, 4), mob("zombified_piglin", 60, 2, 4)]),
    "ash_waste": dict(base="nether_wastes", fog="#4a4644", air=drift(("white_ash", 0.09), ("ash", 0.02)), drop=("mushroom",),
                      mobs=[mob("ghast", 30, 1, 2), mob("zombified_piglin", 80, 3, 4), mob("magma_cube", 25, 1, 3), mob("skeleton", 15, 1, 3), mob("enderman", 1, 2)]),
    "dusk_forest": dict(base="crimson_forest", fog="#2b0836", air=drift(("crimson_spore", 0.012), ("warped_spore", 0.012)), drop=(),
                            mobs=[mob("zombified_piglin", 3, 2, 4), mob("hoglin", 5, 2, 3), mob("piglin", 5, 2, 4), mob("enderman", 3, 1, 3)]),
    "crystal_grove": dict(base="nether_wastes", fog="#3a1050", air=drift(("end_rod", 0.0012), ("witch", 0.001)), drop=("mushroom", "patch_fire"),
                          mobs=[mob("zombified_piglin", 70, 2, 4), mob("piglin", 25, 2, 4), mob("enderman", 12, 1, 3)]),
    "obsidian_crags": dict(base="nether_wastes", fog="#431722", air=drift(("ash", 0.03),), drop=("mushroom",),
                           mobs=[mob("zombified_piglin", 70, 2, 4), mob("magma_cube", 45, 2, 4), mob("ghast", 20, 1), mob("piglin", 15, 2, 4)]),
    "frostfire_hollow": dict(base="soul_sand_valley", fog="#2a5f70", air=drift(("snowflake", 0.012), ("ash", 0.004)), drop=("basalt_pillar", "patch_fire", "patch_crimson", "ore_soul"),
                             mobs=[mob("skeleton", 40, 2, 4), mob("zombified_piglin", 40, 2, 4), mob("ghast", 15, 1), mob("enderman", 5, 1, 2)]),
}
# The game's Nether ends in fog after 96 blocks. Ours has halls and lakes worth seeing.
VIEW = 160.0
# Which of the game's lists name the new biomes too.
FORESTS = ["dusk_forest"]
NO_BASTION = ["molten_sea"]

def biomes(vanilla):
    for name, b in BIOMES.items():
        biome = v1.load(vanilla, f"worldgen/biome/{b['base']}.json")
        biome["features"] = [[f for f in step if not any(d in f for d in b["drop"])] for step in biome["features"]]
        if name == "dusk_forest":
            # The plants of both forests, in an order that both of them agree with.
            both = v1.load(vanilla, "worldgen/biome/warped_forest.json")["features"][9]
            last = biome["features"][9]
            last += [f for f in both if f not in last]
        looks = biome["attributes"]
        spawns = looks["minecraft:gameplay/natural_mob_spawns"]["argument"]
        spawns["spawns_by_category"]["monster"] = b["mobs"]
        spawns["spawn_costs"] = {}
        looks["minecraft:visual/fog_color"] = b["fog"]
        looks["minecraft:visual/ambient_particles"] = b["air"]
        v1.write(f"{NS}/worldgen/biome/{name}.json", biome)

def tags():
    every = [ref(n) for n in BIOMES]
    def tag(path, names):
        v1.write(f"minecraft/tags/worldgen/biome/{path}.json", {"replace": False, "values": names})
    tag("is_nether", every)
    tag("has_structure/bastion_remnant", [n for n in every if n.split(":")[1] not in NO_BASTION])

def build(vanilla):
    view(vanilla)
    settings(vanilla)
    biomes(vanilla)
    tags()
