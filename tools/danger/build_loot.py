#!/usr/bin/env python3
"""Writes the loot tables of net.livingseasons.danger: what fights (fight_1 to 4) and treasure chests (chest_1 to 4) add.

Tier 1 is for danger levels I to V, 2 for VI to X, 3 for XI to XV and 4 for XVI to XX.
Run it from anywhere: python3 tools/danger/build_loot.py
"""
import json
import pathlib

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/data/livingseasons/loot_table/danger"


def item(name, weight, low=1, high=1, enchant=None):
    entry = {"type": "minecraft:item", "name": "minecraft:" + name, "weight": weight}
    if high > 1:
        entry["modifier"] = {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}
    if enchant:
        entry["modifier"] = {"type": "minecraft:enchant_with_levels",
                             "levels": {"type": "minecraft:uniform", "min": enchant[0], "max": enchant[1]},
                             "options": "#minecraft:on_random_loot"}
    return entry


def gear(material, weight, enchant):
    return [item(f"{material}_{piece}", weight, enchant=enchant)
            for piece in ("sword", "axe", "pickaxe", "spear", "helmet", "chestplate", "leggings", "boots")]


TIERS = {
    1: [item("iron_ingot", 20, 2, 4), item("gold_ingot", 14, 1, 3), item("emerald", 14, 1, 3), item("experience_bottle", 12, 1, 3),
        item("golden_carrot", 10, 1, 3), item("book", 6, 1, 3), item("diamond", 3), *gear("iron", 2, (5, 12))],
    2: [item("emerald", 16, 2, 5), item("experience_bottle", 14, 2, 5), item("diamond", 10), item("ender_pearl", 8, 1, 2),
        item("golden_apple", 6), item("book", 6, enchant=(10, 20)), *gear("iron", 2, (15, 25)), *gear("diamond", 1, (5, 15))],
    3: [item("emerald", 14, 4, 8), item("diamond", 16, 1, 3), item("experience_bottle", 14, 3, 7), item("golden_apple", 10, 1, 2),
        item("book", 8, enchant=(20, 30)), item("netherite_scrap", 4), *gear("diamond", 2, (15, 28))],
    4: [item("diamond", 20, 2, 5), item("experience_bottle", 14, 6, 12), item("golden_apple", 12, 2, 3), item("netherite_scrap", 10, 1, 2),
        item("book", 10, enchant=(30, 39)), item("totem_of_undying", 2), item("netherite_upgrade_smithing_template", 2),
        item("enchanted_golden_apple", 1), *gear("diamond", 3, (28, 39))],
}

OUT.mkdir(parents=True, exist_ok=True)
for tier, entries in TIERS.items():
    for kind, rolls in (("fight", 1), ("chest", {"type": "minecraft:uniform", "min": 1, "max": 3})):
        table = {"type": "minecraft:" + ("entity" if kind == "fight" else "chest"), "pools": [{"rolls": rolls, "entries": entries}]}
        (OUT / f"{kind}_{tier}.json").write_text(json.dumps(table, indent=2) + "\n")
