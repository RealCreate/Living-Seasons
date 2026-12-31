#!/usr/bin/env python3
"""Builds everything about the far away storage that is not code: pipes, vault, coffers, ledger, rune gates and cask, with their
textures, models, recipes, loot and names.

Run from anywhere: python3 tools/storage/build_storage.py   (needs Pillow and numpy)
The kinds of pipes must match PipeKind.java, and the coffers CofferTier.java.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
DATA = RES / "data"
MOD = "livingseasons:"

OAK = ((190, 152, 94), (160, 124, 74), (128, 96, 56), (92, 66, 38))
DARK = ((120, 84, 52), (94, 64, 40), (70, 46, 30), (46, 30, 20))
SLATE = ((116, 118, 128), (84, 86, 96), (60, 61, 71), (38, 38, 47))
IRON = ((226, 230, 234), (170, 176, 184), (112, 118, 128), (66, 70, 80))
BLACK = ((112, 104, 112), (74, 68, 78), (48, 43, 54), (28, 24, 34))
COPPER = ((250, 178, 134), (214, 122, 84), (160, 82, 56), (104, 50, 38))
GOLD = ((255, 236, 150), (236, 184, 62), (178, 118, 32), (112, 68, 20))
AMETHYST = ((232, 198, 255), (178, 126, 232), (122, 78, 180), (74, 44, 118))
LAPIS = ((148, 182, 255), (74, 110, 220), (42, 68, 164), (24, 40, 104))
EMBER = ((255, 216, 110), (244, 124, 36), (176, 56, 22), (84, 28, 20))
DRAGON = ((214, 160, 255), (138, 84, 208), (84, 46, 140), (44, 24, 78))
STONE = ((184, 184, 186), (142, 142, 146), (104, 104, 110), (68, 68, 74))
TEAL = ((190, 255, 240), (70, 210, 190), (30, 132, 128), (16, 70, 76))
GREEN = ((206, 255, 190), (104, 220, 100), (48, 146, 60), (24, 82, 38))
RED = ((255, 190, 176), (232, 78, 60), (156, 38, 34), (90, 20, 24))
SKY = ((214, 242, 255), (104, 190, 246), (48, 120, 200), (24, 66, 126))
LEATHER = ((186, 74, 52), (148, 48, 38), (110, 32, 30), (70, 20, 22))
PAPER = ((250, 238, 206), (236, 218, 176), (210, 186, 138), (168, 140, 94))
INK = (74, 50, 34)


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent="\t") + "\n")


def texture(name, im):
    path = ASSETS / f"textures/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def sheet(size=16):
    return Image.new("RGBA", (size, size))


def dot(im, x, y, c, a=255):
    im.putpixel((x, y), (*c, a))


def grain(im, tones, box, seed, along=True):
    """Boards with a little grain in them."""
    own = np.random.default_rng(seed)
    x0, y0, x1, y1 = box
    for y in range(y0, y1):
        for x in range(x0, x1):
            row = y if along else x
            tone = 1 + (row * 7 + seed) % 3 % 2
            if own.random() < 0.14:
                tone = min(3, tone + 1)
            elif own.random() < 0.1:
                tone = max(0, tone - 1)
            dot(im, x, y, tones[tone])


# --- Pipes ---

# frame, metal, sign in the window, its color, whether it glows
PIPES = {
    "wooden_pipe": (OAK, BLACK, None, None, 0),
    "copper_pipe": (OAK, COPPER, "a..a/.aa./.bb./b..b", COPPER, 0),
    "dragon_pipe": (DARK, DRAGON, ".aa./abba/abba/.aa.", DRAGON, 9),
    "golden_pipe": (OAK, GOLD, "a.b./.a.b/.a.b/a.b.", GOLD, 0),
    "iron_pipe": (OAK, IRON, ".aa./aaaa/.bb./.bb.", IRON, 0),
    "amethyst_pipe": (OAK, AMETHYST, ".aa./aabb/aabb/.bb.", AMETHYST, 0),
    "lapis_pipe": (OAK, LAPIS, "a..a/a..a/abba/.bb.", LAPIS, 0),
    "spout_pipe": (OAK, STONE, "aaaa/a..b/a..b/bbbb", STONE, 0),
    "ember_pipe": (DARK, EMBER, "..a./.ab./abba/.bb.", EMBER, 12),
    "rune_pipe": (SLATE, IRON, "a..a/ab.a/a.ba/a..a", TEAL, 12),
    "offer_pipe": (SLATE, GOLD, ".aa./abba/.aa./.bb.", GREEN, 12),
    "request_pipe": (SLATE, GOLD, ".aa./.aa./abba/.bb.", GOLD, 12),
    "stock_pipe": (SLATE, GOLD, "aaaa/.bb./.bb./aaaa", SKY, 12),
    "match_pipe": (SLATE, GOLD, "aa../aa../..bb/..bb", AMETHYST, 12),
    "storage_pipe": (SLATE, GOLD, "aaaa/bbbb/a..a/aaaa", EMBER, 12),
    "craft_pipe": (SLATE, GOLD, "a.a./.b.b/a.a./.b.b", RED, 12),
    "fluid_pipe": (COPPER, IRON, None, None, 0),
    "fluid_pull_pipe": (COPPER, COPPER, "a..a/.aa./.bb./b..b", EMBER, 0),
    "fluid_guide_pipe": (COPPER, IRON, ".aa./aaaa/.bb./.bb.", IRON, 0),
    "fluid_sort_pipe": (COPPER, AMETHYST, ".aa./aabb/aabb/.bb.", AMETHYST, 0),
    "fluid_fill_pipe": (COPPER, LAPIS, "a..a/a..a/abba/.bb.", LAPIS, 0),
    "fluid_spout_pipe": (COPPER, STONE, "aaaa/a..b/a..b/bbbb", STONE, 0),
    "fluid_drain_pipe": (COPPER, EMBER, "a..a/.bb./.bb./a..a", EMBER, 0),
}
GUIDES = ("iron_pipe", "fluid_guide_pipe")


def pipe_texture(frame, metal, sign, color):
    """The middle at the top left, the collar beside it, and the arm below, once along and once across. The sign is at 12, 8."""
    im = sheet()
    for ox, collar in ((0, False), (8, True)):
        for y in range(8):
            for x in range(8):
                edge = min(x, y, 7 - x, 7 - y)
                if edge > (0 if collar else 1):
                    continue
                corner = (x < 2 or x > 5) and (y < 2 or y > 5)
                lit = x + y < 7
                if collar:
                    c = metal[1 if lit else 2]
                elif corner:
                    c = metal[0 if x + y in (0, 7, 14) and lit else 1 if lit else 2]
                    c = metal[3] if (x in (1, 6) and y in (1, 6)) else c
                else:
                    c = frame[(0 if lit else 2) if edge == 0 else (2 if lit else 1)]
                dot(im, ox + x, y, c)
    for i in range(6):
        for n in range(4):
            rail = i in (0, 5)
            if n == 0:
                c = metal[0 if i in (1, 2) else 1 if i < 5 else 2]
            elif rail:
                c = frame[(0 if i == 0 else 2) if n < 3 else (1 if i == 0 else 3)]
            elif n == 3:
                c = frame[2]
            else:
                continue
            dot(im, i, 8 + n, c)
            dot(im, 8 + n, 8 + i, c)
    # Where a guide sends things: an arrow on the arm.
    for i, n in ((2, 1), (3, 1), (1, 2), (2, 2), (3, 2), (4, 2)):
        dot(im, i, 12 + n, RED[1 if n == 1 else 2])
    for i in range(6):
        for n in range(4):
            if im.getpixel((i, 12 + n))[3] == 0 and im.getpixel((i, 8 + n))[3]:
                im.putpixel((i, 12 + n), im.getpixel((i, 8 + n)))
    if sign:
        for y, row in enumerate(sign.split("/")):
            for x, k in enumerate(row):
                if k != ".":
                    dot(im, 12 + x, 12 + y, color[(0 if x + y < 3 else 1) if k == "a" else 2])
    return im


def plane(axis, at, a, b, uv, light=0, swap=False):
    """A sheet without thickness that is seen from both sides."""
    lo, hi = [0, 0, 0], [0, 0, 0]
    others = [i for i in range(3) if i != axis]
    lo[axis] = hi[axis] = at
    for i, o in enumerate(others):
        lo[o], hi[o] = a[i], b[i]
    faces = (("west", "east"), ("down", "up"), ("north", "south"))[axis]
    out = {"from": lo, "to": hi, "faces": {f: {"uv": uv[k] if isinstance(uv[0], list) else uv, "texture": "#pipe"} for k, f in enumerate(faces)}}
    return out | ({"light_emission": light} if light else {})


def pipe_parts(sign, light):
    """For the north side."""
    collar = [plane(2, 4, (4, 4), (12, 12), [8, 0, 16, 8])]
    shut = [plane(2, 4, (4, 4), (12, 12), [0, 0, 8, 8])]
    if sign:
        shut.append(plane(2, 4.25, (6, 6), (10, 10), [12, 12, 16, 16], light))

    def arm(v):
        return [plane(1, y, (5, 0), (11, 4), [[0, v + 4, 6, v], [0, v, 6, v + 4]]) for y in (5, 11)]
    sides = [plane(0, x, (5, 0), (11, 4), [[8, 8, 12, 14], [12, 8, 8, 14]]) for x in (5, 11)]
    return shut, collar + arm(8) + sides, collar + arm(12) + sides


def turned(elements, side):
    """The same part on the south side, for the picture in the hand."""
    out = []
    for e in elements:
        e = json.loads(json.dumps(e))
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        if side == "south":
            e["from"], e["to"] = [16 - x1, y0, 16 - z1], [16 - x0, y1, 16 - z0]
            swap = {"north": "south", "south": "north", "east": "west", "west": "east"}
            e["faces"] = {swap.get(f, f): v | ({"rotation": 180} if f in ("up", "down") else {}) for f, v in e["faces"].items()}
        elif side == "up":
            # Only the closed sides get here, and those look the same from everywhere.
            e["from"], e["to"] = [x0, 16 - z1, y0], [x1, 16 - z0, y1]
            e["faces"] = {{"north": "up", "south": "down"}[f]: v for f, v in e["faces"].items()}
        elif side == "down":
            e["from"], e["to"] = [x0, z0, y0], [x1, z1, y1]
            e["faces"] = {{"north": "down", "south": "up"}[f]: v for f, v in e["faces"].items()}
        elif side == "west":
            e["from"], e["to"] = [z0, y0, x0], [z1, y1, x1]
            e["faces"] = {{"north": "west", "south": "east"}[f]: v for f, v in e["faces"].items()}
        elif side == "east":
            e["from"], e["to"] = [16 - z1, y0, x0], [16 - z0, y1, x1]
            e["faces"] = {{"north": "east", "south": "west"}[f]: v for f, v in e["faces"].items()}
        out.append(e)
    return out


TURN = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}


def pipes():
    for name, (frame, metal, sign, color, light) in PIPES.items():
        texture(f"block/storage/{name}", pipe_texture(frame, metal, sign, color))
        shut, open_, out = pipe_parts(sign, light)
        tex = {"pipe": f"{MOD}block/storage/{name}", "particle": "minecraft:block/" + ("deepslate" if frame is SLATE else "copper_block" if frame is COPPER else "oak_planks")}
        guide = name in GUIDES
        for part, elements in (("shut", shut), ("open", open_)) + ((("out", out),) if guide else ()):
            write(ASSETS / f"models/block/storage/{name}_{part}.json", {"ambientocclusion": False, "textures": tex, "elements": elements})
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:block/block", "textures": tex, "elements":
            [e for s in ("up", "down", "east", "west") for e in turned(shut, s)] + open_ + turned(out if guide else open_, "south"),
            "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.82, 0.82, 0.82]}}})
        item(name, f"item/{name}")
        multipart = []
        for side, turn in TURN.items():
            def model(part):
                return {"model": f"{MOD}block/storage/{name}_{part}"} | turn
            multipart.append({"when": {side: "false"}, "apply": model("shut")})
            if guide:
                multipart.append({"when": {side: "true", "facing": side}, "apply": model("out")})
                multipart.append({"when": {side: "true", "facing": "|".join(s for s in TURN if s != side)}, "apply": model("open")})
            else:
                multipart.append({"when": {side: "true"}, "apply": model("open")})
        write(ASSETS / f"blockstates/{name}.json", {"multipart": multipart})
        loot(name)


# --- Models made of boxes ---

def box(a, b, tex, light=0, only=None, faces=None, tint=None, uv=None):
    """Its picture lies on it as if it were painted on the whole block, so neighbours fit together."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    auto = {"up": (x0, z0, x1, z1), "down": (x0, z0, x1, z1), "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
            "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0), "west": (z0, 16 - y1, z1, 16 - y0)}
    out = {"from": list(a), "to": list(b), "faces": {}}
    for f, spot in auto.items():
        if only and f not in only:
            continue
        shift = [16 * (min(v, w) // 16) if min(v, w) < 0 or max(v, w) > 16 else 0 for v, w in ((spot[0], spot[2]), (spot[1], spot[3]))]
        spot = [min(16, max(0, spot[0] - shift[0])), min(16, max(0, spot[1] - shift[1])), min(16, max(0, spot[2] - shift[0])), min(16, max(0, spot[3] - shift[1]))]
        out["faces"][f] = {"uv": (uv or {}).get(f, spot), "texture": "#" + (faces or {}).get(f, tex)} | ({"tintindex": tint} if tint is not None else {})
    return out | ({"light_emission": light} if light else {})


def moved(elements, dy):
    out = json.loads(json.dumps(elements))
    for e in out:
        e["from"][1] += dy
        e["to"][1] += dy
        if "rotation" in e:
            e["rotation"]["origin"][1] += dy
    return out


def item(name, model):
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": MOD + model}})


def loot(name, half=None, copy=None):
    entry = {"type": "minecraft:item", "name": MOD + name}
    if copy:
        entry["modifier"] = {"type": "minecraft:copy_components", "source": "block_entity", "include": copy}
    if half:
        entry["condition"] = {"type": "minecraft:match_block", "blocks": MOD + name, "state": {"half": "lower"}}
    write(DATA / f"livingseasons/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"condition": {"type": "minecraft:survives_explosion"},
        "entries": [entry], "rolls": 1}], "random_sequence": f"livingseasons:blocks/{name}"})


FACES = (("north", 0), ("east", 90), ("south", 180), ("west", 270))


def vault():
    wood = sheet()
    grain(wood, DARK, (0, 0, 16, 16), 5, along=False)
    for x in (0, 5, 11):
        for y in range(16):
            dot(wood, x, y, DARK[3])
    texture("block/storage/vault_wood", wood)
    trim = sheet()
    grain(trim, OAK, (0, 0, 16, 16), 8)
    for x in range(16):
        dot(trim, x, 0, OAK[0])
        dot(trim, x, 15, OAK[3])
    texture("block/storage/vault_trim", trim)
    iron = sheet()
    grain(iron, BLACK, (0, 0, 16, 16), 3)
    for x in range(1, 16, 4):
        for y in range(1, 16, 4):
            dot(iron, x, y, IRON[1])
            dot(iron, x + 1 if x < 15 else x, y + 1 if y < 15 else y, BLACK[3])
    texture("block/storage/vault_iron", iron)
    dark = sheet()
    grain(dark, ((58, 42, 32), (44, 32, 25), (34, 24, 20), (24, 17, 15)), (0, 0, 16, 16), 4)
    texture("block/storage/vault_inside", dark)
    rune = sheet()
    for y, row in enumerate(("..#..", ".#.#.", "#...#", "#...#", ".#.#.", "..#..", ".#.#.")):
        for x, c in enumerate(row):
            if c == "#":
                dot(rune, x, y, TEAL[0 if x + y < 5 else 1])
    texture("block/storage/vault_rune", rune)
    tex = {"particle": MOD + "block/storage/vault_wood", **{k: f"{MOD}block/storage/vault_{k}" for k in ("wood", "trim", "iron", "inside", "rune")}}

    def posts(y0, y1):
        out = [box((0, y0, 1), (1.5, y1, 15), "wood", faces={"east": "inside"}), box((14.5, y0, 1), (16, y1, 15), "wood", faces={"west": "inside"}),
               box((7.5, y0, 1.5), (8.5, y1, 14), "trim", faces={"east": "inside", "west": "inside"}), box((1.5, y0, 14), (14.5, y1, 15.5), "wood", faces={"north": "inside"})]
        # Iron bands around the corners.
        for x in (0, 14):
            out.append(box((x - 0.1 if x == 0 else 14.4, y0, 0.7), (1.6 if x == 0 else 16.1, y1, 1.1), "iron"))
        return out

    def shelf(y):
        return box((1.5, y, 1.2), (14.5, y + 0.6, 14), "trim")

    def band(y):
        return [box((-0.15, y, 0.6), (0.2, y + 1.6, 15.7), "iron"), box((15.8, y, 0.6), (16.15, y + 1.6, 15.7), "iron"), box((0, y, 15.4), (16, y + 1.6, 15.8), "iron")]
    lower = [box((0, 0, 0), (16, 2, 16), "trim"), *posts(2, 16), shelf(6.8), shelf(12.2), *band(3.2), *band(11)]
    upper = [*posts(0, 12.4), shelf(1.6), shelf(7), *band(3), *band(9.4), box((0, 12.4, 0.5), (16, 14.8, 15.8), "wood"), box((-0.2, 14.8, 0), (16.2, 16, 16), "trim"),
             box((5, 12.2, 0.1), (11, 15.6, 0.6), "iron"), box((6.6, 12.4, 0), (9.4, 15.4, 0.1), "rune", light=12, only=("north",), uv={"north": [0, 0, 5, 7]})]
    for part, elements in (("lower", lower), ("upper", upper)):
        write(ASSETS / f"models/block/storage/vault_{part}.json", {"parent": "minecraft:block/block", "textures": tex, "elements": elements})
    write(ASSETS / "models/item/vault.json", {"parent": "minecraft:block/block", "textures": tex, "elements": moved(lower, -8) + moved(upper, 8),
        "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.42, 0.42, 0.42]}, "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]}}})
    item("vault", "item/vault")
    write(ASSETS / "blockstates/vault.json", {"variants": {f"facing={f},half={h}": {"model": f"{MOD}block/storage/vault_{h}"} | ({"y": y} if y else {}) for f, y in FACES for h in ("lower", "upper")}})
    loot("vault", half=True)


# --- Coffers ---

# wood or shell, metal, lock
COFFERS = {
    "oak": (OAK, STONE, BLACK),
    "ironbound": (DARK, IRON, BLACK),
    "royal": (((150, 70, 190), (118, 42, 156), (88, 28, 120), (58, 16, 82)), GOLD, GOLD),
    "blackforged": (BLACK, ((214, 96, 60), (156, 50, 36), (108, 32, 28), (62, 18, 20)), BLACK),
    "dragonscale": (DRAGON, IRON, GOLD),
    "elder": (((74, 66, 96), (52, 45, 72), (37, 31, 54), (22, 18, 34)), GOLD, TEAL),
}


def coffer_side(im, ox, oy, w, h, tones, metal, scales, front, lock):
    own = np.random.default_rng(w * 3 + h)
    for y in range(h):
        for x in range(w):
            if scales:
                # Rows of round scales, each second one shifted.
                k = (x + (y // 2 % 2) * 2) % 4
                c = tones[0 if k == 1 and y % 2 == 0 else 1 if y % 2 == 0 or k in (1, 2) else 3]
            else:
                c = tones[1 if y < 3 else 2 if own.random() < 0.3 else 1]
                c = tones[3] if y in (2, 7) and own.random() < 0.5 else c
            if y == 3:
                c = tones[3]
            strap = x in (1, 2, w - 3, w - 2)
            if strap:
                c = metal[0 if x in (1, w - 3) and y < 6 else 1 if x in (1, w - 3) else 2]
                if y in (1, 6):
                    c = metal[3]
            if y in (0, h - 1) or x in (0, w - 1):
                c = metal[0 if y == 0 else 1 if x == 0 else 3 if y == h - 1 else 2]
            dot(im, ox + x, oy + y, c)
    if front:
        m = w // 2
        for y in range(2, 7):
            for x in range(m - 2, m + 2):
                dot(im, ox + x, oy + y, lock[0 if y == 2 else 3 if y == 6 else 1 if x < m else 2])


def coffers():
    gem = sheet()
    for x in range(16):
        for y in range(16):
            dot(gem, x, y, (255, 255, 255) if (x // 4 + y // 4) % 4 == 0 else (222, 222, 222) if x + y < 18 else (178, 178, 178))
    texture("item/storage/gem", gem)
    for name, (tones, metal, lock) in COFFERS.items():
        im = sheet(32)
        scales = name in ("dragonscale", "elder")
        coffer_side(im, 0, 0, 14, 10, tones, metal, scales, True, lock)
        coffer_side(im, 14, 0, 12, 10, tones, metal, scales, False, lock)
        coffer_side(im, 0, 10, 14, 12, tones, metal, scales, False, lock)
        for y in range(10, 22):
            for x in range(14, 28):
                dot(im, x, y, tones[3])
        texture(f"item/storage/{name}_coffer", im)

        def uv(x, y, w, h):
            return [x / 2, y / 2, (x + w) / 2, (y + h) / 2]
        spots = {"north": uv(0, 0, 14, 10), "south": uv(0, 0, 14, 10), "east": uv(14, 0, 12, 10), "west": uv(14, 0, 12, 10), "up": uv(0, 10, 14, 12), "down": uv(14, 10, 14, 12)}
        body = box((1, 0, 2), (15, 10, 14), "coffer", uv=spots)
        body["faces"]["south"]["uv"] = uv(14, 0, 12, 10)
        light = box((6.75, 4.6, 1.4), (9.25, 7.1, 2), "gem", light=13, tint=0, only=("north", "up", "down", "east", "west"), uv={f: [0, 0, 16, 16] for f in ("north", "up", "down", "east", "west")})
        write(ASSETS / f"models/item/{name}_coffer.json", {"textures": {"coffer": f"{MOD}item/storage/{name}_coffer", "gem": MOD + "item/storage/gem", "particle": f"{MOD}item/storage/{name}_coffer"},
            "gui_light": "side", "elements": moved([body, light], 3), "display": {
                "gui": {"rotation": [28, 205, 0], "translation": [0, 0, 0], "scale": [0.78, 0.78, 0.78]}, "ground": {"translation": [0, 2, 0], "scale": [0.4, 0.4, 0.4]},
                "fixed": {"scale": [0.7, 0.7, 0.7]}, "on_shelf": {"rotation": [0, 0, 0], "scale": [1, 1, 1]},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                "firstperson_righthand": {"rotation": [0, 135, 0], "translation": [0, 1, 0], "scale": [0.45, 0.45, 0.45]},
                "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 1, 0], "scale": [0.45, 0.45, 0.45]}}})
        write(ASSETS / f"items/{name}_coffer.json", {"model": {"type": "minecraft:model", "model": f"{MOD}item/{name}_coffer", "tints": [{"type": MOD + "coffer"}]}})


# --- Ledger ---

def ledger():
    page = sheet()
    for y in range(16):
        for x in range(16):
            dot(page, x, y, PAPER[2 if x in (0, 15) or y in (0, 15) else 1 if x in (7, 8) or (x * 5 + y * 3) % 11 == 0 else 0])
    own = np.random.default_rng(2)
    for y in range(3, 14, 2):
        for left in (2, 9):
            for x in range(left, left + 5 - int(own.integers(0, 2))):
                if own.random() < 0.85:
                    dot(page, x, y, INK if own.random() < 0.7 else (128, 96, 66))
    for x, y, c in ((2, 2, RED[2]), (3, 2, RED[2]), (2, 3, RED[2]), (12, 11, GREEN[2]), (13, 11, GREEN[2]), (9, 6, LAPIS[1]), (9, 7, LAPIS[1])):
        dot(page, x, y, c)
    texture("block/storage/ledger_page", page)
    cover = sheet()
    grain(cover, LEATHER, (0, 0, 16, 16), 9)
    for i in range(16):
        for x, y in ((i, 0), (i, 15), (0, i), (15, i)):
            dot(cover, x, y, GOLD[2 if (i // 2) % 2 else 1])
    texture("block/storage/ledger_cover", cover)
    edge = sheet()
    for y in range(16):
        for x in range(16):
            dot(edge, x, y, PAPER[1 if y % 2 else 2])
    texture("block/storage/ledger_edge", edge)
    ring = sheet()
    for k, rows in enumerate((("#.", "##", "#."), (".#", "##", "#."), ("##", ".#", "##"), ("#.", "##", ".#"))):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c == "#":
                    dot(ring, (1 + k * 4 + x) % 16, 7 + y, TEAL[(x + y + k) % 2])
    texture("block/storage/ledger_runes", ring)
    tex = {"particle": MOD + "block/storage/vault_wood", "wood": MOD + "block/storage/vault_wood", "trim": MOD + "block/storage/vault_trim", "iron": MOD + "block/storage/vault_iron",
           **{k: f"{MOD}block/storage/ledger_{k}" for k in ("page", "cover", "edge", "runes")}}

    def tilt(e):
        return e | {"rotation": {"origin": [8, 12, 8], "axis": "x", "angle": -22.5}}
    elements = [box((2, 0, 2), (14, 2, 14), "wood", faces={"up": "trim"}), box((3.5, 2, 3.5), (12.5, 3, 12.5), "trim"), box((5.5, 3, 5.5), (10.5, 11, 10.5), "wood"),
                box((5, 9.6, 5), (11, 10.8, 11), "iron"), box((5, 3, 5), (11, 4, 11), "iron"),
                box((5.4, 5, 5.4), (10.6, 9, 10.6), "runes", light=12, only=("north", "south", "east", "west"), uv={f: [0, 6, 8, 11] for f in ("north", "south", "east", "west")}),
                tilt(box((0.5, 11, 1.5), (15.5, 12, 14.5), "cover")), tilt(box((1.2, 12, 2.2), (7.9, 13.2, 13.8), "edge", faces={"up": "page"})), tilt(box((8.1, 12, 2.2), (14.8, 13.2, 13.8), "edge", faces={"up": "page"})),
                # A ribbon.
                tilt(box((7.6, 12.2, 1), (8.4, 13.3, 14.2), "cover"))]
    # The page is written for someone who stands in front of it.
    for e in elements[7:9]:
        left = e["from"][0] > 8
        e["faces"]["up"]["uv"] = [0, 0, 8, 16] if left else [8, 0, 16, 16]
        e["faces"]["up"]["rotation"] = 180
    write(ASSETS / "models/block/storage/ledger.json", {"parent": "minecraft:block/block", "textures": tex, "elements": elements})
    item("ledger", "block/storage/ledger")
    write(ASSETS / "blockstates/ledger.json", {"variants": {f"facing={f}": {"model": MOD + "block/storage/ledger"} | ({"y": y} if y else {}) for f, y in FACES}})
    loot("ledger")


# --- Rune gates and the cask ---

def gates():
    for name, metal, glow in (("rune_gate", IRON, TEAL), ("great_rune_gate", GOLD, AMETHYST)):
        side, light = sheet(), sheet()
        grain(side, SLATE, (0, 0, 16, 16), 6)
        for i in range(16):
            for x, y, t in ((i, 0, 0), (0, i, 0), (i, 15, 3), (15, i, 3)):
                dot(side, x, y, SLATE[t])
        for cx, cy in ((0, 0), (13, 0), (0, 13), (13, 13)):
            for x in range(3):
                for y in range(3):
                    if x + y < 4 and (x in (0, 2) or y in (0, 2)) or x == y == 1:
                        dot(side, cx + x, cy + y, metal[0 if x + y < 2 else 1 if x + y < 3 else 2] if (x, y) != (1, 1) else metal[3])
        for y in range(16):
            for x in range(16):
                far = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
                turn = (np.arctan2(y - 7.5, x - 7.5) / np.pi * 4) % 1
                if far < 6.6:
                    dot(side, x, y, metal[1 if x + y < 15 else 2] if far > 5.6 else SLATE[3])
                if far < 5.6 and (far < 1.4 or (turn + far / 3.2) % 1 < 0.42):
                    dot(light, x, y, glow[0 if far < 1.4 else 1 if far < 3.6 else 2])
        texture(f"block/storage/{name}", side)
        texture(f"block/storage/{name}_glow", light)
        write(ASSETS / f"models/block/storage/{name}.json", {"parent": "minecraft:block/block", "textures": {"particle": MOD + f"block/storage/{name}", "side": MOD + f"block/storage/{name}", "glow": MOD + f"block/storage/{name}_glow"},
            "elements": [box((0, 0, 0), (16, 16, 16), "side"), box((-0.02, -0.02, -0.02), (16.02, 16.02, 16.02), "glow", light=14, uv={f: [0, 0, 16, 16] for f in ("up", "down", "north", "south", "east", "west")})]})
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": f"{MOD}block/storage/{name}"}}})
        item(name, f"block/storage/{name}")
        loot(name)


def cask():
    side, top = sheet(), sheet()
    grain(side, OAK, (0, 0, 16, 16), 12, along=False)
    for x in (3, 5, 10, 12):
        for y in range(16):
            dot(side, x, y, OAK[3])
    for y in (1, 2, 13, 14):
        for x in range(16):
            dot(side, x, y, COPPER[(0 if x % 5 == 1 else 1) if y in (1, 13) else 2])
    for y in range(4, 12):
        for x in range(6, 10):
            side.putpixel((x, y), (0, 0, 0, 0))
    for x in range(5, 11):
        dot(side, x, 3, IRON[1])
        dot(side, x, 12, IRON[3])
    for y in range(3, 13):
        dot(side, 5, y, IRON[1])
        dot(side, 10, y, IRON[2])
    grain(top, OAK, (0, 0, 16, 16), 13)
    for y in range(16):
        for x in range(16):
            far = max(abs(x - 7.5), abs(y - 7.5))
            if far > 5.6:
                dot(top, x, y, COPPER[0 if far > 6.6 and x + y < 12 else 1 if x + y < 18 else 2])
            elif far < 2:
                dot(top, x, y, COPPER[3] if far > 1 else (30, 22, 20))
    texture("block/storage/cask_side", side)
    texture("block/storage/cask_top", top)
    elements = [box((1, 0, 1), (15, 1.5, 15), "top"), box((1, 14.5, 1), (15, 16, 15), "top")]
    for f, a, b in (("north", (1, 0, 1), (15, 16, 1)), ("south", (1, 0, 15), (15, 16, 15)), ("west", (1, 0, 1), (1, 16, 15)), ("east", (15, 0, 1), (15, 16, 15))):
        elements.append(box(a, b, "side", only=("north", "south") if f in ("north", "south") else ("east", "west")))
    write(ASSETS / "models/block/storage/cask.json", {"parent": "minecraft:block/block", "textures": {"particle": MOD + "block/storage/cask_side", "side": MOD + "block/storage/cask_side", "top": MOD + "block/storage/cask_top"},
        "elements": elements})
    write(ASSETS / "blockstates/cask.json", {"variants": {"": {"model": MOD + "block/storage/cask"}}})
    item("cask", "block/storage/cask")
    loot("cask", copy=[MOD + "cask"])


# --- Flat things ---

def flat():
    def draw(name, rows, colors):
        im = sheet()
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != ".":
                    dot(im, x, y, colors[c])
        texture(f"item/{name}", im)
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}item/{name}"}})
    p = {"o": PAPER[3], "a": PAPER[0], "b": PAPER[1], "c": PAPER[2], "r": RED[1], "R": RED[3], "k": INK, "g": TEAL[1], "G": TEAL[2], "w": DARK[1], "W": DARK[3]}
    blank = ["................", "..wW........wW..", "..wooooooooooW..", "..waaaaaaaaacW..", "...oaaaaaaabo...", "...oaaaaaaabo...", "...oaaaaaaabo...", "...oaaaaaaabo...", "...oaaaaaaabo...",
             "...oaaaaaaabo...", "...oaaaaaaabo...", "...oaaaaaabbo...", "..wbbbbbbbbccW..", "..wooooooooooW..", "..wW........wW..", "................"]
    draw("recipe_scroll", blank, p)
    done = [list(r) for r in blank]
    for y in (4, 6, 8):
        for x in (5, 7, 9):
            done[y][x] = "k" if (x + y) % 4 else "g"
    for x in range(5, 10):
        done[10][x] = "G"
    done[12][10], done[13][10], done[12][11], done[13][11] = "r", "R", "r", "R"
    draw("recipe_scroll_written", ["".join(r) for r in done], p)
    write(ASSETS / "items/recipe_scroll.json", {"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": MOD + "pattern",
        "on_true": {"type": "minecraft:model", "model": MOD + "item/recipe_scroll_written"}, "on_false": {"type": "minecraft:model", "model": MOD + "item/recipe_scroll"}}})
    k = {"a": COPPER[0], "b": COPPER[1], "c": COPPER[2], "d": COPPER[3], "i": IRON[1], "j": IRON[2], "k": IRON[3], "t": TEAL[1]}
    draw("pipe_key", ["................", "..........ab....", ".........ab.....", ".........bc...a.", ".........bbc.ab.", ".........bcbbbc.", "........jbtcccd.", ".......ijkcddd..", "......ijk.......", ".....ijk........",
                      "...abjk.........", "..abbc..........", "..b.bc..........", "..bcc...........", "...cd...........", "................"], k)
    item("pipe_key", "item/pipe_key")


# --- Recipes ---

def recipe(name, data, unlock):
    write(DATA / f"livingseasons/recipe/{name}.json", data)
    write(DATA / f"livingseasons/advancement/recipes/{name}.json", {"parent": "minecraft:recipes/root", "criteria": {
        "has_part": {"conditions": {"items": [{"items": unlock}]}, "trigger": "minecraft:inventory_changed"},
        "has_the_recipe": {"conditions": {"recipes": MOD + name}, "trigger": "minecraft:recipe_unlocked"}},
        "requirements": [["has_the_recipe", "has_part"]], "rewards": {"recipes": [MOD + name]}})


def shaped(name, pattern, key, n=1, unlock=None):
    recipe(name, {"type": "minecraft:crafting_shaped", "category": "misc", "key": key, "pattern": pattern, "result": {"id": MOD + name} | ({"count": n} if n > 1 else {})}, unlock or list(key.values())[-1:])


def loose(name, parts, n=1, unlock=None):
    recipe(name, {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": parts, "result": {"id": MOD + name} | ({"count": n} if n > 1 else {})}, unlock or parts[:1])


def recipes():
    mc = "minecraft:"
    shaped("wooden_pipe", ["PNP", "   ", "PNP"], {"P": "#minecraft:planks", "N": mc + "iron_nugget"}, 8)
    signs = {"copper": [mc + "copper_ingot", mc + "redstone"], "golden": [mc + "gold_ingot", mc + "feather"], "iron": [mc + "iron_ingot", mc + "arrow"], "amethyst": [mc + "amethyst_shard", mc + "paper"],
             "lapis": [mc + "lapis_lazuli", mc + "string"], "spout": [mc + "dropper"], "ember": [mc + "magma_block"]}
    for name, parts in signs.items():
        loose(name + "_pipe", [MOD + "wooden_pipe", *parts])
    loose("dragon_pipe", [MOD + "copper_pipe", MOD + "dragon_scale", mc + "diamond"])
    shaped("rune_pipe", [" P ", "PDP", " P "], {"P": MOD + "wooden_pipe", "D": MOD + "rune_dust"}, 4)
    for name, parts in {"offer": [mc + "hopper"], "request": [mc + "book"], "stock": [mc + "item_frame"], "match": [mc + "amethyst_shard"], "storage": ["#c:chests/wooden"],
                        "craft": [mc + "crafting_table", mc + "gold_ingot", MOD + "rune_dust"]}.items():
        loose(name + "_pipe", [MOD + "rune_pipe", *parts])
    shaped("fluid_pipe", ["CGC", "   ", "CGC"], {"G": mc + "glass_pane", "C": mc + "copper_ingot"}, 8)
    for name, parts in {"pull": [mc + "copper_ingot", mc + "redstone"], "guide": signs["iron"], "sort": signs["amethyst"], "fill": signs["lapis"], "spout": signs["spout"], "drain": signs["ember"]}.items():
        loose(f"fluid_{name}_pipe", [MOD + "fluid_pipe", *parts])
    shaped("vault", ["IDI", "PCP", "IPI"], {"I": mc + "iron_ingot", "P": "#minecraft:planks", "C": "#c:chests/wooden", "D": MOD + "rune_dust"})
    shaped("ledger", ["DBD", " L "], {"L": mc + "lectern", "B": mc + "writable_book", "D": MOD + "rune_dust"})
    shaped("rune_gate", ["ODO", "DED", "ODO"], {"O": mc + "obsidian", "E": mc + "ender_pearl", "D": MOD + "rune_dust"}, 2)
    shaped("great_rune_gate", ["DGD", "GRG", "DED"], {"G": mc + "gold_ingot", "E": mc + "ender_eye", "D": MOD + "greater_rune_dust", "R": MOD + "rune_gate"})
    shaped("cask", ["CGC", "GBG", "CGC"], {"C": mc + "copper_ingot", "G": mc + "glass_pane", "B": mc + "barrel"})
    shaped("pipe_key", ["C C", " I ", " I "], {"I": mc + "iron_ingot", "C": mc + "copper_ingot"}, unlock=[MOD + "wooden_pipe", MOD + "fluid_pipe"])
    loose("recipe_scroll", [mc + "paper"] * 3 + [MOD + "rune_dust"], 3, [MOD + "rune_dust"])
    shaped("oak_coffer", ["PIP", "PCP", "PDP"], {"P": "#minecraft:planks", "I": mc + "iron_ingot", "C": "#c:chests/wooden", "D": MOD + "rune_dust"})
    # On the smithing table a coffer keeps its things.
    last = "oak"
    for name, template, addition in (("ironbound", mc + "iron_block", MOD + "rune_dust"), ("royal", mc + "gold_block", mc + "diamond"), ("blackforged", mc + "blaze_rod", mc + "netherite_ingot"),
                                     ("dragonscale", mc + "diamond_block", MOD + "dragon_scale"), ("elder", MOD + "greater_rune_dust", MOD + "elder_scale")):
        recipe(name + "_coffer", {"type": "minecraft:smithing_transform", "template": template, "base": f"{MOD}{last}_coffer", "addition": addition, "result": {"id": f"{MOD}{name}_coffer"}}, [f"{MOD}{last}_coffer"])
        last = name


def tags():
    stones = [n for n, p in PIPES.items() if p[0] is SLATE] + ["rune_gate", "great_rune_gate"]
    for tool, names in (("axe", [n for n in PIPES if n not in stones] + ["vault", "ledger", "cask"]), ("pickaxe", stones)):
        path = DATA / f"minecraft/tags/block/mineable/{tool}.json"
        values = json.loads(path.read_text())["values"]
        path.write_text(json.dumps({"replace": False, "values": values + [MOD + n for n in names if MOD + n not in values]}, indent=2) + "\n")


def names():
    """The names and texts, one per line in names.txt, go to the end of the language file."""
    path = ASSETS / "lang/en_us.json"
    lang = json.loads(path.read_text())
    for line in (Path(__file__).parent / "names.txt").read_text().splitlines():
        if line.strip() and not line.startswith("#"):
            key, text = line.split(" = ", 1)
            key = key.replace("s:", "livingseasons.storage.", 1) if key.startswith("s:") else key.replace("b:", "block.livingseasons.", 1) if key.startswith("b:") else key.replace("i:", "item.livingseasons.", 1)
            lang[key] = text.replace("\\n", "\n")
    path.write_text(json.dumps(lang, indent=RAW[0], ensure_ascii=RAW[1]) + "\n")


pipes()
vault()
coffers()
ledger()
gates()
cask()
flat()
recipes()
tags()
raw = (ASSETS / "lang/en_us.json").read_text()
RAW = ("\t" if "\n\t" in raw else 2 if raw.startswith("{\n  \"") else 4, all(ord(c) < 128 for c in raw))
names()
print(f"{len(PIPES)} pipes, {len(COFFERS)} coffers")
