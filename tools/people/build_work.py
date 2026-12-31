#!/usr/bin/env python3
"""Draws what belongs to the workers and the mayor: the storekeeper's desk, the work posts, the storehouse plans, and what people wear
over their clothes. Also writes the models. Run it from anywhere; the sheets of clothes lie as in PersonModels.java."""
import json
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
WOOD = ((170, 126, 78), (148, 106, 62), (120, 84, 48), (88, 60, 34))
DARK = ((112, 78, 48), (94, 64, 38), (74, 50, 30), (52, 34, 20))
GOLD = ((255, 232, 140), (238, 194, 78), (196, 142, 44), (140, 94, 28))
JOBS = ("farmer", "woodcutter", "fisher", "gatherer", "herder", "miner", "smith", "trader", "dragon_keeper")


def save(im, name):
    path = ASSETS / "textures" / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def write(path, what):
    path = ASSETS / (path + ".json")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(what, indent="\t") + "\n")


def noise(x, y):
    return ((x * 7 + y * 13 + x * y * 3 + x * x) % 7)


def planks(t, w=16, h=16, board=4, upright=False):
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            a, b = (y, x) if upright else (x, y)
            row = b // board
            c = t[2] if b % board == board - 1 else t[1]
            if b % board != board - 1:
                k = noise(a // 3 + row * 5, b)
                c = t[0] if k == 0 or b % board == 0 and k < 4 else t[2] if k == 5 else t[1]
                if (a + row * 7) % 16 == 0:
                    c = t[2]
            im.putpixel((x, y), (*c, 255))
    return im


def paint(im, art, colors, x0=0, y0=0):
    for y, row in enumerate(art.strip("\n").split("\n")):
        for x, c in enumerate(row):
            if c in colors:
                im.putpixel((x0 + x, y0 + y), (*colors[c][:3], 255))
    return im


def desk():
    save(planks(WOOD, board=5), "block/storekeeper_desk_top")
    side = planks(DARK, board=4, upright=True)
    for i in range(16):
        for a in (0, 15):
            side.putpixel((a, i), (*DARK[3], 255))
        side.putpixel((i, 2), (*WOOD[1], 255))
        side.putpixel((i, 3), (*WOOD[3], 255))
        side.putpixel((i, 15), (*DARK[3], 255))
    save(side, "block/storekeeper_desk_side")
    front = side.copy()
    # Six drawers with brass knobs and small paper labels.
    for row in range(2):
        for col in range(2):
            x0, y0 = 1 + col * 7, 5 + row * 5
            for y in range(5):
                for x in range(7):
                    edge = x in (0, 6) or y in (0, 4)
                    c = DARK[3] if edge else WOOD[0] if y == 1 else WOOD[2] if y == 3 else WOOD[1]
                    front.putpixel((x0 + x, y0 + y), (*c, 255))
            front.putpixel((x0 + 3, y0 + 2), (*GOLD[1], 255))
            front.putpixel((x0 + 3, y0 + 3), (*GOLD[3], 255))
            front.putpixel((x0 + 1, y0 + 1), (236, 224, 192, 255))
            front.putpixel((x0 + 2, y0 + 1), (214, 198, 160, 255))
    save(front, "block/storekeeper_desk_front")
    book = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = (238, 226, 194) if x not in (4, 5) else (198, 178, 138)
            if x < 10 and y < 8:
                if y % 2 == 1 and x in (1, 2, 3, 6, 7, 8) and (x + y) % 5:
                    c = (104, 84, 70)
                if y == 0 or y == 7:
                    c = (206, 190, 152)
            elif y >= 8 and x < 8:
                c = (126, 44, 40) if noise(x, y) else (150, 60, 52)  # cover
            elif y >= 8:
                c = (44, 52, 84) if x > 9 or y > 10 else (220, 226, 236)  # ink pot
            book.putpixel((x, y), (*c, 255))
    save(book, "block/storekeeper_desk_book")

    def box(a, b, sides, turn=None):
        faces = {}
        for s, (tex, uv) in sides.items():
            faces[s] = {"texture": "#" + tex, "uv": uv}
        out = {"from": a, "to": b, "faces": faces}
        if turn:
            out["rotation"] = turn
        return out

    paper = {s: ("book", [0, 0, 10, 1]) for s in ("north", "south", "east", "west")}
    paper["up"] = ("book", [0, 0, 10, 8])
    pot = {s: ("book", [10, 11, 13, 14]) for s in ("north", "south", "east", "west", "up")}
    model = {"parent": "block/block", "textures": {"particle": "livingseasons:block/storekeeper_desk_top", **{k: "livingseasons:block/storekeeper_desk_" + k for k in ("top", "side", "front", "book")}},
             "elements": [
                 box([1, 0, 1], [15, 12, 15], {"north": ("front", [1, 4, 15, 16]), **{s: ("side", [1, 4, 15, 16]) for s in ("south", "east", "west")}, "down": ("side", [1, 1, 15, 15])}),
                 box([0, 12, 0], [16, 14, 16], {**{s: ("top", [0, 3, 16, 5]) for s in ("north", "south", "east", "west")}, "up": ("top", [0, 0, 16, 16]), "down": ("top", [0, 0, 16, 16])}),
                 box([2.5, 14, 4], [12.5, 14.8, 12], paper),
                 box([13, 14, 4], [15, 16, 6], pot)]}
    write("models/block/storekeeper_desk", model)
    turned("storekeeper_desk", {"": "storekeeper_desk"})
    write("items/storekeeper_desk", {"model": {"type": "minecraft:model", "model": "livingseasons:block/storekeeper_desk"}})


def toolbox():
    """The builder's chest: a long open box of tools with rolled plans standing in it."""
    side = planks(WOOD, board=4)
    for i in range(16):
        side.putpixel((i, 15), (*WOOD[3], 255))
        for a in (0, 1, 14, 15):
            side.putpixel((a, i), (*DARK[1 if a in (1, 14) else 3], 255))
    for x in (0, 15):
        for y in (7, 13):
            side.putpixel((x, y), (*GOLD[1], 255))
    save(side, "block/builders_chest_side")
    inside = Image.new("RGBA", (16, 16), (*DARK[3], 255))
    for y in range(16):
        for x in range(16):
            if noise(x, y) == 0:
                inside.putpixel((x, y), (*DARK[2], 255))
    # A saw, a square and nails lying in it.
    paint(inside, """
................
..hhh...........
..h.hsssssssss..
..hhhSsSsSsSsS..
................
...........bbb..
..n..n.....b....
....n...n..b....
.n....n....b....
................
""", {"h": WOOD[1], "s": (214, 220, 228), "S": (140, 148, 158), "b": GOLD[1], "n": (176, 182, 190)}, 0, 2)
    save(inside, "block/builders_chest_inside")
    # Left: a rolled plan. Right: a wooden handle above iron.
    things = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(8):
            c = ((240, 230, 200), (226, 212, 176), (204, 186, 146), (184, 164, 124))[min(3, x // 2)]
            if y in (6, 7):
                c = (186, 54, 46) if x < 5 else (140, 36, 32)
            things.putpixel((x, y), (*c, 255))
        for x in range(8, 16):
            iron = y < 6
            t = ((206, 212, 220), (170, 178, 188), (122, 130, 142)) if iron else WOOD
            things.putpixel((x, y), (*t[min(2, (x - 8) // 3)], 255))
    save(things, "block/builders_chest_things")

    def box(a, b, tex, uv=None, skip=(), turn=None):
        faces = {}
        for s in ("north", "south", "east", "west", "up", "down"):
            if s not in skip:
                faces[s] = {"texture": "#" + tex}
                if uv:
                    faces[s]["uv"] = uv
        out = {"from": a, "to": b, "faces": faces}
        if turn:
            out["rotation"] = {"origin": turn[0], "axis": turn[1], "angle": turn[2]}
        return out

    plan, handle, head = [0, 0, 8, 16], [8, 6, 16, 16], [8, 0, 16, 6]
    write("models/block/builders_chest", {"parent": "block/block", "textures": {"particle": "livingseasons:block/builders_chest_side", **{k: "livingseasons:block/builders_chest_" + k for k in ("side", "inside", "things")}}, "elements": [
        box([0, 0, 3], [16, 8, 4], "side"), box([0, 0, 12], [16, 8, 13], "side"),
        box([0, 0, 4], [1, 12, 12], "side"), box([15, 0, 4], [16, 12, 12], "side"),
        {"from": [1, 0, 4], "to": [15, 5, 12], "faces": {"up": {"texture": "#inside", "uv": [1, 2, 15, 12]}, "down": {"texture": "#side"}}},
        box([1, 10.5, 7.25], [15, 12, 8.75], "things", handle),
        box([2.5, 4, 9], [4.5, 15, 11], "things", plan, turn=([3.5, 4, 10], "z", 22.5)),
        box([5, 4, 9.5], [6.8, 13.5, 11.3], "things", plan, turn=([6, 4, 10], "x", -22.5)),
        box([11, 4, 5], [12, 12.5, 6], "things", handle, turn=([11.5, 4, 5.5], "z", -22.5)),
        box([9.8, 12, 4.6], [13.2, 13.8, 6.4], "things", head, turn=([11.5, 4, 5.5], "z", -22.5)),
    ]})
    turned("builders_chest", {"": "builders_chest"})


def builders_book():
    """A blue book with a golden house on it, and a pencil."""
    im = paint(Image.new("RGBA", (16, 16)), """
................
...kkkkkkkkk....
..kBBbbbbbbbk...
..kBbbbbbbbbdk..
..kdbbbbgbbbdk..
..kdbbbgGgbbdk..
..kdbbgGGGgbdk..
..kdbgGGGGGgdk..
..kdbbGGcGGbdkp.
..kdbbGcccGbdpP.
..kdbbGcccGbpPk.
..kddddddddpPk..
..kwWWWWWWpPkk..
..kddddddpPddk..
...kkkkknpkkk...
................
""", {"k": (28, 34, 58), "B": (104, 146, 208), "b": (62, 100, 168), "d": (42, 70, 128), "g": GOLD[0], "G": GOLD[1], "c": GOLD[3], "w": (206, 190, 152), "W": (240, 230, 200), "p": (238, 196, 80), "P": (190, 128, 40), "n": (60, 48, 44)})
    save(im, "item/builders_book")
    write("models/item/builders_book", {"parent": "minecraft:item/handheld", "textures": {"layer0": "livingseasons:item/builders_book"}})
    write("items/builders_book", {"model": {"type": "minecraft:model", "model": "livingseasons:item/builders_book"}})


def turned(name, states):
    variants = {}
    for extra, model in states.items():
        for i, facing in enumerate(("north", "east", "south", "west")):
            v = {"model": "livingseasons:block/" + model}
            if i:
                v["y"] = i * 90
            variants["facing=" + facing + extra] = v
    write("blockstates/" + name, {"variants": variants})


SIGNS = {
    "farmer": ("""
......yy..
.y...yyyy.
yyy..yhyy.
yyy.yyyh..
.g..yhy...
.gg..g..g.
..g.gg.gg.
...gggg...
....gg....
""", {"y": (240, 200, 84), "h": (196, 142, 44), "g": (92, 136, 56)}),
    "woodcutter": ("""
..sss.....
.siiiss...
siiiiiwd..
siiiiwds..
.siiwdss..
..swds....
..wd......
.wd.......
wd........
""", {"s": (118, 126, 138), "i": (206, 214, 222), "w": (150, 104, 60), "d": (96, 62, 34)}),
    "fisher": ("""
..........
...bbbb..b
.bbBBBBbbb
bkBBBBBBb.
bBBBBBBBb.
.bwwwwwbbb
...bbbb..b
..........
""", {"b": (46, 84, 118), "B": (98, 156, 188), "w": (214, 232, 236), "k": (24, 30, 40)}),
    "gatherer": ("""
..g....g..
.gGg.rrg..
..rrrRrrr.
.rRrrrrRr.
dddddddddd
dWdWdWdWdd
.dWdWdWdd.
.WdWdWdWd.
..dddddd..
""", {"g": (70, 112, 48), "G": (120, 164, 74), "r": (170, 38, 48), "R": (232, 110, 106), "d": (104, 70, 38), "W": (188, 142, 84)}),
    "herder": ("""
..........
..wwwwww..
.wWWwWWwww
wWWwWWWkkk
wwWWWwwkek
wWWwWWwkk.
.wwwwwww..
..k....k..
..k....k..
""", {"w": (212, 206, 194), "W": (246, 242, 232), "k": (66, 54, 48), "e": (240, 240, 240)}),
    "miner": ("""
..iiiii...
.ii...dii.
......wdii
.....wd..i
....wd...i
...wd.....
..wd...c..
.wd...cgc.
wd...cgCgc
""", {"i": (206, 214, 222), "w": (170, 120, 70), "d": (110, 72, 40), "c": (96, 98, 106), "g": (142, 144, 150), "C": (240, 176, 120)}),
    "smith": ("""
......y...
..y.....y.
iiiiiiiii.
siiiiiiiii
.ssiiiiis.
...sii....
...sii....
..siiii...
.ssssssss.
""", {"i": (126, 132, 146), "s": (78, 82, 96), "y": (255, 176, 60)}),
    "trader": ("""
....ww....
....ww....
yyyywwyyyy
y...ww...y
gyg.ww.gyg
GGG.ww.GGG
.G..ww..G.
....ww....
..dddddd..
""", {"w": (150, 104, 60), "d": (96, 62, 34), "y": (238, 194, 78), "g": (120, 232, 150), "G": (40, 168, 84)}),
    "dragon_keeper": ("""
...pp..h..
..pPPp.hh.
.pPkPPphh.
pPPPPPPp..
.ppp.PPPp.
....pPPPPp
..pPPPPPPp
.pPPPPPPp.
..pp.ppp..
""", {"p": (92, 48, 132), "P": (158, 96, 206), "k": (255, 226, 120), "h": (226, 214, 190)}),
}


def posts():
    save(planks(DARK, board=4, upright=True), "block/work_post")
    for job in JOBS:
        im = planks(WOOD, board=4)
        for i in range(16):
            for a in (0, 15):
                im.putpixel((a, i), (*DARK[2], 255))
        for x in range(16):
            for y in range(11, 16):
                im.putpixel((x, y), (*WOOD[1 if y < 14 else 2], 255))
            im.putpixel((x, 0), (*DARK[1], 255))
            im.putpixel((x, 10), (*DARK[3], 255))
        art, colors = SIGNS[job]
        rows = art.strip("\n").split("\n")
        # A dark outline so that it reads from far away.
        cells = {(3 + x, 1 + y) for y, row in enumerate(rows) for x, c in enumerate(row) if c in colors}
        for x, y in cells:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (x + dx, y + dy) not in cells and 0 < x + dx < 15 and 0 < y + dy < 10:
                    im.putpixel((x + dx, y + dy), (72, 46, 26, 255))
        paint(im, art, colors, 3, 1)
        save(im, "block/work_post_" + job)
        sign = {"north": {"texture": "#sign", "uv": [0, 0, 16, 11]}, "south": {"texture": "#sign", "uv": [16, 0, 0, 11]}}
        for s in ("up", "down", "east", "west"):
            sign[s] = {"texture": "#sign", "uv": [0, 14, 16, 16] if s in ("up", "down") else [0, 11, 2, 16]}
        wood = {s: {"texture": "#post", "uv": [6, 0, 9, 16]} for s in ("north", "south", "east", "west")}
        wood["up"] = {"texture": "#post", "uv": [6, 6, 9, 9]}
        wood["down"] = {"texture": "#post", "uv": [6, 6, 9, 9], "cullface": "down"}
        cap = {s: {"texture": "#post", "uv": [4, 0, 9, 1]} for s in ("north", "south", "east", "west", "up", "down")}
        write("models/block/work_post_" + job, {"parent": "block/block", "display": {"gui": {"rotation": [12, 205, 0], "scale": [0.85, 0.85, 0.85]}},
              "textures": {"particle": "livingseasons:block/work_post", "post": "livingseasons:block/work_post", "sign": "livingseasons:block/work_post_" + job},
              "elements": [{"from": [6.5, 0, 7], "to": [9.5, 15, 10], "faces": wood}, {"from": [6, 15, 6.5], "to": [10, 16, 10.5], "faces": cap},
                           {"from": [0.5, 4, 5], "to": [15.5, 14.3, 7], "faces": sign}]})
    turned("work_post", {",job=" + job: "work_post_" + job for job in JOBS})
    write("items/work_post", {"model": {"type": "minecraft:model", "model": "livingseasons:block/work_post_farmer"}})


PLANS = {"storehouse": """
.....w.....
....wbw....
...wbbbw...
..wwwwwww..
...wbbbw...
...wbwbw...
...wbwbw...
...wwwww...
""", "mine": """
..wwwww....
.w...www...
......www..
.....ww.w..
....ww..w..
...ww...w..
..ww....w..
.ww........
""", "smithy": """
...........
.wwwwwwww..
wwwwwwwwww.
..wwwwww...
....ww.....
....ww.....
...wwww....
..wwwwww...
"""}


def plans():
    for name, art in PLANS.items():
        plan(name + "_plans", art)


def plan(name, art):
    im = paint(Image.new("RGBA", (16, 16)), """
................
.kkkkkkkkkkkk...
kpPPPPPPPPPPpk..
kpkkkkkkkkkkkk..
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kbbbbbbbbbbbbk.
.kkkkkkkkkkkkkkk
..kpPPPPPrPPPPpk
...kkkkkkrkkkkk.
""", {"k": (40, 44, 66), "p": (190, 172, 132), "P": (232, 218, 182), "b": (58, 96, 152), "w": (216, 232, 246), "r": (186, 54, 46)})
    paint(im, art, {"w": (216, 232, 246)}, 2, 5)
    save(im, "item/" + name)
    write("models/item/" + name, {"parent": "minecraft:item/generated", "textures": {"layer0": "livingseasons:item/" + name}})
    write("items/" + name, {"model": {"type": "minecraft:model", "model": "livingseasons:item/" + name}})


class Sheet:
    def __init__(self):
        self.im = Image.new("RGBA", (64, 64))

    def box(self, part, paint):
        u, v, w, h, d = part
        for side, (x0, y0, fw, fh) in {"right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
                                       "back": (u + 2 * d + w, v + d, w, h), "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d)}.items():
            for y in range(fh):
                for x in range(fw):
                    c = paint(side, x, y, fw, fh)
                    if c is not None:
                        self.im.putpixel((x0 + x, y0 + y), (*c[:3], 255))


BRIM, CROWN, HELMET, PLATE = (0, 0, 12, 1, 12), (0, 14, 8, 8, 8), (32, 14, 8, 6, 8), (0, 38, 8, 20, 6)


def mayor():
    s = Sheet()
    silk = ((70, 68, 84), (44, 42, 54), (28, 26, 34))
    s.box(BRIM, lambda side, x, y, w, h: silk[0] if side == "top" and (x in (0, w - 1) or y in (0, h - 1)) else silk[1] if side in ("top", "bottom") else silk[0])

    def crown(side, x, y, w, h):
        if side in ("top", "bottom"):
            return silk[0] if x in (0, w - 1) or y in (0, h - 1) else silk[1]
        if y >= h - 2:  # ribbon with a buckle
            return GOLD[0] if side == "front" and x in (3, 4) and y == h - 2 else GOLD[2] if side == "front" and x in (3, 4) else (172, 38, 44) if y == h - 2 else (128, 26, 34)
        return silk[0] if x == 1 or x == 2 and y < 2 else silk[2] if x >= w - 2 else silk[1]

    s.box(CROWN, crown)
    robe = ((176, 44, 48), (148, 30, 38), (112, 20, 30))
    fur = ((250, 246, 236), (226, 218, 202))

    def coat(side, x, y, w, h):
        if side == "bottom":
            return None
        spots = (60, 52, 50)
        if side == "front":
            # The golden chain with its medal, over the open robe.
            chain = {0: (0, 7), 1: (1, 6), 2: (1, 6), 3: (2, 5)}
            if y in chain and x in chain[y]:
                return GOLD[0] if y % 2 else GOLD[2]
            if y in (3, 4) and x in (3, 4):
                return GOLD[0] if (x + y) % 2 else GOLD[1]
            if y == 5 and x in (3, 4):
                return GOLD[3]
            if y < 3:
                return spots if noise(x, y) == 3 else fur[noise(x, y) % 2]
            if x in (0, 7):
                return robe[1] if x == 0 else robe[2]
            if x in (1, 6):
                return spots if y % 5 == 4 else fur[y % 2]
            return None
        if side == "top" or y < 2:
            return GOLD[1 + (x + y) % 2] if side == "back" and y == 1 or side == "top" and x in (0, w - 1) else spots if noise(x, y) == 3 else fur[noise(x, y) % 2]
        if y >= h - 2:
            return spots if (x * 3 + y) % 7 == 0 else fur[y % 2]
        return robe[0] if x % 4 == 1 else robe[2] if x % 4 == 3 else robe[1]

    s.box(PLATE, coat)

    def sleeve(side, x, y, w, h):
        if side == "bottom":
            return None
        return fur[y % 2] if y >= h - 2 and side != "top" else robe[0] if x == 1 else robe[2] if x == w - 1 else robe[1]

    s.box((44, 22, 4, 8, 4), sleeve)
    s.im.save(ASSETS / "textures/entity/people/office_mayor.png")

    # Whoever is at their side: a red sash with a golden brooch, and a short chain.
    s = Sheet()

    def sash(side, x, y, w, h):
        if side == "front":
            if y in (1, 2) and x in ((1, 6) if y == 1 else (2, 5)):
                return GOLD[0]
            if y == 3 and x in (3, 4):
                return GOLD[1]
            if 0 <= y - x < 3 and y < 10:
                return robe[0] if y - x == 0 else GOLD[1] if y - x == 1 else robe[2]
            if y in (8, 9, 10) and x in (6, 7) and y - x >= 2:
                return GOLD[0] if (x + y) % 2 else GOLD[2]
        if side == "back" and 0 <= y - (w - 1 - x) < 3:
            return robe[1] if y - (w - 1 - x) != 1 else GOLD[2]
        return None

    s.box(PLATE, sash)
    s.im.save(ASSETS / "textures/entity/people/office_partner.png")


METALS = {"leather": ((166, 108, 66), (134, 82, 48), (98, 58, 34)), "copper": ((236, 152, 112), (200, 112, 78), (146, 76, 52)), "chainmail": ((178, 180, 184), (128, 130, 136), (84, 86, 92)),
          "iron": ((240, 242, 246), (204, 208, 214), (150, 154, 162)), "golden": ((255, 238, 146), (240, 200, 84), (188, 134, 44)), "diamond": ((172, 246, 236), (92, 214, 204), (46, 150, 148)),
          "netherite": ((104, 94, 98), (72, 64, 68), (46, 40, 44))}


def armor(name):
    t, s = METALS[name], Sheet()

    def helmet(side, x, y, w, h):
        if side == "bottom":
            return None
        if side == "front" and y > 2 and not (x in (0, w - 1)):
            return None
        if name == "chainmail" and side != "top" and (x + y) % 2 and y > 1:
            return t[2]
        if side == "top":
            return t[0] if x in (3, 4) else t[1]
        return t[2] if y == h - 1 or side == "front" and y == 2 else t[0] if y == 0 or x == 1 else t[1]

    s.box(HELMET, helmet)

    def plate(side, x, y, w, h):
        if side == "bottom" or y > 9 and side != "top":
            return None
        if side == "top":
            return t[1]
        if side == "front" and y == 0 and x in (3, 4):
            return None
        if name == "chainmail":
            return t[(x + y) % 2 * 2] if y < 9 else t[1]
        if y == 9:
            return t[2]
        if side == "front":
            if x in (0, 7):
                return t[2]
            return t[0] if y in (2, 3) and x in (1, 2, 5) else t[2] if x in (3, 4) and y > 5 or y == 5 else t[1]
        return t[2] if x == 0 or y == 5 else t[0] if y == 1 else t[1]

    s.box(PLATE, plate)
    s.im.save(ASSETS / f"textures/entity/people/armor_{name}.png")


desk()
posts()
plans()
toolbox()
builders_book()
mayor()
for metal in METALS:
    armor(metal)
