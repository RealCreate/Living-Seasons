#!/usr/bin/env python3
"""Moves the data files of a freshly copied mod from the 26.1.2 format to the 26.4 one, in place.

    python3 yungs/tools/data.py <our folder>        # port.py runs before this

Run it once per mod. It also lets the structures appear in our own biomes, and runs the game's own upgrade on the
structure files (.nbt), so the game doesn't have to do that while a world is being made. Needs JAVA_HOME = Java 25.
"""
import json
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent

# Biome tags that other loaders or old versions of Fabric API had, and what they are called now.
OLD_TAGS = {'is_mesa': 'is_badlands', 'in_mesa': 'is_badlands', 'in_jungle': 'is_jungle', 'in_nether': 'is_nether'}

# Our biomes, next to something they are like. Lists that name a whole group of vanilla's (#minecraft:is_forest) have ours
# in them already. All of them are optional: they only exist in worlds with our terrain.
LIKE = {
    'minecraft:plains': ['golden_steppe', 'lavender_fields', 'chalk_downs', 'poppy_meadows'],
    '#c:is_plains': ['golden_steppe', 'lavender_fields', 'chalk_downs', 'poppy_meadows'],
    'minecraft:meadow': ['alpine_meadow', 'heather_moor', 'sakura_valley'],
    'minecraft:savanna': ['baobab_savanna', 'stone_pine_hills', 'olive_grove'],
    'minecraft:desert': ['painted_dunes', 'salt_flats'],
    '#c:is_desert': ['painted_dunes', 'salt_flats'],
    'minecraft:swamp': ['willow_marsh', 'peat_bog', 'cypress_swamp'],
    '#minecraft:is_taiga': ['red_tundra'],
    '#minecraft:is_jungle': ['palm_grove'],
    'minecraft:snowy_slopes': ['glacier'],
    'minecraft:ice_spikes': ['frozen_spires', 'frost_caves'],
    'minecraft:lush_caves': ['fungal_caves', 'underground_jungle'],
}


def with_namespace(name):
    return name if ':' in name else 'minecraft:' + name


def all_of(conditions):
    return conditions[0] if len(conditions) == 1 else {'type': 'minecraft:all_of', 'terms': conditions}


def entity_predicate(predicate):
    return {with_namespace({'type': 'entity_type'}.get(k, k)): v for k, v in predicate.items()}


def convert(node, loot):
    if isinstance(node, list):
        return [convert(v, loot) for v in node]
    if not isinstance(node, dict):
        return node
    if 'Name' in node and set(node) <= {'Name', 'Properties'}:
        return {'id': node['Name'], 'properties': node['Properties']} if node.get('Properties') else node['Name']
    if loot and set(node) == {'min', 'max'}:
        return {'type': 'minecraft:uniform', **node}
    if {'minCount', 'maxCount'} <= set(node):
        low, high = node['minCount'], node['maxCount']
        count = low if low == high else {'type': 'minecraft:uniform', 'min_inclusive': low, 'max_inclusive': high}
        return {'type': node['type'], 'weight': node['weight'], 'count': count}
    out = {}
    for key, value in node.items():
        if key == 'components':
            out[key] = value
            continue
        value = convert(value, loot)
        if key == 'condition' and isinstance(value, str) and 'type' not in node:
            out['type'] = with_namespace(value)
        elif key == 'function' and isinstance(value, str) and loot:
            out['type'] = with_namespace(value)
        elif key == 'functions':
            if value:
                # A potion loses its contents when the stack is already bigger than one, so the count comes last.
                value = sorted(value, key=lambda m: m.get('type') == 'minecraft:set_count')
                out['modifier'] = value[0] if len(value) == 1 else value
        elif key == 'conditions' and isinstance(value, list):
            if value:
                out['condition'] = all_of(value)
        elif key in ('requirements', 'player', 'entity', 'location', 'source', 'projectile') and isinstance(value, list) and value and isinstance(value[0], dict):
            out[key] = all_of(value)
        else:
            out[key] = value
    if out.get('type') == 'minecraft:entity_properties' and 'predicate' in out:
        out['predicate'] = entity_predicate(out['predicate'])
    if out.get('type') == 'minecraft:tag' and 'name' in out:
        out['items'] = '#' + out.pop('name').replace('minecraft:music_discs', 'c:music_discs')
    if set(out) == {'loot_table'}:
        out = {'loot_tables': out['loot_table']}
    if set(out) == {'item'}:
        out = {'id': out['item']}
    return out


def biome_tag(data):
    values, seen = [], set()

    def add(name, required):
        if name not in seen:
            seen.add(name)
            values.append(name if required else {'id': name, 'required': False})

    for value in data['values']:
        name, required = (value, True) if isinstance(value, str) else (value['id'], value.get('required', True))
        if name.startswith('#byg:') or name.startswith('byg:'):
            continue  # Not made for this version, and never will be.
        if name.startswith(('#forge:', '#c:')):
            tag = name.split(':')[1]
            tag = OLD_TAGS.get(tag, tag)
            name, required = '#c:' + (tag if tag.startswith('is_') else 'is_' + tag), False
        add(name, required)
        for ours in LIKE.get(name, []):
            add('livingseasons:' + ours, False)
    return {'values': values}


def main():
    folder = HERE / sys.argv[1] / 'resources'
    changed = 0
    for file in sorted(folder.glob('data/**/*.json')):
        parts = file.relative_to(folder / 'data').parts[1:]
        old = json.loads(file.read_text())
        new = old
        if parts[:3] == ('tags', 'worldgen', 'biome'):
            new = biome_tag(old)
        elif parts[0] in ('loot_table', 'advancement', 'predicate') or parts[:2] in (
                ('worldgen', 'processor_list'), ('worldgen', 'structure'), ('worldgen', 'configured_feature')):
            new = convert(old, parts[0] == 'loot_table')
        if new != old:
            file.write_text(json.dumps(new, indent=2, ensure_ascii=False) + '\n')
            changed += 1
    print('changed', changed, 'json files')
    subprocess.run([HERE.parent / 'gradlew', '-q', '-p', HERE.parent, ':yungs:upgradeStructures', f'-Pfolder={folder}'], check=True)


if __name__ == '__main__':
    main()
