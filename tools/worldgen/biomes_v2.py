"""Living Worlds 2 biomes: which trees and rocks grow where, the new biomes, and where each biome lies.

Trees and rocks are not in the pack as shapes. The features only name species and rock kinds, which the mod grows
itself (TreeSpecies.java, RockGrower.java), so there are no vanilla-looking trees in any biome.
"""
import copy
import json
import os

import build_worldgen as v1
import nether
from build_worldgen import NS, ref, walk, load, write

VEGETATION, ROCKS = 9, 4        # generation steps: rocks come after structures, so none lands in a village house

# ---------------------------------------------------------------- features

PLACED = []                     # our vegetation features in the order every biome lists them

def feature(name, body, placement, step_list=PLACED):
    v1.write_feature(name, body)
    write(f"{NS}/worldgen/placed_feature/{name}.json", {"feature": ref(name), "placement": placement})
    if step_list is not None:
        step_list.append(ref(name))

def spread(count):
    """A number of tries per chunk; below 1 it is a chance."""
    first = ({"type": "minecraft:count", "count": count} if count >= 1 else
             {"type": "minecraft:rarity_filter", "chance": round(1 / count)})
    return [first, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"},
            {"type": "minecraft:biome"}]

def trees_body(species, spacing=2, water=0, dry=False, bees=0.0, extras=()):
    out = {"type": ref("tree"), "trees": [{"tree": k, "weight": w} for k, w in species.items()], "spacing": spacing}
    if water: out["max_water"] = water
    if dry: out["dry"] = True
    if bees: out["bees"] = bees
    if extras: out["extras"] = list(extras)
    return out

# name: (tries per chunk, species and weights, options)
TREES = {
    # Wide and giant trees first: they need the room.
    "elder_grove_giants": (1, {"elder_oak": 3, "great_oak": 2}, dict(spacing=9)),
    "redwood_giants": (3, {"giant_redwood": 3, "redwood": 5}, dict(spacing=7)),
    "kapok_giants": (1, {"kapok": 3, "banyan": 2}, dict(spacing=8, extras=["vines"])),
    "willow_giants": (0.5, {"elder_willow": 1}, dict(spacing=8, water=2)),
    "cherry_giants": (0.5, {"great_cherry": 1}, dict(spacing=8, bees=0.05)),
    "fir_giants": (2, {"great_fir": 1}, dict(spacing=5)),
    "forest_giants": (0.1, {"great_oak": 3, "elder_oak": 1}, dict(spacing=6, bees=0.05)),
    "savanna_giants": (0.25, {"baobab": 3, "great_acacia": 2}, dict(spacing=6, dry=True)),
    "lone_oaks": (0.06, {"great_oak": 3, "oak": 3, "elder_oak": 1}, dict(bees=0.1)),
    "lone_cherries": (0.12, {"cherry": 3, "great_cherry": 1}, dict(bees=0.1)),
    "cloud_giants": (0.25, {"cloud_tree": 1}, dict(spacing=9)),
    "blossom_giants": (0.2, {"blossom_cloud_tree": 1}, dict(spacing=9, bees=0.1)),
    "moon_giants": (0.2, {"moon_tree": 1}, dict(spacing=9, extras=["lights", "glow_berries"])),
    "dragon_blood_giants": (0.2, {"great_dragon_blood": 1}, dict(spacing=9, dry=True)),
    "storey_giants": (0.25, {"storey_tree": 1}, dict(spacing=9)),
    # Forests.
    "cloudwood_trees": (0.5, {"small_cloud_tree": 1}, dict(spacing=5)),
    "blossom_cloud_trees": (0.5, {"small_blossom_cloud_tree": 1}, dict(spacing=5, bees=0.05)),
    "moon_trees": (0.5, {"small_moon_tree": 1}, dict(spacing=5, extras=["lights", "glow_berries"])),
    "storey_trees": (0.5, {"small_storey_tree": 1}, dict(spacing=5)),
    "forest_trees": (6, {"oak": 6, "birch": 3, "maple": 2, "beech": 2, "young_oak": 3, "great_oak": 1}, dict(spacing=3, bees=0.004)),
    "flower_forest_trees": (4, {"oak": 4, "birch": 3, "cherry": 2, "young_oak": 2}, dict(spacing=3, bees=0.05)),
    "birch_trees": (7, {"birch": 6, "birch_clump": 2, "poplar": 1}, dict(spacing=2, bees=0.004)),
    "old_birch_trees": (6, {"old_birch": 5, "birch": 2, "birch_clump": 1}, dict(spacing=3, bees=0.004)),
    "dark_forest_trees": (9, {"dark_oak": 10, "great_oak": 1, "oak": 1}, dict(spacing=4)),
    "maple_trees": (7, {"maple": 8, "beech": 2, "birch": 2, "oak": 1}, dict(spacing=3)),
    "beech_trees": (6, {"beech": 8, "maple": 1, "oak": 1}, dict(spacing=3)),
    "elder_grove_trees": (4, {"oak": 3, "young_oak": 3, "beech": 2}, dict(spacing=3, bees=0.02)),
    "stone_pine_trees": (3, {"stone_pine": 6, "juniper": 3, "oak": 1}, dict(spacing=4, dry=True)),
    "cherry_trees": (3, {"cherry": 6, "great_cherry": 1}, dict(spacing=4, bees=0.05)),
    "sakura_trees": (5, {"cherry": 7, "great_cherry": 1, "maple": 1}, dict(spacing=3, bees=0.05)),
    "pale_trees": (9, {"pale_oak": 1}, dict(spacing=4, extras=["pale_moss", "creaking_heart"])),
    # Cold forests.
    "taiga_trees": (8, {"spruce": 6, "fir": 3, "young_spruce": 3, "pine": 2}, dict(spacing=2)),
    "snowy_taiga_trees": (7, {"alpine_fir": 4, "spruce": 4, "fir": 1, "young_spruce": 2}, dict(spacing=2)),
    "pine_taiga_trees": (6, {"pine": 6, "fir": 2, "great_fir": 1, "snag": 1}, dict(spacing=3)),
    "spruce_taiga_trees": (6, {"fir": 5, "great_fir": 2, "spruce": 3, "snag": 1}, dict(spacing=3)),
    "highland_taiga_trees": (6, {"fir": 4, "pine": 3, "spruce": 3, "snag": 1}, dict(spacing=2)),
    "larch_trees": (7, {"larch": 8, "pine": 2, "birch": 1}, dict(spacing=2)),
    "redwood_understory": (4, {"fir": 3, "young_spruce": 4, "redwood": 1}, dict(spacing=3)),
    "grove_trees": (7, {"alpine_fir": 6, "spruce": 2, "krummholz": 1}, dict(spacing=2)),
    "frost_fir_trees": (5, {"fir": 4, "alpine_fir": 4, "young_spruce": 2}, dict(spacing=2)),
    "windswept_trees": (4, {"alpine_fir": 4, "pine": 2, "krummholz": 3, "spruce": 2}, dict(spacing=3)),
    "windswept_few": (0.6, {"krummholz": 4, "alpine_fir": 2, "juniper": 1}, dict(dry=True)),
    "snowy_few": (0.12, {"alpine_fir": 3, "young_spruce": 2, "snag": 1}, {}),
    # Warm and hot lands.
    "savanna_trees": (0.8, {"acacia": 8, "great_acacia": 1}, dict(spacing=4)),
    "dragon_blood_trees": (1.5, {"dragon_blood": 5, "young_dragon_blood": 3}, dict(spacing=6, dry=True)),
    "baobab_trees": (1, {"acacia": 4, "baobab": 2, "great_acacia": 2}, dict(spacing=5, dry=True)),
    "mesquite_trees": (0.4, {"mesquite": 5, "acacia": 2, "juniper": 1}, dict(dry=True)),
    "badlands_trees": (3, {"juniper": 4, "mesquite": 2, "young_oak": 1}, dict(spacing=3, dry=True)),
    "desert_trees": (0.03, {"dead_oak": 2, "mesquite": 2, "palm": 1}, dict(dry=True)),
    "jungle_trees": (9, {"jungle": 6, "jungle_young": 5, "kapok": 1, "banyan": 1}, dict(spacing=3, extras=["vines", "cocoa"])),
    "sparse_jungle_trees": (2, {"jungle": 4, "jungle_young": 3, "tall_palm": 2}, dict(spacing=3, extras=["vines", "cocoa"])),
    "bamboo_jungle_trees": (2, {"jungle": 4, "kapok": 1, "tall_palm": 1}, dict(spacing=4, extras=["vines"])),
    "palm_trees": (0.7, {"palm": 5, "tall_palm": 2}, dict(spacing=3, dry=True)),
    # Wet places.
    "swamp_trees": (3, {"swamp_oak": 5, "willow": 3}, dict(spacing=4, water=3, extras=["vines"])),
    "willow_trees": (4, {"willow": 6, "swamp_oak": 2}, dict(spacing=4, water=2, extras=["vines"])),
    "mangrove_trees": (9, {"mangrove": 1}, dict(spacing=3, water=5, extras=["propagules", "vines"])),
    "river_trees": (0.3, {"willow": 3, "poplar": 2, "birch": 1}, {}),
    "plains_trees": (0.08, {"oak": 4, "poplar": 2, "young_oak": 2, "maple": 1}, dict(bees=0.1)),
    "birch_taiga_trees": (6, {"birch": 5, "old_birch": 2, "spruce": 3, "young_spruce": 3}, dict(spacing=2)),
    "shield_trees": (3, {"pine": 5, "young_spruce": 3, "birch": 1, "snag": 1}, dict(spacing=3)),
    "bog_trees": (1.5, {"young_spruce": 4, "krummholz": 2, "snag": 2, "birch": 1}, dict(spacing=3, water=1)),
    "cloud_forest_trees": (6, {"fir": 4, "great_fir": 1, "beech": 3, "young_spruce": 2}, dict(spacing=3, extras=["vines"])),
    "bluebell_trees": (5, {"beech": 5, "birch": 3, "young_oak": 1}, dict(spacing=4, bees=0.02)),
    "aspen_trees": (4, {"aspen": 7, "birch_clump": 1}, dict(spacing=2)),
    "mushroom_woods_trees": (2, {"dark_oak": 4, "snag": 1, "young_oak": 1}, dict(spacing=5)),
    "cypress_trees": (2, {"cypress": 7, "juniper": 2, "stone_pine": 1}, dict(spacing=3, dry=True)),
    "olive_trees": (1.5, {"olive": 8, "cypress": 1}, dict(spacing=5, bees=0.02)),
    "palm_grove_trees": (3, {"palm": 4, "tall_palm": 4, "jungle_young": 1}, dict(spacing=3)),
    "volcanic_trees": (0.3, {"dead_oak": 3, "mesquite": 2}, dict(dry=True)),
    "cypress_swamp_trees": (4, {"swamp_cypress": 7, "swamp_oak": 1}, dict(spacing=4, water=4, extras=["vines"])),
    # Undergrowth last.
    "bushes": (1, {"bush": 1}, dict(spacing=1)),
    "many_bushes": (3, {"bush": 1}, dict(spacing=1)),
    "spruce_bushes": (1, {"spruce_bush": 1}, dict(spacing=1)),
    "jungle_bushes": (6, {"jungle_bush": 1}, dict(spacing=1)),
    "dry_bushes": (1, {"dry_bush": 1}, dict(spacing=1, dry=True)),
}
POPLARS = {"red_poplar": 4, "orange_poplar": 5, "yellow_poplar": 2, "spruce": 1}

# name: (average per chunk, kinds and weights, water depth)
ROCK_SETS = {
    "forest_rocks": (0.22, {"mossy_boulder": 6, "mossy_pile": 3}, None),
    "elder_rocks": (0.5, {"mossy_boulder": 5, "mossy_pile": 5}, None),
    "field_rocks": (0.05, {"granite_boulder": 5, "mountain_boulder": 2, "mossy_pile": 1}, None),
    "mountain_rocks": (0.6, {"mountain_boulder": 8, "mountain_pile": 6, "mountain_slab": 4, "stone_spire": 2, "stone_arch": 1}, None),
    "peak_rocks": (0.3, {"snowy_boulder": 5, "snowy_spire": 3}, None),
    "snow_rocks": (0.12, {"snowy_boulder": 5, "snowy_spire": 1}, None),
    "ice_rocks": (0.8, {"ice_spire": 4, "snowy_spire": 2, "snowy_boulder": 1}, None),
    "moor_rocks": (0.45, {"granite_boulder": 6, "mountain_slab": 3, "mountain_pile": 3}, None),
    "gravel_rocks": (0.7, {"basalt_boulder": 5, "mountain_boulder": 3, "stone_spire": 1}, None),
    "desert_rocks": (0.05, {"sandstone_boulder": 6, "sandstone_hoodoo": 1}, None),
    "dune_rocks": (0.4, {"sandstone_boulder": 4, "sandstone_hoodoo": 4, "sandstone_arch": 3}, None),
    "badlands_rocks": (0.12, {"red_boulder": 4, "red_hoodoo": 3}, None),
    "canyon_rocks": (0.6, {"red_hoodoo": 5, "red_arch": 3, "red_boulder": 3}, None),
    "savanna_rocks": (0.12, {"savanna_boulder": 1}, None),
    "jungle_rocks": (0.08, {"mossy_boulder": 3, "jungle_spire": 1}, None),
    "karst_rocks": (1.6, {"jungle_spire": 6, "mossy_boulder": 1}, None),
    "river_rocks": (0.25, {"granite_boulder": 3, "mossy_boulder": 3}, (1, 7)),
    "shore_rocks": (0.3, {"sea_stack": 3, "mountain_boulder": 3}, (0, 12)),
    "shield_rocks": (1.1, {"granite_boulder": 8, "mossy_boulder": 3, "mountain_slab": 1}, None),
    "chalk_rocks": (0.2, {"chalk_boulder": 5, "chalk_arch": 1}, None),
    "volcanic_rocks": (0.8, {"basalt_spire": 4, "basalt_boulder": 5}, None),
    "amethyst_rocks": (1.4, {"amethyst_spire": 5, "amethyst_boulder": 4}, None),
    "sea_rocks": (0.012, {"sea_stack": 1}, (3, 24)),
}
ROCK_ORDER = []

def flowers(name, block, count, under_trees=False):
    feature(name, v1.block(block), [
        {"type": "minecraft:count", "count": count}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING" + "_NO_LEAVES" * under_trees}, {"type": "minecraft:biome"}])

def features(vanilla):
    for name, (count, species, options) in TREES.items():
        feature(name, trees_body(species, **options), spread(count))
    if has_block(vanilla, "poplar_log"):
        feature("poplar_trees", trees_body(POPLARS, 2), spread(7))
    for name, (chance, kinds, water) in ROCK_SETS.items():
        body = {"type": ref("rock"), "chance": chance, "rocks": [{"rock": k, "weight": w} for k, w in kinds.items()]}
        if water:
            body["min_water"], body["max_water"] = water
        feature(name, body, [{"type": "minecraft:biome"}], ROCK_ORDER)
    big = [("huge_brown_mushrooms", "minecraft:huge_brown_mushroom"), ("huge_red_mushrooms", "minecraft:huge_red_mushroom")]
    for name, f in big:
        write(f"{NS}/worldgen/placed_feature/{name}.json", {"feature": f, "placement": [
            {"type": "minecraft:rarity_filter", "chance": 3}, {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]})
        PLACED.append(ref(name))
    feature("volcano", {"type": ref("volcano"), "shape": ref("overworld/v2/volcano")}, [], None)
    flowers("lavender", "minecraft:allium", 70)
    flowers("heather", "minecraft:allium", 12)
    flowers("daisies", "minecraft:oxeye_daisy", 14)
    flowers("bluebells", "minecraft:cornflower", 70, under_trees=True)
    flowers("poppies", "minecraft:poppy", 45)
    flowers("firefly_bushes", "minecraft:firefly_bush", 5, under_trees=True)
    flowers("violet_flowers", "minecraft:allium", 25, under_trees=True)
    flowers("blue_flowers", "minecraft:blue_orchid", 18, under_trees=True)
    for name in ("huge_brown_mushrooms", "huge_red_mushrooms"):
        kind = name[:-1]
        write(f"{NS}/worldgen/placed_feature/many_{name}.json", {"feature": f"minecraft:{kind}", "placement": spread(2)})
        PLACED.append(ref("many_" + name))
    vanilla_trees(vanilla)

def has_block(vanilla, name):
    return os.path.exists(os.path.join(vanilla, f"loot_table/blocks/{name}.json"))

# Vanilla's own tree features are what saplings grow into, so they get our species too.
SAPLINGS = [
    ("azalea", {"azalea": 1}), ("mega_jungle", {"jungle": 3, "kapok": 1}), ("jungle_bush", {"jungle_bush": 1}), ("jungle", {"jungle_young": 3, "jungle": 1}),
    ("super_birch", {"old_birch": 1}), ("birch", {"birch": 3, "birch_clump": 1}), ("cherry", {"cherry": 5, "great_cherry": 1}),
    ("pale_oak", {"pale_oak": 1}), ("dark_oak", {"dark_oak": 1}), ("swamp_oak", {"swamp_oak": 1}), ("fancy_oak", {"great_oak": 1}),
    ("oak", {"young_oak": 3, "oak": 3, "maple": 1}), ("mega_spruce", {"great_fir": 1, "fir": 3}), ("mega_pine", {"redwood": 1, "fir": 2}),
    ("spruce", {"spruce": 2, "young_spruce": 1}), ("pine", {"pine": 1}), ("acacia", {"acacia": 1}),
    ("tall_mangrove", {"mangrove": 1}), ("mangrove", {"mangrove": 1}),
    ("red_poplar", {"red_poplar": 1}), ("orange_poplar", {"orange_poplar": 1}), ("yellow_poplar", {"yellow_poplar": 1}),
]

def vanilla_trees(vanilla):
    folder = "worldgen/configured_feature" if v1.OLD else "worldgen/feature"
    for fn in sorted(os.listdir(os.path.join(vanilla, folder))):
        old = load(vanilla, f"{folder}/{fn}") if fn.endswith(".json") else {"type": "a folder"}
        if old["type"] != "minecraft:tree":
            continue
        name = fn[:-5]
        species = next((s for prefix, s in SAPLINGS if name.startswith(prefix)), None)
        if species is None:
            raise SystemExit(f"no species for vanilla tree {name}")
        options = {}
        if "bees" in name:
            options["bees"] = 0.002 if "0002" in name else 0.05 if "005" in name else 0.02 if "002" in name else 1.0
        if "mangrove" in name:
            options.update(water=5, extras=["propagules"])
        if name == "pale_oak_creaking":
            options["extras"] = ["pale_moss", "creaking_heart"]
        elif name == "pale_oak":
            options["extras"] = ["pale_moss"]
        if name == "jungle_tree":
            options["extras"] = ["cocoa", "vines"]
        body = trees_body(species, 0, **options)
        write(f"minecraft/{folder}/{fn}", v1.old_feature(body) if v1.OLD else body)

# ---------------------------------------------------------------- biomes

# Vanilla features that place vanilla trees or boulders, taken out of every biome.
REMOVED = {"trees_", "dark_forest_vegetation", "pale_garden_vegetation", "bamboo_vegetation", "forest_rock", "ice_spike"}

# biome: (tree features, rock features)
GROWS = {
    "plains": (["plains_trees", "bushes"], ["field_rocks"]),
    "sunflower_plains": (["plains_trees"], ["field_rocks"]),
    "snowy_plains": (["snowy_few"], ["snow_rocks"]),
    "ice_spikes": ([], ["ice_rocks"]),
    "desert": (["desert_trees"], ["desert_rocks"]),
    "swamp": (["swamp_trees"], []),
    "mangrove_swamp": (["mangrove_trees"], []),
    "forest": (["forest_giants", "forest_trees", "bushes"], ["forest_rocks"]),
    "flower_forest": (["flower_forest_trees"], []),
    "birch_forest": (["birch_trees", "bushes"], ["forest_rocks"]),
    "dark_forest": (["dark_forest_trees", "bushes", "huge_brown_mushrooms", "huge_red_mushrooms"], ["forest_rocks"]),
    "pale_garden": (["pale_trees"], []),
    "old_growth_birch_forest": (["old_birch_trees", "bushes"], ["forest_rocks"]),
    "old_growth_pine_taiga": (["pine_taiga_trees", "spruce_bushes"], ["elder_rocks"]),
    "old_growth_spruce_taiga": (["fir_giants", "spruce_taiga_trees", "spruce_bushes"], ["elder_rocks"]),
    "taiga": (["taiga_trees", "spruce_bushes"], ["forest_rocks"]),
    "snowy_taiga": (["snowy_taiga_trees"], ["snow_rocks"]),
    "savanna": (["savanna_giants", "savanna_trees", "dry_bushes"], ["savanna_rocks"]),
    "savanna_plateau": (["savanna_trees", "dry_bushes"], ["savanna_rocks"]),
    "windswept_hills": (["windswept_few", "spruce_bushes"], ["mountain_rocks"]),
    "windswept_gravelly_hills": (["windswept_few"], ["gravel_rocks"]),
    "windswept_forest": (["windswept_trees", "spruce_bushes"], ["mountain_rocks"]),
    "windswept_savanna": (["savanna_trees", "dry_bushes"], ["mountain_rocks"]),
    "jungle": (["jungle_trees", "jungle_bushes"], ["jungle_rocks"]),
    "sparse_jungle": (["sparse_jungle_trees", "jungle_bushes"], ["jungle_rocks"]),
    "bamboo_jungle": (["bamboo_jungle_trees", "jungle_bushes"], ["jungle_rocks"]),
    "badlands": (["mesquite_trees"], ["badlands_rocks"]),
    "eroded_badlands": ([], ["badlands_rocks"]),
    "wooded_badlands": (["badlands_trees", "dry_bushes"], ["badlands_rocks"]),
    "meadow": (["lone_oaks", "bushes"], ["field_rocks"]),
    "cherry_grove": (["cherry_trees"], ["field_rocks"]),
    "grove": (["grove_trees"], ["snow_rocks"]),
    "snowy_slopes": ([], ["peak_rocks"]),
    "frozen_peaks": ([], ["peak_rocks"]),
    "jagged_peaks": ([], ["peak_rocks"]),
    "stony_peaks": ([], ["mountain_rocks"]),
    "stony_shore": ([], ["shore_rocks"]),
    "river": (["river_trees", "bushes"], ["river_rocks"]),
    "frozen_river": (["snowy_few"], ["river_rocks"]),
    "dappled_forest": (["poplar_trees", "bushes"], ["forest_rocks"]),
    "ocean": ([], ["sea_rocks"]), "cold_ocean": ([], ["sea_rocks"]), "deep_cold_ocean": ([], []), "deep_ocean": ([], []),
    "frozen_ocean": ([], []), "deep_frozen_ocean": ([], []), "lukewarm_ocean": ([], ["sea_rocks"]), "deep_lukewarm_ocean": ([], []),
    "warm_ocean": ([], []), "mushroom_fields": ([], []), "dripstone_caves": ([], []), "deep_dark": ([], []),
}

NEW = {}        # name -> (base biome, biome whose ground it copies, (trees, rocks), change)

def biome(name, base, trees, rocks, ground=None):
    def deco(fn):
        NEW[name] = ("minecraft:" + base, "minecraft:" + (ground or base), (trees, rocks), fn)
        return fn
    return deco

@biome("alpine_meadow", "meadow", ["lone_oaks", "windswept_few"], ["mountain_rocks"])
def _(b):
    b["temperature"] = 0.4
    v1.tint(b, grass="#7fbf5a")

@biome("maple_woods", "forest", ["maple_trees", "bushes"], ["forest_rocks"])
def _(b):
    b["temperature"] = 0.6
    v1.tint(b, grass="#86b35a")

@biome("beech_forest", "forest", ["beech_trees", "bushes"], ["forest_rocks"])
def _(b):
    b["temperature"] = 0.65
    v1.tint(b, grass="#74b04c", foliage="#6fae3f")

@biome("elder_grove", "forest", ["elder_grove_giants", "elder_grove_trees", "many_bushes"], ["elder_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.65, 0.9
    plants = b["features"][VEGETATION]
    plants.insert(plants.index("minecraft:glow_lichen") + 1, "minecraft:patch_large_fern")
    v1.tint(b, grass="#4f9a3c", foliage="#3f8a30", fog="#b9d3c0")

@biome("sakura_valley", "cherry_grove", ["cherry_giants", "sakura_trees"], ["forest_rocks"])
def _(b):
    b["temperature"] = 0.65

@biome("lavender_fields", "plains", ["lone_cherries", "lavender", "bushes"], ["field_rocks"])
def _(b):
    v1.tint(b, grass="#8dbb6b")

@biome("golden_steppe", "plains", ["plains_trees", "dry_bushes"], ["moor_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 1.0, 0.2
    v1.add_feature(b, "minecraft:patch_dry_grass_badlands", before="minecraft:brown_mushroom_normal")
    v1.tint(b, grass="#b8b25a", foliage="#a6a24a")

@biome("heather_moor", "windswept_hills", ["windswept_few", "heather", "spruce_bushes"], ["moor_rocks"], ground="plains")
def _(b):
    b["temperature"] = 0.35
    v1.tint(b, grass="#8a9a5b", foliage="#7d8a4e", fog="#c3ccd4")

@biome("stone_pine_hills", "savanna", ["stone_pine_trees", "dry_bushes"], ["moor_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.95, 0.35
    v1.tint(b, grass="#a3b25c", foliage="#7f9a45")

@biome("baobab_savanna", "savanna", ["savanna_giants", "baobab_trees", "dry_bushes"], ["savanna_rocks"])
def _(b):
    v1.tint(b, grass="#c2b457", foliage="#a8a645")

@biome("larch_forest", "taiga", ["larch_trees", "spruce_bushes"], ["forest_rocks"])
def _(b):
    b["temperature"] = 0.28
    v1.tint(b, grass="#90a85a")

@biome("highland_taiga", "taiga", ["highland_taiga_trees", "spruce_bushes"], ["mountain_rocks"])
def _(b):
    b["temperature"] = 0.2

@biome("redwood_forest", "old_growth_spruce_taiga", ["redwood_giants", "redwood_understory", "spruce_bushes"], ["elder_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.45, 0.9
    v1.tint(b, grass="#5f9a4a", foliage="#4f8a3f", fog="#c0cfcb")

@biome("frost_fir_forest", "snowy_taiga", ["fir_giants", "frost_fir_trees"], ["snow_rocks"])
def _(b):
    v1.tint(b, fog="#cfdde8")

@biome("frozen_spires", "snowy_plains", ["snowy_few"], ["ice_rocks"])
def _(b):
    v1.tint(b, fog="#cfe2f2")

@biome("glacier", "frozen_peaks", [], ["ice_rocks"])
def _(b):
    b["temperature"] = -0.9

@biome("willow_marsh", "swamp", ["willow_giants", "willow_trees"], [])
def _(b):
    v1.tint(b, grass="#6f9a4c", foliage="#7aa650", water="#4c7a66")

@biome("kapok_jungle", "jungle", ["kapok_giants", "jungle_trees", "jungle_bushes"], ["jungle_rocks"])
def _(b):
    v1.tint(b, fog="#bcd8c4")

@biome("karst_jungle", "jungle", ["sparse_jungle_trees", "jungle_bushes"], ["karst_rocks"])
def _(b):
    v1.tint(b, grass="#5cc24a", fog="#cfe3dc")

@biome("painted_dunes", "desert", ["desert_trees"], ["dune_rocks"])
def _(b):
    v1.tint(b, sky="#7fb4e6")

@biome("red_canyons", "badlands", ["mesquite_trees"], ["canyon_rocks"])
def _(b):
    pass

@biome("palm_beach", "beach", ["palm_trees"], [])
def _(b):
    b["temperature"] = 0.95

@biome("red_tundra", "plains", ["snowy_few", "spruce_bushes"], ["moor_rocks"])
def _(b):
    b["temperature"] = 0.2
    v1.tint(b, grass="#a8603c", foliage="#a04a30", fog="#c9d3da")

@biome("birch_taiga", "taiga", ["birch_taiga_trees", "spruce_bushes"], ["forest_rocks"])
def _(b):
    b["temperature"] = 0.28
    v1.tint(b, grass="#86a765")

@biome("granite_shield", "taiga", ["shield_trees", "spruce_bushes"], ["shield_rocks"])
def _(b):
    b["temperature"] = 0.29
    v1.tint(b, grass="#7f9c5c")

@biome("peat_bog", "swamp", ["bog_trees", "heather", "spruce_bushes"], [])
def _(b):
    b["temperature"] = 0.35
    v1.tint(b, grass="#8a8047", foliage="#75743c", water="#5a4a33", fog="#c4c9c4")

@biome("cloud_forest", "forest", ["cloud_forest_trees", "many_bushes"], ["elder_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.5, 1.0
    plants = b["features"][VEGETATION]
    plants.insert(plants.index("minecraft:glow_lichen") + 1, "minecraft:patch_large_fern")
    v1.tint(b, grass="#5fa556", foliage="#4c9445", fog="#dde6e6", sky="#a9c3d6")

@biome("bluebell_wood", "birch_forest", ["bluebell_trees", "bluebells", "bushes"], ["forest_rocks"])
def _(b):
    b["temperature"] = 0.62
    v1.tint(b, grass="#6cab55", foliage="#74b548")

@biome("aspen_glade", "birch_forest", ["aspen_trees", "daisies", "bushes"], ["field_rocks"])
def _(b):
    b["temperature"] = 0.5
    v1.tint(b, grass="#9cbd5c")

@biome("poppy_meadows", "plains", ["lone_oaks", "poppies", "bushes"], ["field_rocks"])
def _(b):
    b["temperature"] = 0.75
    v1.tint(b, grass="#93bc58")

@biome("mushroom_woods", "dark_forest", ["mushroom_woods_trees", "many_huge_brown_mushrooms", "many_huge_red_mushrooms", "bushes"], ["elder_rocks"])
def _(b):
    b["temperature"] = 0.65
    v1.tint(b, grass="#6f8a55", foliage="#5f7a48", fog="#b7adc0")

@biome("chalk_downs", "plains", ["plains_trees", "daisies", "bushes"], ["chalk_rocks"])
def _(b):
    b["temperature"] = 0.7
    v1.tint(b, grass="#93c265")

@biome("cypress_hills", "savanna", ["cypress_trees", "dry_bushes"], ["moor_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.95, 0.35
    v1.tint(b, grass="#a9b45f", foliage="#5f8040")

@biome("olive_grove", "plains", ["olive_trees", "lavender", "dry_bushes"], ["field_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.92, 0.4
    v1.tint(b, grass="#a5b866", foliage="#8a9f5e")

@biome("palm_grove", "plains", ["palm_grove_trees", "jungle_bushes"], ["jungle_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.95, 0.8
    v1.tint(b, grass="#7cc04e", foliage="#5fb03a")

@biome("bamboo_highlands", "bamboo_jungle", ["bamboo_jungle_trees", "jungle_bushes"], ["karst_rocks"])
def _(b):
    v1.tint(b, grass="#6cc454", fog="#cfe6dc")

@biome("dragon_blood_hills", "savanna", ["dragon_blood_giants", "dragon_blood_trees", "dry_bushes"], ["moor_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 1.1, 0.25
    v1.tint(b, grass="#a9a862", foliage="#8a9350", fog="#e3d5c3", sky="#8fb6e0")

@biome("salt_flats", "desert", [], ["chalk_rocks"])
def _(b):
    v1.tint(b, sky="#8fbfe8", fog="#e6e8e4")

@biome("volcanic_fields", "savanna", ["volcanic_trees", "dry_bushes"], ["volcanic_rocks"])
def _(b):
    b["temperature"] = 1.6
    v1.tint(b, grass="#7f8a4a", foliage="#77803f", fog="#b3aca8")

@biome("cypress_swamp", "swamp", ["cypress_swamp_trees"], [])
def _(b):
    v1.tint(b, grass="#66893f", foliage="#5e8a3c", water="#53663a")

@biome("volcano", "windswept_gravelly_hills", [], [])
def _(b):
    b["temperature"], b["downfall"] = 1.8, 0.1
    b["features"][8].remove("minecraft:spring_water")
    b["features"][1].remove("minecraft:lake_lava_surface")
    v1.add_feature(b, ref("volcano"), step=2)
    spawns = b["attributes"]["minecraft:gameplay/natural_mob_spawns"]["argument"]["spawns_by_category"]
    spawns.pop("creature")
    spawns["monster"].append({"type": "minecraft:magma_cube", "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 3}, "weight": 40})
    b["attributes"]["minecraft:visual/ambient_particles"] = {"argument": [{"particle": {"type": "minecraft:white_ash"}, "probability": 0.02}], "modifier": "append"}
    v1.tint(b, grass="#6f7440", foliage="#6b6f3a", sky="#8a93a3", fog="#a39a96")

# Biomes out of a fairy tale: grand cloud trees, and colors that no real place has.
def ferns(b):
    plants = b["features"][VEGETATION]
    plants.insert(plants.index("minecraft:glow_lichen") + 1, "minecraft:patch_large_fern")

@biome("cloudwood", "forest", ["cloud_giants", "cloudwood_trees", "firefly_bushes", "daisies", "bushes"], ["elder_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.65, 0.9
    ferns(b)
    v1.tint(b, grass="#6cc65c", foliage="#7bd65f", water="#4aa3c9", fog="#dfeaec", sky="#a5cfe8")

@biome("blossom_heights", "cherry_grove", ["blossom_giants", "blossom_cloud_trees", "firefly_bushes"], ["chalk_rocks"])
def _(b):
    b["temperature"] = 0.65
    v1.tint(b, grass="#a3cf86", water="#7fb4e8", fog="#f4dfe9", sky="#b4c8f4")

@biome("moonglow_grove", "forest", ["moon_giants", "moon_trees", "firefly_bushes", "blue_flowers"], ["elder_rocks"])
def _(b):
    b["temperature"], b["downfall"] = 0.45, 0.9
    ferns(b)
    v1.tint(b, grass="#56cbb8", foliage="#55efe2", water="#2fc4cf", fog="#a8d8dc", sky="#6f9fdc")

@biome("amethyst_vale", "forest", ["storey_giants", "storey_trees", "violet_flowers"], ["amethyst_rocks"])
def _(b):
    b["temperature"] = 0.6
    v1.tint(b, grass="#a58be6", foliage="#cf86ff", water="#7a63d6", fog="#d3c5ea", sky="#a59ce8")

def is_removed(name):
    return any(name.startswith("minecraft:" + r) for r in REMOVED)

def outfit(b, grows, exists):
    """Takes vanilla's trees out and puts ours in, in one fixed order so no two biomes disagree."""
    b["features"] = [[f for f in step if not is_removed(f) and exists(f)] for step in b["features"]]
    while len(b["features"]) <= VEGETATION:
        b["features"].append([])
    trees, rocks = ({ref(n) for n in names} for names in grows)
    unknown = trees - set(PLACED) | rocks - set(ROCK_ORDER)
    if unknown:
        raise SystemExit(f"unknown features {unknown}")
    b["features"][ROCKS] = [f for f in ROCK_ORDER if f in rocks] + b["features"][ROCKS]
    b["features"][VEGETATION] = [f for f in PLACED if f in trees] + b["features"][VEGETATION]

def biomes(vanilla):
    def exists(f):
        return not f.startswith("minecraft:") or os.path.exists(os.path.join(vanilla, "worldgen/placed_feature", f.split(":")[1] + ".json"))
    names = {fn[:-5] for fn in os.listdir(os.path.join(vanilla, "worldgen/biome"))}
    for name in sorted(names):
        b = load(vanilla, f"worldgen/biome/{name}.json")
        if name in GROWS:
            outfit(b, GROWS[name], exists)
            write(f"minecraft/worldgen/biome/{name}.json", b)
        elif any(is_removed(f) for step in b["features"] for f in step):
            raise SystemExit(f"{name} still has vanilla trees")
    for name, (base, _, grows, change) in NEW.items():
        b = load(vanilla, f"worldgen/biome/{base.split(':')[1]}.json")
        change(b)
        outfit(b, grows, exists)
        write(f"{NS}/worldgen/biome/{name}.json", b)
    for name, (base, _, change) in v1.CAVES.items():
        b = load(vanilla, f"worldgen/biome/{base.split(':')[1]}.json")
        change(b)
        outfit(b, ([], []), exists)
        write(f"{NS}/worldgen/biome/{name}.json", b)

# ---------------------------------------------------------------- where biomes lie

# Hotter than any ordinary land: the climate that VolcanoShape.java gives the cone and the land around its foot.
VOLCANO_HEAT = {"cone": [1.85, 2.0], "fields": [1.55, 1.85]}

TEMPERATURES = [(-1.0, -0.45), (-0.45, -0.15), (-0.15, 0.2), (0.2, 0.55), (0.55, 1.0)]
HUMIDITIES = [(-1.0, -0.35), (-0.35, -0.1), (-0.1, 0.1), (0.1, 0.3), (0.3, 1.0)]
HILLY = -0.2                    # erosion below this counts as hilly land

# Rows run from frozen to hot, columns from dry to wet. Each side of a valley (weirdness below or above 0) and hilly
# or flat land pick from their own table, so neighbouring regions with one climate still look different.
FLAT_A = """
snowy_plains   snowy_plains    snowy_taiga       snowy_taiga     frost_fir_forest
heather_moor   plains          larch_forest      taiga           redwood_forest
flower_forest  plains          forest            birch_forest    dark_forest
golden_steppe  savanna         stone_pine_hills  jungle          kapok_jungle
desert         desert          painted_dunes     baobab_savanna  jungle
"""
FLAT_B = """
ice_spikes        snowy_plains     frozen_spires    snowy_taiga              taiga
plains            plains           maple_woods      old_growth_pine_taiga    old_growth_spruce_taiga
sunflower_plains  lavender_fields  beech_forest     old_growth_birch_forest  elder_grove
golden_steppe     baobab_savanna   plains           sparse_jungle            bamboo_jungle
desert            painted_dunes    desert           savanna                  sparse_jungle
"""
HILLY_A = """
snowy_plains   frozen_spires    snowy_taiga       frost_fir_forest  frost_fir_forest
heather_moor   heather_moor     maple_woods       highland_taiga    redwood_forest
flower_forest  lavender_fields  beech_forest      forest            elder_grove
golden_steppe  dragon_blood_hills          stone_pine_hills  karst_jungle      kapok_jungle
desert         painted_dunes    red_canyons       baobab_savanna    karst_jungle
"""
HILLY_B = """
ice_spikes        frozen_spires   snowy_taiga       highland_taiga  highland_taiga
heather_moor      plains          larch_forest      highland_taiga  old_growth_spruce_taiga
sunflower_plains  sakura_valley   forest            birch_forest    dark_forest
savanna           baobab_savanna  stone_pine_hills  sparse_jungle   karst_jungle
painted_dunes     desert          red_canyons       savanna         jungle
"""
# Deep inland other biomes take over. The continents rise slowly towards their middle, so this adds few borders.
FAR_FLAT_A = """
snowy_plains   frozen_spires   snowy_taiga      frost_fir_forest  frost_fir_forest
red_tundra     red_tundra      birch_taiga      granite_shield    cloud_forest
poppy_meadows  chalk_downs     bluebell_wood    aspen_glade       mushroom_woods
olive_grove    cypress_hills   olive_grove      palm_grove        bamboo_highlands
salt_flats     desert          volcanic_fields  baobab_savanna    jungle
"""
FAR_FLAT_B = """
ice_spikes     snowy_plains     snowy_taiga    snowy_taiga     taiga
red_tundra     red_tundra       moonglow_grove  granite_shield  cloud_forest
poppy_meadows  blossom_heights  amethyst_vale   bluebell_wood   cloudwood
golden_steppe  olive_grove      cypress_hills  palm_grove      kapok_jungle
salt_flats     volcanic_fields  painted_dunes  savanna         sparse_jungle
"""
FAR_HILLY_A = """
snowy_plains     frozen_spires  snowy_taiga       frost_fir_forest  highland_taiga
heather_moor     red_tundra     granite_shield    granite_shield    cloud_forest
amethyst_vale    poppy_meadows  aspen_glade       bluebell_wood     cloudwood
dragon_blood_hills  cypress_hills  stone_pine_hills  bamboo_highlands  karst_jungle
volcanic_fields  painted_dunes  volcanic_fields   baobab_savanna    karst_jungle
"""
FAR_HILLY_B = """
ice_spikes       frozen_spires  highland_taiga  highland_taiga  frost_fir_forest
red_tundra       moonglow_grove  birch_taiga     highland_taiga  old_growth_spruce_taiga
aspen_glade      blossom_heights  chalk_downs     beech_forest    mushroom_woods
golden_steppe    cypress_hills  olive_grove     karst_jungle    bamboo_highlands
volcanic_fields  desert         red_canyons     savanna         jungle
"""
def rows(table):
    return [row.split() for row in table.strip().splitlines()]

# (far inland, hilly, side of the valley) -> table
TABLES = {(far, hilly, side): rows(tables[far][hilly * 2 + side]) for far in (0, 1) for hilly in (0, 1) for side in (0, 1)
          for tables in [((FLAT_A, FLAT_B, HILLY_A, HILLY_B), (FAR_FLAT_A, FAR_FLAT_B, FAR_HILLY_A, FAR_HILLY_B))]}
CONTINENT = [(-1.2, 0.03), (0.03, 0.3), (0.3, 1.0)]     # coast and near it, inland, far inland
# Vanilla's ordinary lowland biomes: only these are swapped by the tables.
LOWLAND = {"snowy_plains", "ice_spikes", "snowy_taiga", "taiga", "plains", "sunflower_plains", "forest", "flower_forest", "birch_forest",
           "old_growth_birch_forest", "dark_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga", "savanna", "jungle",
           "sparse_jungle", "bamboo_jungle", "desert"}
# Other vanilla biomes give one side of the valley to one of ours.
OTHER_SIDE = {"meadow": "alpine_meadow", "cherry_grove": "sakura_valley", "badlands": "red_canyons", "eroded_badlands": "red_canyons",
              "frozen_peaks": "glacier", "windswept_hills": "heather_moor"}
# These would swallow a biome of vanilla's whole, so it keeps the drier lands (up to this humidity band).
KEEPS_DRY = {"cherry_grove": 0, "eroded_badlands": 0, "frozen_peaks": 1}
RIVER_HALF = 0.02               # how much of a valley line is river biome; the banks belong to the land around them

def span(v):
    return (v, v) if isinstance(v, (int, float)) else tuple(v)

def middle(v):
    a, b = span(v)
    return (a + b) / 2

def band(bands, v):
    m = middle(v)
    return next((i for i, (a, b) in enumerate(bands) if m < b), len(bands) - 1)

def full(name):
    return ref(name) if name in NEW else "minecraft:" + name

def situation(p):
    """Which kind of land this is: continent band, hilly or not, side of the valley, temperature row and humidity column."""
    return (band(CONTINENT, p["continentalness"]), int(middle(p["erosion"]) < HILLY), int(middle(p["weirdness"]) >= 0),
            band(TEMPERATURES, p["temperature"]), band(HUMIDITIES, p["humidity"]))

def pick(p):
    continent, hilly, side, t, h = situation(p)
    return full(TABLES[int(continent == 2), hilly, side][t][h])

def swamp(p):
    _, _, side, t, h = situation(p)
    return ref("peat_bog" if t < 2 else "willow_marsh" if side else "cypress_swamp") if t < 2 or side or h > 2 else "minecraft:swamp"

def by_climate(p, choose):
    """Splits land that vanilla lists as one wherever our choice changes within it."""
    pieces = [{**p, "continentalness": list(c), "temperature": list(t), "humidity": list(h)} for t in overlapping(TEMPERATURES, p["temperature"])
              for h in overlapping(HUMIDITIES, p["humidity"]) for c in overlapping(CONTINENT, p["continentalness"])]
    names = [choose(q) for q in pieces]
    return [(names[0], p)] if len(set(names)) == 1 else list(zip(names, pieces))

def overlapping(bands, v):
    a, b = span(v)
    return [(max(a, x), min(b, y)) for x, y in bands if min(b, y) - max(a, x) > 1e-6] or [(a, b)]

def placement(vanilla, report, choose=pick, other={}, caves=(), volcanic="volcanic_fields"):
    """Writes the biome map of new worlds. An add-on passes its own choice for ordinary land, for other vanilla biomes, and its caves."""
    out, seen = [], set()
    def put(name, p):
        key = name + json.dumps(p, sort_keys=True)
        if key not in seen:
            seen.add(key)
            out.append({"biome": name, "parameters": p})
    for e in json.load(open(report))["biomes"]:
        p, name = e["parameters"], e["biome"].split(":")[1]
        if isinstance(p["depth"], list):
            put(e["biome"], p)
            continue
        inland = span(p["continentalness"])[0] >= -0.19 and "swamp" not in name and not any(o in name for o in v1.OCEANS)
        if span(p["weirdness"]) == (-0.05, 0.05) and inland:
            # A valley line: river in the middle, and on each bank what grows on that side of the valley.
            frozen = middle(p["temperature"]) < -0.45
            put("minecraft:frozen_river" if frozen else "minecraft:river", {**p, "weirdness": [-RIVER_HALF, RIVER_HALF]})
            for weird in ([-0.05, -RIVER_HALF], [RIVER_HALF, 0.05]):
                for biome_name, bank in by_climate({**p, "weirdness": weird}, choose):
                    put(biome_name, bank)
            continue
        if name in LOWLAND:
            for biome_name, land in by_climate(p, choose):
                put(biome_name, land)
        elif name in other:
            for biome_name, land in by_climate(p, other[name]):
                put(biome_name, land)
        elif name == "swamp":
            for biome_name, land in by_climate(p, swamp):
                put(biome_name, land)
        elif name == "beach" and middle(p["temperature"]) > 0.2:
            put(ref("palm_beach"), p)
        elif name in OTHER_SIDE and middle(p["weirdness"]) >= 0 and band(HUMIDITIES, p["humidity"]) > KEEPS_DRY.get(name, -1):
            put(ref(OTHER_SIDE[name]), p)
        else:
            put(e["biome"], p)

    def cave(name, **ranges):
        put(name if ":" in name else ref(name), {"continentalness": [-0.19, 0.8], "depth": [0.2, 0.9], "erosion": [-1.0, 1.0], "humidity": [-1.0, 1.0],
                        "offset": 0.0, "temperature": [-1.0, 1.0], "weirdness": [-1.0, 1.0], **ranges})
    cave("fungal_caves", humidity=[0.3, 0.7], temperature=[-0.45, 0.55], weirdness=[-0.85, -0.2])
    cave("frost_caves", humidity=[-1.0, 0.3], temperature=[-1.0, -0.45], weirdness=[-0.5, 0.5])
    cave("underground_jungle", humidity=[0.3, 0.7], temperature=[0.2, 1.0], weirdness=[0.2, 0.85])

    for name, part in (("volcano", "cone"), (volcanic, "fields")):
        everywhere = [-2.0, 2.0]
        # The same two depths as every other surface biome. With any depth allowed they would win high in the air and deep down.
        for depth in (0.0, 1.0):
            put(name if ":" in name else ref(name), {"continentalness": everywhere, "depth": depth, "erosion": everywhere, "humidity": everywhere,
                            "offset": 0.0, "temperature": VOLCANO_HEAT[part], "weirdness": everywhere})

    for name, ranges in caves:
        cave(name, **ranges)

    used = {e["biome"] for e in out}
    # Minecraft refuses to load a world where two entries share a climate. Only caves have ranges of their own, so check those.
    ranges = [(e["biome"], [span(v) for k, v in e["parameters"].items() if k != "offset"]) for e in out]
    for name, mine in ranges:
        if isinstance(mine[1], tuple) and mine[1][0] < mine[1][1]:
            for other_name, theirs in ranges:
                if theirs is not mine and all(min(b, d) > max(a, c) or a == b == c for (a, b), (c, d) in zip(mine, theirs)):
                    raise SystemExit(f"{name} and {other_name} overlap: {mine} {theirs}")

    vanilla_names = {e["biome"] for e in json.load(open(report))["biomes"]}
    missing = [n for n in NEW if ref(n) not in used] + sorted(vanilla_names - used)
    if missing:
        raise SystemExit(f"biomes that lie nowhere: {missing}")
    preset = load(vanilla, "worldgen/world_preset/normal.json")
    preset["dimensions"]["minecraft:overworld"]["generator"]["biome_source"] = {"type": "minecraft:multi_noise", "biomes": out}
    preset["dimensions"]["minecraft:the_nether"]["generator"] = nether.generator(volcanic.startswith(nether.BOP))
    write("minecraft/worldgen/world_preset/normal.json", preset)

# ---------------------------------------------------------------- giant trees

GIANTS = {
    "giant_oak": ("elder_grove", {"world_oak": 1}),
    "giant_cherry": ("sakura_valley", {"world_cherry": 1}),
    "giant_willow": ("willow_marsh", {"world_willow": 1}),
    "giant_kapok": ("kapok_jungle", {"world_kapok": 1}),
}

def giants():
    for name, (where, species) in GIANTS.items():
        write(f"{NS}/worldgen/structure/{name}.json", {
            "type": ref("giant_tree"), "biomes": ref(where), "spawn_overrides": {}, "step": "surface_structures",
            "chance": 0.65, "trees": [{"tree": k, "weight": w} for k, w in species.items()]})
    write(f"{NS}/worldgen/structure_set/giant_trees.json", {
        "structures": [{"structure": ref(name), "weight": 1} for name in GIANTS],
        "placement": {"type": "minecraft:random_spread", "spacing": 7, "separation": 4, "salt": 740213655,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 9}}})

# ---------------------------------------------------------------- ground and tags

# Grassy land where a cliff shows bare rock. Deserts, badlands, beaches and peaks have their own ground.
ROCKY = ["plains", "sunflower_plains", "forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "dark_forest", "taiga",
         "snowy_taiga", "snowy_plains", "old_growth_pine_taiga", "old_growth_spruce_taiga", "savanna", "savanna_plateau", "jungle",
         "sparse_jungle", "bamboo_jungle", "meadow", "cherry_grove", "grove", "windswept_forest", "river", "frozen_river", "pale_garden"]

def cliffs():
    def state(name):
        return {"type": "minecraft:block", "result_state": {"Name": "minecraft:" + name} if v1.OLD else "minecraft:" + name}
    def when(condition, then):
        return {"type": "minecraft:condition", "if_true": condition, "then_run": then}
    def patch(noise, lo, hi, name):
        return when({"type": "minecraft:noise_threshold", "noise": noise, "min_threshold": lo, "max_threshold": hi}, state(name))
    grassy = ["minecraft:" + n for n in ROCKY] + [ref(n) for n, (base, ground, _, _) in NEW.items() if ground.split(":")[1] in ROCKY]
    def on(biomes, *rules):
        return when({"type": "minecraft:biome", "biome_is": [ref(b) for b in biomes]}, {"type": "minecraft:sequence", "sequence": list(rules)})
    steep = {"type": "minecraft:steep"}
    own = [
        on(["volcanic_fields"], patch("minecraft:gravel", 0.08, 9.0, "gravel"), patch("minecraft:surface", 0.1, 9.0, "blackstone"),
           patch("minecraft:surface", -0.12, 0.1, "smooth_basalt"), when(steep, state("smooth_basalt"))),
        on(["volcano"], patch("minecraft:surface", 0.15, 9.0, "smooth_basalt"), state("blackstone")),
        on(["salt_flats"], patch("minecraft:gravel", 0.12, 9.0, "diorite"), patch("minecraft:surface", 0.3, 9.0, "white_terracotta"), state("calcite")),
        on(["chalk_downs"], when(steep, {"type": "minecraft:sequence", "sequence": [patch("minecraft:surface", 0.2, 9.0, "diorite"), state("calcite")]})),
        on(["granite_shield"], when(steep, state("granite")), patch("minecraft:gravel", 0.14, 0.2, "stone"), patch("minecraft:surface", 0.28, 9.0, "granite")),
        on(["red_tundra"], patch("minecraft:gravel", 0.1, 0.2, "coarse_dirt")),
        on(["dragon_blood_hills"], when(steep, state("granite")), patch("minecraft:gravel", 0.1, 0.2, "coarse_dirt"),
           patch("minecraft:surface", 0.3, 9.0, "granite")),
        on(["peat_bog"], patch("minecraft:gravel", 0.12, 0.2, "mud"), patch("minecraft:gravel", -0.2, -0.12, "podzol")),
    ]
    return own + [when({"type": "minecraft:biome", "biome_is": grassy}, when({"type": "minecraft:steep"}, {"type": "minecraft:sequence", "sequence": [
        patch("minecraft:surface", 0.12, 0.3, "andesite"), patch("minecraft:surface", -0.32, -0.2, "tuff"),
        patch("minecraft:gravel", 0.1, 0.16, "mossy_cobblestone"), state("stone")]}))]

def ground_like():
    like = {}
    for name, (_, ground, *_) in {**NEW, **v1.CAVES}.items():
        like.setdefault(ground, []).append(ref(name))
    return like

def surface_changer(changed):
    like = ground_like()
    def names(v):
        return [v] if isinstance(v, str) else v
    def change(node):
        if node.get("type") == "minecraft:biome" and "biome_is" in node:
            now = names(node["biome_is"])
            extra = [b for v in now for b in like.get(v, []) if b not in now]
            if extra:
                node["biome_is"] = now + extra
                changed[0] += 1
        if node.get("type") == "minecraft:sequence":
            # Both lists of ground by biome (top layer and the one under it) start with the frozen peaks.
            first = node["sequence"][0]
            condition = first.get("if_true") if isinstance(first, dict) else None
            biomes_named = names(condition.get("biome_is", [])) if isinstance(condition, dict) else []
            if [n for n in biomes_named if n.startswith("minecraft:")] == ["minecraft:frozen_peaks"]:
                node["sequence"][:0] = cliffs()
                changed[0] += 1
                changed[1] += 1
    return change

def surface(vanilla, ns):
    """Ground rules. 26.1 and 26.2 keep them in the noise settings, later versions in many small files."""
    changed = [0, 0]
    if v1.OLD:
        ns["surface_rule"] = walk(ns["surface_rule"], surface_changer(changed))
    else:
        base = os.path.join(vanilla, "worldgen/material_rule")
        for dirpath, _, files in os.walk(base):
            for fn in files:
                rel = os.path.relpath(os.path.join(dirpath, fn), base)
                before = changed[0]
                data = walk(load(vanilla, "worldgen/material_rule/" + rel), surface_changer(changed))
                if changed[0] > before:
                    write("minecraft/worldgen/material_rule/" + rel, data)
    if changed[1] != 2:
        raise SystemExit(f"vanilla's ground rules changed shape: found {changed[1]} places for cliffs instead of 2")

def tags(vanilla):
    like = {}
    for name, (base, *_) in {**NEW, **v1.CAVES}.items():
        like.setdefault(base, []).append(ref(name))
    base = os.path.join(vanilla, "tags/worldgen/biome")
    for dirpath, _, files in os.walk(base):
        for fn in files:
            rel = os.path.relpath(os.path.join(dirpath, fn), base)
            values = load(vanilla, "tags/worldgen/biome/" + rel)["values"]
            extra = sorted({b for v in values if isinstance(v, str) for b in like.get(v, [])})
            if extra:
                write("minecraft/tags/worldgen/biome/" + rel, {"replace": False, "values": extra})
    # Common tags that vanilla has no version of; ClimateZone.java reads this one.
    write("c/tags/worldgen/biome/is_swamp.json", {"replace": False, "values": [ref("willow_marsh"), ref("peat_bog"), ref("cypress_swamp")]})
