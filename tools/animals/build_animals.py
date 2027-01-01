#!/usr/bin/env python3
"""Shapes and paints the animals. All of it is our own. Usage: build_animals.py <folder>

Shapes are written with y up, the ground at 0 and the nose towards low z, and saved in the game's way (y down, ground at 24).
The skin is painted by where a pixel sits on the animal, so that markings run on over the edges of the boxes.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)


def rnd(*k):
    n = 1469598103
    for v in k:
        n = ((n ^ (int(v) & 0xffff)) * 16777619) & 0xffffffff
    n ^= n >> 13
    n = (n * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535


def soft(x, y, z, s, seed=0):
    x, y, z = x / s + 50, y / s + 50, z / s + 50
    i, j, k = math.floor(x), math.floor(y), math.floor(z)
    f = [v * v * (3 - 2 * v) for v in (x - i, y - j, z - k)]
    out = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                out += rnd(i + a, j + b, k + c, seed) * (f[0] if a else 1 - f[0]) * (f[1] if b else 1 - f[1]) * (f[2] if c else 1 - f[2])
    return out


class P:
    """One pixel: its place, the way its face looks, and some noise."""

    def __init__(self, part, pos, n, seed):
        self.part, (self.x, self.y, self.z), self.n = part, pos, n
        self.ax = abs(self.x)
        self.r = rnd(math.floor(self.x * 2), math.floor(self.y * 2), math.floor(self.z * 2), seed)
        self.c = soft(self.x, self.y, self.z, 3.2, seed)
        self.v = 0.55 * self.c + 0.45 * self.r
        self.side, self.up, self.down = abs(n[0]) > .5, n[1] > .5, n[1] < -.5
        self.front, self.back = n[2] < -.5, n[2] > .5

    def fur(self, *ramp, bias=0.0):
        k = min(max((self.v - .5) * 1.25 + .5 + bias, 0), .999) * len(ramp)
        return rgb(ramp[int(k)])

    def at(self, y, z):
        return math.floor(self.y) == y and math.floor(self.z) == z


class Animal:
    def __init__(self, name, scale=1.0, width=128):
        self.name, self.scale, self.width = name, scale, width
        self.parts, self.pivots, self.boxes = [], {}, []

    def part(self, name, at, parent=None, turn=(0, 0, 0)):
        o = self.pivots[parent] if parent else (0, 24, 0)
        rel = [at[0] - o[0], (o[1] - at[1]) if parent else 24 - at[1], at[2] - o[2]]
        p = {"name": name, "at": [round(v, 3) for v in rel], "turn": [round(math.radians(t), 4) for t in turn], "boxes": []}
        if parent:
            p["parent"] = parent
        self.parts.append(p)
        self.pivots[name] = at
        return name

    def box(self, start, size, grow=0.0):
        """The box of the last part, in the place it has when nothing is turned."""
        part = self.parts[-1]
        o = self.pivots[part["name"]]
        b = {"from": [round(start[0] - o[0], 3), round(o[1] - start[1] - size[1], 3), round(start[2] - o[2], 3)], "size": [round(v) for v in size]}
        if grow:
            b["grow"] = grow
        part["boxes"].append(b)
        self.boxes.append((b, part["name"], start))

    def save(self, folder, paint, skins=("",)):
        x = y = row = 0
        for b, _, _ in sorted(self.boxes, key=lambda e: -(e[0]["size"][1] + e[0]["size"][2])):
            w, h, d = b["size"]
            if x + 2 * (w + d) > self.width:
                x, y, row = 0, y + row, 0
            b["uv"] = [x, y]
            x += 2 * (w + d)
            row = max(row, h + d)
        height = 16
        while height < y + row:
            height *= 2
        for skin in skins:
            img = np.zeros((height, self.width, 4), np.uint8)
            for b, part, (sx, sy, sz) in self.boxes:
                (w, h, d), (u, v) = b["size"], b["uv"]
                top = sy + h
                X, Y, Z = np.array([1., 0, 0]), np.array([0, -1., 0]), np.array([0, 0, 1.])
                o = np.array([sx, top, sz], float)
                for fw, fh, fx, fy, q, du, dv, n in (
                    (d, h, u, v + d, o + Z * d, -Z, Y, -X), (w, h, u + d, v + d, o, X, Y, -Z),
                    (d, h, u + d + w, v + d, o + X * w, Z, Y, X), (w, h, u + 2 * d + w, v + d, o + X * w + Z * d, -X, Y, Z),
                    (w, d, u + d, v, o + Z * d, X, -Z, -Y), (w, d, u + d + w, v, o + Y * h, X, Z, Y)):
                    for j in range(fh):
                        for i in range(fw):
                            p = P(part, q + du * (i + .5) + dv * (j + .5), n, len(self.name))
                            c = paint(p, skin)
                            if c is not None:
                                img[fy + j, fx + i] = (*np.clip(c, 0, 255), 255)
            Image.fromarray(img).save(folder / f"{self.name}{skin}.png")
        (folder / f"{self.name}.json").write_text(json.dumps({"scale": self.scale, "width": self.width, "height": height, "parts": self.parts}) + "\n")


SIDES = (("left", 1), ("right", -1))
DARK, GLINT = rgb("15100d"), rgb("e9eef2")


def legs(a, who, x, y, z, upper, lower, foot, ul, ll, parent, haunch=None):
    """A leg of three parts. upper, lower and foot are (width, height, depth); ul and ll how far apart the joints are.
    The haunch (width, height, depth, how far it sits up and back) hides the top of the leg and only follows it a little."""
    for side, s in SIDES:
        n = f"{side}_{who}"
        if haunch:
            w, h, d, up, back = haunch
            a.part(n + "_haunch", (x * s, y + up, z + back), parent)
            a.box((x * s - w / 2, y + up - h + 2, z + back - d / 2), (w, h, d), .1)
        a.part(n, (x * s, y, z), parent)
        a.box((x * s - upper[0] / 2, y - ul - 1, z - upper[2] / 2), upper, 0.05)
        a.part(n + "_low", (x * s, y - ul, z), n)
        a.box((x * s - lower[0] / 2, y - ul - ll, z - lower[2] / 2), lower, 0.02)
        a.part(n + "_foot", (x * s, y - ul - ll, z), n + "_low")
        a.box((x * s - foot[0] / 2, y - ul - ll - foot[1] / 2, z + lower[2] / 2 - foot[2]), foot, 0.06)


def ball(a, name, radius, at, parent=None, squash=(1, 1, 1), step=2):
    """Round, out of flat layers that are eight-cornered."""
    if name:
        a.part(name, at, parent)
    y = -radius
    while y < radius - .01:
        r = math.sqrt(max(0, radius ** 2 - (abs(y + step / 2)) ** 2)) + .25
        for wide, deep in ((1, .5), (.86, .86), (.5, 1)):
            w, d = max(1, round(2 * r * wide * squash[0])), max(1, round(2 * r * deep * squash[2]))
            a.box((at[0] - w / 2, at[1] + y * squash[1], at[2] - d / 2), (w, max(1, round(step * squash[1])), d), .01 if wide == 1 else 0)
        y += step


def spines(a, name, parent, at, radii, count, lean, keep=lambda x, y, z: True):
    """Spines all over an egg, evenly spread. lean lays them back."""
    n = 0
    for i in range(count):
        y = 1 - 2 * (i + .5) / count
        r, t = math.sqrt(1 - y * y), i * 2.39996
        x, z = r * math.cos(t), r * math.sin(t)
        if not keep(x, y, z):
            continue
        dx, dy, dz = x, y, z + lean
        l = math.sqrt(dx * dx + dy * dy + dz * dz)
        dx, dy, dz = dx / l, dy / l, dz / l
        p = (at[0] + x * radii[0], at[1] + y * radii[1], at[2] + z * radii[2])
        a.part(f"{name}_{n}", p, parent, (math.degrees(math.asin(dy)), math.degrees(math.atan2(dx, dz)), 0))
        a.box((p[0] - .5, p[1] - .5, p[2] - 1), (1, 1, 3), -.22)
        n += 1


# ---------------------------------------------------------------- deer

def deer(folder):
    # What a coat looks like in summer and in winter: the body, the dark parts, the belly.
    coats = {
        "": ((("7a4224", "874a28", "95552f", "a16138"), ("53301d", "5e3722", "683f28")), (("5f5247", "6b5d50", "77685a", "837365"), ("463a31", "4f4238", "594b40")), ("bda98b", "cbb89a", "d8c7ab")),
        "_dark": ((("3f2a1e", "4a3224", "553b2b", "604433"), ("281a13", "312018", "3a271d")), (("3b342f", "453d37", "504740", "5b5149"), ("28231f", "302a26", "39322d")), ("8f7a63", "9c8770", "a9947c")),
        "_pale": ((("b08a5c", "bd976a", "caa578", "d6b388"), ("8a6843", "97744d", "a38058")), (("a39683", "b0a391", "bdb09e", "c9bdac"), ("7f7363", "8b7f6f", "978b7b")), ("e3d6c0", "ece1ce", "f5ecdc")),
        "_white": ((("ded9d0", "e9e5dd", "f3f0ea", "fcfaf6"), ("cbc4b8", "d6d0c5", "e0dbd1")),) * 2 + (("f0ece4", "f7f4ee", "fefdfa"),),
    }
    for name in ("stag", "buck", "hind", "fawn"):
        stag, buck = name in ("stag", "buck"), name == "buck"
        a = Animal(name, {"stag": 1.1, "buck": 1.0, "hind": .95, "fawn": .58}[name])
        a.part("body", (0, 17, 0))
        a.part("chest", (0, 17, -1), "body")
        a.box((-4, 12, -11), (8, 10, 11))
        a.box((-3.5, 21, -10), (7, 1, 8), .3)
        a.part("rump", (0, 17, 0), "body")
        a.box((-4, 13, -1), (8, 9, 7), -.15)
        a.box((-4, 12.6, 5), (8, 9, 6), .15)
        a.part("tail", (0, 21, 11), "rump", (20, 0, 0))
        a.box((-1.5, 17, 10.5), (3, 4, 1))
        a.part("neck", (0, 19, -9), "chest", (38, 0, 0))
        a.box((-2.5, 17, -11.5), (5, 9, 6))
        if name == "stag":
            a.box((-3, 16, -12.5), (6, 7, 7), .1)
        a.part("neck_top", (0, 25, -9), "neck", (-6, 0, 0))
        a.box((-2, 24, -11), (4, 6, 5))
        a.part("head", (0, 29, -9), "neck_top", (-26, 0, 0))
        a.box((-2.5, 27, -13), (5, 5, 6))
        a.box((-1.5, 27, -18), (3, 3, 5), .15)
        a.part("jaw", (0, 27, -12), "head")
        a.box((-1, 26, -17), (2, 1, 6), .1)
        for side, s in SIDES:
            a.part(side + "_ear", (2.2 * s, 31, -8.5), "head", (0, 0, 62 * s))
            a.box((2.2 * s - 1, 31, -9), (2, 4, 1), .1)
            if stag:
                a.part(side + "_antler", (1.5 * s, 32, -9.5), "head", (-30, 0, 34 * s))
                a.box((1.5 * s - .5, 32, -10), (1, 6, 1), .25)
                a.part(side + "_brow", (1.5 * s, 33, -9.5), side + "_antler", (75, 0, 0))
                a.box((1.5 * s - .5, 33, -10), (1, 5, 1), .02)
                a.part(side + "_beam", (1.5 * s, 38, -9.5), side + "_antler", (20, 0, -20 * s))
                a.box((1.5 * s - .5, 37.5, -10), (1, 7, 1), .15)
                if buck: # its first years: one tine less, and no crown
                    continue
                a.part(side + "_bez", (1.5 * s, 39, -9.5), side + "_beam", (62, 0, 12 * s))
                a.box((1.5 * s - .5, 39, -10), (1, 4, 1))
                for i, (x, z, n) in enumerate(((34, 22, 4), (-26, 10, 5), (6, -34, 4))):
                    a.part(f"{side}_crown_{i}", (1.5 * s, 44, -9.5), side + "_beam", (x, 0, z * s))
                    a.box((1.5 * s - .5, 44, -10), (1, n, 1), -.03 * i)
        legs(a, "front", 2.6, 15, -8, (2, 8, 3), (2, 8, 2), (2, 2, 3), 6.6, 7.4, "chest", (3, 8, 5, 2, 0))
        legs(a, "hind", 2.6, 15.5, 7.6, (2, 8, 4), (2, 8, 2), (2, 2, 3), 7, 7.8, "rump", (4, 10, 7, 3, 0))

        def paint(p, skin):
            kind = skin.replace("_winter", "")
            coat, dark = coats[kind][1 if "_winter" in skin else 0]
            pale = coats[kind][2]
            white = kind == "_white"
            k = p.part
            if "antler" in k or "beam" in k or "crown" in k or "brow" in k or "bez" in k:
                h = p.y if "crown" in k else 0
                return p.fur("e3d3b2", "efe3c8") if h > 46 or ("brow" in k and p.y > 36) or ("bez" in k and p.y > 41) else p.fur("6e573d", "7d6547", "8e7553")
            if k.endswith("foot"):
                return p.fur("8d7f74", "9c8e82") if white else p.fur("1f1814", "2a211b")
            if k.endswith("ear"):
                return p.fur(*pale) if p.front and abs(p.ax - 2.2) < .6 and p.y < 34 else p.fur(*(dark if p.y > 34 else coat))
            if k in ("head", "jaw"):
                if k == "jaw" or (p.z < -13 and p.y < 28):
                    return p.fur(*pale)
                if p.z < -17:
                    return (rgb("b98a80") if white else DARK) if p.y > 28 else p.fur(*pale)
                if p.side and p.at(29, -12):
                    return DARK
                if p.side and p.at(30, -12):
                    return p.fur("b9aca0") if white else p.fur("2c1d14")
                if p.side and p.at(29, -13):
                    return p.fur(*pale)
                return p.fur(*(dark if p.up and p.ax < 1 else coat))
            if "hind_haunch" in k and p.back and p.y > 13:
                return p.fur("e6d6b8", "f1e5cb", "f8efdb")
            if k in ("chest", "rump") and p.y < 14 and p.c < .5:
                return p.fur("a87a52", "b88a62") if not kind else p.fur(*pale, bias=-.3)
            if "front" in k or "hind" in k:
                return p.fur(*(dark if p.y < 5.5 + 5 * p.c else coat), bias=-.12 if p.y < 10 else 0)
            if k == "tail":
                return p.fur("f0e6d2", "fbf5e8") if p.back is False and p.front else p.fur(*coat, bias=-.2)
            if k == "rump" and p.back and p.y > 14.5 and p.ax < 3.6 or (k == "rump" and p.z > 9.6 and 15 < p.y < 21 and p.side):
                return p.fur("e6d6b8", "f1e5cb", "f8efdb")
            if p.down:
                return p.fur(*pale)
            if name == "fawn" and k in ("chest", "rump") and p.y > 14 and rnd(int(p.y // 2), int((p.z + 40) // 2), 3 if p.x > 0 else 4) > .55 and int(p.y) % 2 and int(p.z + 40) % 2:
                return rgb("fffefb" if white else "f3e6cc")
            if "neck" in k:
                return p.fur(*(dark if stag and p.y < 25 else coat), bias=.15 if p.up else 0)
            if p.up and p.ax < 1:
                return p.fur(*dark)
            return p.fur(*coat, bias=(p.y - 17) * .03)
        a.save(folder, paint, [c + w for c in coats for w in ("", "_winter")])


# ---------------------------------------------------------------- bear

def bear(folder):
    a = Animal("bear", 1.15, 256)
    a.part("body", (0, 14, 0))
    a.part("chest", (0, 15, -1), "body")
    a.box((-7, 8, -13), (14, 14, 13))
    a.box((-5, 21, -12), (10, 3, 9), .2)
    a.part("rump", (0, 15, 0), "body")
    a.box((-7, 8, -1), (14, 13, 14), .3)
    a.part("tail", (0, 19, 13), "rump", (20, 0, 0))
    a.box((-1.5, 16, 12.5), (3, 3, 3))
    a.part("neck", (0, 17, -11), "chest", (6, 0, 0))
    a.box((-5, 12, -17), (10, 10, 8), .1)
    a.part("head", (0, 18, -16), "neck", (2, 0, 0))
    a.box((-4.5, 13, -23), (9, 9, 8))
    a.box((-5.5, 13, -19), (11, 6, 4), .05)
    a.box((-2.5, 14, -28), (5, 4, 5), .1)
    a.box((-1.5, 17, -28.6), (3, 2, 2), .12)
    a.part("jaw", (0, 14, -21), "head")
    a.box((-2, 12.4, -27), (4, 2, 7), .05)
    for side, s in SIDES:
        a.part(side + "_ear", (3.8 * s, 21, -17), "head", (0, -12 * s, 14 * s))
        a.box((3.8 * s - 1.5, 21, -17.5), (3, 3, 2))
    legs(a, "front", 4.3, 12, -8, (5, 7, 6), (5, 6, 5), (6, 2, 7), 5.4, 5.7, "chest", (6, 10, 8, 3, 0))
    legs(a, "hind", 4.3, 12, 8, (5, 7, 6), (5, 6, 5), (6, 2, 7), 5.4, 5.9, "rump", (6, 11, 10, 4, 0))

    coats = {
        "": (("4a2e1c", "553622", "613f28", "6e4930"), ("2f1d13", "382317", "42291b"), ("7b563a", "886143", "946d4c")),
        "_cinnamon": (("8a5730", "98633a", "a77046", "b67e53"), ("5b381f", "684226", "754c2e"), ("c39a68", "cfa877", "dbb687")),
        "_black": (("17161a", "1e1d22", "26252b", "2f2e35"), ("0e0d10", "131216", "19181c"), ("33323a", "3b3a43", "44434c")),
        "_spirit": (("d8c9a8", "e2d5b8", "ece1c8", "f5ecd8"), ("b8a47e", "c4b18c", "d0be9b"), ("f0e6d0", "f6eedc", "fcf6e9")),
    }

    def paint(p, skin):
        kind = skin.replace("_asleep", "")
        coat, dark, light = coats[kind]
        muzzle = ("8a6238", "976e43", "a47a4e") if kind == "_black" else light
        k = p.part
        if k.endswith("foot"):
            return p.fur("cbb89a", "e0d0b4") if p.front and int(p.x + 20) % 2 and p.y < 1.1 else p.fur("241610", "2c1b13")
        if k in ("head", "jaw"):
            if p.z < -27.5 and p.y > 16.9 and k == "head":
                return p.fur("0f0b0a", "1c1614")
            if k == "jaw" and p.up:
                return p.fur("8c3b38", "a04843")
            if p.z < -23 and k == "head":
                return p.fur(*muzzle, bias=.1 if p.up else 0)
            if k == "jaw":
                return p.fur(*muzzle, bias=-.3)
            if p.front and math.floor(p.y) == 18 and math.floor(p.ax) in (2, 3):
                return p.fur(*dark, bias=-.3) if "_asleep" in skin else DARK if p.ax < 3 else rgb("d9c7a8")
            if p.front and math.floor(p.y) == 19 and 1.9 < p.ax < 4.1:
                return p.fur(*dark)
            return p.fur(*coat, bias=.12)
        if k.endswith("ear"):
            return p.fur(*dark, bias=-.2) if p.front and p.y < 23 and abs(p.ax - 3.8) < 1 else p.fur(*coat)
        if "front" in k or "hind" in k:
            return p.fur(*(coat if p.y > 6 + 6 * p.c else dark), bias=(p.y - 9) * .04)
        if p.up and p.y > 22:
            return p.fur(*light, bias=.1)
        return p.fur(*coat, bias=(p.y - 15) * .035)
    a.save(folder, paint, [c + w for c in coats for w in ("", "_asleep")])


# ---------------------------------------------------------------- squirrel

def squirrel(folder):
    a = Animal("squirrel", .5)
    a.part("body", (0, 5, 3))
    a.box((-3, 2, -2), (6, 7, 7))
    a.part("chest", (0, 6, -1), "body")
    a.box((-2.5, 3, -6), (5, 6, 6), .1)
    a.part("head", (0, 8, -5), "chest")
    a.box((-2.5, 6, -10), (5, 5, 5), .15)
    a.box((-1.5, 6, -12), (3, 3, 2))
    for side, s in SIDES:
        a.part(side + "_ear", (1.8 * s, 11, -6.5), "head", (-8, 0, 12 * s))
        a.box((1.8 * s - .5, 11, -7), (1, 2, 1), .25)
        a.box((1.8 * s - .5, 13, -7), (1, 3, 1), -.1)
    legs(a, "front", 1.7, 5, -4, (2, 3, 2), (1, 3, 1), (2, 1, 2), 2, 2.5, "chest")
    legs(a, "hind", 2.8, 5, 3.5, (2, 5, 5), (1, 3, 2), (2, 1, 5), 2, 2.5, "body")
    parent = "body"
    for i, (y, z, w, h, d, turn) in enumerate(((5, 7, 3, 3, 5, 25), (5, 11, 5, 4, 5, 32), (5, 15, 6, 5, 5, 28), (5, 19, 5, 4, 5, -20), (5, 23, 3, 3, 3, -30))):
        a.part(f"tail_{i}", (0, y, z), parent, (turn, 0, 0))
        a.box((-w / 2, y - h / 2, z - .5), (w, h, d), .1)
        parent = f"tail_{i}"
    a.part("nut", (.6, 1.1, -5.2), "left_front_foot")
    a.box((-.4, .1, -6.2), (2, 2, 2))

    # The coat, the tips of the ears, the edge of the tail, the feet, and the belly.
    snow = ("eadfcd", "f5ecdd", "fffaf0")
    coats = {
        "": (("a3481c", "b35321", "c26029", "cf6f34"), ("6e2c12", "7d3516"), ("c9672f", "d97e42", "e6955a"), ("7a3a1c", "8a4522"), snow),
        "_winter": (("76655c", "857369", "938177", "a34f28"), ("6e2c12", "7d3516"), ("c9672f", "d97e42", "e6955a"), ("7a3a1c", "8a4522"), snow),
        "_gray": (("6f6b66", "7d7973", "8b8780", "9a8b78"), ("77726c", "85807a"), ("c9c6c0", "d8d5cf", "e8e5e0"), ("8d7a66", "9b8873"), snow),
        "_gray_winter": (("7b7a79", "8a8988", "999896", "a7a5a2"), ("85827e", "93908b"), ("d3d1cd", "e0deda", "edebe8"), ("8d857b", "9b9389"), snow),
        "_black": (("1b1718", "231e1f", "2c2627", "3a2c26"), ("120f10", "191516"), ("4a352b", "574035", "302829"), ("1a1616", "231d1d"), ("33292a", "3d3131", "473938")),
        "_white": (("dedad3", "e9e6e0", "f4f2ed", "fdfcf9"), ("e0d6cd", "ece4dc"), ("f3f1ec", "fbfaf7", "ffffff"), ("e0b9ae", "eac7bd"), ("f6f4f0", "fcfbf8", "ffffff")),
    }
    coats["_black_winter"], coats["_white_winter"] = coats["_black"], coats["_white"]

    def paint(p, skin):
        coat, tips, edge, feet, pale = coats[skin]
        k = p.part
        if k == "nut":
            return p.fur("4f3518", "5f4220") if p.y > 1.1 else p.fur("8a5a2b", "a06c36")
        if k == "head":
            if p.side and p.at(8, -9):
                return DARK
            if p.side and p.at(9, -9):
                return p.fur("2a1710")
            if p.side and (p.at(8, -8) or p.at(8, -10) or p.at(10, -9)):
                return p.fur("4a3c38") if "black" in skin else p.fur("e2c4a0") if "white" not in skin else p.fur(*pale)
            if p.z < -11.9 and math.floor(p.y) == 8 and p.ax < 1:
                return DARK
            if p.y < 7.4 or (p.z < -10 and p.y < 8):
                return p.fur(*pale)
            return p.fur(*coat)
        if "ear" in k:
            return p.fur(*tips) if p.y > 12.6 else p.fur(*coat)
        if "tail" in k:
            return p.fur(*edge) if p.side and p.r > .62 else p.fur(*coat, bias=.12 if p.up else -.06)
        if "foot" in k:
            return p.fur(*feet)
        if p.down or (k == "chest" and p.front) or (k in ("chest", "body") and p.y < 3.6 + p.c):
            return p.fur(*pale)
        return p.fur(*coat, bias=(p.y - 6) * .05)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- hedgehog

def hedgehog(folder):
    a = Animal("hedgehog", .5)
    a.part("body", (0, 5, 0))
    a.box((-4, 1.5, -5), (8, 6, 11))
    a.part("coat", (0, 5, 0), "body")
    a.box((-5, 3, -4), (10, 5, 10))
    a.box((-4, 7.5, -4), (8, 2, 10))
    a.box((-3, 9, -3), (6, 1, 8))
    a.box((-4, 3, 5), (8, 5, 2))
    a.box((-4, 5, -5), (8, 4, 2))
    spines(a, "spine", "coat", (0, 5.2, .8), (5.1, 4.6, 6.2), 170, .75, lambda x, y, z: y > -.25 and z > -.86)
    a.part("head", (0, 5, -4), "body")
    a.box((-3, 2.2, -8), (6, 5, 4), .1)
    a.box((-1.5, 2.6, -11), (3, 3, 3))
    a.box((-.5, 4.2, -12), (1, 1, 1), .25)
    for side, s in SIDES:
        a.part(side + "_ear", (2.4 * s, 6.6, -6), "head", (0, 0, 24 * s))
        a.box((2.4 * s - 1, 6.4, -6.5), (2, 2, 1))
    legs(a, "front", 2.4, 3, -2.5, (2, 2, 2), (2, 1, 2), (2, 1, 3), 1, 1.5, "body")
    legs(a, "hind", 2.4, 3, 3.5, (2, 2, 2), (2, 1, 2), (2, 1, 3), 1, 1.5, "body")
    # What is left to see when it rolls up.
    ball(a, "ball", 6, (0, 6, 0))
    pivots = a.pivots
    spines(a, "ball_spine", "ball", (0, 6, 0), (5.9, 5.9, 5.9), 130, .25)

    # The face, the snout, the feet, then the spines at the tip, in the middle and at the root, and what is between them.
    coats = {
        "": (("a98a68", "b89a76", "c7aa87"), ("6b523c", "7a5f47"), ("7a5a42", "87664c"), ("efe2c2", "f7eed6"), ("8d7050", "a08360"), ("33251c", "443327"), ("2a1e17", "35271d", "433226", "56412f")),
        "_blond": (("dcc7a4", "e6d3b3", "efdfc4"), ("b3936c", "c0a07a"), ("c79f86", "d3ac94"), ("fff8e4", "fffcf0"), ("dcbd86", "e6ca97"), ("a07e52", "ae8b5e"), ("8f6f49", "9d7c54", "ab8a61", "ba9970")),
        "_dark": (("5b4a3e", "685548", "756153"), ("2e241e", "3a2e26"), ("3c2f28", "473930"), ("b9aa94", "c8baa5"), ("43362c", "504136"), ("1a1411", "231b17"), ("15100e", "1d1613", "261d19", "302520")),
        "_white": (("f0e2d6", "f6ebe1", "fcf4ec"), ("e6c1b4", "eecdc2"), ("e2b0a4", "ebbeb3"), ("ffffff", "fdfbf6"), ("f0e9dc", "f6f1e7"), ("ddd2c1", "e6dccd"), ("cfc3b1", "dad0c0", "e4dbcd", "eee7db")),
    }

    def paint(p, skin):
        k = p.part
        face, snout, feet, tip, middle, root, under = coats[skin]
        if k == "head":
            if p.side and p.at(4, -8) or p.side and p.at(5, -8):
                return DARK
            if p.z < -11:
                return DARK
            if p.z < -8 and (p.up or p.y > 4.6):
                return p.fur(*snout)
            return p.fur(*face, bias=.1)
        if "ear" in k:
            return p.fur(*face, bias=-.35)
        if "foot" in k or "low" in k:
            return p.fur(*feet)
        if "spine" in k:
            z = p.z - pivots[k][2]
            return p.fur(*tip) if z > 1 else p.fur(*middle) if z > 0 else p.fur(*root)
        if k in ("coat", "ball"):
            return p.fur(*under)
        return p.fur(*face, bias=-.2)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- birds

def wings(a, x, y, z, seg, chord, parent="body", fold=None):
    """Three parts from shoulder to tip. seg are their lengths, chord their depths. `fold` is the box of the shut wing."""
    for side, s in SIDES:
        at, up = x * s, parent
        for name, n, c in zip(("wing", "wing_mid", "wing_tip"), seg, chord):
            a.part(f"{side}_{name}", (at, y, z), up)
            left = at if s > 0 else at - n
            a.box((left, y - .5, z - 1), (n, 1, 3), .02 if name == "wing_mid" else 0)
            a.box((left, y, z + 1), (n, 0, c), .0)
            up, at = f"{side}_{name}", at + n * s
        (fx, fy, fz), (h, d) = fold
        a.part(side + "_fold", (fx * s, fy + h, fz), parent)
        a.box((fx * s - (0 if s > 0 else 1), fy, fz), (1, h, d), .05)
        a.box((fx * s - (0 if s > 0 else 1), fy + h - 3, fz + d - 1), (1, 2, max(3, d // 2)), -.05)


def feather(p, base, z0, length, tips=None):
    """Paints a wing or tail: rows of feathers, with a notched end."""
    z = p.z - z0
    lane = int(p.x + 60) % 2
    if z > length - 1 and lane:
        return None
    c = p.fur(*base, bias=-.16 if lane else .1)
    if tips and z > length * tips[0]:
        c = p.fur(*tips[1:], bias=-.16 if lane else .1)
    return c


def songbirds(folder):
    looks = {
        "robin": dict(back=("6b5840", "776349", "846f53"), breast=("d4591c", "e06a24", "ea7c33"), belly=("e4ddd0", "f1ece2"), face="breast", wing=("5a4934", "66543d", "73604a"), beak="2b241f"),
        "blue_tit": dict(back=("6f8a45", "7c9850", "8aa65c"), breast=("e8c52c", "f0d244", "f7de62"), belly=("f0d95a", "f6e680"), face="white", wing=("2f69a8", "3b7abb", "4c8ccb"), beak="2b2b30"),
        "swallow": dict(back=("1c2a52", "243668", "2f457f"), breast=("ece4d4", "f7f1e6"), belly=("f1ebdf", "fbf8f0"), face="red", wing=("19233f", "212e52", "2a3a65"), beak="1b1b1f"),
        "bullfinch": dict(back=("6d747c", "7a828a", "88919a"), breast=("cf4238", "da5348", "e4665a"), belly=("e06056", "f0ebe6"), face="cap", wing=("17181d", "22242b", "2d3038"), beak="1b1b1f"),
        "bullfinch_female": dict(back=("76716a", "837d75", "908a81"), breast=("a3887a", "b09587", "bca294"), belly=("b39a8d", "ece5de"), face="cap", wing=("17181d", "22242b", "2d3038"), beak="1b1b1f"),
        "great_tit": dict(back=("66753c", "738346", "819151"), breast=("e2c32f", "ecd046", "f4dc60"), belly=("eed85c", "f4e47e"), face="mask", stripe=("15161a", "1f2026"), wing=("4a5a68", "576877", "667787"), beak="1b1b1f", bar="eef0ee"),
        "chaffinch": dict(back=("7a4a34", "87543c", "946046"), breast=("bf7059", "cb7e66", "d68d75"), belly=("e0b3a2", "efddd3"), face="hood", hood=("64788c", "71869a", "8094a7"), wing=("22201f", "2d2a29", "383534"), beak="7f8a96", bar="f3f1ec"),
        "chaffinch_female": dict(back=("6d6250", "7a6e5a", "877b66"), breast=("a89a84", "b5a791", "c1b49f"), belly=("cfc5b4", "e2dacb"), face="hood", hood=("73675a", "807467", "8d8174"), wing=("2c2926", "383430", "443f3a"), beak="a39482", bar="ece7dd"),
        "blackbird": dict(back=("121215", "19191d", "212126"), breast=("131316", "1b1b1f", "232328"), belly=("151518", "1d1d21"), face="ring", wing=("0f0f12", "17171b", "1f1f24"), beak="f09a1c"),
        "blackbird_female": dict(back=("3b2c21", "463528", "513e30"), breast=("5c4635", "6a523f", "78604b"), belly=("57463a", "655347"), face="ring", specks="3a2b20", wing=("33261d", "3e2f24", "49382b"), beak="a8792f"),
        "goldfinch": dict(back=("dcb714", "e8c51f", "f2d235"), breast=("eccb1f", "f5d731", "fbe24f"), belly=("f3de5c", "faf3d6"), face="forehead", wing=("141416", "1d1d20", "27272b"), beak="e88f4a", bar="f7f6f1"),
        "cardinal": dict(back=("a3161a", "b01c1e", "bd2624"), breast=("cc1f1f", "d92a26", "e33a31"), belly=("c9241f", "d5302a"), face="black", wing=("8d1519", "9a1b1e", "a72423"), beak="e8602c"),
        "cardinal_female": dict(back=("8d7450", "9a815b", "a78e67"), breast=("c39a68", "cfa876", "dab585"), belly=("d2b286", "dfc49d"), face="black", crest=("a8402c", "b64e36"), wing=("93473a", "8a6248", "a05a40"), beak="e8602c"),
        "sparrow": dict(back=("7a5232", "8a5f3b", "5a3d27"), breast=("a8a198", "b5aea5", "c1bbb2"), belly=("c6c0b6", "d5d0c7"), face="bib", hood=("6e6a66", "7b7772"), wing=("6b4529", "7d5232", "3f2d20"), beak="24211f", bar="e9e4da"),
        "sparrow_female": dict(back=("7f6a4e", "8d775a", "5f4e39"), breast=("ab9d86", "b8aa93", "c4b7a1"), belly=("c9bda9", "d8cebc"), face="brow", hood=("7a6a53", "87765e"), wing=("6a563f", "79644a", "463828"), beak="a08a68", bar="ddd3c0"),
    }
    sizes = {"blackbird": .54, "cardinal": .5, "great_tit": .45, "goldfinch": .4}
    for name in (n for n in looks if "_female" not in n):
        fork, stout, long = name == "swallow", name in ("bullfinch", "chaffinch", "cardinal", "sparrow", "goldfinch"), name in ("blackbird", "cardinal")
        a = Animal(name, sizes.get(name, .42))
        a.part("body", (0, 8, 0), turn=(-18, 0, 0))
        a.box((-3, 4, -4), (6, 7, 8))
        a.box((-2, 5, 3.5), (4, 5, 3), .1)
        a.part("head", (0, 10.5, -2.5), "body", (18, 0, 0))
        a.box((-2.5, 9.5, -6), (5, 5, 5), .2)
        if name == "cardinal":
            a.part("crest", (0, 14.2, -3.4), "head", (24, 0, 0))
            a.box((-1, 13.6, -4.6), (2, 3, 3), .05)
            a.box((-.5, 16.2, -3.2), (1, 1, 2), .1)
        a.part("beak", (0, 11.5, -6), "head")
        a.box((-.5, 11, -8), (1, 1, 2), .1)
        if stout:
            a.box((-1, 10.7, -7), (2, 2, 1), 0)
        a.part("tail", (0, 8.6, 6), "body", (6, 0, 0))
        a.box((-1.5, 8, 5.5), (3, 1, 9 if long else 7), -.05)
        if fork:
            for side, s in SIDES:
                a.part(side + "_fork", (1 * s, 8.5, 11), "tail", (0, 14 * s, 0))
                a.box((1 * s - .5, 8, 11), (1, 1, 7), -.1)
        wings(a, 3, 9.5, -2, (4, 5, 7) if fork else (4, 4, 5), (5, 5, 4), fold=((3, 5, -3), (5, 8)))
        for side, s in SIDES:
            a.part(side + "_leg", (1.4 * s, 4.6, 1.2), "body", (18, 0, 0))
            a.box((1.4 * s - .5, 1, .7), (1, 4, 1), -.2)
            a.part(side + "_foot", (1.4 * s, 1, 1.2), side + "_leg")
            a.box((1.4 * s - 1, .2, -1), (2, 1, 3), -.15)

        def head(p, l):
            face, y = l["face"], math.floor(p.y)
            if p.side and p.at(12, -5):
                return DARK
            if face == "breast":
                return p.fur(*l["breast"]) if p.z < -3.6 and p.y < 13.6 else p.fur(*l["back"])
            if face == "white":
                if p.up or p.y > 13.5:
                    return p.fur("2f69a8", "3b7abb") if p.ax < 1.9 and p.z > -5.4 else p.fur("f2f4f4")
                if y == 12 or (p.y < 10.5) or (p.front and p.ax < 1 and p.y < 12):
                    return p.fur("1d2c4a", "26385c")
                return p.fur("eceeee", "fafafa")
            if face == "red":
                return p.fur("a8361f", "b84428") if p.z < -3.4 and p.y < 12 or (p.front and p.y > 13.4) else p.fur(*l["back"])
            if face == "cap":
                return p.fur("0f1014", "191b21") if p.y > 12.6 or p.z < -5 else p.fur(*(l["breast"] if p.z < -2 else l["back"]))
            if face == "mask": # a white cheek in a black hood
                return p.fur("eceeee", "fafafa") if y in (10, 11) and (p.side and p.z < -1.8 or p.front and p.ax > 1.4) else p.fur("121317", "1c1d23")
            if face == "hood":
                if p.up or p.back or p.y > 13:
                    return p.fur("1c1c20", "2a2b30") if p.front and p.y > 13.5 and "chaffinch" == p.who else p.fur(*l["hood"])
                return p.fur(*l["breast"])
            if face == "ring":
                if p.side and (p.at(12, -4) or p.at(12, -6)):
                    return rgb(l["beak"]) if not l.get("specks") else p.fur(*l["breast"])
                return p.fur(*l["breast"]) if l.get("specks") and p.y < 11 else p.fur(*l["back"])
            if face == "forehead":
                return p.fur("111113", "1b1b1e") if p.y > 13 and p.z < -3 or p.front and p.y > 12.6 else p.fur(*l["breast"])
            if face == "black":
                mask = p.front and p.y < 13 or p.side and p.z < -5 and p.y < 12
                return p.fur("121013", "1c181b") if mask else p.fur(*(l["breast"] if p.y < 13.4 else l.get("crest", l["back"]) if p.up else l["breast"]))
            if face == "bib":
                if p.front and p.ax < 1.6 and p.y < 12 or p.down and p.z < -3 or p.side and p.z < -5 and y == 12:
                    return p.fur("141214", "1e1b1d")
                if p.up and p.ax < 1.7 or p.front and p.y > 13:
                    return p.fur(*l["hood"])
                return p.fur("7c3f1f", "8c4a26") if p.up or p.y > 12.6 or p.back else p.fur("c9c5be", "d8d4ce")
            if p.side and y == 13 and p.z < -2: # a pale brow
                return p.fur("dccfb4", "e8dcc4")
            return p.fur(*l["hood"]) if p.up or p.back or p.y > 12.6 else p.fur(*l["breast"])

        def paint(p, skin, name=name):
            l, k = looks[name + skin], p.part
            p.who = name + skin
            if k == "beak":
                return rgb(l["beak"])
            if "leg" in k or "foot" in k:
                return p.fur("4a3a30", "57453a")
            if k == "head":
                return head(p, l)
            if k == "crest":
                return p.fur(*l.get("crest", l["breast"]))
            if "wing" in k or "fold" in k:
                if "fold" not in k and abs(p.n[1]) > .5 and p.z > -.5:
                    return feather(p, l["wing"], -1, 4)
                if "fold" not in k:
                    return p.fur(*l["wing"], bias=.25 if p.y > 8.5 else -.1)
                if "bar" in l:
                    return rgb(l["bar"]) if math.floor(p.y) == 8 and p.z < 1.5 or name in ("chaffinch", "goldfinch") and math.floor(p.y) == 6 and -1 < p.z < 3 else p.fur(*l["wing"])
                if name in ("blue_tit", "bullfinch"):
                    return rgb("eef0ee") if math.floor(p.y) == 8 and p.z < 2 else p.fur(*l["wing"])
                return p.fur(*l["wing"], bias=.25 if p.y > 8.5 else -.1)
            if "tail" in k or "fork" in k:
                return p.fur(*l["wing"])
            if p.up or p.y > 9.3 and not p.front:
                return p.fur(*l["back"])
            if p.front and l.get("stripe") and p.ax < 1:
                return p.fur(*l["stripe"])
            if p.front and l["face"] == "bib" and p.ax < 2 and p.y > 8.5:
                return p.fur("141214", "1e1b1d")
            if l.get("specks") and p.front and p.r > .72:
                return rgb(l["specks"])
            if p.front or p.y < 9.3 and p.z < -.5 and not p.down:
                return p.fur(*(l["breast"] if p.y > 5.2 else l["belly"]))
            if name in ("blue_tit", "bullfinch", "great_tit", "goldfinch", "cardinal") and p.z < 2:
                return p.fur(*l["breast"])
            return p.fur(*(l["belly"] if p.y < 7.5 else l["back"]))
        a.save(folder, paint, ("", "_female") if name + "_female" in looks else ("",))


def goose(folder):
    # The coat, the dark feathers and the pale ones, then the neck, the beak and the legs.
    pale, orange, legs = ("d6cfc4", "e6e0d6", "f3efe7"), ("e58a2e", "ef9a3f"), ("dd8a5c", "e79a6c")
    black, soot = ("131316", "1a1a1e", "222227"), ("26262b", "2f2f35")
    coats = {
        "": (("7c7064", "887c6f", "95897b"), ("4c443d", "574e46", "635950"), pale, ("7c7064", "887c6f", "95897b"), orange, legs),
        "_canada": (("75624e", "826e58", "907b64"), ("463a2f", "524438", "5e4f41"), ("d9cbb6", "e6dac8", "f1e8da"), black, black, soot),
        "_barnacle": (("8b9098", "999ea6", "a8adb4"), ("2a2b31", "35363d", "41434b"), ("e3e4e6", "eeeff0", "f8f8f8"), black, black, soot),
        "_snow": (("eae8e3", "f4f2ee", "fdfcfa"), ("d6d2ca", "e1ded7", "ebe9e3"), ("f4f2ee", "faf9f6", "ffffff"), ("eae8e3", "f4f2ee", "fdfcfa"), ("d9828a", "e4949a"), ("cf6a72", "da7b82")),
    }
    for name in ("goose",):
        a = Animal(name, .72)
        a.part("body", (0, 11, 0))
        a.box((-4, 6, -8), (8, 9, 11))
        a.box((-3.5, 7, 2), (7, 7, 7), .1)
        a.box((-3, 7, -10), (6, 7, 3), .05)
        a.part("tail", (0, 12.5, 8.5), "body", (-8, 0, 0))
        a.box((-3, 11.5, 8), (6, 2, 5))
        a.part("neck", (0, 12.5, -8.5), "body", (8, 0, 0))
        a.box((-2, 11.5, -10.5), (4, 7, 4), .15)
        a.part("neck_top", (0, 18, -8.5), "neck", (-6, 0, 0))
        a.box((-1.5, 17.5, -10), (3, 6, 3), .2)
        a.part("head", (0, 23, -8.5), "neck_top")
        a.box((-2, 22.4, -12), (4, 4, 5), .05)
        a.part("beak", (0, 23.5, -11.5), "head")
        a.box((-1.5, 23, -15), (3, 2, 4), -.05)
        a.part("jaw", (0, 23, -11.5), "head")
        a.box((-1, 22.3, -14.6), (2, 1, 4), -.1)
        wings(a, 4, 13, -5, (9, 9, 9), (9, 9, 7), fold=((4, 8, -6), (7, 14)))
        for side, s in SIDES:
            a.part(side + "_leg", (2 * s, 7, 0), "body")
            a.box((2 * s - 1, 3, -1), (2, 4, 2), -.1)
            a.part(side + "_shin", (2 * s, 4, 0), side + "_leg")
            a.box((2 * s - .5, .5, -.5), (1, 4, 1), .1)
            a.part(side + "_foot", (2 * s, .5, 0), side + "_shin")
            a.box((2 * s - 2, 0, -3), (4, 1, 4), -.1)

        def paint(p, skin):
            k = p.part
            coat, dark, pale, neck, beak, feet = coats[skin]
            if k in ("beak", "jaw"):
                if skin == "_snow" and k == "beak" and p.side and math.floor(p.y) == 23:
                    return p.fur("3a2a2c")
                return p.fur(*beak) if p.z > -14.8 or skin in ("_canada", "_barnacle") else p.fur("f3d9b8")
            if "leg" in k or "shin" in k or "foot" in k:
                return p.fur(*feet) if "leg" not in k else p.fur(*coat)
            if k == "head":
                if p.side and p.at(24, -11):
                    return rgb("4a3a30") if skin == "_canada" else DARK
                if skin == "_canada" and (p.side and p.y < 25 and -10.6 < p.z < -7.8 or p.down):
                    return p.fur("ece6dc", "faf7f1")
                if skin == "_barnacle" and (p.z < -8.7 and p.y > 22.9 or p.front) and not (p.side and p.z < -11 and p.y < 24):
                    return p.fur("ece4cf", "f6f0df")
                return p.fur(*neck, bias=-.1)
            if "neck" in k and skin:
                return p.fur(*neck) if skin != "_canada" or p.y > 12.6 else p.fur(*pale)
            if skin == "_barnacle" and "wing" not in k and "fold" not in k and k != "tail" and p.z < -5.5:
                return p.fur(*neck)
            if skin == "_snow" and ("fold" in k and p.z > 4.5 or "wing_tip" in k and p.z > -3.6):
                return p.fur("1c1c20", "26262b") if "fold" in k else feather(p, ("1c1c20", "26262b"), -4, 7)
            if skin == "_snow" and "wing" in k:
                return p.fur(*coat) if p.z < -3 else feather(p, coat, -4, 9 if "tip" not in k else 7)
            if skin == "_barnacle" and "fold" in k and p.z <= 5:
                return p.fur(*black) if int(p.z + 40) % 4 == 0 else p.fur(*pale) if int(p.z + 40) % 4 == 3 else p.fur(*coat)
            if "neck" in k:
                return p.fur(*coat, bias=-.35 if int(p.z + 30 + p.y * .5) % 2 else .1)
            if k == "tail":
                return p.fur(*pale) if p.z > 11 or p.down else p.fur(*dark)
            if "fold" in k:
                if p.z > 5:
                    return p.fur("2f2a26", "38322d")
                return p.fur(*pale) if (int(p.z + 40) + int(p.y) // 2) % 4 == 0 and p.r > .2 else p.fur(*dark, bias=.2)
            if "wing" in k:
                if p.z < -3:
                    return p.fur("a9a7a4", "b8b6b2", "c6c4c0")
                c = 9 if "tip" not in k else 7
                return feather(p, coat if not p.down else ("9a9086", "a69c92"), -4, c, (.45, "2e2925", "38322d"))
            if p.z > 6.5 and p.y < 11:
                return p.fur(*pale)
            if p.side and p.y < 9 and int(p.z + 40) % 3 == 0:
                return p.fur(*dark)
            if skin in ("_canada", "_barnacle") and p.front:
                return p.fur(*pale)
            return p.fur(*(pale if p.y < 7.2 else coat), bias=(p.y - 10) * .02)
        a.save(folder, paint, list(coats))


def owl(folder):
    a = Animal("barn_owl", .62)
    a.part("body", (0, 9, 0), turn=(-10, 0, 0))
    a.box((-4, 4, -3.5), (8, 11, 7))
    a.box((-3, 3, 0), (6, 5, 4), .1)
    a.part("head", (0, 15, 0), "body", (10, 0, 0))
    a.box((-4.5, 14.5, -4), (9, 8, 7), .1)
    a.box((-4, 15, -5), (8, 7, 1))
    a.part("beak", (0, 18, -5), "head", (12, 0, 0))
    a.box((-.5, 16, -5.8), (1, 3, 1), .05)
    a.part("tail", (0, 5, 3.5), "body", (-50, 0, 0))
    a.box((-2.5, 4.5, 3), (5, 1, 6))
    wings(a, 4, 13, -1.5, (8, 8, 9), (8, 8, 7), fold=((4, 4, -3), (10, 7)))
    for side, s in SIDES:
        a.part(side + "_leg", (2 * s, 4.5, 0), "body", (10, 0, 0))
        a.box((2 * s - 1, 1, -1), (2, 4, 2))
        a.part(side + "_foot", (2 * s, 1, 0), side + "_leg")
        a.box((2 * s - 1.5, 0, -2.5), (3, 1, 4), -.05)

    snow = ("ece5d8", "f6f1e8", "fffdf8")
    # The back, the front, the face, and the flecks.
    coats = {
        "": (("c08a45", "cc9852", "d8a662", "e2b474"), snow, snow, "8d8680"),
        "_dark": (("6f5a48", "7c6550", "8b6f50", "a07a4c"), ("b9793a", "c68646", "d29454"), ("d8b993", "e3c7a5", "ecd5b8"), "5a534e"),
        "_white": (("ebe6da", "f3efe6", "f9f6ef", "fefcf8"), ("f4f1ea", "faf8f3", "ffffff"), ("f7f4ee", "fcfaf6", "ffffff"), "c9c2b6"),
    }

    def paint(p, skin):
        k = p.part
        gold, white, face, fleck = coats[skin]
        grey = p.r > .84
        if k == "beak":
            return p.fur("d9b7a0", "e6c8b2")
        if k == "head":
            if p.front and p.z < -4.5:
                x, y = p.ax, p.y - 15
                # A heart: two round cheeks that meet in a dent at the top.
                if y > 6 and (x < 1 or x > 3) or y < 1 and x > 2 or y < 2 and x > 3:
                    return p.fur(*gold)
                if math.floor(y) in (3, 4) and 1.9 < x < 3:
                    return DARK
                if math.floor(y) in (3, 4) and x < 2 and x > 1:
                    return p.fur("d9b894", "e4c8a8")
                return p.fur(*face)
            return rgb(fleck) if grey and not p.front else p.fur(*gold)
        if "foot" in k:
            return p.fur("3d332d", "b09a86") if p.z > -2 else p.fur("2a221d")
        if "leg" in k:
            return p.fur(*white)
        if "fold" in k:
            return rgb(fleck) if grey or p.r < .12 else p.fur(*gold, bias=-.12 if int(p.z + 40) % 3 == 0 else .1)
        if "wing" in k or k == "tail":
            if p.down:
                return feather(p, white, -.5 if "wing" in k else 3, 8 if "tip" not in k else 7)
            c = feather(p, gold, -.5 if "wing" in k else 3, (8 if "tip" not in k else 7) if "wing" in k else 9)
            return c if c is None or int(p.z + 40) % 3 else c * .78
        if p.back or p.up or (p.side and p.z > 1):
            return rgb(fleck) if grey else p.fur(*gold)
        return rgb("5b4028" if skin == "_dark" else fleck if skin else "a98455") if p.r > (.9 if skin == "_dark" else .95) else p.fur(*white)
    a.save(folder, paint, list(coats))


def stork(folder):
    a = Animal("stork", .86)
    a.part("body", (0, 17, 0), turn=(-14, 0, 0))
    a.box((-3.5, 13, -6), (7, 8, 10))
    a.box((-3, 14, 3), (6, 6, 5), .05)
    a.part("tail", (0, 17.5, 7.5), "body", (-6, 0, 0))
    a.box((-2.5, 17, 7), (5, 1, 5))
    a.part("neck", (0, 19, -5), "body", (30, 0, 0))
    a.box((-1.5, 18, -7), (3, 8, 3), .2)
    a.box((-2, 16.5, -7.5), (4, 5, 3), .1)
    a.part("neck_top", (0, 25, -5.5), "neck", (-28, 0, 0))
    a.box((-1.5, 24.5, -7), (3, 6, 3), .02)
    a.part("head", (0, 30, -5.5), "neck_top", (20, 0, 0))
    a.box((-1.5, 29.5, -8.5), (3, 3, 5), .15)
    a.part("beak", (0, 31, -8), "head")
    a.box((-.5, 30.6, -18), (1, 1, 10), .15)
    a.part("jaw", (0, 30.4, -8), "head")
    a.box((-.5, 29.6, -17.4), (1, 1, 10), 0)
    wings(a, 3.5, 19.5, -4, (10, 11, 11), (9, 9, 8), fold=((3.5, 14, -5), (7, 13)))
    for side, s in SIDES:
        a.part(side + "_leg", (1.8 * s, 14, 1), "body", (14, 0, 0))
        a.box((1.8 * s - 1, 11, 0), (2, 3, 2), .05)
        a.box((1.8 * s - .5, 7, .5), (1, 5, 1), .05)
        a.part(side + "_shin", (1.8 * s, 7.5, 1), side + "_leg")
        a.box((1.8 * s - .5, .5, .5), (1, 7, 1))
        a.part(side + "_foot", (1.8 * s, .5, 1), side + "_shin")
        a.box((1.8 * s - 1.5, 0, -2), (3, 1, 4), -.15)

    def paint(p, skin):
        k = p.part
        white, black, red = ("e9e6df", "f4f2ec", "fefdfa"), ("16171c", "1f2127", "2a2d35"), ("c63a22", "d4482b", "de5a3a")
        if skin: # black with a gleam of green, and white below
            belly, white = white, ("15181a", "1b2422", "232a33", "2c2a38")
        if k in ("beak", "jaw") or "shin" in k or "foot" in k or ("leg" in k and p.y < 11):
            return p.fur(*red)
        if k == "head":
            if p.side and p.at(31, -8):
                return DARK
            return (p.fur(*red) if skin else p.fur("2a2523")) if p.side and p.at(31, -9) else p.fur(*white)
        if skin and "wing" not in k and "fold" not in k and k != "tail" and "neck" not in k and (p.y < 16.4 or p.down):
            return p.fur(*belly)
        if skin and "wing" in k and p.down and "tip" not in k and p.z < -2:
            return p.fur(*belly)
        if "fold" in k:
            return p.fur(*(black if p.y < 17 or p.z > 6.5 else white))
        if "wing" in k:
            c = 9 if "tip" not in k else 8
            if "tip" in k and p.z > -3.5:
                return feather(p, black, -3, c)
            if p.z < -2:
                return p.fur(*white)
            return feather(p, white, -3, c, (.36, *black))
        return p.fur(*white, bias=(p.y - 18) * .03)
    a.save(folder, paint, ("", "_black"))


# ---------------------------------------------------------------- moose

def moose(folder):
    # The body, the legs and belly, the pale parts of the legs.
    coats = {
        "": (("3d2b20", "493527", "553f2f", "634b39"), ("2a1d15", "34251b", "3f2e22"), ("8b7a68", "988674", "a59380")),
        "_dark": (("1f1814", "28201a", "322821", "3d3129"), ("14100d", "1c1612", "251d18"), ("6b5d50", "78695b", "857667")),
        "_tawny": (("6a4c31", "785839", "866543", "95734f"), ("48321f", "553d28", "624831"), ("ac9779", "b9a586", "c6b394")),
        "_white": (("d9d2c6", "e5dfd4", "f0ebe2", "faf7f0"), ("c5bcad", "d1c9bb", "ddd6ca"), ("ece7dd", "f4f0e8", "fcfaf5")),
    }
    for name in ("moose", "moose_cow", "moose_calf"):
        bull, calf = name == "moose", name == "moose_calf"
        a = Animal(name, {"moose": 1.38, "moose_cow": 1.25, "moose_calf": .68}[name], 256)
        a.part("body", (0, 21, 0))
        a.part("chest", (0, 21, -1), "body")
        a.box((-4.5, 14, -12), (9, 12, 12))
        a.box((-3, 25, -11), (6, 3, 9), .25)
        a.box((-3.5, 13, -11.5), (7, 2, 9), .1)
        a.part("rump", (0, 21, 0), "body")
        a.box((-4.5, 15, -1), (9, 10, 7), -.1)
        a.box((-4.5, 15, 5), (9, 9, 6), .1)
        a.part("tail", (0, 23, 11), "rump", (14, 0, 0))
        a.box((-1, 20, 10.5), (2, 3, 1), .1)
        a.part("neck", (0, 23, -10.5), "chest", (64, 0, 0))
        a.box((-3, 20, -13.5), (6, 8, 7), .1)
        a.part("neck_top", (0, 27, -10.5), "neck", (-8, 0, 0))
        a.box((-2.5, 25.5, -13), (5, 5, 6))
        a.part("head", (0, 30.5, -10.5), "neck_top", (-46, 0, 0))
        a.box((-2.5, 28, -15), (5, 6, 7))
        a.box((-2, 27.4, -21), (4, 5, 7), .1)
        a.box((-2.5, 26.2, -24), (5, 5, 5), .05)
        a.part("jaw", (0, 28, -13.5), "head")
        a.box((-1.5, 25.6, -22), (3, 2, 9), .05)
        if not calf:
            a.part("bell", (0, 27, -13), "head")
            a.box((-.5, 21.5 if bull else 23, -14.5), (1, 6 if bull else 4, 3), .15)
        for side, s in SIDES:
            a.part(side + "_ear", (2.4 * s, 32.5, -9.5), "head", (0, 0, 58 * s))
            a.box((2.4 * s - 1, 32.5, -10), (2, 5, 1), .15)
            if bull:
                a.part(side + "_antler", (2.2 * s, 33.5, -10.5), "head", (0, 0, 74 * s))
                a.box((2.2 * s - .5, 33.5, -11), (1, 6, 1), .35)
                a.part(side + "_palm", (2.2 * s, 39, -10.5), side + "_antler", (-14, 0, -44 * s))
                a.box((2.2 * s - .5, 38, -14), (1, 8, 7), .12)
                a.box((2.2 * s - .5, 45.5, -12.5), (1, 3, 6), .02)
                for i, (y, z, n, turn) in enumerate(((39, -14, 4, 66), (42.5, -14, 4, 44), (45.5, -13, 4, 24), (48, -10.5, 3, 6), (48, -8, 3, -14), (45.5, -6.8, 3, -38))):
                    a.part(f"{side}_tine_{i}", (2.2 * s, y, z), side + "_palm", (turn, 0, 0))
                    a.box((2.2 * s - .5, y, z - .5), (1, n, 1), .02 * (3 - i))
        legs(a, "front", 2.9, 18, -8.6, (3, 10, 4), (2, 9, 2), (3, 2, 4), 8, 8.8, "chest", (4, 10, 6, 3, 0))
        legs(a, "hind", 2.9, 18.5, 7.8, (3, 10, 5), (2, 9, 2), (3, 2, 4), 8.3, 9, "rump", (4, 12, 8, 4, 0))

        def paint(p, skin):
            coat, dark, pale = coats[skin]
            k, white = p.part, skin == "_white"
            if calf and not white:
                coat, dark, pale = ("8a5a38", "966541", "a3714b", "b07e57"), ("6a4329", "774e31", "845939"), ("b99a7c", "c5a788", "d1b495")
            if "antler" in k or "palm" in k or "tine" in k:
                return p.fur("dccba6", "e8d9b8", "f2e6ca") if "tine" in k else p.fur("8a7350", "9a825d", "aa926b", "bba37b") if "palm" in k else p.fur("6b563b", "7a6447")
            if k.endswith("foot"):
                return p.fur("18120f", "221a15") if not white else p.fur("8a7d70", "988b7d")
            if k.endswith("ear"):
                return p.fur(*pale) if p.front and abs(p.ax - 2.4) < .6 and p.y < 36.5 else p.fur(*dark)
            if k in ("head", "jaw"):
                if k == "head" and p.side and p.at(31, -14):
                    return DARK
                if k == "head" and p.side and (p.at(32, -14) or p.at(31, -13)):
                    return p.fur(*dark, bias=-.2)
                if k == "head" and p.z < -23.9 and math.floor(p.y) == 29 and 1 < p.ax < 2:
                    return rgb("14100e")
                if k == "head" and p.side and p.at(29, -23):
                    return rgb("14100e") if not white else rgb("b08a80")
                if p.z < -20:
                    return p.fur(*pale, bias=-.15) if p.y < 28.2 or p.front else p.fur(*coat, bias=.35)
                return p.fur(*coat, bias=.22 if p.z < -14.5 else .05)
            if k == "bell":
                return p.fur(*dark)
            if ("front" in k or "hind" in k) and p.y < 11 + 2 * p.c:
                return p.fur(*pale, bias=(p.y - 5) * -.03)
            if k in ("chest", "rump") and p.y > 24:
                return p.fur(*coat, bias=.25)
            if p.down:
                return p.fur(*dark)
            if k in ("chest", "rump", "neck") and p.y < 17 + p.c:
                return p.fur(*dark)
            return p.fur(*coat, bias=(p.y - 20) * .025)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- penguins

def penguins(folder):
    """Four kinds and the gray chick. They differ in size, beak, head and in how high the white goes."""
    kinds = {
        "emperor": dict(scale=1.02, beak=4, back=("23262d", "2c3038", "363b44", "424852"), gold=("e9a62c", "f2b843", "f7cd6c")),
        "king": dict(scale=.86, beak=5, back=("4b5563", "566171", "616d7e", "6e7b8c"), gold=("ee7f14", "f59124", "faa43f")),
        "adelie": dict(scale=.66, beak=2, back=("15181f", "1d212a", "262b35", "303642"), gold=None),
        "rockhopper": dict(scale=.55, beak=2, back=("1b2029", "242a35", "2e3541", "39414f"), gold=("f1d02c", "f8dd4d", "fdec86")),
        "penguin_chick": dict(scale=.42, beak=2, back=("8b8f94", "989ca1", "a5a9ae", "b3b7bb"), gold=None),
    }
    for name, l in kinds.items():
        chick, slim = name == "penguin_chick", name == "king"
        a = Animal(name, l["scale"])
        a.part("body", (0, 5, 0))
        w = 3.5 if slim else 4
        a.box((-w, 3, -3), (int(2 * w), 9, 7), .15 if not chick else .5)
        a.box((-w + .5, 11, -2.6), (int(2 * w - 1), 5, 6), .1 if not chick else .35)
        a.box((-3, 2, -2), (6, 2, 6))
        a.part("tail", (0, 3.4, 3.6), "body", (-38, 0, 0))
        a.box((-1.5, 2.9, 3.2), (3, 1, 4), -.05)
        a.part("neck", (0, 15.6, .2), "body")
        a.box((-2.5, 15, -2.3), (5, 3, 5), .15 if not chick else .4)
        a.part("head", (0, 18, 0), "neck")
        a.box((-2.5, 17.4, -3), (5, 4, 5), .12 if not chick else .3)
        a.part("beak", (0, 19, -3), "head", (4, 0, 0))
        a.box((-.5, 19, -3 - l["beak"]), (1, 1, l["beak"]), .12 if name != "rockhopper" else .3)
        a.part("jaw", (0, 18.7, -3), "head", (4, 0, 0))
        a.box((-.5, 18, -2.6 - l["beak"]), (1, 1, l["beak"]), 0 if name != "rockhopper" else .15)
        for side, s in SIDES:
            if name == "rockhopper":
                for i, (turn, out) in enumerate(((38, 30), (18, 52), (62, 14))):
                    a.part(f"{side}_crest_{i}", (2 * s, 20.8, -2 + i * .8), "head", (-turn, out * s, 0))
                    a.box((2 * s - .5, 20.4, -2 + i * .8), (1, 1, 5 - i), -.22)
            x = w + .1
            a.part(side + "_flipper", (x * s, 14.4, .4), "body", (0, 0, 7 * s))
            a.box((x * s - (0 if s > 0 else 1), 8, -1.4), (1, 7, 4), 0 if not chick else .15)
            a.part(side + "_flipper_tip", ((x + .5) * s, 8.2, .6), side + "_flipper", (0, 0, 5 * s))
            a.box((x * s - (0 if s > 0 else 1), 4.6, -.9), (1, 4, 3), -.08)
            a.part(side + "_leg", (2 * s, 4.6, .6), "body")
            a.box((2 * s - 1, 2.4, -.6), (2, 3, 3), .05)
            a.part(side + "_shin", (2 * s, 2.7, .6), side + "_leg")
            a.box((2 * s - 1, .5, -.4), (2, 3, 2), -.1)
            a.part(side + "_foot", (2 * s, .7, .6), side + "_shin")
            a.box((2 * s - 1.5, 0, -3), (3, 1, 5), -.05)

        def paint(p, skin, name=name, l=l, chick=chick):
            k, y = p.part, math.floor(p.y)
            back, gold = l["back"], l["gold"]
            white = ("e6e6e2", "f1f1ee", "fbfbf9") if not chick else ("c9ccce", "d5d8da", "e1e3e5")
            black = ("0f1116", "171a20", "1f232a")
            if "crest" in k:
                return p.fur(*gold)
            if k in ("beak", "jaw"):
                if name == "rockhopper":
                    return p.fur("b8461c", "c95526")
                if name == "adelie":
                    return p.fur("1c1516", "4a2620")
                if chick:
                    return p.fur("1b1c1f", "26272b")
                return p.fur("e58a3a", "ef9c52") if k == "jaw" else p.fur("15161a", "202228")
            if "foot" in k or "shin" in k:
                return p.fur("d99a8e", "e4aa9e") if name in ("adelie", "rockhopper") else p.fur("1c1d21", "282a2f")
            if "leg" in k:
                return p.fur(*back)
            if "flipper" in k:
                inner = p.n[0] * p.x < 0 and p.side
                return p.fur(*white) if inner else p.fur(*back, bias=.2 if p.front else 0)
            if k == "tail":
                return p.fur(*black)
            if k == "head":
                if p.side and p.at(19, -2):
                    return DARK if name != "rockhopper" else rgb("c4281e")
                if chick:
                    mask = p.z < -1 and (p.side and 17.5 < p.y < 20.6 or p.front) and not (p.front and p.y > 20.4)
                    return p.fur("f0f1f1", "fafafa") if mask else p.fur(*black)
                if name == "adelie" and p.side and (p.at(19, -3) or p.at(19, -1) or p.at(20, -2) or p.at(18, -2)):
                    return p.fur("f2f2ef", "ffffff")
                if name in ("emperor", "king") and p.side and -1.4 < p.z < 1.2 and p.y < 20.2:
                    return p.fur(*gold)
                if name == "rockhopper" and p.side and p.z < -1.6 and y == 20:
                    return p.fur(*gold)
                return p.fur(*black)
            if k == "neck":
                if chick:
                    return p.fur(*(white if p.front else back))
                if name in ("emperor", "king"):
                    if p.side and -1.6 < p.z < 1.4:
                        return p.fur(*gold)
                    if p.front:
                        return p.fur(*(gold if p.y < 16.8 or name == "king" and p.ax < 1.8 else black))
                    return p.fur(*(black if p.z < 1 else back))
                return p.fur(*(white if p.front and p.y < (16.4 if name == "adelie" else 15.4) else black))
            # The white front, with a dark edge towards the back.
            front = p.front or p.side and p.z < -1.2 or p.down
            if chick:
                return p.fur(*(white if p.front else back))
            if gold and name != "rockhopper" and front and p.y > 14.2:
                return p.fur(*gold, bias=.35)
            if front:
                return p.fur(*white, bias=.1)
            if p.side and p.z < -.2:
                return p.fur(*black)
            return p.fur(*back, bias=(p.y - 9) * .02)
        a.save(folder, paint)


# ---------------------------------------------------------------- seal

def seal(folder):
    a = Animal("seal", 1.0)
    a.part("body", (0, 4, 0))
    a.box((-5, 0, -5), (10, 8, 9), .1)
    a.part("chest", (0, 4, -4), "body")
    a.box((-4.5, .2, -11), (9, 8, 8), .05)
    a.part("neck", (0, 5, -10), "chest", (-20, 0, 0))
    a.box((-3.5, 1.4, -14), (7, 7, 6), .1)
    a.part("head", (0, 5.6, -13.4), "neck", (20, 0, 0))
    a.box((-3, 3, -18), (6, 6, 6), .1)
    a.box((-2, 3, -20), (4, 3, 3), .1)
    a.part("jaw", (0, 3.4, -16), "head")
    a.box((-1.5, 2.3, -19.4), (3, 1, 4), .05)
    for side, s in SIDES:
        a.part(side + "_whiskers", (2 * s, 4, -19), "head", (0, 28 * s, 0))
        a.box((2 * s - (0 if s > 0 else 3), 3, -19), (3, 2, 0))
    a.part("hips", (0, 3.8, 3.5), "body")
    a.box((-4, .1, 3), (8, 7, 6), .05)
    a.part("tail", (0, 3, 8.5), "hips")
    a.box((-2.5, .3, 8), (5, 5, 5), .1)
    for side, s in SIDES:
        a.part(side + "_fluke", (1.4 * s, 2.2, 12.5), "tail", (0, 14 * s, 0))
        a.box((1.4 * s - 1.5, 1.7, 12), (3, 1, 6), 0)
        a.part(side + "_flipper", (4.4 * s, 2.2, -7.5), "chest", (0, -32 * s, 12 * s))
        a.box((4.4 * s - (0 if s > 0 else 7), 1.4, -9), (7, 1, 4), 0)
        a.part(side + "_flipper_tip", (10.4 * s, 1.9, -7.4), side + "_flipper", (0, -22 * s, 0))
        a.box((10.4 * s - (0 if s > 0 else 4), 1.4, -8.6), (4, 1, 3), -.05)
    # The coat, the belly, and the spots.
    coats = {
        "": (("72777a", "7e8386", "8b9093", "989da0"), ("b4b7b5", "c1c4c2", "ced1cf"), "43484c"),
        "_dark": (("2f3236", "393d41", "44484d", "50555a"), ("565b60", "62676c", "6e7378"), "85898c"),
        "_sandy": (("9c8361", "a98f6c", "b69c78", "c4aa86"), ("d3c0a0", "ddccae", "e7d7bc"), "6b543a"),
        "_silver": (("b5bdc4", "c1c9d0", "ced5db", "dbe1e6"), ("dfe4e8", "e9edf0", "f4f6f8"), "8d99a4"),
        "_pup": (("dedcd3", "e9e7df", "f3f2ec", "fdfcf8"), ("eae8e0", "f4f2ec", "fefdfb"), None),
    }

    def paint(p, skin):
        coat, belly, spot = coats[skin]
        k = p.part
        if "whiskers" in k:
            return rgb("e9e4d8") if (math.floor(p.x * 2) + math.floor(p.y)) % 2 == 0 else None
        if "flipper" in k or "fluke" in k:
            edge = "tip" in k or "fluke" in k and p.z > 16
            c = p.fur(*coat, bias=-.25 if edge else -.05)
            return c * .86 if int(p.z * 1 + 60) % 2 and not p.side else c
        if k == "head":
            if p.front and p.at(6, -19) and 1.2 < p.ax < 3 or p.side and p.at(6, -18):
                return DARK
            if p.front and p.z < -19.9:
                return DARK if p.y > 4.9 and p.ax < 1 else p.fur(*belly)
            if p.z < -18.2:
                return rgb("1b1a1b") if p.up and p.z < -19 and p.ax < 1 else p.fur(*belly)
            return p.fur(*coat, bias=.15)
        if k == "jaw":
            return p.fur(*belly, bias=-.2)
        if p.down or p.y < 2.2 + 1.2 * p.c:
            return p.fur(*belly)
        if spot and soft(p.x if not p.side else p.x * .3, p.y, p.z, 1.5, 23) > .63:
            return p.fur(spot, spot) * (.92 + .16 * p.r)
        return p.fur(*coat, bias=(p.y - 5) * .05)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- puffin

def puffin(folder):
    a = Animal("puffin", .6)
    a.part("body", (0, 8, 0), turn=(-38, 0, 0))
    a.box((-3.5, 4, -4), (7, 7, 9))
    a.box((-2.5, 4.6, 4.5), (5, 5, 3), .1)
    a.part("head", (0, 11, -3.5), "body", (38, 0, 0))
    a.box((-3, 10, -7), (6, 6, 6), .1)
    a.part("beak", (0, 12.6, -7), "head", (6, 0, 0))
    a.box((-.5, 11.6, -9), (1, 4, 2), .35)
    a.box((-.5, 12, -11), (1, 3, 2), .15)
    a.part("jaw", (0, 11.7, -7), "head", (6, 0, 0))
    a.box((-.5, 10.8, -10), (1, 1, 3), .2)
    a.part("fish", (0, 12, -9.4), "head")
    a.box((-1, 11.4, -10), (2, 1, 2), -.1)
    for side, s in SIDES:  # three to each side, hanging down
        for i, (z, turn, long) in enumerate(((-10.4, 34, 4), (-9.4, 52, 3), (-8.5, 40, 3))):
            a.part(f"{side}_fish_{i}", (.6 * s, 12, z), "fish", (0, 0, turn * s))
            a.box((.6 * s - (0 if s > 0 else long), 11.4, z - .5), (long, 1, 1), .02)
    a.part("tail", (0, 8.4, 7), "body", (10, 0, 0))
    a.box((-1.5, 8, 6.8), (3, 1, 3), -.05)
    wings(a, 3.5, 9.6, -2, (4, 4, 5), (5, 4, 3), fold=((3.5, 5, -3), (5, 9)))
    for side, s in SIDES:
        a.part(side + "_leg", (1.6 * s, 4.4, 2.4), "body", (38, 0, 0))
        a.box((1.6 * s - .5, 2, 1.9), (1, 3, 1), .1)
        a.part(side + "_shin", (1.6 * s, 2.6, 2.4), side + "_leg")
        a.box((1.6 * s - .5, .4, 1.9), (1, 3, 1), 0)
        a.part(side + "_foot", (1.6 * s, .6, 2.4), side + "_shin")
        a.box((1.6 * s - 1.5, 0, -.6), (3, 1, 4), -.15)

    def paint(p, skin):
        k = p.part
        black, white = ("121318", "1b1d23", "25272f"), ("e9e8e4", "f4f3f0", "fdfdfb")
        orange = ("e0601a", "ec7328", "f5883d")
        dull = skin == "_winter"
        if k in ("beak", "jaw"):
            if p.z > -8 and k == "beak":
                return p.fur("4d5b70", "5b6a80") if not dull else p.fur("4a4a50", "57575e")
            if k == "beak" and -8.9 < p.z < -8 or k == "jaw" and p.z > -8:
                return p.fur("f0cf5e", "f7dd80") if not dull else p.fur("8d8268", "9b9076")
            return p.fur(*orange) if not dull else p.fur("a8623a", "b67148")
        if "fish" in k:
            if k == "fish":
                return p.fur("a9bccb", "c4d3de")
            return p.fur("4f6b85", "62809b") if p.up or p.ax > (3 if "0" in k else 2.4) else p.fur("b9cad7", "d2dee7", "e9f0f4")
        if "foot" in k or "shin" in k or "leg" in k:
            return p.fur(*orange) if not dull else p.fur("c47a48", "d08a58")
        if k == "head":
            if p.side and p.at(13, -5):
                return DARK
            if p.side and (p.at(14, -5) or p.at(12, -5)):
                return p.fur("c8381f", "d5472b") if not dull else p.fur("8b8b90", "98989d")
            cheek = p.side and p.z < -2 and 10.6 < p.y < 15 or p.front and p.ax > .9 and p.y < 15
            if cheek:
                return p.fur(*white, bias=-.2) if not dull else p.fur("8f9299", "9da0a7", "abaeb5")
            return p.fur(*black)
        if "fold" in k:
            return p.fur(*black)
        if "wing" in k:
            if p.z < .5:
                return p.fur(*black)
            return feather(p, black if not p.down else ("4a4d55", "565962"), -1, 5 if "tip" not in k else 3)
        if k == "tail":
            return p.fur(*black)
        if p.z < -2.4 and p.y > 8.6 or p.front and p.y > 9.6:
            return p.fur(*black)
        if p.up or p.side and p.y > 8.8 or p.back and p.y > 8:
            return p.fur(*black)
        return p.fur(*white)
    a.save(folder, paint, ("", "_winter"))


# ---------------------------------------------------------------- arctic hare

def hare(folder):
    a = Animal("arctic_hare", .72)
    a.part("body", (0, 7, 3))
    a.box((-3.5, 3.5, -2), (7, 8, 8), .1)
    a.part("chest", (0, 8, -1), "body")
    a.box((-3, 4.5, -6), (6, 6, 6), .05)
    a.part("head", (0, 10, -5), "chest")
    a.box((-2.5, 8, -10), (5, 5, 6), .1)
    a.box((-1.5, 8, -11.5), (3, 3, 2), .15)
    for side, s in SIDES:
        a.part(side + "_ear", (1.4 * s, 12.8, -5.5), "head", (-20, 0, 9 * s))
        a.box((1.4 * s - 1, 12.6, -6), (2, 7, 1), .05)
    a.part("tail", (0, 8.4, 9), "body", (-10, 0, 0))
    a.box((-1.5, 7, 8.6), (3, 3, 2), .1)
    legs(a, "front", 1.7, 7, -4, (2, 4, 2), (2, 4, 2), (2, 1, 3), 3, 3.5, "chest")
    legs(a, "hind", 2.8, 7, 5, (3, 6, 6), (2, 4, 2), (3, 1, 7), 3, 3.5, "body")
    snow = ("dfe3e6", "eaedef", "f4f6f7", "fdfefe")
    # The coat, the belly, the ears inside.
    coats = {
        "": (("8a7a66", "978672", "a4937f", "b2a18d"), ("dcd6cb", "e8e3da", "f3efe8"), ("c9a593", "d6b4a3")),
        "_blue": (("66707a", "727c86", "7f8993", "8c96a0"), ("c5cbd0", "d1d7dc", "dee3e7"), ("b39c9a", "c0aaa8")),
        "_winter": (snow, snow, ("e3bcb0", "eccac0")),
    }
    coats["_blue_winter"] = (("cfd6dc", "dbe1e6", "e6ebef", "f1f4f7"), snow, ("d5b7b2", "e0c5c0"))

    def paint(p, skin):
        coat, belly, pink = coats[skin]
        k = p.part
        if "ear" in k:
            if p.y > 17.4:
                return p.fur("15161a", "202126")
            return p.fur(*pink) if p.front and abs(p.ax - 1.4) < .6 else p.fur(*coat)
        if k == "head":
            if p.side and p.at(10, -9):
                return DARK
            if p.side and (p.at(11, -9) or p.at(10, -8) or p.at(10, -10)):
                return p.fur(*belly, bias=.1)
            if p.z < -11.4 and math.floor(p.y) == 10 and p.ax < 1:
                return p.fur("b98a80", "c6988e")
            return p.fur(*belly) if p.y < 9 or p.down else p.fur(*coat, bias=.08)
        if k == "tail":
            return p.fur(*belly, bias=.2)
        if "foot" in k:
            return p.fur(*belly)
        if p.down or p.y < 5.2 + p.c:
            return p.fur(*belly)
        return p.fur(*coat, bias=(p.y - 7) * .04)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- snowy owl

def snowy_owl(folder):
    a = Animal("snowy_owl", .78)
    a.part("body", (0, 9, 0), turn=(-10, 0, 0))
    a.box((-4.5, 3.6, -4), (9, 11, 8))
    a.box((-3.5, 2.6, 0), (7, 5, 5), .1)
    a.part("head", (0, 14.4, 0), "body", (10, 0, 0))
    a.box((-4, 14, -4), (8, 7, 7), .2)
    a.box((-3, 20.6, -3), (6, 1, 5), .1)
    a.box((-3.5, 14.8, -4.8), (7, 5, 1))
    a.part("beak", (0, 17, -4.8), "head", (10, 0, 0))
    a.box((-.5, 15.6, -5.6), (1, 2, 1), .05)
    a.part("tail", (0, 5, 4), "body", (-48, 0, 0))
    a.box((-2.5, 4.5, 3.4), (5, 1, 6))
    wings(a, 4.5, 12.6, -1.5, (8, 9, 9), (8, 8, 7), fold=((4.5, 3.6, -3.4), (10, 8)))
    for side, s in SIDES:
        a.part(side + "_leg", (2 * s, 4.4, 0), "body", (10, 0, 0))
        a.box((2 * s - 1.5, 1, -1.5), (3, 4, 3))
        a.part(side + "_foot", (2 * s, 1, 0), side + "_leg")
        a.box((2 * s - 1.5, 0, -2.6), (3, 1, 4), .1)

    def paint(p, skin):
        k = p.part
        white = ("e6e8ea", "f1f3f4", "fbfcfc")
        # Old males are almost pure white, females and young ones have soft flecks. Never whole rows of them: short ones, here and there.
        many = {"": .04, "_speckled": .58, "_dark": .86}[skin]
        soft_ = p.fur("a69d93", "b3aba1", "beb7ae") if skin == "_dark" else p.fur("bab3aa", "c5bfb7", "d0cbc4")
        deep = p.fur("7d746b", "8a8178", "988f86") if skin == "_dark" else p.fur("9f968c", "aaa299", "b6aea6")

        def fleck(u, v, much, plain):
            """A fleck is two pixels wide, and every second row is set off by half of one, as feathers lie."""
            u, v = math.floor(u + 40), math.floor(v + 40)
            if v % 2:
                return plain
            u += v // 2 % 2 * 2
            h = math.sin((u // 4) * 12.9898 + v * 78.233 + (p.n[0] * 3 + p.n[2]) * 5.1) * 43758.5453
            h -= math.floor(h)
            if h > many * much or u % 4 > 1:
                return plain
            return deep if u % 4 == int(h * 97) % 2 and not p.front else soft_
        if k == "beak":
            return p.fur("1a1a1e", "26262b")
        if k == "head":
            if p.front and p.z < -4.6:
                x, y = p.ax, math.floor(p.y)
                if y in (17, 18) and x > 1.5:
                    return DARK if x < 2.5 and y == 17 else rgb("f7c81e") if y == 17 else rgb("e0ab12")
                if y == 19 and x > 1.5:
                    return p.fur("8c857d", "9b948b")
                return p.fur(*white)
            return p.fur(*white) if p.front else fleck(p.z if p.side else p.x, p.y if not p.up else p.z, .55, p.fur(*white))
        if "leg" in k or "foot" in k:
            return p.fur("17171a", "e4e6e8") if "foot" in k and p.z < -2.4 else p.fur(*white)
        if "wing" in k or k == "tail":
            c = feather(p, white, -.5 if "wing" in k else 3, (8 if "tip" not in k else 7) if "wing" in k else 9)
            if c is None or p.down:
                return c
            return fleck(p.x, p.z, .9, c)
        # Most on the back, few on the breast.
        across, down = (p.z, p.y) if p.side else (p.x, p.z) if p.up or p.down else (p.x, p.y)
        return fleck(across, down, .42 if p.front else 1.0, p.fur(*white))
    a.save(folder, paint, ("", "_speckled", "_dark"))


# ---------------------------------------------------------------- crocodile

def crocodile(folder):
    # The back, the sides, the bands, and the belly.
    coats = {
        "": (("3f4a2e", "4a5636", "566340", "62704a"), ("5b6642", "68744d", "768258"), "2c3420", ("b9b184", "c7bf93", "d5cda3")),
        "_dark": (("25292a", "2d3233", "363c3c", "404746"), ("373e3b", "424a46", "4d5651"), "16191a", ("8f8d76", "9d9b83", "aba991")),
        "_sandy": (("86744c", "948258", "a29065", "b09e73"), ("9f8e64", "ad9c71", "bbaa80"), "5d4e30", ("d8cca4", "e3d8b3", "eee4c3")),
        "_white": (("e4ddd0", "ece6da", "f4efe5", "fbf8f1"), ("ece4d8", "f3ede2", "faf6ee"), "cfc3b2", ("f2e4d8", "f8ede3", "fdf6ef")),
    }
    for name in ("crocodile", "crocodile_young"):
        young = name != "crocodile"
        a = Animal(name, .32 if young else 1.02)
        a.part("body", (0, 6, 2))
        a.box((-6, 2, -3), (12, 7, 11), .1)
        a.part("chest", (0, 6, -3), "body")
        a.box((-5.5, 2.3, -11), (11, 6, 9), .05)
        a.part("neck", (0, 5.6, -10.5), "chest")
        a.box((-4.5, 2.6, -15), (9, 5, 6), .05)
        a.part("head", (0, 5.4, -14.5), "neck")
        a.box((-4, 4.4, -20), (8, 3, 6), .15)
        long = 6 if young else 11
        a.box((-2.5, 4.4, -20 - long), (5, 2, long), .1)
        if not young:
            a.box((-2, 6, -31.2), (4, 1, 3), .05)  # the nose
        a.part("jaw", (0, 4.2, -15), "head")
        a.box((-3.5, 2.6, -20), (7, 2, 5), .05)
        a.box((-2, 2.8, -19.6 - long), (4, 1, long), .2)
        for side, s in SIDES:
            a.part(side + "_eye", (2.4 * s, 7, -18), "head")
            a.box((2.4 * s - 1, 6.8, -19.2), (2, 2, 2), .05)
            # Teeth to both sides of the snout, drawn on thin sheets.
            a.part(side + "_teeth", (2.7 * s, 4.5, -20), "head")
            a.box((2.62 * s, 3, -20 - long + .5), (0, 2, long - 1))
            a.part(side + "_low_teeth", (2.3 * s, 3.9, -20), "jaw")
            a.box((2.35 * s, 3.6, -19.4 - long + .5), (0, 2, long - 2))
        parent = "body"
        for i, (w, h, d) in enumerate(((9, 6, 8), (7, 5, 8), (5, 5, 8), (3, 5, 8), (2, 4, 8))):
            z = 7.6 + i * 7.4
            a.part(f"tail_{i}", (0, 5.4 - i * .5, z), parent)
            a.box((-w / 2, 5.6 - i * .45 - h / 2, z - .4), (w, h, d), .02)
            parent = f"tail_{i}"
            for s in (1, -1) if i < 2 else (0,):  # two rows of scutes that run into one
                a.box((s * (1.6 - i * .5) - .5, 5.6 - i * .45 + h / 2, z + .2), (1, 2 if i > 1 else 1, 7), -.05)
        at = a.parts
        for part, z0, n, top in (("body", -2.6, 10, 9), ("chest", -10.4, 7, 8.3), ("neck", -14.4, 3, 7.6)):
            a.parts.append(a.parts.pop(next(i for i, p in enumerate(at) if p["name"] == part)))
            for x in ((-3.6, -1.3, 1.3, 3.6) if part != "neck" else (-1.5, 1.5)):
                a.box((x - .5, top, z0), (1, 1, n), -.02)
        order = ["body", "chest", "neck", "head"]
        a.parts.sort(key=lambda p: order.index(p["name"]) if p["name"] in order else 9)
        legs(a, "front", 6.6, 5.6, -7.6, (3, 4, 4), (3, 3, 3), (4, 1, 5), 2.6, 2.4, "chest")
        legs(a, "hind", 6.8, 5.8, 5, (4, 5, 5), (3, 3, 3), (4, 1, 6), 2.8, 2.4, "body")

        def paint(p, skin):
            back, sides, band, belly = coats[skin]
            k = p.part
            if "teeth" in k:
                u, v = math.floor(p.z * 1 + 60), p.y - (3 if "low" not in k else 3.6)
                up = v if "low" in k else 2 - v
                return rgb("efe8d2") if u % 2 == ("low" in k) and up < (1.9 if u % 4 < 2 else 1) else None
            if "eye" in k:
                if p.side and math.floor(p.y - .8) == 7 and p.z < -17.9 and p.z > -19.3:
                    return rgb("c9a326") if p.z > -18.3 else DARK
                return p.fur(*back)
            if k == "jaw":
                return p.fur("d99a8a", "e3a898") if p.up else p.fur(*belly)
            if k == "head":
                if p.down:
                    return p.fur("d99a8a", "e3a898")
                if p.up and p.z < -30 and not young and 0 < p.ax - .8 < 1 and math.floor(p.z) == -31:
                    return DARK
                return p.fur(*back, bias=.08) if (math.floor(p.x * 1.01) + math.floor(p.z)) % 3 else p.fur(*back, bias=-.14)
            if p.down or p.y < 3.4 + p.c and "front" not in k and "hind" not in k:
                return p.fur(*belly)
            if "foot" in k and p.front:
                return rgb("cfc8b0") if math.floor(p.x * 1 + 40) % 2 else p.fur(*sides)
            # Scales in rows, and dark bands over the back and the tail.
            row = math.floor(p.z + 60) % 2 == 0
            z = p.z + 1.4 * soft(p.x, p.y, p.z, 2.5, 4)
            bands = (6, 2.4) if "tail" in k else (7, 2)
            if (z + 70) % bands[0] < bands[1] and ("tail" in k or "body" in k or "chest" in k):
                return p.fur(band, band) * (1.02 + .22 * p.r + (.25 if young else 0)) if not young or p.y < 8 else p.fur(*back)
            c = p.fur(*(back if p.up or p.y > 6.4 else sides), bias=.1 if row else -.1)
            return c * (1.12 if young else 1)
        a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- otter

def otter(folder):
    a = Animal("otter", .68)
    a.part("body", (0, 7, 2))
    a.box((-3, 4, -2), (6, 6, 9), .15)
    a.part("chest", (0, 7, -2), "body")
    a.box((-2.5, 4.2, -9), (5, 6, 8), .15)
    a.part("neck", (0, 7.6, -8), "chest", (-16, 0, 0))
    a.box((-2.5, 5.2, -12), (5, 5, 5), .05)
    a.part("head", (0, 8, -11.4), "neck", (16, 0, 0))
    a.box((-3, 6, -16), (6, 5, 5), .05)
    a.box((-2, 6, -18), (4, 3, 2), .15)
    a.part("jaw", (0, 6.4, -14), "head")
    a.box((-1.5, 5.3, -17.6), (3, 1, 4), .1)
    for side, s in SIDES:
        a.part(side + "_ear", (2.7 * s, 10.4, -12.4), "head")
        a.box((2.7 * s - .5, 9.8, -13), (1, 2, 1), .1)
        a.part(side + "_whiskers", (1.9 * s, 7, -17), "head", (0, 24 * s, 0))
        a.box((1.9 * s - (0 if s > 0 else 2), 6, -17), (2, 2, 0))
    parent = "body"
    for i, (w, z) in enumerate(((4, 6.5), (3, 11), (2, 15.5))):
        a.part(f"tail_{i}", (0, 7.2, z), parent, (-16 if i == 0 else 6, 0, 0))
        a.box((-w / 2, 7.2 - w / 2, z - .5), (w, w, 6), .15 - .05 * i)
        parent = f"tail_{i}"
    a.part("fish", (0, 6.3, -17.6), "head")
    a.box((-4, 5.3, -18.4), (7, 2, 1), .1)
    a.box((3, 4.9, -17.9), (2, 3, 0))
    legs(a, "front", 2.2, 6, -6.4, (2, 4, 3), (2, 3, 2), (3, 1, 3), 2.8, 2.6, "chest")
    legs(a, "hind", 2.6, 6.2, 4.4, (3, 4, 4), (2, 3, 2), (3, 1, 4), 2.9, 2.7, "body")
    coats = {
        "": (("4a3222", "573c2a", "644733", "72533d"), ("b79f83", "c6af94", "d4bfa5")),
        "_dark": (("2a1f19", "342720", "3f3028", "4a3a31"), ("8b7764", "9b8774", "ab9885")),
        "_silver": (("7a7169", "89807a", "98908a", "a7a09a"), ("cfc8be", "dbd5cc", "e7e2da")),
        "_pup": (("6a5848", "776454", "857262", "938071"), ("b5a694", "c3b5a4", "d1c5b5")),
    }

    def paint(p, skin):
        coat, belly = coats[skin]
        k = p.part
        if "whiskers" in k:
            return rgb("b9ab97") if (math.floor(p.x * 2) + math.floor(p.y)) % 2 == 0 else None
        if k == "fish":
            if p.x > 3.6 and p.n[2] and (p.y < 5.9 and p.x > 4) != (p.y > 6.9 and p.x > 4) or p.x < 3.1:
                return DARK if p.x < -3 and p.r > .5 and p.front else p.fur("7d98ab", "98b1c1") if p.y > 6.3 else p.fur("cfdbe2", "e4ecf0")
            return p.fur("6d889b", "7d98ab")
        if k == "head":
            if p.side and p.at(9, -15) or p.front and p.z > -16.3 and math.floor(p.y) == 9 and p.ax > 2:
                return DARK
            if p.z < -18 and p.y > 7.7 and p.ax < 1.1 or p.up and p.z < -17.2 and p.ax < 1:
                return rgb("1c1614")
            return p.fur(*belly) if p.y < 7.4 + .8 * p.c and p.z < -12 or p.down else p.fur(*coat, bias=.06)
        if k == "jaw":
            return p.fur(*belly)
        if "foot" in k:
            return p.fur(*coat, bias=-.3)
        if "tail" in k:
            return p.fur(*coat, bias=-.05)
        if "neck" in k or "chest" in k:
            return p.fur(*belly) if p.down or p.y < 5.6 + p.c or p.front else p.fur(*coat)
        return p.fur(*belly, bias=-.2) if p.down else p.fur(*coat, bias=(p.y - 7) * .04)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- beaver

def beaver(folder):
    a = Animal("beaver", .78)
    a.part("body", (0, 7, 2), turn=(7, 0, 0))
    a.box((-5, 2, -3), (10, 10, 11), .1)
    a.box((-4, 2.6, 7), (8, 8, 3), .1)
    a.part("chest", (0, 7, -2), "body")
    a.box((-4.5, 2.4, -8), (9, 8, 7), .05)
    a.part("head", (0, 8, -7), "chest", (-7, 0, 0))
    a.box((-3.5, 5, -13), (7, 7, 7), .1)
    a.box((-2.5, 5, -15.5), (5, 4, 3), .1)
    a.part("teeth", (0, 5.4, -15), "head")
    a.box((-1, 3.4, -15.6), (2, 3, 1), -.15)
    a.part("jaw", (0, 5.4, -11.5), "head")
    a.box((-2, 3.8, -14.4), (4, 2, 4), -.1)
    for side, s in SIDES:
        a.part(side + "_ear", (3 * s, 11.6, -8.4), "head", (0, 0, 24 * s))
        a.box((3 * s - 1, 11, -9), (2, 2, 1), .05)
        a.part(side + "_whiskers", (2.4 * s, 6.4, -14.6), "head", (0, 24 * s, 0))
        a.box((2.4 * s - (0 if s > 0 else 2), 5.4, -14.6), (2, 2, 0))
    a.part("tail", (0, 4.4, 9.4), "body", (-12, 0, 0))
    a.box((-2, 3.2, 9), (4, 2, 3), .1)
    a.part("tail_flat", (0, 4, 11.6), "tail", (6, 0, 0))
    a.box((-3.5, 3.4, 11.4), (7, 1, 9), .05)
    a.box((-2.5, 3.4, 20.3), (5, 1, 2), 0)
    a.part("stick", (0, 4.8, -16), "head")
    a.box((-9, 4.2, -16.6), (18, 1, 1), .15)
    a.box((5, 4.9, -16.4), (1, 3, 1), -.1)
    a.box((-7, 4.9, -16.4), (3, 2, 0))
    legs(a, "front", 3, 5, -5.4, (2, 3, 3), (2, 3, 2), (2, 1, 3), 2.2, 2.2, "chest")
    legs(a, "hind", 4, 5.4, 4.6, (3, 5, 6), (2, 3, 3), (4, 1, 6), 2.5, 2.3, "body")
    coats = {
        "": (("4e3321", "5c3e29", "6b4a32", "7a573c"), ("7f6650", "8e745d", "9d836b")),
        "_dark": (("231a16", "2d221d", "372b25", "42342d"), ("4b3e37", "584a42", "65564e")),
        "_golden": (("8a5a2b", "9a6834", "aa763e", "ba864b"), ("b08a5f", "bf9a6f", "ceaa80")),
    }

    def paint(p, skin):
        coat, belly = coats[skin]
        k = p.part
        if "whiskers" in k:
            return rgb("a3917a") if (math.floor(p.x * 2) + math.floor(p.y)) % 2 == 0 else None
        if k == "teeth":
            return p.fur("dd7a22", "e88b32")
        if k == "stick":
            if p.y > 6 and p.n[2] and p.x < -4 and p.r > .3 or p.x < -4 and p.y > 5.6:
                return p.fur("5f8f3a", "73a548")
            return p.fur("e3cf9f", "efdcb0") if p.ax > 8.7 else p.fur("6a4f35", "7a5d40")
        if "tail_flat" in k or k == "tail" and p.z > 10.6:
            # A net of scales.
            return p.fur("2b2725", "34302d", "3e3936") * (1.25 if (math.floor(p.x + 40) + math.floor(p.z)) % 2 else .92)
        if "foot" in k:
            return p.fur("2a2422", "35302d")
        if k == "head":
            if p.side and p.at(9, -12):
                return DARK
            if p.z < -15.4 and p.y > 7.4 and p.ax < 1.6:
                return rgb("1d1716")
            return p.fur(*belly) if p.z < -13 and p.y < 7.6 or p.down else p.fur(*coat, bias=.08)
        if k == "jaw":
            return p.fur(*belly, bias=-.2)
        if p.down or p.y < 3.4 + p.c:
            return p.fur(*belly, bias=-.1)
        return p.fur(*coat, bias=(p.y - 7) * .03)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- ducks

def ducks(folder):
    brown, pale = ("6b5138", "7d6045", "8f7254", "a08365"), ("c9b594", "d7c5a6", "e4d5b9")
    for name in ("duck", "mandarin", "duckling"):
        small = name == "duckling"
        a = Animal(name, .3 if small else .56)
        a.part("body", (0, 7, 0))
        a.box((-4, 3, -6), (8, 7, 11), .05)
        a.box((-3, 3.6, -7.5), (6, 6, 3), .05)
        a.box((-3, 4.5, 4), (6, 5, 4), .05)
        a.part("tail", (0, 8.6, 7), "body", (14, 0, 0))
        a.box((-2.5, 7.8, 6.6), (5, 1, 4))
        if name == "duck":
            a.part("curl", (0, 9, 8), "tail", (50, 0, 0))
            a.box((-.5, 8.6, 7.6), (1, 1, 2), -.1)
        a.part("neck", (0, 9, -5.5), "body", (4, 0, 0))
        a.box((-2, 8, -7.5), (4, 2 if small else 5, 4), .05)
        y = 10 if small else 13
        a.part("head", (0, y, -5.5), "neck", (-4, 0, 0))
        a.box((-2.5, y - .5, -8.5), (5, 5, 5), .1)
        a.part("beak", (0, y + 1, -8.3), "head")
        a.box((-1.5, y + .6, -11.5), (3, 1, 3 if small else 4), .1)
        a.part("jaw", (0, y + .4, -8.3), "head")
        a.box((-1, y - .3, -11.2), (2, 1, 3), 0)
        if name == "mandarin":
            a.part("crest", (0, y + 4, -5), "head", (-24, 0, 0))
            a.box((-1.5, y + 2, -5), (3, 3, 5), .1)
            a.box((-1, y + .6, -2), (2, 3, 3), 0)
            for side, s in SIDES:  # the sails on its back, and the whiskers of orange feathers
                a.part(side + "_sail", (2.6 * s, 9.6, 3), "body", (-12, 0, 8 * s))
                a.box((2.6 * s - .5, 9.4, 1.6), (1, 4, 3), -.1)
                a.part(side + "_beard", (2.5 * s, y + .8, -6.4), "head", (16, 10 * s, 0))
                a.box((2.5 * s - .5, y - 2.4, -7), (1, 4, 4), .05)
        wings(a, 4, 8.6, -4, (6, 6, 6) if not small else (3, 3, 3), (6, 6, 5) if not small else (3, 3, 2), fold=((4, 4, -4.6), (5, 11 if not small else 7)))
        for side, s in SIDES:
            a.part(side + "_leg", (2 * s, 4, .6), "body")
            a.box((2 * s - 1, 2, -.4), (2, 2, 2), -.1)
            a.part(side + "_shin", (2 * s, 2.4, .6), side + "_leg")
            a.box((2 * s - .5, .4, .1), (1, 2, 1), .05)
            a.part(side + "_foot", (2 * s, .4, .6), side + "_shin")
            a.box((2 * s - 1.5, 0, -2.4), (3, 1, 4), -.1)

        def paint(p, skin, name=name, y=y):
            k = p.part
            hen = "hen" in skin
            up = p.y - y
            if small:
                dark, light = {"": (("5b4a2c", "695735", "77643f"), ("e9cf62", "f2dc78", "f9e78f")), "_mandarin": (("5d5148", "6c5f55", "7a6d62"), ("dccdb4", "e7dac4", "f1e7d5")), "_teal": (("4b4033", "594d3e", "675a49"), ("d6bf8a", "e2cd9b", "ecdaad"))}[skin]
                if k in ("beak", "jaw"):
                    return p.fur("5d5a55", "6b6862")
                if "leg" in k or "shin" in k or "foot" in k:
                    return p.fur("6e6248", "7c6f54")
                if k == "head":
                    if p.side and p.at(y + 2, -8):
                        return DARK
                    return p.fur(*dark) if p.y > y + 3 or p.side and math.floor(p.y) == y + 2 and p.z > -8 or p.back else p.fur(*light)
                if "fold" in k or "wing" in k:
                    return p.fur(*(light if p.z > .5 and p.r > .4 else dark))
                return p.fur(*(dark if p.up or p.y > 8 and p.z > -5 else light))
            mandarin, teal = "mandarin" in name or "mandarin" in skin, "teal" in skin
            if "leg" in k or "shin" in k or "foot" in k:
                if "leg" in k and p.y > 2.6:
                    return p.fur(*pale)
                return p.fur("e0762a", "ec8838") if not teal else p.fur("6b6a66", "787772")
            if k in ("beak", "jaw"):
                if mandarin and not hen:
                    return p.fur("c9353a", "d6484a") if p.z > -12 else rgb("f0e3d6")
                if hen:
                    return p.fur("c77f3a", "d28d48") if not mandarin and p.ax > .9 else p.fur("6f655a", "7c7267")
                return p.fur("3b3d42", "474a50") if teal else p.fur("d8c03a", "e4ce4c")
            if "sail" in k:
                return p.fur("e88a2c", "f29c42") if p.y < 12.6 else p.fur("f4ead8", "faf3e6")
            if "beard" in k:
                return p.fur("c96a24", "db7c30", "e88f45") if (math.floor(p.y) + math.floor(p.z)) % 2 else p.fur("e59a55", "efac6b")
            if k == "crest":
                return p.fur("2d5b4a", "3a6e58") if p.y < y + 2.6 else p.fur("9c3f24", "b04e2e") if p.z < -1.6 else p.fur("2b3f63", "36507a")
            fine = lambda c, d: p.fur(*c) if (math.floor(p.x * 2) + math.floor(p.y * 1.01) * 2 + math.floor(p.z * 2)) % 3 else p.fur(*d)
            speck = lambda: p.fur(*brown) if (math.floor(p.z + 40) + 2 * math.floor(p.y + p.x + 40)) % 3 else p.fur("4a3626", "56412f")
            if k == "head" or "neck" in k:
                eye = k == "head" and p.side and p.at(y + 2, -8)
                if eye:
                    return DARK
                if hen:
                    if mandarin:
                        if k == "head" and p.side and (up > 1 and up < 4 and p.z < -6.6 or math.floor(up) == 2 and p.z > -7):
                            return p.fur("efebe4", "faf7f2")
                        return p.fur("77777a", "858588", "939396")
                    if k == "head" and p.side and math.floor(up) == 2:
                        return p.fur("4a3626", "56412f")
                    if k == "head" and (p.up or up > 3.6):
                        return p.fur("5b4531", "6a523b")
                    return p.fur("b79b74", "c5aa83", "d3b993") if k == "head" else speck()
                if mandarin:
                    if k != "head":
                        return p.fur("a8542a", "ba6435") if p.y > 10 else p.fur("4b2a5c", "5a3570")
                    if p.up and p.ax < 1.6 or p.front and up > 3 and p.ax < 1.6:
                        return p.fur("3c6d4f", "4a7f5e") if p.z < -5.4 else p.fur("9c3f24", "b04e2e")
                    return p.fur("f0e9db", "f8f3e9") if up > 1.6 else p.fur("dd8a44", "e99b58")
                if teal:
                    if k == "head" and p.side and -7.6 < p.z and up > .8 and up < 3.6:
                        return p.fur("1f7d6b", "2a937e", "36a890")
                    return p.fur("7c3d22", "8d482a", "9d5533")
                if "neck" in k and p.y < 9.4 + .2:
                    return p.fur("f0eee8", "faf8f4")
                return p.fur("0f4a30", "15603e", "1d774e", "2b8c6a")
            if k == "curl":
                return p.fur("15181b", "1e2226") if not hen else None
            if "fold" in k:
                if p.y < 5.9 and 1 < p.z < 4.6:
                    return p.fur("2b4ea8", "3b63c4") if not teal else p.fur("1f8a5c", "2fa570")
                if p.y < 5.9 and .2 < p.z <= 1 or p.y < 5.9 and 4.6 <= p.z < 5.3:
                    return rgb("f2efe8")
                if hen or mandarin:
                    return speck() if not mandarin else p.fur("5a5046", "685d52") if hen else p.fur("4d4038", "5b4d44")
                return p.fur("8d8a86", "9b9894") if p.z < 3 else p.fur("5e5750", "6b645c")
            if "wing" in k:
                shine = ("2b4ea8", "3b63c4") if not teal else ("1f8a5c", "2fa570")
                if p.z < -2:
                    return p.fur("8f8a83", "9d9891") if not hen else p.fur("86705a", "947d66")
                if "mid" in k and p.z < .4 and p.up:
                    return p.fur(*shine)
                return feather(p, ("7a726a", "89817a") if p.up else ("d8d3cb", "e4e0d9"), -3, 6 if "tip" not in k else 5)
            if k == "tail":
                return p.fur("efece5", "f9f7f2") if not hen and not mandarin and p.ax > 1 else speck() if hen else p.fur("3a3430", "47403b")
            if hen:
                if mandarin:
                    return p.fur("efebe4", "faf7f2") if p.down or p.y < 4.4 else p.fur("efe8da", "f6f1e6") if (math.floor(p.z + 40) + math.floor(p.y) * 2) % 4 == 0 and p.z < 2 else p.fur("7b6f60", "897c6c")
                return p.fur(*pale) if p.down else speck()
            if mandarin:
                if p.front or p.z < -5.4:
                    return p.fur("4b2a5c", "5a3570", "6a4283")
                if p.side and -5.4 < p.z < -3.8:
                    return rgb("f6f2ea") if math.floor(p.z * 1.01) % 2 else rgb("16161a")
                if p.down or p.y < 4.6:
                    return p.fur("efebe4", "faf7f2")
                return p.fur("d79a56", "e3aa69") if p.side else p.fur("4d4038", "5b4d44")
            if p.z > 5.4:
                return p.fur("15181b", "1e2226") if not teal else p.fur("d8b75c", "e5c670")
            if p.z < -5.2:
                return p.fur("5e2f1f", "6d3826", "7c432f") if not teal else fine(pale, ("7c6a4e", "8a775a"))
            if p.up:
                return p.fur("837b72", "918980")
            return fine(("b9b8b6", "c7c6c4", "d3d2d0"), ("9a9997", "a8a7a5"))
        a.save(folder, paint, {"duck": ("", "_hen", "_teal", "_teal_hen", "_mandarin_hen"), "mandarin": ("",), "duckling": ("", "_mandarin", "_teal")}[name])


# ---------------------------------------------------------------- swan

def swan(folder):
    coats = {
        "": (("e6e6e6", "f1f1f0", "fafaf9", "ffffff"), None, ("e8782c", "f28a3c")),
        "_black": (("17171a", "1f1f23", "28282d", "323238"), None, ("c42a2e", "d33c3c")),
        "_necked": (("e6e6e6", "f1f1f0", "fafaf9", "ffffff"), ("141416", "1c1c1f", "252529"), ("56606b", "636d78")),
    }
    for name in ("swan", "cygnet"):
        small = name == "cygnet"
        a = Animal(name, .44 if small else 1.0)
        a.part("body", (0, 9, 0))
        a.box((-5, 4, -8), (10, 9, 14), .1)
        a.box((-4, 5, -10), (8, 7, 3), .1)
        a.box((-4, 6, 5), (8, 6, 5), .1)
        a.part("tail", (0, 10.6, 9), "body", (12, 0, 0))
        a.box((-3, 9.6, 8.6), (6, 2, 5), -.05)
        up = 3 if small else 6
        a.part("neck", (0, 11, -8.5), "body", (26, 0, 0))
        a.box((-2, 9.5, -10.5), (4, up + 2, 4), .1)
        a.part("neck_mid", (0, 11 + up, -8.5), "neck", (-30, 0, 0))
        a.box((-1.5, 10.5 + up, -10), (3, up + 1, 3), .2)
        a.part("neck_top", (0, 11 + 2 * up, -8.5), "neck_mid", (-10, 0, 0))
        a.box((-1.5, 10.6 + 2 * up, -10), (3, up, 3), .05)
        y = 10.5 + 3 * up
        a.part("head", (0, y, -8.5), "neck_top", (22, 0, 0))
        a.box((-2, y - 1, -12), (4, 4, 6), .05)
        a.part("beak", (0, y, -12), "head", (8, 0, 0))
        a.box((-1.5, y - .6, -16), (3, 2, 4), -.05)
        a.box((-.5, y + 1.3, -13), (1, 1, 2), .05)
        a.part("jaw", (0, y - .4, -12), "head", (8, 0, 0))
        a.box((-1, y - 1.5, -15.6), (2, 1, 4), 0)
        wings(a, 5, 11.6, -5, (12, 12, 11) if not small else (5, 5, 5), (11, 10, 9) if not small else (4, 4, 4), fold=((5, 6, -6.4), (7, 16 if not small else 10)))
        for side, s in SIDES:
            a.part(side + "_leg", (2.4 * s, 5.4, 1.4), "body")
            a.box((2.4 * s - 1, 3, .4), (2, 3, 2), 0)
            a.part(side + "_shin", (2.4 * s, 3.2, 1.4), side + "_leg")
            a.box((2.4 * s - .5, .5, .9), (1, 3, 1), .15)
            a.part(side + "_foot", (2.4 * s, .5, 1.4), side + "_shin")
            a.box((2.4 * s - 2, 0, -2), (4, 1, 5), -.1)

        def paint(p, skin):
            k = p.part
            coat, neck, beak = coats[skin]
            if small:
                coat, neck, beak = (("a9a49c", "b7b2aa", "c5c0b8", "d2cec7"), None, ("4a4a4e", "57575c")) if skin == "" else (("c8c3bb", "d5d0c9", "e0dcd6"), None, ("4a4a4e", "57575c"))
            if k in ("beak", "jaw"):
                if skin == "_black" and not small:
                    return rgb("f6ece6") if -15.4 < p.z < -14.6 else p.fur(*beak)
                if skin == "_necked" and p.y > y + 1.2 and not small:
                    return p.fur("d2333a", "df4a4c")
                if p.y > y + 1.2 or p.z > -12.8 or p.z < -15.6:
                    return p.fur("1a1a1d", "242428")
                return p.fur(*beak)
            if "leg" in k or "shin" in k or "foot" in k:
                return p.fur(*coat) if "leg" in k and p.y > 4 else p.fur("232326", "2e2e32")
            if k == "head":
                if p.side and p.at(math.floor(y) + 1, -11):
                    return DARK if skin != "_black" or small else rgb("c8323a")
                if not neck and not small and skin == "" and p.side and p.z < -10.8 and p.y < y + 1.4:
                    return rgb("1a1a1d")
                if neck and p.side and math.floor(p.y) == math.floor(y) + 1 and p.z > -10:
                    return rgb("f4f4f4")
                return p.fur(*(neck or coat))
            if "neck" in k:
                return p.fur(*(neck if neck and p.y > 11.5 else coat))
            if "fold" in k:
                if skin == "_black" and p.z > 5.5 and p.y < 9:
                    return p.fur("e8e6e2", "f4f2ef")
                return p.fur(*coat, bias=-.2 if (math.floor(p.z + 40) + math.floor(p.y / 2)) % 4 == 0 else .1)
            if "wing" in k:
                tip = ("e8e6e2", "f4f2ef") if skin == "_black" else coat
                return p.fur(*coat) if p.z < -3 else feather(p, tip if "tip" in k or "mid" in k and p.z > 1.5 else coat, -4, {"wing": 11, "mid": 10, "tip": 9}[k.split("_")[-1]] if not small else 4)
            return p.fur(*coat, bias=(p.y - 9) * .02)
        a.save(folder, paint, list(coats) if not small else ("", "_black"))


# ---------------------------------------------------------------- heron

def heron(folder):
    a = Animal("heron", .86)
    a.part("body", (0, 18, 0), turn=(-24, 0, 0))
    a.box((-3, 14.5, -6), (6, 7, 9))
    a.box((-2.5, 15.2, 2), (5, 5, 5), .05)
    a.part("tail", (0, 18, 6.5), "body", (-4, 0, 0))
    a.box((-2, 17, 6), (4, 1, 5))
    a.part("neck", (0, 19.5, -5), "body", (64, 0, 0))
    a.box((-1.5, 18.5, -6.5), (3, 7, 3), .12)
    a.part("neck_mid", (0, 25, -5), "neck", (-68, 0, 0))
    a.box((-1, 24.2, -6), (2, 7, 2), .3)
    a.part("neck_top", (0, 30.6, -5), "neck_mid", (22, 0, 0))
    a.box((-1, 30, -6), (2, 6, 2), .22)
    a.part("plumes", (0, 20, -6), "neck", (40, 0, 0))
    a.box((-1.5, 14, -6.6), (3, 6, 0))
    a.part("head", (0, 35.4, -5), "neck_top", (6, 0, 0))
    a.box((-1.5, 34.6, -8.5), (3, 3, 5), .02)
    a.part("crest", (0, 37, -4), "head", (-14, 0, 0))
    a.box((-.5, 36.6, -4), (1, 0, 6))
    a.part("beak", (0, 35.9, -8), "head")
    a.box((-.5, 35.6, -17), (1, 1, 9), .15)
    a.part("jaw", (0, 35.4, -8), "head")
    a.box((-.5, 34.7, -16.4), (1, 1, 9), 0)
    a.part("fish", (0, 35.4, -15.5), "head")
    a.box((-3.5, 34.4, -16), (6, 2, 1), .05)
    a.box((2.5, 34, -15.5), (2, 3, 0))
    wings(a, 3, 20, -4, (9, 10, 10), (9, 9, 8), fold=((3, 14.6, -5), (7, 13)))
    for side, s in SIDES:
        a.part(side + "_leg", (1.6 * s, 15, 1), "body", (24, 0, 0))
        a.box((1.6 * s - 1, 12, 0), (2, 4, 2), 0)
        a.box((1.6 * s - .5, 7.6, .5), (1, 5, 1), .05)
        a.part(side + "_shin", (1.6 * s, 8, 1), side + "_leg")
        a.box((1.6 * s - .5, .5, .5), (1, 8, 1))
        a.part(side + "_foot", (1.6 * s, .5, 1), side + "_shin")
        a.box((1.6 * s - 1.5, 0, -2.4), (3, 1, 5), -.2)
    white = ("e9e8e5", "f3f2ef", "fbfaf8", "ffffff")
    # The back, the neck, the crown, the long feathers, the beak, and the legs.
    coats = {
        "": (("7d8892", "8a959f", "97a2ac", "a5b0b9"), ("d9dadb", "e5e6e6", "f0f0f0"), ("15171b", "1f2227"), ("2c3138", "383e46"), ("d59a33", "e0aa47"), ("8b7a55", "998863")),
        "_egret": (white, white, white[:2], white, ("e0b02c", "ebbf42"), ("1f2022", "2a2b2e")),
        "_purple": (("5b5a69", "686777", "757486", "828195"), ("9a5232", "aa6040", "b96f4f"), ("1a1820", "24222b"), ("3b3a48", "474656"), ("c98f35", "d69f48"), ("b08a3c", "be994c")),
    }

    def paint(p, skin):
        k = p.part
        back, neck, crown, long, beak, feet = coats[skin]
        if k == "fish":
            return p.fur("6d889b", "7d98ab") if p.y > 35.4 or p.x > 2.6 else p.fur("cfdbe2", "e4ecf0")
        if k in ("beak", "jaw"):
            return p.fur(*beak)
        if "shin" in k or "foot" in k or "leg" in k and p.y < 12:
            return p.fur(*feet)
        if "leg" in k:
            return p.fur(*(neck if not skin else back))
        if k == "crest":
            return p.fur(*crown)
        if k == "plumes":
            return p.fur(*(neck if skin != "" else back), bias=.2) if math.floor(p.x + 40) % 2 or p.y > 16 else None
        if k == "head":
            if p.side and p.at(36, -8):
                return rgb("e6c232") if p.r < 2 and p.z < -7.5 and False else DARK
            return p.fur(*crown) if (p.side and math.floor(p.y) == 36 and p.z > -7 or p.y > 37 and p.ax > .5) and skin != "_white" else p.fur(*neck)
        if "neck" in k:
            if not skin and p.front and p.r > .72:  # soft flecks, no bars
                return p.fur("9aa0a6", "aeb3b8")
            if skin == "_purple" and (p.back or p.front and p.r > .7):
                return p.fur("5d3a33", "6c463b")
            return p.fur(*neck)
        if "fold" in k:
            return p.fur(*(long if p.z > 5 or p.y < 16.2 else back), bias=-.15 if math.floor(p.z + 40) % 3 == 0 else .05)
        if "wing" in k:
            c = 9 if "tip" not in k else 8
            return p.fur(*back) if p.z < -2 else feather(p, long if "tip" in k or p.z > 1 else back, -3, c)
        if p.down or p.front or p.y < 15.6:
            return p.fur(*(neck if skin != "_purple" else back))
        return p.fur(*back)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- kingfisher

def kingfisher(folder):
    a = Animal("kingfisher", .36)
    a.part("body", (0, 7, 0), turn=(-34, 0, 0))
    a.box((-3, 4, -4), (6, 6, 8), .1)
    a.part("head", (0, 9.6, -3.5), "body", (34, 0, 0))
    a.box((-3, 8, -7), (6, 6, 6), .1)
    a.part("crest", (0, 13.4, -2), "head", (-30, 0, 0))
    a.box((-2, 11.6, -2), (4, 3, 2), 0)
    a.part("beak", (0, 10.4, -7), "head")
    a.box((-.5, 10, -14), (1, 1, 7), .25)
    a.part("jaw", (0, 9.8, -7), "head")
    a.box((-.5, 9, -13.4), (1, 1, 7), .1)
    a.part("fish", (0, 9.8, -12.4), "head")
    a.box((-3, 9, -13), (5, 2, 1), 0)
    a.box((2, 8.6, -12.5), (2, 3, 0))
    a.part("tail", (0, 7.6, 3.6), "body", (14, 0, 0))
    a.box((-1.5, 7, 3.4), (3, 1, 4))
    wings(a, 3, 8.8, -2.4, (4, 4, 4), (5, 5, 4), fold=((3, 4.6, -3.4), (5, 9)))
    for side, s in SIDES:
        a.part(side + "_leg", (1.4 * s, 3.4, 1.6), "body", (34, 0, 0))
        a.box((1.4 * s - .5, 1.8, 1.1), (1, 2, 1), .1)
        a.part(side + "_shin", (1.4 * s, 2, 1.6), side + "_leg")
        a.box((1.4 * s - .5, .4, 1.1), (1, 2, 1), -.05)
        a.part(side + "_foot", (1.4 * s, .5, 1.6), side + "_shin")
        a.box((1.4 * s - 1, 0, -.6), (2, 1, 3), -.15)
    blue, sky, rust, white = ("0f6fb0", "1780c4", "2392d6", "36a6e6"), ("3cc3ea", "56d3f4", "74e0fa"), ("d0691d", "df7a2a", "ec8d3d"), ("ecebe6", "f6f5f2", "fefdfb")
    # The back, the line down the back, the breast, the cheek.
    coats = {"": (blue, sky, rust, rust), "_belted": (("4c6075", "586d83", "657b92", "738aa1"), ("4c6075", "586d83"), white, ("4c6075", "586d83", "657b92")), "_ruddy": (("b4512a", "c46036", "d27044", "df8155"), ("8fb6e8", "a5c8f2"), ("e0a05a", "eab06c", "f2c081"), ("cf6b3c", "db7c4c"))}

    def paint(p, skin):
        k = p.part
        back, line, breast, cheek = coats[skin]
        if k == "fish":
            return p.fur("6d889b", "7d98ab") if p.y > 10 or p.x > 2 else p.fur("cfdbe2", "e4ecf0")
        if k in ("beak", "jaw"):
            return p.fur("d8402c", "e4553c") if skin == "_ruddy" else p.fur("1b1c20", "26272c") if k == "beak" or skin else p.fur("c9542e", "d5653c")
        if "leg" in k or "shin" in k or "foot" in k:
            return p.fur("d8482c", "e25b3c") if skin != "_belted" else p.fur("3a3a3e", "47474b")
        if k == "crest":
            return p.fur(*back) if skin == "_belted" or p.r > .3 else p.fur(*line)
        if k == "head":
            if p.side and p.at(11, -6):
                return DARK
            if p.side and skin == "_belted":
                return p.fur(*white) if p.y < 10 or p.at(11, -7) else p.fur(*back)
            if p.side and 9.6 < p.y < 12 and p.z > -5:
                return p.fur(*cheek) if p.z < -3 else p.fur(*white)
            if p.y < 10 or p.down:
                return p.fur(*white) if p.y < 9.6 else p.fur(*(back if skin != "_ruddy" else breast))
            if not skin and p.r > .66:
                return p.fur(*line)
            return p.fur(*back)
        if "fold" in k:
            return p.fur(*back, bias=-.25) if p.y < 6 or (math.floor(p.z + 40) * 3 + math.floor(p.y)) % 5 or p.r < .35 else p.fur(*(line if skin != "_belted" else white))
        if "wing" in k:
            return p.fur(*back) if p.z < -.4 else feather(p, back if p.up else breast, -1.4, 5 if "tip" not in k else 4)
        if k == "tail":
            return p.fur(*back)
        if p.up:
            return p.fur(*(line if p.ax < 1.2 else back))
        if skin == "_belted" and p.z < -1 and p.z > -3 or skin == "_belted" and p.front and p.y > 7.5 and p.y < 9:
            return p.fur("4c6075", "586d83")
        if p.y > 8.6 and p.side:
            return p.fur(*back)
        return p.fur(*breast)
    a.save(folder, paint, list(coats))


# ---------------------------------------------------------------- Minecraft's own animals, made new

def nest(folder):
    """The nest of the storks, a wide bowl of branches."""
    a = Animal("stork_nest", 1.0)
    a.part("bowl", (0, 0, 0))
    a.box((-12, 0, -12), (24, 3, 24))
    for i in range(3):
        for k in range(12):
            t = 2 * math.pi * (k + i / 3) / 12
            r = 11.5 + .8 * i
            a.part(f"twig_{i}_{k}", (math.sin(t) * r, 2.2 + i * 1.3 + .5 * (k % 2), math.cos(t) * r), "bowl", (8 * math.sin(k * 5), math.degrees(t) + 14 * math.sin(k * 3 + i), 9 * math.cos(k * 7 + i)))
            x, y, z = a.pivots[a.parts[-1]["name"]]
            a.box((x - 4.5, y - .5, z - .5), (9, 1, 1), .12)

    def paint(p, skin):
        if p.part == "bowl" and p.up and math.hypot(p.x, p.z) < 8.5 + p.c:
            return p.fur("b89a5e", "c7aa6c", "d6bb7e", "a88a50")
        return p.fur("4e3a24", "5f482e", "6f5638", "806545", "8d7353")
    a.save(folder, paint)


# --- Not in the game yet: the cow, to compare with Minecraft's. ---

def cow(folder):
    """As large as Minecraft's cow, so that pens and farms fit it."""
    a = Animal("cow", 1.0)
    a.part("body", (0, 16, 0))
    a.part("chest", (0, 17, -1), "body")
    a.box((-5, 11, -8), (10, 11, 9))
    a.box((-4, 21.4, -8), (8, 1, 9), .15)
    a.part("rump", (0, 17, 0), "body")
    a.box((-6, 11, 0), (12, 11, 7), .1)
    a.box((-5, 12, 6), (10, 10, 4), .2)
    a.part("udder", (0, 11, 5), "rump")
    a.box((-2.5, 9.4, 2.5), (5, 2, 5))
    for x in (-1.5, .5):
        a.box((x, 8.6, 3.4), (1, 1, 1), -.1)
        a.box((x, 8.6, 5.6), (1, 1, 1), -.1)
    a.part("tail", (0, 21.5, 10), "rump", (10, 0, 0))
    a.box((-.5, 14.5, 9.8), (1, 7, 1), .1)
    a.part("tail_tip", (0, 14.5, 10.3), "tail")
    a.box((-1, 10.5, 9.8), (2, 4, 1), .2)
    a.part("neck", (0, 19, -7), "chest", (-6, 0, 0))
    a.box((-3, 14, -11), (6, 8, 6), .1)
    a.box((-1, 12, -10), (2, 3, 6), .05)
    a.part("head", (0, 21, -10), "neck", (12, 0, 0))
    a.box((-3.5, 17.5, -15), (7, 6, 6), .1)
    a.box((-2.5, 16.5, -18.5), (5, 5, 4), .2)
    a.box((-2, 23.2, -14), (4, 1, 4), .1)
    a.part("jaw", (0, 17, -13.5), "head")
    a.box((-2, 15.5, -18), (4, 2, 5), .05)
    for side, s in SIDES:
        a.part(side + "_ear", (3.5 * s, 22, -10.5), "head", (0, -18 * s, 12 * s))
        a.box((3.5 * s - (0 if s > 0 else 4), 20.8, -11), (4, 2, 1), .1)
        a.part(side + "_horn", (2.8 * s, 23.3, -11.5), "head", (0, 0, 50 * s))
        a.box((2.8 * s - .5, 23, -12), (1, 3, 1), .15)
        a.part(side + "_horn_tip", (2.8 * s, 26, -11.5), side + "_horn", (22, 0, -48 * s))
        a.box((2.8 * s - .5, 25.8, -12), (1, 3, 1), -.1)
    legs(a, "front", 3.2, 12.5, -5, (3, 7, 4), (3, 6, 3), (3, 2, 4), 5.6, 5.9, "chest", (4, 8, 6, 3, 0))
    legs(a, "hind", 3.7, 13, 6.5, (3, 7, 4), (3, 6, 3), (3, 2, 4), 6, 6.2, "rump", (4, 10, 7, 4, .3))

    def paint(p, skin):
        k = p.part
        brown, dark, white = ("5a3a24", "66442b", "724e33", "7f5a3c"), ("3a2517", "442c1c", "4f3422"), ("d8cfc1", "e7e0d4", "f4efe6")
        pink = ("c98f86", "d8a198", "e4b3aa")
        if "horn" in k:
            return p.fur("cfc3a8", "ded4bb") if "tip" not in k or p.y < 27.5 else p.fur("5b5146", "6b6053")
        if k.endswith("foot"):
            return p.fur("2b241f", "3a312a")
        if k == "udder":
            return p.fur(*pink)
        if k == "jaw":
            return p.fur(*pink) if p.z < -16 else p.fur(*white)
        if k == "head":
            if p.z < -14.9 and p.y < 21.8:
                if p.front and math.floor(p.y) == 19 and 1 < p.ax < 2.2:
                    return rgb("5b332f")
                return p.fur(*pink) if p.z < -16.6 else p.fur(*white)
            if p.side and math.floor(p.y) == 20 and math.floor(p.z) in (-14, -13):
                return DARK if math.floor(p.z) == -14 else rgb("2b1b12")
            if p.side and math.floor(p.y) == 21 and math.floor(p.z) in (-14, -13):
                return p.fur(*dark)
            if (p.front or p.up) and p.ax < 1.6 - .3 * p.c:
                return p.fur(*white)
            return p.fur(*brown)
        if "ear" in k:
            return p.fur(*pink) if p.front and 4.2 < p.ax < 6.6 and p.y > 21.5 else p.fur(*dark)
        if k == "tail_tip":
            return p.fur(*dark, bias=-.1)
        if ("front" in k or "hind" in k) and p.y < 12:
            return p.fur(*(white if p.y < 3 + 3.5 * p.c else brown), bias=(p.y - 9) * .03)
        patch = soft(p.x if not p.side else p.x * .4, p.y, p.z, 5.2, 11)
        if (patch > .56 and p.z > -6 and (k in ("chest", "rump") or "haunch" in k and p.y > 11)) or p.down:
            return p.fur(*white)
        return p.fur(*brown, bias=(p.y - 17) * .03)
    a.save(folder, paint)


if __name__ == "__main__":
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    for f in (deer, bear, squirrel, hedgehog, songbirds, goose, owl, stork, nest, cow, moose, penguins, seal, puffin, hare, snowy_owl, crocodile, otter, beaver, ducks, swan, heron, kingfisher):
        f(out)
    import sea
    import warm
    import woods
    for f in sea.ALL + warm.ALL + woods.ALL:
        f(out)
