#!/usr/bin/env python3
"""Draws what the season bosses leave behind, the season weapons and the altar, and writes their models, recipes, runes, tags,
the structure of the season circles and all names. Run it from anywhere. All of it is our own drawing."""
import json
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "end"))
from build_end import ASSETS, DATA, NS, cloud, hexes, rng, save, spread  # noqa: E402

BOSSES = {
    # season, material, heart, offering, weapon, rune for weapons, rune for armor
    "thorn_stag": ("spring", "living_thorn", "thornheart", "blossom_wreath", "thornlance", "bramble", "second_spring"),
    "cinder_giant": ("summer", "ember_slag", "cinderheart", "ember_bowl", "cinder_axe", "eruption", "ember_skin"),
    "hollow_reaper": ("fall", "hollow_wood", "hollowheart", "harvest_sheaf", "reaper_scythe", "harvest", "fading"),
    "frost_matriarch": ("winter", "eternal_ice", "frostheart", "frozen_candle", "frost_tusk", "rime", "ice_shell"),
}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n")


# ---------------------------------------------------------------- pictures

class Icon:
    """Shapes on a small grid, shaded from the upper left, with a dark edge around them all."""

    def __init__(self, name, size=16):
        self.name, self.n = name, size
        self.rgb = np.zeros((size, size, 3))
        self.on = np.zeros((size, size), bool)
        self.r = rng(name)
        self.y, self.x = np.mgrid[0:size, 0:size] + 0.5

    def fill(self, mask, colors, light=None):
        c = hexes(*colors)
        if light is None:
            ys, xs = np.nonzero(mask)
            if not len(ys):
                return self
            light = 1 - ((self.x - xs.min()) + (self.y - ys.min())) / max(1, (xs.max() - xs.min()) + (ys.max() - ys.min()))
        v = np.clip(light + 0.16 * (self.r.random(mask.shape) - 0.5), 0, 0.999)
        self.rgb[mask] = c[(v * len(c)).astype(int)][mask]
        self.on |= mask
        return self

    def disc(self, x, y, rx, ry=None, colors=()):
        ry = ry or rx
        return self.fill(((self.x - x) / rx) ** 2 + ((self.y - y) / ry) ** 2 <= 1, colors)

    def line(self, a, b, wide, colors, end=None):
        (x0, y0), (x1, y1) = a, b
        dx, dy = x1 - x0, y1 - y0
        t = np.clip(((self.x - x0) * dx + (self.y - y0) * dy) / (dx * dx + dy * dy), 0, 1)
        far = np.hypot(self.x - x0 - t * dx, self.y - y0 - t * dy)
        w = wide + ((end if end is not None else wide) - wide) * t
        side = ((self.x - x0) * dy - (self.y - y0) * dx) / np.hypot(dx, dy)
        return self.fill(far <= w / 2, colors, 0.5 + 0.45 * side / np.maximum(w / 2, 0.5) * (1 if dx * dy <= 0 else -1))

    def dots(self, color, *at):
        for x, y in at:
            self.rgb[y, x] = hexes(color)[0]
            self.on[y, x] = True
        return self

    def save(self, edge="1a1418", folder="item"):
        m = self.on
        near = np.zeros_like(m)
        near[1:] |= m[:-1]
        near[:-1] |= m[1:]
        near[:, 1:] |= m[:, :-1]
        near[:, :-1] |= m[:, 1:]
        self.rgb[near & ~m] = hexes(edge)[0]
        save(self.name, self.rgb, (m | near) * 255.0, folder)


BARK = ("2c2016", "4a3725", "6d5439", "8a6e4c")
LEAF = ("2f5a24", "3f7430", "6cab4a", "9bd267")
BLOOM = ("d86a9c", "f48ab8", "fbc4dc", "ffe9f1")
ROCK = ("17120f", "2d2420", "4a3c34", "6a584c")
FIRE = ("d8400c", "ff7a18", "ffb02e", "fff0a0")
DEAD = ("241a1c", "443338", "6d565a", "8f767a")
SOUL = ("6a2bc4", "9a4dff", "c78bff", "f0dcff")
FALL = ("8a2f12", "b04a16", "e2912a", "f7c860")
ICE = ("2f7fc0", "4a9fd8", "98d6f4", "effbff")
GOLD = ("7a5418", "b58c3a", "e0bb5c", "fff0b0")
STEEL = ("5b4d66", "8f7fa0", "c9bbd8", "f4eefa")


def heart(name, shell, core, extra):
    i = Icon(name)
    i.disc(5, 5, 3.6, 3.6, shell).disc(11, 5, 3.6, 3.6, shell)
    i.fill((np.abs(i.x - 8) < 13.6 - i.y) & (i.y > 5.5) & (np.abs(i.x - 8) < 6.6), shell)
    i.fill((np.abs(i.x - 8) < 8.8 - i.y * 0.7) & (i.y > 4.5) & (i.y < 12) & (np.abs(i.x - 8) < 3), core)
    extra(i)
    i.save()


def pictures():
    Icon("living_thorn").line((3, 13.5), (12.5, 3), 4, BARK, 1.2).line((6.5, 9.8), (4.6, 5.6), 1.8, BARK, 0.9).line((9, 7.2), (13, 9), 1.8, BARK, 0.9).dots("b6ff6a", (5, 11), (6, 9), (8, 8), (10, 5)).save()
    i = Icon("ember_slag").disc(7, 9, 5.2, 4.2, ROCK).disc(10.5, 6.5, 3.4, 3, ROCK)
    i.dots("ff8a1e", (4, 9), (5, 9), (6, 10), (7, 10), (8, 9), (9, 8), (10, 7), (11, 6)).dots("ffe27a", (6, 9), (8, 8), (10, 6)).dots("d8400c", (5, 11), (8, 11), (12, 7)).save()
    i = Icon("hollow_wood").line((3.5, 12.5), (12, 4.5), 5, DEAD)
    i.disc(4.4, 11.6, 2.4, 2.4, ("0c0608", "2a1420")).dots("c78bff", (4, 11)).dots("9a4dff", (3, 11), (4, 12), (8, 7), (10, 6)).line((10, 5), (8.5, 2), 1.2, DEAD).dots("e2912a", (8, 2), (7, 2), (8, 1)).save()
    i = Icon("eternal_ice")
    i.fill((np.abs(i.x - 8) * 0.8 + np.abs(i.y - 8) * 0.62 < 4.2), ICE).fill((np.abs(i.x - 12) + np.abs(i.y - 11) * 0.7 < 2.2), ICE).fill((np.abs(i.x - 4) + np.abs(i.y - 11.5) * 0.7 < 2), ICE)
    i.dots("ffffff", (7, 4), (6, 6), (6, 7)).save("123a5c")

    heart("thornheart", BARK, ("6de04a", "b6ff6a", "eaffb0"), lambda i: i.dots("f48ab8", (3, 4), (4, 3), (12, 5)).dots("ffe9f1", (3, 3), (12, 4)).dots("6cab4a", (2, 5), (11, 3), (13, 4)))
    heart("cinderheart", ROCK, FIRE, lambda i: i.dots("ff8a1e", (3, 5), (4, 6), (12, 4), (11, 5), (12, 7), (6, 11), (9, 12)))
    heart("hollowheart", DEAD, SOUL, lambda i: i.dots("e2912a", (3, 3), (12, 3), (4, 4), (11, 9)).dots("0c0608", (5, 6), (10, 6), (5, 7)))
    heart("frostheart", ICE, ("9be4ff", "d8f5ff", "ffffff"), lambda i: i.dots("ffffff", (3, 4), (4, 3), (11, 3)))

    # Offerings.
    i = Icon("blossom_wreath")
    far = np.hypot(i.x - 8, i.y - 8)
    i.fill((far < 6.6) & (far > 3.6), LEAF)
    for k in range(6):
        a = k * np.pi / 3 + 0.3
        i.disc(8 + 5 * np.cos(a), 8 + 5 * np.sin(a), 1.5, 1.5, BLOOM)
        i.dots("ffd84a", (int(8 + 5 * np.cos(a)), int(8 + 5 * np.sin(a))))
    i.save("1d3316")
    i = Icon("ember_bowl")
    i.disc(8, 6.6, 3.2, 4.4, FIRE).line((8, 6), (9.2, 1.6), 2.6, FIRE, 0.8)
    i.fill((i.y > 8) & (((i.x - 8) / 6.3) ** 2 + ((i.y - 8) / 5.4) ** 2 <= 1), GOLD).fill((i.y > 7.4) & (i.y < 9) & (np.abs(i.x - 8) < 6.4), GOLD).save()
    i = Icon("harvest_sheaf")
    for x in (4, 6.2, 8, 9.8, 12):
        i.line((8 + (x - 8) * 0.35, 10), (x, 2.8), 1.7, FALL)
        i.line((8, 10), (8 + (x - 8) * 0.8, 14), 1.4, FALL)
    i.fill((i.y > 8.6) & (i.y < 10.8) & (np.abs(i.x - 8) < 2.8), SOUL).save()
    i = Icon("frozen_candle")
    i.fill((np.abs(i.x - 8) < 2.6) & (i.y > 6) & (i.y < 13), ICE).disc(8, 13, 5, 1.6, ("6b7f96", "9fb4c8", "dcecf7")).line((8, 5.6), (8, 1.8), 2.8, ("6fe0ff", "b6f4ff", "ffffff"), 0.8).dots("ffffff", (6, 7), (6, 8)).dots("effbff", (5, 10), (10, 9)).save("123a5c")

    # The harvest feast.
    ROAST = ("7a3a12", "a9571c", "d6852c", "f3b75a", "ffe0a0")
    i = Icon("feast_turkey").disc(8, 12.4, 7, 2, ("8a5a1c", "c8902e", "ffe08a")).disc(8, 8.4, 5.4, 4.2, ROAST).disc(4.4, 9.8, 2.2, 1.8, ROAST).disc(11.8, 9.8, 2.2, 1.8, ROAST)
    i.line((4, 7.2), (2, 3.6), 1.4, ("cdbb98", "fff6e0")).line((12, 7.2), (14, 3.6), 1.4, ("cdbb98", "fff6e0"))
    i.dots("fff2c8", (6, 5), (7, 5), (5, 6)).dots("6cab4a", (3, 12), (12, 12), (5, 13), (10, 13)).dots("d8342a", (4, 12), (11, 12)).save()
    i = Icon("feast_pie")
    i.fill((i.y > 8) & (i.y < 13.4) & (np.abs(i.x - 8) < 7.4 - 0.34 * (i.y - 8)), ("8a4d18", "b86f26", "dda04a")).disc(8, 7.6, 7, 3.6, ("b86f26", "e0a04c", "f6cd84")).disc(8, 7.3, 5.4, 2.4, ("c8540e", "ea7a1a", "ff9e34")).disc(8, 6, 2.2, 1.3, ("d9cbb4", "fff8ea", "ffffff"))
    i.dots("b8480a", (4, 7), (11, 8), (6, 9)).dots("ffffff", (8, 4)).save()
    i = Icon("feast_corn").line((3.4, 12.8), (12, 4.2), 5.2, ("c8860c", "f0b41e", "ffd94a", "fff09a"), 3.4)
    for x in range(16):
        for y in range(16):
            if i.on[y, x] and (x + 2 * y) % 5 == 0:
                i.rgb[y, x] = hexes("b8780a")[0]
    i.line((2.4, 13.8), (8.6, 11.6), 2.2, LEAF, 0.8).line((2.4, 13.8), (4.4, 7.4), 2.2, LEAF, 0.8).dots("fffbe0", (8, 6), (9, 6), (9, 7), (8, 7)).dots("fff0b0", (10, 7)).save()

    # Weapons.
    def lance(i, k):
        i.line((3.5 * k, 3.5 * k), (i.n - 1.5, i.n - 1.5), 2.2, BARK)
        i.line((0.7, 0.7), (5.6 * k, 5.6 * k), 1, ("6cab4a", "9bd267", "eaffb0"), 4.4 * k ** 0.5)
        for at, to in (((6.6, 6.6), (9.4, 4.6)), ((7.4, 7.4), (5.2, 10))):
            i.line((at[0] * k, at[1] * k), (to[0] * k, to[1] * k), 1.6 * k ** 0.5, BARK, 0.8)
        i.disc(6.3 * k, 6.3 * k, 1.3 * k ** 0.6, None, BLOOM)
    i = Icon("thornlance")
    i.line((2, 14), (10, 6), 1.9, BARK).line((9, 7), (14.6, 1.4), 3.6, ("4e9a34", "9bd267", "eaffb0"), 0.8).line((8, 8), (6, 4.6), 1.5, BARK, 0.8).line((7.6, 8.4), (11.4, 10.4), 1.5, BARK, 0.8).disc(8.4, 7.8, 1.5, None, BLOOM).save()
    big = Icon("thornlance_in_hand", 32)
    lance(big, 1.6)
    big.save()
    i = Icon("cinder_axe").line((2.2, 13.8), (11.4, 4.2), 1.9, ROCK)
    # A broad blade across the shaft, its edge glowing.
    u, w = (i.x - i.y - 5) / 1.414, (i.x + i.y - 15.6) / 1.414
    i.fill((np.abs(w) < 5.4) & (np.abs(u - 0.6) < 1.6 + np.abs(w) * 0.55) & (w > -5) & (w < 5), ROCK)
    i.fill((np.abs(w) > 3.6) & (np.abs(w) < 5.6) & (np.abs(u - 0.6) < 1.4 + np.abs(w) * 0.55), FIRE)
    i.dots("ff8a1e", (9, 5), (10, 6), (5, 10), (3, 12)).dots("ffe27a", (10, 5)).save()
    i = Icon("reaper_scythe").line((3, 14), (10.6, 2.6), 1.7, DEAD)
    i.fill((np.hypot(i.x - 5.4, i.y - 9.6) < 8) & (np.hypot(i.x - 5, i.y - 11.4) > 7.6) & (i.y < 9.5) & (i.x < 12), STEEL).dots("b266ff", (3, 4), (5, 3), (7, 3), (2, 6)).disc(10.4, 3, 1.4, None, GOLD).dots("e2912a", (7, 9), (5, 11)).save()
    i = Icon("frost_tusk").line((2.4, 13.6), (7.6, 8.4), 1.9, ("374a64", "5d7593", "aec3d9"))
    i.disc(10.4, 5.6, 4, None, ICE).line((9, 3), (5.6, 1.6), 2, ICE, 0.8).line((13, 7), (14.4, 10.6), 2, ICE, 0.8).line((12, 4), (14.8, 1.2), 2.4, ICE, 0.8).disc(7.6, 8.4, 1.6, None, GOLD).dots("ffffff", (8, 4), (9, 3), (9, 4)).save("123a5c")

    # Eggs, in the colors of each boss.
    for name, a, b in (("thorn_stag", BARK, BLOOM), ("cinder_giant", ROCK, FIRE), ("hollow_reaper", ("6a3514", "8f4d1e", "b86a28"), GOLD), ("frost_matriarch", ("4a5f7c", "738cab", "aec3d9"), ICE)):
        i = Icon(name + "_spawn_egg")
        egg = ((i.x - 8) / (4.9 - 0.12 * (8 - i.y))) ** 2 + ((i.y - 8.6) / 6) ** 2 <= 1
        i.fill(egg, a)
        i.fill(egg & (spread(cloud(rng(name), 16, 6)) > 0.72), b)
        i.save()

    # The altar: dark stone with a wheel of the four seasons on top.
    r = rng("season_altar")
    stone = hexes("24242a", "2f2f37", "3c3c46", "4b4b57")
    v = spread(0.6 * cloud(r, 16, 5) + 0.4 * r.random((16, 16)))
    side = stone[(v * 3.99).astype(int)]
    side[0:2] = stone[3]
    side[14:] = stone[0]
    side[2] = stone[0]
    glow, lit = np.zeros((16, 16, 3)), np.zeros((16, 16))
    for x, c in ((2, "8fe05a"), (6, "ff8a1e"), (10, "b266ff"), (13, "86cdf3")):
        for y in range(5, 12):
            if (x * 7 + y * 5) % 4:
                glow[y, x if y % 3 else x + 1] = hexes(c)[0]
                lit[y, x if y % 3 else x + 1] = 1
    save("season_altar_side", np.where(lit[..., None] > 0, glow, side))
    save("season_altar_side_glow", glow, lit * 255)
    top = stone[(spread(0.5 * cloud(r, 16, 4) + 0.5 * r.random((16, 16))) * 3.99).astype(int)]
    y, x = np.mgrid[0:16, 0:16] - 7.5
    far = np.hypot(x, y)
    ring = (far > 4.4) & (far < 6.4)
    glow, lit = np.zeros((16, 16, 3)), np.zeros((16, 16))
    for q, (light, dark) in enumerate((("b6ff6a", "6cab4a"), ("ffb02e", "ff6a14"), ("c78bff", "8a44e0"), ("d8f5ff", "6fbde8"))):
        m = ring & ((x > 0) == (q in (0, 1))) & ((y > 0) == (q in (1, 2))) & (np.abs(x) > 0.6) & (np.abs(y) > 0.6)
        glow[m] = np.where((r.random((16, 16)) < 0.5)[..., None], hexes(light)[0], hexes(dark)[0])[m]
        lit[m] = 1
    m = far < 2.2
    glow[m] = hexes("fff6d8")[0]
    lit[m] = 1
    top[(far > 3.4) & (far < 4.4) | (far > 6.4) & (far < 7.4)] = stone[0]
    save("season_altar_top", np.where(lit[..., None] > 0, glow, top))
    save("season_altar_top_glow", glow, lit * 255)


# ---------------------------------------------------------------- files

def item(name, parent="minecraft:item/generated"):
    write(ASSETS / f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": f"{NS}:item/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{name}"}})


def linear(base, more):
    return {"base": base, "per_level_above_first": more}


def files(names):
    for boss, (season, material, heart_, offering, weapon, first, second) in BOSSES.items():
        for name in (material, heart_, offering, boss + "_spawn_egg"):
            item(name)
        item(weapon, "minecraft:item/handheld_mace" if weapon == "frost_tusk" else "minecraft:item/handheld")
        base = {"thornlance": "netherite_spear", "cinder_axe": "netherite_axe", "reaper_scythe": "netherite_sword", "frost_tusk": "mace"}[weapon]
        write(DATA / f"{NS}/recipe/{weapon}.json", {"type": "minecraft:smithing_transform", "template": f"{NS}:{material}", "base": f"minecraft:{base}", "addition": f"{NS}:{heart_}", "result": {"id": f"{NS}:{weapon}"}})
        write(DATA / f"{NS}/recipe/{weapon}_tempering.json", {"type": f"{NS}:season_tempering", "base": f"{NS}:{weapon}", "addition": f"{NS}:{heart_}"})
        for rune, what in ((first, "weapon"), (second, "armor")):
            write(DATA / f"{NS}/enchantment/{rune}.json", {
                "description": {"translate": f"enchantment.{NS}.{rune}"}, "supported_items": f"#{NS}:holds_{what}_legends", "weight": 1, "max_level": 3,
                "min_cost": linear(60, 10), "max_cost": linear(120, 10), "anvil_cost": 8, "slots": ["mainhand" if what == "weapon" else "armor"],
                "exclusive_set": f"#{NS}:legendary"})
    for name in ("feast_turkey", "feast_pie", "feast_corn"):
        item(name)
    write(ASSETS / "models/item/thornlance_in_hand.json", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": f"{NS}:item/thornlance_in_hand"}})
    write(ASSETS / "items/thornlance.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": f"{NS}:item/thornlance"}}],
        "fallback": {"type": "minecraft:model", "model": f"{NS}:item/thornlance_in_hand"}}, "swap_animation_scale": 1.95})

    write(DATA / f"{NS}/tags/enchantment/legendary.json", {"values": [f"{NS}:{r}" for b in BOSSES.values() for r in b[5:]]})
    write(DATA / f"{NS}/tags/item/holds_weapon_legends.json", {"values": ["#minecraft:enchantable/weapon", "#minecraft:enchantable/bow", "#minecraft:enchantable/crossbow", "#minecraft:enchantable/trident"]})
    write(DATA / f"{NS}/tags/item/holds_armor_legends.json", {"values": ["#minecraft:enchantable/armor"]})
    # Our weapons are weapons of their kinds.
    for tag, name in (("spears", "thornlance"), ("axes", "cinder_axe"), ("swords", "reaper_scythe"), ("enchantable/mace", "frost_tusk"), ("enchantable/durability", "frost_tusk"), ("enchantable/weapon", "frost_tusk"), ("enchantable/vanishing", "frost_tusk")):
        path = DATA / f"minecraft/tags/item/{tag}.json"
        have = json.loads(path.read_text())["values"] if path.exists() else []
        if f"{NS}:{name}" not in have:
            write(path, {"values": have + [f"{NS}:{name}"]})

    offerings = {
        "blossom_wreath": ["pink_petals", "flowering_azalea", "honeycomb", "lily_of_the_valley", "golden_apple", "moss_block", "pink_tulip", "cherry_sapling"],
        "ember_bowl": ["blaze_powder", "sunflower", "blaze_powder", "magma_cream", "bowl", "fire_charge", "gold_block"],
        "harvest_sheaf": ["hay_block", "pumpkin", "amethyst_shard", "phantom_membrane", "ghast_tear", f"{NS}:leaf_pile", "golden_carrot"],
        "frozen_candle": ["blue_ice", "snow_block", "blue_ice", "white_candle", "diamond", "prismarine_crystals", "soul_soil"]}
    for name, parts in offerings.items():
        write(DATA / f"{NS}/recipe/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [p if ":" in p else "minecraft:" + p for p in parts], "result": {"id": f"{NS}:{name}"}})

    altar = json.loads((ASSETS / "models/block/star_altar.json").read_text().replace("star_altar", "season_altar"))
    altar["textures"]["side_glow"] = f"{NS}:block/season_altar_side_glow"
    for side in ("north", "south", "east", "west"):
        altar["elements"][1]["faces"][side] = {"uv": [0, 0, 16, 16], "texture": "#side_glow", "cullface": side}
    write(ASSETS / "models/block/season_altar.json", altar)
    write(ASSETS / "blockstates/season_altar.json", {"variants": {"": {"model": f"{NS}:block/season_altar"}}})
    write(ASSETS / "items/season_altar.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/season_altar"}})

    write(DATA / f"{NS}/worldgen/structure/season_circle.json", {"type": f"{NS}:season_circle", "biomes": f"#{NS}:has_structure/season_circle", "spawn_overrides": {}, "step": "top_layer_modification", "terrain_adaptation": "none"})
    write(DATA / f"{NS}/worldgen/structure_set/season_circles.json", {"structures": [{"structure": f"{NS}:season_circle", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 44, "separation": 22, "salt": 418203377, "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 8}}})
    write(DATA / f"{NS}/tags/worldgen/biome/has_structure/season_circle.json", {"values": ["#minecraft:is_overworld"]})
    write(DATA / f"{NS}/tags/worldgen/structure/season_circles.json", {"values": [f"{NS}:season_circle"]})
    write(DATA / f"{NS}/damage_type/season_wrath.json", {"exhaustion": 0.1, "message_id": "livingseasons.season_wrath", "scaling": "never"})
    for path, new in ((DATA / "minecraft/tags/damage_type/bypasses_armor.json", ["season_wrath"]), (DATA / f"{NS}/tags/entity_type/keeps_own_strength.json", list(BOSSES)), (DATA / f"{NS}/tags/entity_type/never_carried.json", list(BOSSES) + ["boss_prop"])):
        tag = json.loads(path.read_text())
        tag["values"] += [f"{NS}:{n}" for n in new if f"{NS}:{n}" not in tag["values"]]
        path.write_text(json.dumps(tag, indent="\t" if "\n\t" in path.read_text() else 2) + "\n")

    path = ASSETS / "lang/en_us.json"
    lang = json.loads(path.read_text())
    for k, v in names.items():
        lang[k if k.startswith(("livingseasons.", "death.", "subtitles.")) else k.replace(".", f".{NS}.", 1)] = v
    text = path.read_text()
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + ("\n" if text.endswith("\n") else ""))


NAMES = {
    "structure.season_circle": "Season Circle",
    "livingseasons.circle_map": "Map to a Season Circle",
    "livingseasons.lore.beasts": "Four Beasts",
    "livingseasons.lore.beasts.text": "\"Before there were stones, we thanked every season where it came out of the ground. A wreath in spring, a bowl of embers in summer, a sheaf in fall, a candle in winter. Then it stood before us, a stag or a giant, a great bird or a mother of ice, and it was glad to be seen.\"\n\"The houses did not call them to thank them. They called them to keep them. Nobody has brought anything since. I would not go there without a sword.\"",
    "livingseasons.lore.beasts.lost": "Left on an altar in the middle of an old stone circle. The clans know where they stand: beat one of their armies.",
    "entity.thorn_stag": "Thorn Stag", "entity.cinder_giant": "Cinder Giant", "entity.hollow_reaper": "Harvestwing", "entity.frost_matriarch": "Frost Matriarch", "entity.boss_prop": "Wrath of the Season",
    "item.thorn_stag_spawn_egg": "Thorn Stag Spawn Egg", "item.cinder_giant_spawn_egg": "Cinder Giant Spawn Egg", "item.hollow_reaper_spawn_egg": "Harvestwing Spawn Egg", "item.frost_matriarch_spawn_egg": "Frost Matriarch Spawn Egg",
    "item.living_thorn": "Living Thorn", "item.living_thorn.tip": "Left by the Thorn Stag. For its legendary runes and weapon",
    "item.ember_slag": "Ember Slag", "item.ember_slag.tip": "Left by the Cinder Giant. For its legendary runes and weapon",
    "item.hollow_wood": "Hollow Wood", "item.hollow_wood.tip": "Left by the Harvestwing. For its legendary runes and weapon",
    "item.eternal_ice": "Eternal Ice", "item.eternal_ice.tip": "Left by the Frost Matriarch. For its legendary runes and weapon",
    "item.thornheart": "Thornheart", "item.thornheart.tip": "Still beats. Makes a Thornlance, and makes it stronger",
    "item.cinderheart": "Cinderheart", "item.cinderheart.tip": "Never cools. Makes a Cinder Axe, and makes it stronger",
    "item.hollowheart": "Hollowheart", "item.hollowheart.tip": "Whispers. Makes a Harvest Scythe, and makes it stronger",
    "item.frostheart": "Frostheart", "item.frostheart.tip": "Never melts. Makes a Frost Tusk, and makes it stronger",
    "item.blossom_wreath": "Blossom Wreath", "item.blossom_wreath.tip": "An offering for a season circle, in spring",
    "item.ember_bowl": "Ember Bowl", "item.ember_bowl.tip": "An offering for a season circle, in summer",
    "item.harvest_sheaf": "Harvest Sheaf", "item.harvest_sheaf.tip": "An offering for a season circle, in fall",
    "item.frozen_candle": "Frozen Candle", "item.frozen_candle.tip": "An offering for a season circle, in winter",
    "item.thornlance": "Thornlance", "item.cinder_axe": "Cinder Axe", "item.reaper_scythe": "Harvest Scythe", "item.frost_tusk": "Frost Tusk",
    "livingseasons.weapon.thorn_stag": "Bramble · Level %s", "livingseasons.weapon.thorn_stag.tip": "Roots hold what it hits",
    "livingseasons.weapon.cinder_giant": "Eruption · Level %s", "livingseasons.weapon.cinder_giant.tip": "Every fourth blow bursts into fire",
    "livingseasons.weapon.hollow_reaper": "Harvest · Level %s", "livingseasons.weapon.hollow_reaper.tip": "Every kill heals you and withers those around it",
    "livingseasons.weapon.frost_matriarch": "Rime · Level %s", "livingseasons.weapon.frost_matriarch.tip": "Frost jumps to those who stand close",
    "livingseasons.weapon.next": "%s of %s %s for level %s, at a smithing table",
    "enchantment.bramble": "Bramble", "enchantment.second_spring": "Second Spring", "enchantment.eruption": "Eruption", "enchantment.ember_skin": "Ember Skin",
    "enchantment.harvest": "Harvest", "enchantment.fading": "Fading", "enchantment.rime": "Rime", "enchantment.ice_shell": "Ice Shell",
    "livingseasons.rune.about.bramble": "Roots hold what you hit, and hurt it.", "livingseasons.rune.about.second_spring": "When you are close to death, you heal fast. Every 90 seconds.",
    "livingseasons.rune.about.eruption": "Every fourth blow bursts into fire.", "livingseasons.rune.about.ember_skin": "Whoever hits you burns. Fire goes out on you.",
    "livingseasons.rune.about.harvest": "Kills heal you and wither those around. Weak enemies fall faster.", "livingseasons.rune.about.fading": "Now and then a blow goes right through you.",
    "livingseasons.rune.about.rime": "Frost slows what you hit and jumps to those around it.", "livingseasons.rune.about.ice_shell": "Below 60% health, ice takes the next blows and slows those around you. Every minute.",
    "livingseasons.rune.use.legendary": "Legendary: one on each piece, in a place of its own",
    "block.season_altar": "Season Altar", "block.season_altar.sleeps": "The altar sleeps", "block.season_altar.busy": "The beast of this season is still awake",
    "block.season_altar.done": "You have beaten the %s this season. Come back next year", "block.season_altar.room": "There has to be open air above the altar",
    "block.season_altar.offer.spring": "It is spring. The altar waits for a %s", "block.season_altar.offer.summer": "It is summer. The altar waits for an %s",
    "block.season_altar.offer.fall": "It is fall. The altar waits for a %s", "block.season_altar.offer.winter": "It is winter. The altar waits for a %s",
    "livingseasons.boss.rank": "%s · %s", "livingseasons.boss.lost": "The %s has gone back to sleep. The offering is lost.",
    "livingseasons.boss.won": "%s beat the %s!", "livingseasons.boss.helped": "You helped, but you have already won against it this season. It leaves you nothing more until next year.",
    "livingseasons.boss.paid": "Its strength is yours: runes, its remains and a %s. Next year it comes back stronger, and leaves more.",
    "livingseasons.boss.thorn_stag.title": "Root and Crown of Spring", "livingseasons.boss.cinder_giant.title": "The Summer That Never Ended", "livingseasons.boss.hollow_reaper.title": "It Comes for the Harvest", "livingseasons.boss.frost_matriarch.title": "Mother of the Long Night",
    "livingseasons.boss.thorn_stag.stage1": "Its roots go deeper", "livingseasons.boss.thorn_stag.stage2": "The whole wood is angry",
    "livingseasons.boss.cinder_giant.stage1": "Its heart burns hotter", "livingseasons.boss.cinder_giant.stage2": "The mountain wakes",
    "livingseasons.boss.hollow_reaper.stage1": "The leaves blow thicker", "livingseasons.boss.hollow_reaper.stage2": "Its whole tail burns",
    "livingseasons.boss.frost_matriarch.stage1": "The cold bites", "livingseasons.boss.frost_matriarch.stage2": "The longest night begins",
    "livingseasons.boss.thorn_stag.bloom": "Flowers feed it. Cut them down!", "livingseasons.boss.thorn_stag.stunned": "It ran into the stone. Strike now!",
    "livingseasons.boss.cinder_giant.heat": "Its heart opens. Hide behind a stone!", "livingseasons.boss.cinder_giant.cooled": "Its rock has gone cold. Strike now!",
    "livingseasons.boss.hollow_reaper.harvest": "It draws you in. Run!", "livingseasons.boss.hollow_reaper.fog": "Only one of them is real. Look for the tail that glows", "livingseasons.boss.hollow_reaper.found": "You found it. Strike now!",
    "livingseasons.boss.frost_matriarch.blizzard": "A blizzard! Stay close to a fire",
    "death.attack.livingseasons.season_wrath": "%1$s fell to the %2$s", "death.attack.livingseasons.season_wrath.player": "%1$s fell to the %2$s",
    "livingseasons.viewer.from.legendary_rune": "The four season bosses leave them: the Thorn Stag in spring, the Cinder Giant in summer, the Harvestwing in fall and the Frost Matriarch in winter. Nothing stands in for them at the rune table.",
    "livingseasons.viewer.from.season_material": "Its season boss leaves it, more with every win. Call the boss with an offering at a season circle.",
    "livingseasons.viewer.from.season_heart": "Its season boss leaves one with the first win, and more with later ones. It makes a season weapon at a smithing table, and makes that weapon stronger.",
    "livingseasons.viewer.from.season_altar": "Stands in the middle of every season circle, from about 2,000 blocks from the start. It can't be mined.",
    "item.feast_turkey": "Golden Harvest Turkey",
    "item.feast_turkey.tip": "Heals and guards you and every player at your table",
    "item.feast_pie": "Harvest Pie",
    "item.feast_pie.tip": "You and every player at your table dig faster",
    "item.feast_corn": "Buttered Corn",
    "item.feast_corn.tip": "You and every player at your table run faster",
    "livingseasons.feast.shared": "%s shares the harvest feast with you",
    "subtitles.livingseasons.entity.harvestwing.gobble": "Harvestwing gobbles",
    "subtitles.livingseasons.entity.young_turkey.gobble": "Young turkey gobbles",
    "livingseasons.viewer.from.season_feast": "The Harvestwing leaves it in fall, more with every win. Eat it, and everyone within 8 blocks gets the same good of it.",
    "livingseasons.viewer.rune.legendary": "Dust can't stand in for a legendary rune",
}

if __name__ == "__main__":
    pictures()
    files(NAMES)
