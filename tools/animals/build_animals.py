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
        b = {"from": [round(start[0] - o[0], 3), round(o[1] - start[1] - size[1], 3), round(start[2] - o[2], 3)], "size": list(size)}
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
    for name in ("stag", "hind", "fawn"):
        stag = name == "stag"
        a = Animal(name, {"stag": 1.1, "hind": .95, "fawn": .58}[name])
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
        if stag:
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
                a.part(side + "_bez", (1.5 * s, 39, -9.5), side + "_beam", (62, 0, 12 * s))
                a.box((1.5 * s - .5, 39, -10), (1, 4, 1))
                for i, (x, z, n) in enumerate(((34, 22, 4), (-26, 10, 5), (6, -34, 4))):
                    a.part(f"{side}_crown_{i}", (1.5 * s, 44, -9.5), side + "_beam", (x, 0, z * s))
                    a.box((1.5 * s - .5, 44, -10), (1, n, 1), -.03 * i)
        legs(a, "front", 2.6, 15, -8, (2, 8, 3), (2, 8, 2), (2, 2, 3), 6.6, 7.4, "chest", (3, 8, 5, 2, 0))
        legs(a, "hind", 2.6, 15.5, 7.6, (2, 8, 4), (2, 8, 2), (2, 2, 3), 7, 7.8, "rump", (4, 10, 7, 3, 0))

        def paint(p, skin):
            winter = skin == "_winter"
            coat = ("5f5247", "6b5d50", "77685a", "837365") if winter else ("7a4224", "874a28", "95552f", "a16138")
            dark = ("463a31", "4f4238", "594b40") if winter else ("53301d", "5e3722", "683f28")
            pale = ("bda98b", "cbb89a", "d8c7ab")
            k = p.part
            if "antler" in k or "beam" in k or "crown" in k or "brow" in k or "bez" in k:
                h = p.y if "crown" in k else 0
                return p.fur("e3d3b2", "efe3c8") if h > 46 or ("brow" in k and p.y > 36) or ("bez" in k and p.y > 41) else p.fur("6e573d", "7d6547", "8e7553")
            if k.endswith("foot"):
                return p.fur("1f1814", "2a211b")
            if k.endswith("ear"):
                return p.fur(*pale) if p.front and abs(p.ax - 2.2) < .6 and p.y < 34 else p.fur(*(dark if p.y > 34 else coat))
            if k in ("head", "jaw"):
                if k == "jaw" or (p.z < -13 and p.y < 28):
                    return p.fur(*pale)
                if p.z < -17:
                    return DARK if p.y > 28 else p.fur(*pale)
                if p.side and p.at(29, -12):
                    return DARK
                if p.side and p.at(30, -12):
                    return p.fur("2c1d14")
                if p.side and p.at(29, -13):
                    return p.fur(*pale)
                return p.fur(*(dark if p.up and p.ax < 1 else coat))
            if "hind_haunch" in k and p.back and p.y > 13:
                return p.fur("e6d6b8", "f1e5cb", "f8efdb")
            if k in ("chest", "rump") and p.y < 14 and p.c < .5:
                return p.fur("a87a52", "b88a62")
            if "front" in k or "hind" in k:
                return p.fur(*(dark if p.y < 5.5 + 5 * p.c else coat), bias=-.12 if p.y < 10 else 0)
            if k == "tail":
                return p.fur("f0e6d2", "fbf5e8") if p.back is False and p.front else p.fur(*coat, bias=-.2)
            if k == "rump" and p.back and p.y > 14.5 and p.ax < 3.6 or (k == "rump" and p.z > 9.6 and 15 < p.y < 21 and p.side):
                return p.fur("e6d6b8", "f1e5cb", "f8efdb")
            if p.down:
                return p.fur(*pale)
            if name == "fawn" and k in ("chest", "rump") and p.y > 14 and rnd(int(p.y // 2), int((p.z + 40) // 2), 3 if p.x > 0 else 4) > .55 and int(p.y) % 2 and int(p.z + 40) % 2:
                return rgb("f3e6cc")
            if "neck" in k:
                return p.fur(*(dark if stag and p.y < 25 else coat), bias=.15 if p.up else 0)
            if p.up and p.ax < 1:
                return p.fur(*dark)
            return p.fur(*coat, bias=(p.y - 17) * .03)
        a.save(folder, paint, ("", "_winter"))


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

    def paint(p, skin):
        coat, dark = ("4a2e1c", "553622", "613f28", "6e4930"), ("2f1d13", "382317", "42291b")
        light = ("7b563a", "886143", "946d4c")
        k = p.part
        if k.endswith("foot"):
            return p.fur("cbb89a", "e0d0b4") if p.front and int(p.x + 20) % 2 and p.y < 1.1 else p.fur("241610", "2c1b13")
        if k in ("head", "jaw"):
            if p.z < -27.5 and p.y > 16.9 and k == "head":
                return p.fur("0f0b0a", "1c1614")
            if k == "jaw" and p.up:
                return p.fur("8c3b38", "a04843")
            if p.z < -23 and k == "head":
                return p.fur(*light, bias=.1 if p.up else 0)
            if k == "jaw":
                return p.fur(*light, bias=-.3)
            if p.front and math.floor(p.y) == 18 and math.floor(p.ax) in (2, 3):
                return p.fur(*dark, bias=-.3) if skin == "_asleep" else DARK if p.ax < 3 else rgb("d9c7a8")
            if p.front and math.floor(p.y) == 19 and 1.9 < p.ax < 4.1:
                return p.fur(*dark)
            return p.fur(*coat, bias=.12)
        if k.endswith("ear"):
            return p.fur("2a1a11", "35211a") if p.front and p.y < 23 and abs(p.ax - 3.8) < 1 else p.fur(*coat)
        if "front" in k or "hind" in k:
            return p.fur(*(coat if p.y > 6 + 6 * p.c else dark), bias=(p.y - 9) * .04)
        if p.up and p.y > 22:
            return p.fur(*light, bias=.1)
        return p.fur(*coat, bias=(p.y - 15) * .035)
    a.save(folder, paint, ("", "_asleep"))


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

    def paint(p, skin):
        coat = ("a3481c", "b35321", "c26029", "cf6f34") if skin == "" else ("76655c", "857369", "938177", "a34f28")
        pale = ("eadfcd", "f5ecdd", "fffaf0")
        k = p.part
        if k == "nut":
            return p.fur("4f3518", "5f4220") if p.y > 1.1 else p.fur("8a5a2b", "a06c36")
        if k == "head":
            if p.side and p.at(8, -9):
                return DARK
            if p.side and p.at(9, -9):
                return p.fur("2a1710")
            if p.side and (p.at(8, -8) or p.at(8, -10) or p.at(10, -9)):
                return p.fur("e2c4a0")
            if p.z < -11.9 and math.floor(p.y) == 8 and p.ax < 1:
                return DARK
            if p.y < 7.4 or (p.z < -10 and p.y < 8):
                return p.fur(*pale)
            return p.fur(*coat)
        if "ear" in k:
            return p.fur("6e2c12", "7d3516") if p.y > 12.6 else p.fur(*coat)
        if "tail" in k:
            return p.fur("c9672f", "d97e42", "e6955a") if p.side and p.r > .62 else p.fur(*coat, bias=.12 if p.up else -.06)
        if "foot" in k:
            return p.fur("7a3a1c", "8a4522")
        if p.down or (k == "chest" and p.front) or (k in ("chest", "body") and p.y < 3.6 + p.c):
            return p.fur(*pale)
        return p.fur(*coat, bias=(p.y - 6) * .05)
    a.save(folder, paint, ("", "_winter"))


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

    def paint(p, skin):
        k = p.part
        face = ("a98a68", "b89a76", "c7aa87")
        if k == "head":
            if p.side and p.at(4, -8) or p.side and p.at(5, -8):
                return DARK
            if p.z < -11:
                return DARK
            if p.z < -8 and (p.up or p.y > 4.6):
                return p.fur("6b523c", "7a5f47")
            return p.fur(*face, bias=.1)
        if "ear" in k:
            return p.fur("8a6c50", "977859")
        if "foot" in k or "low" in k:
            return p.fur("7a5a42", "87664c")
        if "spine" in k:
            z = p.z - pivots[k][2]
            return p.fur("efe2c2", "f7eed6") if z > 1 else p.fur("8d7050", "a08360") if z > 0 else p.fur("33251c", "443327")
        if k in ("coat", "ball"):
            return p.fur("2a1e17", "35271d", "433226", "56412f")
        return p.fur(*face, bias=-.2)
    a.save(folder, paint)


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
    }
    for name, l in looks.items():
        fork = name == "swallow"
        a = Animal(name, .42)
        a.part("body", (0, 8, 0), turn=(-18, 0, 0))
        a.box((-3, 4, -4), (6, 7, 8))
        a.box((-2, 5, 3.5), (4, 5, 3), .1)
        a.part("head", (0, 10.5, -2.5), "body", (18, 0, 0))
        a.box((-2.5, 9.5, -6), (5, 5, 5), .2)
        a.part("beak", (0, 11.5, -6), "head")
        a.box((-.5, 11, -8), (1, 1, 2), .1)
        a.part("tail", (0, 8.6, 6), "body", (6, 0, 0))
        a.box((-1.5, 8, 5.5), (3, 1, 7), -.05)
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

        def paint(p, skin, l=l, name=name):
            k = p.part
            if k == "beak":
                return rgb(l["beak"])
            if "leg" in k or "foot" in k:
                return p.fur("4a3a30", "57453a")
            if k == "head":
                if p.side and p.at(12, -5):
                    return DARK
                if l["face"] == "breast":
                    return p.fur(*l["breast"]) if p.z < -3.6 and p.y < 13.6 else p.fur(*l["back"])
                if l["face"] == "white":
                    if p.up or p.y > 13.5:
                        return p.fur("2f69a8", "3b7abb") if p.ax < 1.9 and p.z > -5.4 else p.fur("f2f4f4")
                    if math.floor(p.y) == 12 or (p.y < 10.5) or (p.front and p.ax < 1 and p.y < 12):
                        return p.fur("1d2c4a", "26385c")
                    return p.fur("eceeee", "fafafa")
                if l["face"] == "red":
                    return p.fur("a8361f", "b84428") if p.z < -3.4 and p.y < 12 or (p.front and p.y > 13.4) else p.fur(*l["back"])
                return p.fur("0f1014", "191b21") if p.y > 12.6 or p.z < -5 else p.fur(*(l["breast"] if p.z < -2 else l["back"]))
            if "wing" in k or "fold" in k:
                if name == "robin" or name == "swallow" or "fold" not in k:
                    return feather(p, l["wing"], -1, 4) if abs(p.n[1]) > .5 and p.z > -.5 and "fold" not in k else p.fur(*l["wing"], bias=.25 if p.y > 8.5 else -.1)
                return rgb("eef0ee") if math.floor(p.y) == 8 and p.z < 2 else p.fur(*l["wing"])
            if "tail" in k or "fork" in k:
                return p.fur(*l["wing"])
            if p.up or p.y > 9.3 and not p.front:
                return p.fur(*l["back"])
            if p.front or p.y < 9.3 and p.z < -.5 and not p.down:
                return p.fur(*(l["breast"] if p.y > 5.2 else l["belly"]))
            if name in ("blue_tit", "bullfinch") and p.z < 2:
                return p.fur(*l["breast"])
            return p.fur(*(l["belly"] if p.y < 7.5 else l["back"]))
        a.save(folder, paint)


def goose(folder):
    for name, col in (("goose", None),):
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
            coat, dark, pale = ("7c7064", "887c6f", "95897b"), ("4c443d", "574e46", "635950"), ("d6cfc4", "e6e0d6", "f3efe7")
            if k in ("beak", "jaw"):
                return p.fur("e58a2e", "ef9a3f") if p.z > -14.8 else p.fur("f3d9b8")
            if "leg" in k or "shin" in k or "foot" in k:
                return p.fur("dd8a5c", "e79a6c") if "leg" not in k else p.fur(*coat)
            if k == "head":
                return DARK if p.side and p.at(24, -11) else p.fur(*coat, bias=-.1)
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
            return p.fur(*(pale if p.y < 7.2 else coat), bias=(p.y - 10) * .02)
        a.save(folder, paint)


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

    def paint(p, skin):
        k = p.part
        gold, white = ("c08a45", "cc9852", "d8a662", "e2b474"), ("ece5d8", "f6f1e8", "fffdf8")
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
                return p.fur(*white)
            return rgb("8d8680") if grey and not p.front else p.fur(*gold)
        if "foot" in k:
            return p.fur("3d332d", "b09a86") if p.z > -2 else p.fur("2a221d")
        if "leg" in k:
            return p.fur(*white)
        if "fold" in k:
            return p.fur("8f8781", "9d958e") if grey or p.r < .12 else p.fur(*gold, bias=-.12 if int(p.z + 40) % 3 == 0 else .1)
        if "wing" in k or k == "tail":
            if p.down:
                return feather(p, white, -.5 if "wing" in k else 3, 8 if "tip" not in k else 7)
            c = feather(p, gold, -.5 if "wing" in k else 3, (8 if "tip" not in k else 7) if "wing" in k else 9)
            return c if c is None or int(p.z + 40) % 3 else c * .78
        if p.back or p.up or (p.side and p.z > 1):
            return rgb("8d8680") if grey else p.fur(*gold)
        return rgb("a98455") if p.r > .95 else p.fur(*white)
    a.save(folder, paint)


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
        if k in ("beak", "jaw") or "shin" in k or "foot" in k or ("leg" in k and p.y < 11):
            return p.fur(*red)
        if k == "head":
            if p.side and p.at(31, -8):
                return DARK
            return p.fur("2a2523") if p.side and p.at(31, -9) else p.fur(*white)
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
    a.save(folder, paint)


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
    for f in (deer, bear, squirrel, hedgehog, songbirds, goose, owl, stork, nest, cow):
        f(out)
