#!/usr/bin/env python3
"""Makes the hatched dragons round: the shape of build_dragon.py (assets/livingseasons/dragon/model.json) with its skin from
sculpt.py, and the textures of all seven kinds in the colors of paint.py.

Run from anywhere: python3 tools/dragon/build_hatched.py [--look folder]
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import build_dragon as bd
import build_species as bs
import paint
import sculpt
import species_paint as sp

EYE = (-5.0, -0.5, 1.5)
FINERY = ("swept", "crown", "antler", "ram", "fin", "tail_spade", "tail_spikes", "tail_fan")
SHEETS = ("sail1", "sail2", "sail3", "fin", "fan", "spade")


def make():
    bd.BONES.clear()
    bd.shape()
    spec = dict(eye=EYE, scale=1)
    form = sculpt.sculpt("hatched", spec)
    bd.SIZE, bd.HEIGHT = 256, 512
    spots = bd.layout()
    form.places()
    bd.HEIGHT = math.ceil(max(c["uv"][1] + bd.used(c)[1] + bd.used(c)[3] for b in bd.BONES for c in b["cubes"]) / 16) * 16
    sp.HEAD[:] = bd.flat("head")
    spec["form"] = form
    return spec, spots


def hexed(colors):
    return ["%02x%02x%02x" % c for c in colors]


def painter(kind):
    k = paint.KINDS[kind]
    coat = dict(hide=hexed(k["hide"]), eye=k["eye"])

    def draw(skin, face, x, y, z, i, j, w, h, bone):
        s = sp.Skin(np.zeros((*x.shape, 3)))
        if skin == "eyeball":
            s.color[:] = sp.rgb(coat["hide"])[0]
            sp.eye(s, coat, "east", y, z, (EYE[0], EYE[1], EYE[2] * 1.05), "galewing")
            return s
        sheet = skin in SHEETS
        for at in np.ndindex(x.shape):
            here = (i[at] - 0.5, j[at] - 0.5, w, h) if sheet else (math.floor(i[at]), math.floor(j[at]), round(w), round(h))
            color, light = paint.paint(kind, skin, face, (x[at], y[at], z[at]), here, bone)
            if color is None:
                s.keep[at] = False
                continue
            s.color[at] = color
            if light:
                s.glow[at], s.shine[at] = light[:3], light[3] / 255
        if sculpt.SQUARE and bone == "head" and skin == "hide" and face in ("east", "west"):
            sp.eye(s, coat, "east", y, z, EYE, "galewing")
        return s
    return draw


def textures(spec, spots, kind):
    plain, glow = (np.zeros((bd.HEIGHT * bs.FINE, bd.SIZE * bs.FINE, 4), dtype=np.uint8) for _ in range(2))
    draw, put = painter(kind), bs.putter(plain, glow)
    for group in spots:
        b, _, c = group[0]
        if "quads" in c:
            for _, _, one in group:
                spec["form"].paint(one, draw, put)
            continue
        at = bd.flat(b["name"])
        for face, place, flip, p, i, j, w, h in bs.texels(c):
            s = draw(c["skin"], face, *(q + o for q, o in zip(p, at)), i, j, w, h, b["name"])
            for k in ("color", "glow", "shine", "keep"):
                setattr(s, k, getattr(s, k)[flip])
            put(place, s, s.keep, 1, None)
    return plain, glow


def look(spec, spots, folder):
    stand = {f"neck{n}": {"rot": (r, 0, 0)} for n, r in enumerate((-0.55, -0.45, -0.05, 0.35, 0.45), 1)} | {"head": {"rot": (0.28, 0, 0)}}
    fly = {k: {"rot": v} for k, v in __import__("species_shapes").both(__import__("species_shapes").spread).items()}
    sheet = Image.new("RGB", (1800, 1920))
    for n, kind in enumerate(paint.KINDS):
        k = paint.KINDS[kind]
        keep = (k["horns"], "tail_" + k["tail"])
        plain, glow = textures(spec, spots, kind)
        without = tuple(f for f in FINERY if f not in keep)
        hide = lambda pose, *a, **b: bs.view(plain, glow, pose, *a, form=spec["form"], without=without, **b)
        if n == 0:
            at = bd.chain(stand)["head"][1]
            sheet.paste(hide(stand, 50, 8, (900, 640), zoom=15, middle=(at[0], at[1], at[2] - 5)), (0, 0))
            sheet.paste(hide(stand | fly, 30, 28, (900, 640)), (900, 0))
        sheet.paste(hide(stand, 62, 14, (450, 640)) if n else hide(stand, 62, 14, (450, 640)), (450 * (n % 4), 640 + 640 * (n // 4)))
    sheet.save(Path(folder) / "hatched.png")


def build():
    spec, spots = make()
    if "--look" in sys.argv:
        return look(spec, spots, sys.argv[sys.argv.index("--look") + 1])
    write_shape(spec["form"], "model")
    for kind in paint.KINDS:
        for picture, end in zip(textures(spec, spots, kind), ("", "_glow")):
            Image.fromarray(picture).save(bd.RES / f"textures/entity/dragon/{kind}{end}.png", optimize=True)


def write_shape(form, name):
    """The bones with what is still flat or square, and the round skin."""
    round_ones = [(b, b["cubes"]) for b in bd.BONES]
    for b, cubes in round_ones:
        b["cubes"] = [c for c in cubes if "quads" not in c]
    bd.write_shape(f"dragon/{name}.json")
    for b, cubes in round_ones:
        b["cubes"] = cubes
    form.write(name, [bd.SIZE, bd.HEIGHT])


if __name__ == "__main__":
    build()
