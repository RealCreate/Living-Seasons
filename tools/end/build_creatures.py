#!/usr/bin/env python3
"""Shapes and paints the creatures of the End.

Every creature is a list of boxes. This writes it down twice, so that both always fit together: as a skin (and what of it glows
in the dark), and as a file that net.livingseasons.client.end.CreatureShape builds the model from. All of it is our own.
"""
import json

import numpy as np

from build_end import ASSETS, cloud, hexes, rng, save, spread

class Creature:
    def __init__(self, name, width=128, folder="entity/end"):
        self.name, self.width, self.folder = name, width, folder
        self.parts, self.boxes = [], []

    def part(self, name, at, parent=None, turn=(0, 0, 0)):
        self.parts.append({"name": name, "at": list(at), "turn": [round(float(np.radians(t)), 4) for t in turn], "boxes": []})
        if parent:
            self.parts[-1]["parent"] = parent
        return name

    def box(self, start, size, colors, mirror=False, **paint):
        """A box of the last part. `paint` maps a face to a function that draws on it, or `all` to one for every face."""
        b = {"from": list(start), "size": list(size)}
        if mirror:
            b["mirror"] = True
        self.parts[-1]["boxes"].append(b)
        self.boxes.append((b, colors, paint))

    def pack(self):
        """Lays the boxes out in rows, the tall ones first."""
        x = y = row = 0
        for b, _, _ in sorted(self.boxes, key=lambda e: -(e[0]["size"][1] + e[0]["size"][2])):
            w, h, d = b["size"]
            bw, bh = 2 * (w + d), h + d
            if x + bw > self.width:
                x, y, row = 0, y + row, 0
            b["uv"] = [x, y]
            x += bw
            row = max(row, bh)
        self.height = 16
        while self.height < y + row:
            self.height *= 2

    def paint(self, suffix="", swap={}):
        r = rng(self.name)
        img = np.zeros((self.height, self.width, 3))
        alpha = np.zeros((self.height, self.width))
        glow, lit = np.zeros_like(img), np.zeros_like(alpha)
        for b, colors, paint in self.boxes:
            colors = swap.get(colors, colors) if isinstance(colors, str) else colors
            w, h, d = b["size"]
            u, v = b["uv"]
            where = {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "west": (u, v + d, d, h), "north": (u + d, v + d, w, h),
                     "east": (u + d + w, v + d, d, h), "south": (u + d + w + d, v + d, w, h)}
            for face, (fx, fy, fw, fh) in where.items():
                n = max(fw, fh, 4)
                values = spread(0.55 * cloud(r, n, max(3, n // 3)) + 0.45 * r.random((n, n)))[:fh, :fw]
                shade = {"up": 0.12, "down": -0.22}.get(face, 0) + np.linspace(0.08, -0.12, fh)[:, None]
                ramp = hexes(*colors)
                piece = ramp[np.clip(((values + shade) * len(ramp)).astype(int), 0, len(ramp) - 1)]
                g, m = np.zeros((fh, fw, 3)), np.zeros((fh, fw))
                a = np.full((fh, fw), 255.0)
                for key in ("all", "sides" if face not in ("up", "down") else "ends", face):
                    if key in paint:
                        paint[key](piece, g, m, a, r)
                img[fy:fy + fh, fx:fx + fw] = piece
                alpha[fy:fy + fh, fx:fx + fw] = a
                glow[fy:fy + fh, fx:fx + fw] = g
                lit[fy:fy + fh, fx:fx + fw] = m
        save(self.name + suffix, img, alpha, self.folder)
        if not suffix:
            if self.folder != "entity/end":
                # What glows only a little shines through in its full color, or it would turn dark.
                part = glow.sum(2) / np.maximum(1, img.sum(2))
                weak = (lit > 0) & (part < 0.95) & (part > 0)
                glow, lit = np.where(weak[..., None], img, glow), np.where(weak, part, lit)
            save(self.name + "_glow", glow, lit * 255, self.folder)

    def write(self):
        self.pack()
        path = ASSETS / f"creatures/{self.name}.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps({"width": self.width, "height": self.height, "parts": self.parts}) + "\n")


def spots(color, count, size=1):
    c = hexes(*color)

    def draw(piece, g, m, a, r):
        h, w = m.shape
        for i in range(count):
            y, x = r.integers(0, max(1, h - size + 1)), r.integers(0, max(1, w - size + 1))
            piece[y:y + size, x:x + size] = g[y:y + size, x:x + size] = c[i % len(c)]
            m[y:y + size, x:x + size] = 1
    return draw


def pixels(rows, palette, at=(0, 0), glows=""):
    """A picture on a face, written as text."""
    def draw(piece, g, m, a, r):
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                py, px = y + at[1], x + at[0]
                if ch != "." and py < m.shape[0] and px < m.shape[1]:
                    piece[py, px] = hexes(palette[ch])[0]
                    if ch in glows:
                        g[py, px] = piece[py, px]
                        m[py, px] = 1
    return draw


def shining(piece, g, m, a, r):
    """Crystal: all of it shines, its bright facets most."""
    g[:] = piece * 0.75
    m[:] = 1


def ragged(depth):
    """A torn lower edge."""
    def draw(piece, g, m, a, r):
        h, w = m.shape
        for x in range(w):
            a[h - r.integers(0, depth + 1):, x] = 0
    return draw


def trim(color, *rows):
    def draw(piece, g, m, a, r):
        for y in rows:
            piece[y] = hexes(color)[0]
    return draw


def both(*draws):
    def draw(*args):
        for d in draws:
            d(*args)
    return draw


AZURE = ("1d6fa8", "2b95cc", "49bfe6", "83e2f7", "d2fbff")
VOID = ("120d20", "1a142b", "231b38", "2d2347", "3a2e5a")
HIDE = ("12304f", "173f66", "1d517e", "256493")
PALE = ("7fb7c9", "95cad8", "b0dde6", "c8edf2")


def skyray():
    c = Creature("skyray")
    light = ("9ff6ff", "e6ffff")
    c.part("body", (0, 18, 0))
    c.box((-4, -2, -7), (8, 3, 14), HIDE, up=both(spots(light, 9), pixels(["ab", "ab", "..", "ab", "ab", "..", "ab", "ab"], dict(a="6fe9f5", b="9ff6ff"), (3, 3), "ab")), down=lambda p, g, m, a, r: p.__setitem__(slice(None), hexes(*PALE)[r.integers(0, 4, p.shape[:2])]))
    c.part("head", (0, 0, -7), "body")
    c.box((-3, -2, -4), (6, 3, 4), HIDE, west=pixels(["ab"], dict(a="e6ffff", b="9ff6ff"), (0, 1), "ab"), east=pixels(["ba"], dict(a="e6ffff", b="9ff6ff"), (2, 1), "ab"))
    c.box((-4, -1, -8), (1, 1, 5), HIDE)
    c.box((3, -1, -8), (1, 1, 5), HIDE)
    for side, s in (("left", 1), ("right", -1)):
        flip = s < 0
        c.part(side + "_wing", (4 * s, -1, 0), "body")
        c.box((0 if s > 0 else -8, -1, -6), (8, 2, 11), HIDE, flip, up=spots(light, 8), down=spots(("5cc7dd",), 4))
        c.part(side + "_tip", (8 * s, 0, 0), side + "_wing")
        c.box((0 if s > 0 else -9, 0, -4), (9, 1, 8), HIDE, flip, up=spots(light, 9), down=spots(("5cc7dd",), 6))
        c.part(side + "_fin", (9 * s, 0, 0), side + "_tip")
        c.box((0 if s > 0 else -5, 0, -2), (5, 1, 5), ("2f8fb8", "49bfe6", "83e2f7"), flip, all=shining)
    parent = "body"
    for i in range(4):
        c.part(f"tail_{i}", (0, 0 if i else -1, 7 if not i else 6), parent)
        w = 3 - i // 2 if i < 3 else 1
        c.box((-w / 2, 0, 0), (w, 1, 6), HIDE if i < 3 else AZURE, **({"all": shining} if i == 3 else {"up": spots(light, 2)}))
        parent = f"tail_{i}"
    c.write()
    c.paint()


def void_stalker():
    c = Creature("void_stalker")
    robe = ("0d0916", "140e22", "1b142e", "241b3d")
    c.part("body", (0, -4, 0))
    c.box((-4, 0, -2), (8, 13, 4), robe, sides=spots(("5b2a94", "8d43d6"), 3))
    c.part("cloak", (0, 0, 0), "body")
    c.box((-5, 0, -3), (10, 21, 6), robe, sides=ragged(8), down=lambda p, g, m, a, r: a.fill(0))
    c.part("head", (0, 0, 0), "body")
    c.box((-4, -9, -4), (8, 9, 8), VOID, north=pixels([".aaaaaa.", ".abbbba.", ".wcbbcw.", ".vwbbwv.", "..bbbb..", "..bbbb.."], dict(a="1a142b", b="05030a", w="f3dcff", c="c04bff", v="8d2fd6"), (0, 2), "wcv"))
    c.part("horn_left", (3, -8, 0), "head", (-25, 0, 24))
    c.box((0, -8, -1), (2, 9, 2), VOID, sides=spots(("a94bff",), 3))
    c.part("horn_right", (-3, -8, 0), "head", (-25, 0, -24))
    c.box((-2, -8, -1), (2, 9, 2), VOID, sides=spots(("a94bff",), 3))
    for side, s in (("left", 1), ("right", -1)):
        c.part(side + "_arm", (5.5 * s, 1.5, 0), "body")
        c.box((-1.5, -1, -1.5), (3, 13, 3), robe)
        c.part(side + "_hand", (0, 12, 0), side + "_arm")
        c.box((-1, 0, -1), (2, 10, 2), VOID)
        for i in (-1, 0, 1):
            c.box((-0.5 + i * 0.9, 9, -1 + abs(i) * 0.6), (1, 6, 1), ("6c2bb0", "a94bff", "e0b3ff"), all=shining)
        c.part(side + "_leg", (2 * s, 13, 0), "body")
        c.box((-1, 0, -1), (2, 15, 2), VOID)
    c.write()
    c.paint()


def shardling():
    c = Creature("shardling", 64)
    c.part("body", (0, 18, 0))
    c.box((-4, -3, -4), (8, 5, 8), VOID, north=pixels([".www.", "wcccw", ".www."], dict(w="83e2f7", c="ffffff"), (1, 1), "wc"), sides=spots(("49bfe6",), 2))
    for i, (x, z, h, tx, tz) in enumerate(((0, 0, 8, -8, 0), (-3, 1, 5, 0, -26), (3, 1, 6, 6, 24), (0, 3, 5, -30, 4), (1, -3, 4, 16, 8))):
        c.part(f"spike_{i}", (x, -2, z), "body", (tx, 20 * i, tz))
        c.box((-1, -h, -1), (2, h, 2), AZURE, all=shining)
    for name, x, z in (("front_left", 3, -3), ("front_right", -3, -3), ("back_left", 3, 3), ("back_right", -3, 3)):
        c.part(name, (x, 1, z), "body")
        c.box((-1, 0, -1), (2, 5, 2), VOID, sides=spots(("49bfe6",), 1))
    c.write()
    c.paint()


def crystal_colossus():
    c = Creature("crystal_colossus", 256)
    stone = ("1b1530", "251d3f", "2f264e", "3b305f", "483b72")
    vein = spots(("49bfe6", "83e2f7", "b58bff"), 14)
    c.part("body", (0, -8, 0))
    c.box((-15, -24, -9), (30, 22, 18), stone, sides=vein, north=pixels(["....www....", "...wcccw...", "..wccfccw..", ".wccfffccw.", ".wcfffffcw.", ".wccfffccw.", "..wccfccw..", "...wcccw...", "....www...."],
                                                                               dict(w="2b95cc", c="83e2f7", f="ffffff"), (9, 6), "wcf"))
    c.box((-9, -2, -6), (18, 9, 12), stone, sides=spots(("49bfe6",), 6))
    c.part("head", (0, -23, -4), "body")
    c.box((-6, -11, -7), (12, 12, 12), stone, north=pixels(["............", "ww........ww", "wffw....wffw", ".wffw..wffw.", "..ww....ww..", "............", "...c.cc.c...", "...cccccc..."], dict(w="2b95cc", f="e6ffff", c="49bfe6"), (0, 2), "wfc"))
    for i, (x, z, h, tx, tz) in enumerate(((0, -1, 13, -6, 0), (-4, 0, 9, -4, -20), (4, 0, 10, -4, 20), (-2, 3, 8, -28, -8), (3, 3, 7, -26, 10))):
        c.part(f"crown_{i}", (x, -9, z), "head", (tx, 0, tz))
        c.box((-1.5, -h, -1.5), (3, h, 3), AZURE, all=shining)
    for side, s in (("left", 1), ("right", -1)):
        c.part(side + "_arm", (19 * s, -19, 0), "body")
        c.box((-5, -5, -6), (10, 16, 12), stone, sides=spots(("49bfe6",), 4))
        for i, (x, z, h, tx, tz) in enumerate(((1, 0, 15, 0, 22), (3, -3, 10, 14, 38), (2, 4, 11, -20, 30))):
            c.part(f"{side}_shard_{i}", (x * s, -3, z), side + "_arm", (tx, 0, tz * s))
            c.box((-2, -h, -2), (4, h, 4), AZURE, all=shining)
        c.part(side + "_fist", (0, 11, 0), side + "_arm")
        c.box((-4, 0, -4), (8, 12, 8), stone, sides=spots(("49bfe6",), 3))
        c.box((-6, 11, -6), (12, 11, 12), stone, sides=spots(("49bfe6", "83e2f7"), 6), down=shining)
        c.part(side + "_leg", (7 * s, 7, 0), "body")
        c.box((-5, 0, -5), (10, 25, 11), stone, sides=spots(("49bfe6",), 5))
    c.write()
    c.paint()


def endling():
    c = Creature("endling")
    skin = ("7d6a99", "8b77a8", "9a86b6", "a894c3")
    gold = "ffc862"
    robes = {"": ("2f6f4f", "3a8260", "479672", "55aa84"), "_1": ("7a2740", "92304c", "a93b5a", "bf4a69"), "_2": ("23698f", "2c7da6", "3893be", "4aa9d2"),
             "_3": ("33303c", "403c4b", "4f4a5c", "5f596d"), "_4": ("5c3a94", "6d47ab", "7f56c1", "9268d4")}
    # Robes hang down almost to the ground, over thin legs.
    c.part("body", (0, 3, 0))
    c.box((-4, 0, -2.5), (8, 11, 5), "robe", sides=trim(gold, 9), north=pixels(["...ab...", "..a..b..", "...ab..."], dict(a=gold, b="fff0b8"), (0, 2), "ab"))
    c.part("skirt", (0, 10, 0), "body")
    c.box((-4.5, 0, -3), (9, 8, 6), "robe", sides=trim(gold, 6), down=lambda p, g, m, a, r: p.__setitem__(slice(None), hexes("1a142b")[0]))
    c.part("head", (0, 0, 0), "body")
    c.box((-4, -9, -4), (8, 9, 8), skin, north=pixels(["........", "........", "........", ".aa..aa.", ".ee..ee.", ".ee..ee.", ".aa..aa.", "...mm..."], dict(a="4a3a66", e="ffd977", m="5d4a7d"), (0, 0), "e"))
    c.part("hood", (0, 0, 0), "head")
    c.box((-4.5, -9.5, -1), (9, 10, 6), "robe", north=lambda p, g, m, a, r: a.fill(0), sides=trim(gold, 9), up=trim(gold, 0))
    for side, s in (("left", 1), ("right", -1)):
        c.part(side + "_crest", (2.5 * s, -9, -2), "head", (-30, 0, 18 * s))
        c.box((-0.5, -7, -0.5), (1, 7, 1), ("ffb636", "ffd977", "fff0b8"), all=shining)
        c.part(side + "_arm", (5.5 * s, 1.5, 0), "body")
        c.box((-1.5, -1.5, -2), (3, 9, 4), "robe", sides=trim(gold, 8))
        c.box((-1, 7, -1), (2, 5, 2), skin)
        c.part(side + "_leg", (2 * s, 11, 0), "body")
        c.box((-1, 0, -1), (2, 10, 2), skin)
    c.write()
    for suffix, colors in robes.items():
        c.paint(suffix, {"robe": colors})


if __name__ == "__main__":
    skyray()
    void_stalker()
    shardling()
    crystal_colossus()
    endling()
