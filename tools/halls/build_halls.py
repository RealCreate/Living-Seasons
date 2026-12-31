#!/usr/bin/env python3
"""Draws the blocks and items of the halls, and writes their models, recipes, loot, tags, structures and names. Run it from anywhere.
All of it is our own drawing. The keepers and the guards come from build_keepers.py."""
import json
import sys
from pathlib import Path

import numpy as np

T = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(T / "end"), str(T / "boss")]
from build_end import ASSETS, DATA, NS, hexes, rng, save  # noqa: E402
from build_items import BARK, FIRE, GOLD, ICE, LEAF, ROCK, SOUL, STEEL, Icon, item, write  # noqa: E402

HOUSES = ("thorn", "cinder", "hollow", "frost", "closed")
STONE = {"thorn": ("4a5246", "5c6556", "6f7867", "848d7a"), "cinder": ("1c181a", "2a2427", "393235", "4b4246"), "hollow": ("3a3842", "4a4853", "5c5a66", "706e7c"),
         "frost": ("3f6f9e", "5285b4", "6b9dcb", "a8d0f0"), "closed": ("24262c", "2f323a", "3c404a", "4d525f")}
LIGHT = {"thorn": ("4e9a34", "b6ff6a"), "cinder": ("d8400c", "ffc23c"), "hollow": ("7a35d6", "d9a8ff"), "frost": ("2f7fc0", "effbff"), "closed": ("9c7428", "f7d98a")}
# The signs of the clans, as on their banners, and of the place that all four closed.
SIGN = {
    "thorn": ["..#....#..", "...#..##..", "..######..", ".##....##.", "###....#..", ".#......#.", ".#....###.", "..##..##..", "..######..", ".#..#....."],
    "cinder": ["....#.....", "....##....", "...###.#..", "..####.##.", ".########.", ".###.####.", ".##...###.", ".##.#..##.", "..#.##.#..", "...####..."],
    "hollow": ["..######..", ".########.", ".#..##..#.", ".#..##..#.", ".###..###.", "..######..", "...####...", "..#.##.#..", "..#.##.#..", ".........."],
    "frost": ["....##....", ".#..##..#.", "..#.##.#..", "...####...", "####..####", "####..####", "...####...", "..#.##.#..", ".#..##..#.", "....##...."],
    "closed": ["..######..", ".#..##..#.", "#...##...#", "#...##...#", "####..####", "####..####", "#...##...#", "#...##...#", ".#..##..#.", "..######.."],
}
# Spring, summer, fall and winter.
SEASON = [["..##..##..", ".####.###.", ".###..###.", "..##oo##..", "....oo....", ".##.oo.##.", "###.##.###", "###.##.##.", ".#..##....", "....##...."],
          ["#...##...#", ".#..##..#.", "...####...", "..######..", "####oo####", "####oo####", "..######..", "...####...", ".#..##..#.", "#...##...#"],
          [".......###", "....#####.", "..######o#", ".#####o###", ".####o###.", "#### o###.".replace(" ", "#"), "###o####..", ".#o####...", ".o###.....", "o........."],
          SIGN["frost"]]
SEASON_LIGHT = [("d86a9c", "ffd3e6"), ("ff8a1e", "fff0a0"), ("b04a16", "f7c860"), ("4a9fd8", "effbff")]


def tile(name, colors):
    """A dressed stone with a frame."""
    r = rng(name)
    c = hexes(*colors)
    v = r.random((16, 16)) * 1.6 + 0.9
    v[2:14, 2:14] -= 0.5
    img = c[np.clip(v.astype(int), 0, 3)]
    img[0] = img[:, 0] = c[3]
    img[15] = img[:, 15] = c[0]
    img[2, 2:14] = img[2:14, 2] = c[0] * 0.8
    img[13, 2:14] = img[2:14, 13] = c[2]
    return img


def sign(img, rows, dark, light, at=3, shine=1.0):
    d, l = hexes(dark)[0], hexes(light)[0]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img[y + at, x + at] = l if ch == "o" else d + (l - d) * shine * (0.55 + 0.45 * (1 - y / 9))
    return img


def shine(name, img, rows, dark, light, at=3):
    """The stone, and its sign once more on its own, for the layer that shines."""
    save(name, sign(img, rows, dark, light, at))
    on = np.zeros((16, 16))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            on[y + at, x + at] = 255.0 * (ch != ".")
    save(name + "_glow", img, on)


def blocks():
    for h in HOUSES:
        shine(f"carved_{h}_stone", tile(f"carved_{h}_stone", STONE[h]), SIGN[h], *LIGHT[h])
        # A grate, with what lies under it shining through.
        r = rng("vent " + h)
        img = tile(f"hall_vent_{h}", STONE[h])
        glow = hexes(*LIGHT[h])
        for y in range(3, 13):
            for x in range(3, 13):
                img[y, x] = hexes("0a0808")[0] if x % 2 else glow[0] * (0.5 + 0.5 * r.random()) if r.random() < 0.75 else glow[1]
        img[7:9, 3:13] = hexes(*STONE[h])[2]
        save(f"hall_vent_{h}", img)
        # Bars: roots, chains of iron, bones, icicles, and gold.
        img, on = np.zeros((16, 16, 3)), np.zeros((16, 16), bool)
        bar = {"thorn": BARK, "cinder": ROCK, "hollow": ("8a8176", "a69c8f", "c2b9aa", "ddd6c8"), "frost": ICE, "closed": GOLD}[h]
        c = hexes(*bar)
        for x in (1, 5, 9, 13):
            for y in range(16):
                dx = int(round(0.8 * np.sin(y * 0.8 + x))) if h == "thorn" else 0
                for k in (0, 1):
                    xx = np.clip(x + dx + k, 0, 15)
                    img[y, xx], on[y, xx] = c[2 - k if r.random() < 0.8 else 3], True
        for y in (3, 11):
            for x in range(16):
                img[y, x], img[y + 1, x], on[y:y + 2, x] = c[3 if x % 4 else 1], c[1], True
        for y, x in ((3, 1), (11, 5), (3, 9), (11, 13)):
            img[y, x] = glow[1]
        save(f"hall_bars_{h}", img, on * 255.0)
        coffer(h)
    for i in range(4):
        for lit in (0, 1):
            img = tile(f"rune_dial_{i}", STONE["closed"])
            d, l = SEASON_LIGHT[i]
            if not lit:
                d, l = ("%02x%02x%02x" % tuple((hexes(c)[0] * 0.5 + 38).astype(int)) for c in (d, l))
            shine(f"rune_dial_{i}" + ("_lit" if lit else ""), img, SEASON[i], d, l)
        img = hexes(*STONE["closed"])[np.clip((rng(f"mural {i}").random((16, 16)) * 3).astype(int), 0, 2)]
        img[0] = img[15] = img[:, 0] = img[:, 15] = hexes("9c7428")[0]
        img[0, ::3] = img[15, ::3] = hexes("f7d98a")[0]
        shine(f"rune_mural_{i}", img, SEASON[i], *SEASON_LIGHT[i])
    img = tile("rune_dial_side", STONE["closed"])
    for k, (y, x) in enumerate(((4, 4), (4, 9), (9, 4), (9, 9))):
        img[y:y + 3, x:x + 3] = hexes(LIGHT[HOUSES[k]][1])[0] * 0.8
        img[y + 1, x + 1] = hexes(LIGHT[HOUSES[k]][0])[0]
    save("rune_dial_side", img)
    # The lid: four fields, one for each seal.
    img = tile("closed_gate", STONE["closed"])
    for k, (y, x) in enumerate(((2, 2), (2, 9), (9, 2), (9, 9))):
        for dy in range(5):
            for dx in range(5):
                if abs(dy - 2) + abs(dx - 2) < 3:
                    img[y + dy, x + dx] = hexes(LIGHT[HOUSES[k]][abs(dy - 2) + abs(dx - 2) < 2])[0]
    img[7:9, :] = img[:, 7:9] = hexes("b58c3a")[0]
    save("closed_gate", img)
    r, c = rng("icicle"), hexes(*ICE)
    v = np.tile(r.random(16) * 2.6 + 0.8, (16, 1)) + 0.5 * r.random((16, 16))
    save("icicle", c[np.clip(v.astype(int), 0, 3)])


def coffer(h):
    """One sheet for its sides, lid and lock."""
    c, l, r = hexes(*STONE[h]), hexes(*LIGHT[h]), rng("coffer " + h)
    trim = hexes(*{"thorn": BARK, "cinder": GOLD, "hollow": ("8a8176", "a69c8f", "c2b9aa", "ddd6c8"), "frost": ICE, "closed": GOLD}[h])
    side = c[np.clip((r.random((16, 16)) * 2.4 + 0.4).astype(int), 0, 3)]
    for x in range(0, 16, 4):
        side[:, x] = c[0] * 0.8
    for x in (0, 1, 14, 15):
        side[:, x] = trim[2 if x % 14 == 0 else 1]
    side[3] = side[15] = trim[1]
    side[2] = side[14] = trim[3]
    side[9:13:3, 4:12] = side[9:13, 4:12:7] = l[0]
    save(f"hall_coffer_{h}_side", side)
    top = c[np.clip((r.random((16, 16)) * 2.4 + 0.6).astype(int), 0, 3)]
    top[0:2] = top[14:] = trim[2]
    top[:, 0:2] = top[:, 14:] = trim[1]
    save(f"hall_coffer_{h}_top", sign(top, SIGN[h], *LIGHT[h]))
    lock = np.tile(l[1], (16, 16, 1))
    lock[::2] = l[0] * 0.5 + l[1] * 0.5
    save(f"hall_coffer_{h}_lock", lock)


def banners():
    from PIL import Image
    for h in HOUSES:
        big = np.zeros((64, 64, 4), np.uint8)
        small = np.zeros((64, 64, 4), np.uint8)
        for y, row in enumerate(SIGN[h]):
            for x, ch in enumerate(row):
                if ch != ".":
                    shade = 255 - 5 * y
                    for ox in (1, 22):  # front and back of the cloth
                        big[13 + int(y * 1.6):13 + int(y * 1.6 + 1.6), ox + 2 + int(x * 1.6):ox + 2 + int(x * 1.6 + 1.6)] = (shade, shade, shade, 255)
                    small[7 + y, 2 + x] = (shade, shade, shade, 255)
        for kind, img in (("banner", big), ("shield", small)):
            path = ASSETS / f"textures/entity/{kind}/{h}.png"
            path.parent.mkdir(parents=True, exist_ok=True)
            Image.fromarray(img).save(path)
        write(DATA / f"{NS}/banner_pattern/{h}.json", {"asset_id": f"{NS}:{h}", "translation_key": f"block.{NS}.banner.{h}"})
        write(DATA / f"{NS}/tags/banner_pattern/pattern_item/{h}.json", {"values": [f"{NS}:{h}"]})


def items():
    paper = ("b9a57c", "d6c59c", "e8dab6", "f6ecd2")
    for h in HOUSES:
        i = Icon(f"{h}_banner_pattern")
        i.fill((i.x > 2) & (i.x < 14) & (i.y > 1) & (i.y < 15), paper)
        for y, row in enumerate(SIGN[h]):
            for x, ch in enumerate(row):
                if ch != ".":
                    i.dots(LIGHT[h][0] if h != "frost" else "2f7fc0", (x + 3, y + 3))
        i.save("3a2c18")
        item(f"{h}_banner_pattern")
        write(DATA / f"{NS}/recipe/{h}_banner_pattern.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": ["minecraft:paper", f"{NS}:carved_{h}_stone"], "result": {"id": f"{NS}:{h}_banner_pattern"}})
        if h != "closed":
            i = Icon(f"{h}_seal")
            i.disc(8, 8, 6.4, 6.4, ("6b1f24", "8f2d30", "b8443f", "d9685a") if h == "cinder" else {"thorn": ("23431d", "2f5a24", "3f7430", "6cab4a"), "hollow": ("32184f", "4a2378", "6433a0", "8a52cc"), "frost": ("235a8c", "3a7fb8", "62aadc", "98d6f4")}[h])
            for y, row in enumerate(SIGN[h]):
                for x, ch in enumerate(row):
                    if ch != "." and 1 <= y + 3 < 15:
                        i.dots(LIGHT[h][1], (x + 3, y + 3))
            i.save()
            item(f"{h}_seal")
    i = Icon("fourfold_seal").disc(8, 8, 6.8, 6.8, GOLD)
    for k, (x, y) in enumerate(((5.4, 5.4), (10.6, 5.4), (5.4, 10.6), (10.6, 10.6))):
        i.disc(x, y, 2, 2, (LIGHT[HOUSES[k]][0], LIGHT[HOUSES[k]][1]))
    i.dots("ffffff", (7, 7), (8, 8), (7, 8), (8, 7)).save()
    i = Icon("hall_chart")
    i.fill((i.x > 2) & (i.x < 14) & (i.y > 3) & (i.y < 13), paper).fill((i.y > 1.5) & (i.y < 4) & (i.x > 1) & (i.x < 15), ("9c8658", "c4ae7e", "efe2c0")).fill((i.y > 12) & (i.y < 14.5) & (i.x > 1) & (i.x < 15), ("9c8658", "c4ae7e", "efe2c0"))
    i.dots("8f2d30", (10, 9), (11, 10), (11, 8), (9, 10), (9, 8)).dots("6b5630", (4, 6), (5, 6), (6, 7), (7, 7), (7, 8)).dots("3f7430", (5, 9), (5, 10), (4, 10)).dots("2f7fc0", (9, 5), (10, 5), (11, 6)).save("3a2c18")

    # The relics.
    i = Icon("vine_hook")
    for k in range(3):
        far = np.hypot(i.x - 5.4 - k * 0.3, i.y - 10.4 + k * 0.3)
        i.fill((far < 4.4 - k) & (far > 3.2 - k), LEAF)
    i.line((8, 8), (12, 4), 1.5, STEEL)
    i.dots("c9bbd8", (12, 2), (13, 3), (13, 4), (12, 5), (11, 6), (11, 2), (10, 2), (9, 3), (9, 4)).dots("f4eefa", (12, 3), (11, 3)).dots("f48ab8", (4, 7), (2, 11)).dots("b6ff6a", (6, 13), (8, 10)).save()
    i = Icon("forge_hammer").line((2.4, 13.6), (9.4, 6.6), 1.9, BARK)
    i.line((6.4, 3.2), (12.8, 9.6), 5.2, ROCK).line((8, 4.8), (9.2, 6), 5.4, GOLD).dots("ff8a1e", (11, 6), (12, 8), (6, 3), (10, 9), (5, 4)).dots("ffe27a", (12, 7), (7, 2), (11, 10)).save()
    i = Icon("seeing_lantern").line((8, 1), (8, 3.4), 1.2, STEEL)
    i.fill((np.abs(i.x - 8) < 3.2) & (i.y > 3) & (i.y < 5), STEEL).fill((np.abs(i.x - 8) < 3.6) & (i.y > 5) & (i.y < 12), SOUL).fill((np.abs(i.x - 8) < 4.2) & (i.y > 12) & (i.y < 14), STEEL).fill((np.abs(np.abs(i.x - 8) - 3.5) < 0.6) & (i.y > 5) & (i.y < 12), STEEL)
    i.disc(8, 8.6, 1.9, 1.4, ("f0dcff", "ffffff")).dots("2a1048", (8, 8), (7, 8)).save()
    tusk = ("a3947e", "c3b59d", "e2d8c4", "fbf6ea")
    i = Icon("frost_horn").line((3, 4), (4.4, 9), 5.6, tusk, 4.4).line((4.4, 9), (8.6, 12), 4.2, tusk, 3).line((8.6, 12), (14, 11.4), 2.8, tusk, 1.2)
    i.disc(3, 3.4, 2.6, 1.6, GOLD).disc(3, 3.2, 1.4, 0.7, ("120d0a", "2a1c10")).line((6.6, 13), (8.2, 10), 1.2, GOLD).line((12.2, 13), (12.4, 10.2), 1, GOLD).dots("98d6f4", (5, 8), (7, 10), (4, 7), (10, 11)).save()
    i = Icon("waymakers_key").line((8.6, 7.4), (3, 13), 1.7, GOLD).line((4.4, 11.6), (6.4, 13.6), 1.3, GOLD).line((6.2, 9.8), (7.8, 11.4), 1.3, GOLD)
    far = np.hypot(i.x - 10.8, i.y - 5.2)
    i.fill((far < 4) & (far > 2), GOLD).disc(10.8, 5.2, 1.4, 1.4, ("6fe0ff", "ffffff")).dots("6de04a", (8, 2), (8, 3)).dots("ff8a1e", (13, 2), (13, 3)).dots("b266ff", (8, 7), (9, 7)).dots("6fe0ff", (13, 7), (13, 8)).save()
    for name in ("fourfold_seal", "hall_chart", "seeing_lantern", "frost_horn"):
        item(name)
    for name in ("vine_hook", "forge_hammer", "waymakers_key"):
        item(name, "minecraft:item/handheld")
    i = Icon("hall_guard_spawn_egg").disc(8, 8.6, 4.8, 6, ("2b2d33", "383b43", "484c56", "5b606c"))
    i.dots("b6ff6a", (6, 7), (6, 5)).dots("ffc23c", (10, 7), (9, 11)).dots("b266ff", (5, 10), (8, 4)).dots("6fe0ff", (11, 9), (7, 13)).save()
    item("hall_guard_spawn_egg")


# ---------------------------------------------------------------- files

def one(name, model):
    write(ASSETS / f"models/block/{name}.json", model)


def cube(name, texture=None):
    one(name, {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/{texture or name}"}})


def glowing(name, light, faces=("north", "south", "west", "east", "up", "down"), end=None):
    """A cube whose sign shines in the dark."""
    whole = {f: {"uv": [0, 0, 16, 16], "texture": "#all" if f in faces or not end else "#end", "cullface": f} for f in ("north", "south", "west", "east", "up", "down")}
    one(name, {"parent": "minecraft:block/block", "textures": {"all": f"{NS}:block/{name}", "glow": f"{NS}:block/{name}_glow", "particle": f"{NS}:block/{name}"} | ({"end": f"{NS}:block/{end}"} if end else {}),
               "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": whole}, {"from": [0, 0, 0], "to": [16, 16, 16], "light_emission": light, "shade": False, "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#glow", "cullface": f} for f in faces}}]})


def state(name, variants, shown):
    write(ASSETS / f"blockstates/{name}.json", {"variants": variants})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/{shown}"}})


def m(name, **more):
    return {"model": f"{NS}:block/{name}", **more}


def element(a, b, tex, uv=None, **own):
    x0, y0, z0, x1, y1, z1 = *a, *b
    faces = {"down": [x0, z0, x1, z1], "up": [x0, z0, x1, z1], "north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0]}
    return {"from": list(a), "to": list(b), "faces": {f: {"uv": own.get(f + "_uv", [min(16, max(0, v)) for v in u]), "texture": own.get(f, tex)} for f, u in faces.items()}}


def block_files():
    for h in HOUSES:
        glowing(f"carved_{h}_stone", 13)
        state(f"carved_{h}_stone", {"": m(f"carved_{h}_stone")}, f"carved_{h}_stone")
        cube(f"hall_vent_{h}")
        one(f"hall_bars_{h}", {"parent": "minecraft:block/block", "textures": {"bar": f"{NS}:block/hall_bars_{h}", "particle": f"{NS}:block/hall_bars_{h}"},
            "elements": [{"from": [0, 0, z], "to": [16, 16, z + 0.01], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#bar"} for f in ("north", "south")}} for z in (7, 9)]
                        + [{"from": [x, 0, 7], "to": [x + 2, 16, 9], "faces": {"west": {"uv": [x, 0, x + 1, 16], "texture": "#bar"}, "east": {"uv": [x + 1, 0, x + 2, 16], "texture": "#bar"}}} for x in ((1, 5, 9, 13) if h != "thorn" else ())]})
        one(f"hall_coffer_{h}", {"parent": "minecraft:block/block", "textures": {"side": f"{NS}:block/hall_coffer_{h}_side", "top": f"{NS}:block/hall_coffer_{h}_top", "lock": f"{NS}:block/hall_coffer_{h}_lock", "particle": f"{NS}:block/carved_{h}_stone"},
            "elements": [element((1.5, 0, 2.5), (14.5, 8, 13.5), "#side"), element((1, 8, 2), (15, 12, 14), "#side", up="#top", up_uv=[0, 0, 16, 16]), element((3, 12, 4), (13, 13, 12), "#side", up="#top", up_uv=[2, 2, 14, 14]),
                         element((6.5, 6, 1.4), (9.5, 10, 2.4), "#lock")] + [element((x, 0, z), (x + 2.5, 1.5, z + 2.5), "#side") for x in (0.8, 12.7) for z in (1.8, 11.7)]})
    turned = {"north": 0, "east": 90, "south": 180, "west": 270}
    state("hall_coffer", {f"facing={f},house={h}": m(f"hall_coffer_{h}", **({"y": y} if y else {})) for h in HOUSES for f, y in turned.items()}, "hall_coffer_thorn")
    state("hall_vent", {f"house={h}": m(f"hall_vent_{h}") for h in HOUSES}, "hall_vent_thorn")
    state("hall_bars", {f"axis={a},house={h}": m(f"hall_bars_{h}", **({"y": 90} if a == "z" else {})) for h in HOUSES for a in "xz"}, "hall_bars_thorn")
    for i in range(4):
        for lit in ("", "_lit"):
            glowing(f"rune_dial_{i}{lit}", 15 if lit else 9, ("north", "south", "west", "east"), "rune_dial_side")
        glowing(f"rune_mural_{i}", 15)
    state("rune_dial", {f"lit={'true' if lit else 'false'},sign={i}": m(f"rune_dial_{i}{lit}") for i in range(4) for lit in ("", "_lit")}, "rune_dial_0_lit")
    state("rune_mural", {f"sign={i}": m(f"rune_mural_{i}") for i in range(4)}, "rune_mural_0")
    one("closed_gate", {"parent": "minecraft:block/block", "textures": {"top": f"{NS}:block/closed_gate", "side": f"{NS}:block/carved_closed_stone", "particle": f"{NS}:block/closed_gate"}, "elements": [element((0, 12, 0), (16, 16, 16), "#side", up="#top", down="#top")]})
    state("closed_gate", {"": m("closed_gate")}, "closed_gate")
    one("icicle", {"parent": "minecraft:block/block", "textures": {"ice": f"{NS}:block/icicle", "particle": f"{NS}:block/icicle"},
                   "elements": [element((5, 11, 5), (11, 16, 11), "#ice"), element((6, 6, 6), (10, 11, 10), "#ice"), element((7, 2, 7), (9, 6, 9), "#ice"), element((10, 12, 3), (13, 16, 6), "#ice"), element((2.5, 10, 9), (5.5, 16, 12), "#ice"), element((3.2, 7, 9.8), (4.6, 10, 11.2), "#ice")]})
    state("icicle", {"": m("icicle")}, "icicle")


def drop(name):
    write(DATA / f"{NS}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": f"{NS}:{name}"}], "rolls": 1}], "random_sequence": f"{NS}:blocks/{name}"})


MATERIAL = {"thorn": "living_thorn", "cinder": "ember_slag", "hollow": "hollow_wood", "frost": "eternal_ice"}
BASE = {"thorn": "minecraft:mossy_stone_bricks", "cinder": "minecraft:polished_blackstone_bricks", "hollow": "minecraft:deepslate_bricks", "frost": "minecraft:packed_ice", "closed": "minecraft:deepslate_tiles"}


def many(name, weight, low, high=None, quality=0):
    e = {"type": "minecraft:item", "name": name if ":" in name else "minecraft:" + name, "weight": weight}
    if high:
        e["modifier"] = {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}
    if quality:
        e["quality"] = quality
    return e


def rolls(low, high, *entries):
    return {"rolls": {"type": "minecraft:uniform", "min": low, "max": high}, "entries": list(entries)}


def loot():
    own = {"thorn": [many("golden_apple", 5, 1, 2), many("honeycomb", 6, 3, 8), many("flowering_azalea", 5, 1, 3), many("moss_block", 6, 4, 12), many("glow_berries", 9, 4, 12), many("cherry_sapling", 3, 1, 2)],
           "cinder": [many("raw_iron", 9, 5, 14), many("raw_gold", 8, 4, 10), many("coal", 9, 6, 18), many("blaze_powder", 6, 2, 6), many("magma_cream", 5, 2, 5), many("obsidian", 5, 2, 6)],
           "hollow": [many("bone", 8, 4, 10), many("soul_lantern", 6, 1, 4), many("amethyst_shard", 8, 4, 12), many("ender_pearl", 6, 1, 4), many("echo_shard", 3, 1, 2), many("pumpkin_pie", 8, 2, 5)],
           "frost": [many("blue_ice", 8, 2, 6), many("prismarine_crystals", 6, 3, 8), many("rabbit_stew", 5, 1), many("cooked_salmon", 9, 3, 8), many("diamond", 4, 1, 2), many("leather_boots", 2, 1)]}
    own["closed"] = [many("echo_shard", 6, 1, 4), many("netherite_scrap", 4, 1, 2), many("amethyst_shard", 8, 6, 16), many("ender_pearl", 6, 2, 6), many("golden_apple", 7, 1, 3)]
    for h in HOUSES:
        gems = [many("emerald", 14, 3, 9), many("gold_ingot", 12, 3, 8), many("iron_ingot", 12, 4, 10), many("diamond", 6, 1, 3, 1), many("lapis_lazuli", 8, 4, 12), many("experience_bottle", 6, 2, 6), many(f"{NS}:carved_{h}_stone", 6, 2, 6), many(f"{NS}:{h}_banner_pattern", 3, 1)]
        food = [many("bread", 10, 2, 6), many("cooked_beef", 9, 2, 5), many("baked_potato", 8, 3, 8), many("golden_carrot", 7, 2, 6), many("arrow", 9, 8, 24)]
        write(DATA / f"{NS}/loot_table/chests/hall_{h}.json", {"type": "minecraft:chest", "pools": [rolls(2, 4, *gems), rolls(1, 2, *own[h]), rolls(1, 2, *food)]})
        best = [many("diamond", 14, 2, 5), many("emerald_block", 7, 1, 2), many("gold_block", 7, 1, 3), many("golden_apple", 9, 1, 3), many("netherite_scrap", 5, 1, 2, 1), many("experience_bottle", 8, 6, 14), many("enchanted_golden_apple", 1, 1, None, 1), many("totem_of_undying", 2, 1), many("netherite_upgrade_smithing_template", 2, 1)]
        write(DATA / f"{NS}/loot_table/chests/hall_{h}_rich.json", {"type": "minecraft:chest", "pools": [rolls(3, 5, *best), rolls(2, 3, *own[h]), rolls(1, 1, many(f"{NS}:{h}_banner_pattern", 1, 1), many(f"{NS}:carved_{h}_stone", 2, 6, 12))]})
    write(DATA / f"{NS}/loot_table/entities/hall_guard.json", {"type": "minecraft:entity", "pools": [rolls(0, 1, many("bone", 6, 1, 2), many("gold_nugget", 6, 2, 6), many("emerald", 4, 1, 2), many("arrow", 5, 2, 6))]})


def data():
    for h in HOUSES:
        drop(f"carved_{h}_stone")
        write(DATA / f"{NS}/recipe/carved_{h}_stone.json", {"type": "minecraft:crafting_shaped", "category": "building", "group": f"{NS}:carved_stone", "key": {"S": BASE[h], "M": f"{NS}:{MATERIAL[h]}" if h != "closed" else "minecraft:echo_shard"}, "pattern": ["SSS", "SMS", "SSS"], "result": {"id": f"{NS}:carved_{h}_stone", "count": 8}})
    drop("rune_mural")
    write(DATA / f"{NS}/recipe/rune_mural.json", {"type": "minecraft:crafting_shapeless", "category": "building", "ingredients": [f"{NS}:carved_{h}_stone" for h in HOUSES[:4]], "result": {"id": f"{NS}:rune_mural", "count": 4}})
    write(DATA / f"{NS}/recipe/icicle.json", {"type": "minecraft:stonecutting", "ingredient": "minecraft:packed_ice", "result": {"id": f"{NS}:icicle", "count": 4}})
    write(DATA / f"{NS}/recipe/fourfold_seal.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [f"{NS}:{h}_seal" for h in HOUSES[:4]], "result": {"id": f"{NS}:fourfold_seal"}})

    biomes = {"thorn": ["minecraft:forest", "minecraft:flower_forest", "minecraft:birch_forest", "minecraft:old_growth_birch_forest", "minecraft:windswept_forest", "minecraft:cherry_grove", "minecraft:taiga", "minecraft:old_growth_pine_taiga", "minecraft:old_growth_spruce_taiga", "#minecraft:is_jungle"],
              "cinder": ["minecraft:desert", "#minecraft:is_savanna", "#minecraft:is_badlands"],
              "hollow": ["minecraft:swamp", "minecraft:mangrove_swamp", "minecraft:dark_forest", "minecraft:pale_garden"],
              "frost": ["minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:snowy_taiga", "minecraft:grove", "minecraft:snowy_slopes", "minecraft:frozen_peaks", "minecraft:jagged_peaks"],
              "closed": ["#minecraft:is_overworld"]}
    for h, some in biomes.items():
        write(DATA / f"{NS}/tags/worldgen/biome/has_structure/hall_{h}.json", {"values": some})
        write(DATA / f"{NS}/worldgen/structure/hall_{h}.json", {"type": f"{NS}:hall", "house": h, "biomes": f"#{NS}:has_structure/hall_{h}", "spawn_overrides": {k: {"bounding_box": "full", "spawns": []} for k in ("monster",)}, "step": "top_layer_modification", "terrain_adaptation": "none"})
    write(DATA / f"{NS}/worldgen/structure_set/halls.json", {"structures": [{"structure": f"{NS}:hall_{h}", "weight": 1} for h in HOUSES[:4]], "placement": {"type": "minecraft:random_spread", "spacing": 38, "separation": 18, "salt": 730114629, "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 8}}})
    write(DATA / f"{NS}/worldgen/structure_set/closed_halls.json", {"structures": [{"structure": f"{NS}:hall_closed", "weight": 1}], "placement": {"type": "minecraft:random_spread", "spacing": 84, "separation": 40, "salt": 265870331, "exclusion_zone": {"other_set": f"{NS}:halls", "chunk_count": 6}}})
    write(DATA / f"{NS}/tags/worldgen/structure/halls.json", {"values": [f"{NS}:hall_{h}" for h in HOUSES[:4]]})
    write(DATA / f"{NS}/tags/worldgen/structure/closed_halls.json", {"values": [f"{NS}:hall_closed"]})

    keepers = ["keeper_" + h for h in HOUSES]
    for path, new in ((DATA / f"{NS}/tags/entity_type/keeps_own_strength.json", keepers), (DATA / f"{NS}/tags/entity_type/never_carried.json", keepers + ["way_door"]), (DATA / f"{NS}/tags/entity_type/wears_armor_further_out.json", ["hall_guard"]),
                      (DATA / "minecraft/tags/block/mineable/pickaxe.json", [f"carved_{h}_stone" for h in HOUSES] + ["rune_mural", "hall_vent", "hall_coffer", "icicle"]), (DATA / "minecraft/tags/item/pickaxes.json", ["forge_hammer"]),
                      (DATA / "minecraft/tags/block/wither_immune.json", ["hall_bars", "closed_gate", "rune_dial"]), (DATA / "minecraft/tags/block/dragon_immune.json", ["hall_bars", "closed_gate", "rune_dial"])):
        text = path.read_text() if path.exists() else '{"values": []}'
        tag = json.loads(text)
        tag["values"] += [f"{NS}:{n}" for n in new if f"{NS}:{n}" not in tag["values"]]
        path.write_text(json.dumps(tag, indent="\t" if "\n\t" in text else 2) + "\n")

    path = ASSETS / "lang/en_us.json"
    text = path.read_text()
    lang = json.loads(text)
    for k, v in NAMES.items():
        lang[k if k.startswith("livingseasons.") else k.replace(".", f".{NS}.", 1)] = v
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + ("\n" if text.endswith("\n") else ""))


HALL = {"thorn": "Thorn Keep", "cinder": "Cinder Forge", "hollow": "Hollow Crypt", "frost": "Frost Hall", "closed": "Hall of the Closed Stones"}
KEEPER = {"thorn": "Bramble Knight", "cinder": "Last Smith", "hollow": "Lantern Bearer", "frost": "Horn Blower", "closed": "Waymaker"}
TITLE = {"thorn": "The Hedge Grew Through Him", "cinder": "The Fire Must Not Go Out", "hollow": "It Still Digs", "frost": "It Calls and Nobody Comes", "closed": "Who Turned the Key"}
SAYS = {"thorn": ("His roots go deeper", "He has forgotten who he was", "The hook caught the stone. Strike now!"), "cinder": ("The bellows blow", "The forge runs over", "His hammer is stuck. Strike now!"),
        "hollow": ("More lights go out", "It has dug a place for you", "You found it in the dark. Strike now!"), "frost": ("The horn grows louder", "The whole hall sings", "Out of breath. Strike now!")}
NAMES = {
    "livingseasons.hall.barred": "Barred. Something in this room holds it shut", "livingseasons.hall.holds": "The stones hold as long as the keeper stands", "livingseasons.hall.no_map": "It shows nothing from here. Try it further out, in the Overworld",
    "livingseasons.hall.watch": "The stones show you something. Watch", "livingseasons.hall.wrong": "Wrong. It begins again", "livingseasons.hall.solved": "Something opens", "livingseasons.hall.sealed": "Four houses closed it. It takes the seals of all four",
    "livingseasons.hall.unsealed": "The four seals fit. The way down is open", "livingseasons.hall_map": "Map to a Hall", "livingseasons.closed_map": "Map to the Closed Stones",
    "livingseasons.keeper.won": "%s beat the %s!", "livingseasons.keeper.relic": "It leaves you what it was known for: %s", "entity.hall_guard": "Hall Guard", "item.hall_guard_spawn_egg": "Hall Guard Spawn Egg", "entity.way_door": "Door",
    "item.hall_chart": "Torn Map", "item.hall_chart.tip": "Open it to see the way to the closest hall of the four houses",
    "item.fourfold_seal": "Fourfold Seal", "item.fourfold_seal.tip": "Opens the place where the stones were closed. Open it in your hand to see the way",
    "item.vine_hook": "Vine Hook", "item.vine_hook.tip": "Pulls you to a wall or a ledge, and small creatures to you. Sneak to let go",
    "item.forge_hammer": "Forge Hammer", "item.forge_hammer.tip": "Whatever it mines comes out smelted",
    "item.seeing_lantern": "Seeing Lantern", "item.seeing_lantern.tip": "Shows monsters and chests through walls for ten seconds",
    "item.frost_horn": "Frost Horn", "item.frost_horn.tip": "Freezes the monsters around you for some seconds",
    "item.waymakers_key": "Waymaker's Key", "item.waymakers_key.tip": "Opens a door to any runestone that you have woken, in every world. Friends can come along",
    "livingseasons.viewer.from.hall_chart": "Caravans sell it, and one in four robber chiefs drops it. Opened in the Overworld, it becomes a map to the closest hall that nobody has a map to yet.",
    "livingseasons.viewer.from.hall_seal": "The keeper of a hall leaves the seal of its house to everyone who helped to beat it. One of each makes a Fourfold Seal.",
    "livingseasons.viewer.from.fourfold_seal": "Open it in your hand for a map to the closest Hall of the Closed Stones. Use it on the gate there to open the way down.",
    "livingseasons.viewer.from.hall_relic": "Left by the keepers of the halls, with the first win against each: the Vine Hook in a Thorn Keep, the Forge Hammer in a Cinder Forge, the Seeing Lantern in a Hollow Crypt and the Frost Horn in a Frost Hall.",
    "livingseasons.viewer.from.waymakers_key": "The Waymaker leaves it with your first win, at the bottom of the Hall of the Closed Stones. It takes the seals of all four houses to get in.",
    "block.hall_coffer": "Strongbox", "block.rune_dial": "Season Dial", "block.rune_mural": "Season Mural", "block.hall_vent": "Trap Grate", "block.hall_bars": "Hall Bars", "block.closed_gate": "Closed Gate", "block.icicle": "Icicle",
}
for _h in HOUSES:
    NAMES |= {f"livingseasons.x.structure_{_h}": "", f"entity.keeper_{_h}": KEEPER[_h], f"livingseasons.keeper.{_h}.title": TITLE[_h], f"livingseasons.hall_coffer.{_h}": f"Strongbox of the {HALL[_h]}",
              f"block.carved_{_h}_stone": f"Carved {_h.capitalize()} Stone", f"item.{_h}_banner_pattern": f"{_h.capitalize()} Banner Pattern", f"structure.hall_{_h}": HALL[_h]}
    del NAMES[f"livingseasons.x.structure_{_h}"]
    for _c in ("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"):
        NAMES[f"block.banner.{_h}.{_c}"] = f"{_c.replace('_', ' ').title()} {_h.capitalize()} Sign"
    if _h != "closed":
        for _k, _v in zip(("stage1", "stage2", "stunned"), SAYS[_h]):
            NAMES[f"livingseasons.keeper.{_h}.{_k}"] = _v
        NAMES[f"item.{_h}_seal"], NAMES[f"item.{_h}_seal.tip"] = f"Seal of {_h.capitalize()}", "One of four. Together they open the place where the stones were closed"
        for _r, _v in (("blade", "Watchman"), ("archer", "Archer"), ("champion", "Champion")):
            NAMES[f"livingseasons.hall_guard.{_h}.{_r}"] = f"{HALL[_h]} {_v}"
NAMES |= {"livingseasons.keeper.closed.stage1": "It takes the hammer of summer", "livingseasons.keeper.closed.stage2": "It takes the lantern of fall", "livingseasons.keeper.closed.stage3": "It takes the horn of winter", "livingseasons.keeper.closed.stunned": "It lost its hold. Strike now!"}

LORE = {
    "keep": ("The Knight in the Hedge", "\"I said I would guard the garden until spring was safe. They laughed and gave me the green coat.\"\n\"The hedge came in through the window in the second year. In the third it came in through me. I still know the words. I only no longer know what they are for.\"", "Kept by the last one in a Thorn Keep."),
    "forge": ("The Smith's Bill", "\"For the House of Cinder: forty bands of iron, to go around forty stones, so that they cannot open. Forty nails as long as my arm.\"\n\"I made what they ordered. Nobody told me what it was for, and I did not ask, because the fire was good and the pay was better. When the stones cracked I heard it in the anvil. It has not stopped. So I do not stop either.\"", "Kept by the last one in a Cinder Forge."),
    "crypt": ("One Grave Too Few", "\"I have buried everyone who died in the forty days. When no wound closes, there is a lot to dig.\"\n\"I counted them, and there is one grave too few. So I go round with the lantern and look who is still up.\"", "Kept by the last one in a Hollow Crypt."),
    "horn": ("Three Short and One Long", "\"When it breathes again, blow the horn: three short and one long. Then everyone will know that they can come home.\"\n\"It breathed again on the forty-first day. I blew until my lips froze to the horn. But they had all gone to the war.\"", "Kept by the last one in a Frost Hall."),
    "closed": ("Who Turned the Key", "Four houses closed the stones, but a stone does not close by itself. Someone had to know how they were built, and to turn the key in all of them at once, down here, where the roads come together.\n\"I was a Waymaker. They told me it would only be until the harvest. When I heard it cry out I turned the key back, and nothing moved. So I stayed with my hand on it. If someone ever comes who opens doors instead, give it to them.\"\nThe key is warm. It has been waiting for your hand.", "Four seals open the way down to it.")
}
for _id, (_title, _text, _lost) in LORE.items():
    NAMES |= {f"livingseasons.lore.{_id}": _title, f"livingseasons.lore.{_id}.text": _text, f"livingseasons.lore.{_id}.lost": _lost}

if __name__ == "__main__":
    blocks()
    banners()
    items()
    block_files()
    loot()
    data()
