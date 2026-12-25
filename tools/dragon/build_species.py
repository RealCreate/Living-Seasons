#!/usr/bin/env python3
"""Makes the wild dragons: their shapes with their resting poses (assets/livingseasons/dragon/<species>.json) and their textures.

Run from anywhere: python3 tools/dragon/build_species.py [names] [--look folder]
Needs Pillow and numpy. Everything is drawn by these files (species_shapes.py, species_paint.py); there is no other source
for the pictures. With --look it also draws a few views of each, to judge them without starting the game.

Textures have two pixels to a unit of the model. Every coat has a plain picture and one of what glows; the mossback has
one more pair for its garden, in each season.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import build_dragon as bd
import species_paint as sp
from species_shapes import SPECIES

FINE = 2
SADDLED = "--saddled" in sys.argv
GARDEN = ("moss", "leaf", "vine", "cap", "stem", "plant0", "plant1", "plant2")
# Folded wings: how deep the three sails still are.
NARROW = (0.5, 0.35, 0.45)
SHARED = {"tooth", "claw", "horntip", "whisker", "vine", "stone", "feeler"}


def texels(c):
    """For every face of a box: its name, its place in the picture, and where each of its pixels lies on the bone."""
    for name, a, b, cc, ua, va, ub, vb in bd.face_quads(c):
        nu, nv = round(abs(ub - ua) * FINE), round(abs(vb - va) * FINE)
        fu, fv = np.meshgrid((np.arange(nu) + 0.5) / nu, (np.arange(nv) + 0.5) / nv)
        p = [b[k] + (a[k] - b[k]) * fu + (cc[k] - b[k]) * fv for k in range(3)]
        flip = (slice(None, None, 1 if vb > va else -1), slice(None, None, 1 if ub > ua else -1))
        place = (slice(round(min(va, vb) * FINE), round(max(va, vb) * FINE)), slice(round(min(ua, ub) * FINE), round(max(ua, ub) * FINE)))
        i, j = fu * nu / FINE, fv * nv / FINE
        face = bd.SEEN.get(name, name)
        if c["faces"] in (["up"], ["east"]):
            # Sheets are painted from the bone that they grow from: i along the bone or to the back, j away from it.
            lo = c["at"]
            i, j = (np.abs(p[0] - (lo[0] + c["size"][0] if c["mirror"] else lo[0])), p[2] - lo[2]) if c["faces"] == ["up"] else (p[2] - lo[2], p[1] - lo[1])
        yield face, place, flip, p, i, j, nu / FINE, nv / FINE


def make(name):
    bd.BONES.clear()
    bd.SHARED = SHARED
    spec = SPECIES[name]()
    bd.SIZE, spec["scale"] = spec["size"]
    bd.HEIGHT = 512
    spots = bd.layout()
    high = max(c["uv"][1] + bd.used(c)[1] + bd.used(c)[3] for b in bd.BONES for c in b["cubes"])
    bd.HEIGHT = math.ceil(high / 16) * 16
    sp.HEAD[:] = bd.flat("head")
    return spec, spots


def textures(name, spec, spots, coat, season="summer", garden=None):
    """garden: only the garden (True), only the rest (False), or all of it."""
    high, wide = bd.HEIGHT * FINE, bd.SIZE * FINE
    plain, glow = (np.zeros((high, wide, 4), dtype=np.uint8) for _ in range(2))
    for group in spots:
        b, _, c = group[0]
        if garden is not None and (c["skin"] in GARDEN) != garden:
            continue
        at = bd.flat(b["name"])
        for face, place, flip, p, i, j, w, h in texels(c):
            p = [q + o for q, o in zip(p, at)]
            s = sp.paint(name, coat, season, c["skin"], face, *p, i, j, w, h, b["name"], spec)
            for picture, color, alpha in ((plain, s.color, s.keep * 1.0), (glow, s.glow, s.shine)):
                pixels = np.concatenate([np.clip(color, 0, 255), np.round(255 * alpha)[..., None]], -1).astype(np.uint8)
                picture[place] = (pixels * (s.keep & (alpha > 0.08))[..., None])[flip]
    return plain, glow


# --- Poses ---

def tidy(v):
    return int(v) if float(v).is_integer() else round(float(v), 4)


def standing(spec):
    """The resting pose with the legs bent so that the feet are on the ground, as SpeciesModel does it."""
    pose = {k: {"rot": v} for k, v in spec["stand"].items()}
    for n, narrow in zip((1, 2, 3), NARROW):
        for side in ("left", "right"):
            pose[f"sail{n}_{side}"] = {"scale": (1, 1, narrow)}
    by = {b["name"]: b for b in bd.BONES}
    body = by["body"]
    lean = pose.get("body", {"rot": (0, 0, 0)})["rot"][0]
    for upper, lower, foot, knee, z in (("arm", "forearm", "hand", 1, spec["hip"][0]), ("thigh", "shin", "foot", -1, spec["hip"][1])):
        for side in ("left", "right"):
            u, l, f = (by.get(f"{n}_{side}") for n in (upper, lower, foot))
            if not f:
                continue
            uy, uz = u["pivot"][1], u["pivot"][2]
            hy = body["pivot"][1] + uy * math.cos(lean) - uz * math.sin(lean)
            hz = uy * math.sin(lean) + uz * math.cos(lean)
            a, b = l["pivot"][1], f["pivot"][1]
            ty, tz = 24 - ankle(f) - hy, z - hz
            far = min(max(math.hypot(ty, tz), abs(a - b) + 0.1), a + b - 0.05)
            line = math.atan2(tz, ty)
            first = line + knee * math.acos((a * a + far * far - b * b) / (2 * a * far))
            second = line - knee * math.acos((b * b + far * far - a * a) / (2 * b * far))
            pose[f"{upper}_{side}"] = {"rot": (first - lean, 0, 0)}
            pose[f"{lower}_{side}"] = {"rot": (second - first, 0, 0)}
            pose[f"{foot}_{side}"] = {"rot": (-second, 0, 0)}
    return pose


def ankle(foot):
    """The height of the ankle over the sole."""
    c = foot["cubes"][0]
    return c["at"][1] + c["size"][1]


def write(name, spec):
    bones = []
    for b in bd.BONES:
        entry = {"name": b["name"]}
        if b["parent"]:
            entry["parent"] = b["parent"]
        entry["pivot"] = [tidy(v) for v in b["pivot"]]
        if any(b["rot"]):
            entry["turn"] = [tidy(v) for v in b["rot"]]
        entry["boxes"] = []
        for c in b["cubes"]:
            cube = {"at": [tidy(v) for v in c["at"]], "size": c["size"], "uv": c["uv"]}
            if c["faces"]:
                cube["face"] = c["faces"][0]
            if c["mirror"]:
                cube["mirror"] = True
            entry["boxes"].append(cube)
        bones.append(json.dumps(entry))
    poses = {k: {n: [tidy(v) for v in rot] for n, rot in spec[k].items()} for k in ("stand", "fly") if k in spec}
    path = bd.RES / f"dragon/{name}.json"
    path.write_text('{\n"size": [%d, %d],\n"feet": %s,\n"poses": %s,\n"bones": [\n%s\n]\n}\n' % (bd.SIZE, bd.HEIGHT, json.dumps(spec["hip"]), json.dumps(poses), ",\n".join(bones)))


# --- A look at it, without the game ---

def view(plain, glow, pose, turn, tilt, size=(900, 640), zoom=None, back=(146, 182, 224), middle=None):
    a = glow[..., 3:] / 255
    seen = plain[..., :3] * 0.92 * (1 - a) + glow[..., :3] * a
    solid = plain[..., 3] > 0
    frames = bd.chain(pose)
    points, dyes = [], []
    for b in bd.BONES:
        m, o = frames[b["name"]]
        if b["name"] == "saddle" and not SADDLED:
            continue
        for c in b["cubes"]:
            for face, place, flip, p, *_ in texels(c):
                keep = solid[place][flip]
                q = np.stack([v[keep] for v in p], -1) @ np.array(m).T + np.array(o)
                points.append(q)
                dyes.append(np.maximum(seen[place][flip][keep] * {"top": 1, "belly": 0.6, "north": 0.88, "south": 0.8}.get(face, 0.78), (seen * a)[place][flip][keep]))
    p, col = np.concatenate(points), np.concatenate(dyes)
    if middle is None:
        middle = (p.min(0) + p.max(0)) / 2
    p = p - np.array(middle)
    a, e = math.radians(turn), math.radians(tilt)
    right = np.array([math.cos(a), 0, math.sin(a)])
    to = np.array([math.sin(a) * math.cos(e), -math.sin(e), -math.cos(a) * math.cos(e)])
    up = np.cross(to, right)
    if up[1] > 0:
        up = -up
    x, y, depth = p @ right, -(p @ up), p @ to
    if zoom is None:
        zoom = 0.92 * min(size[0] / (np.ptp(x) + 1), size[1] / (np.ptp(y) + 1))
        x, y = x - (x.min() + x.max()) / 2, y - (y.min() + y.max()) / 2
    order = np.argsort(depth)
    X, Y = np.round(x[order] * zoom + size[0] / 2).astype(int), np.round(y[order] * zoom + size[1] / 2).astype(int)
    col = np.clip(col[order], 0, 255).astype(np.uint8)
    picture = np.full((size[1], size[0], 3), back, dtype=np.uint8)
    flat = np.full(size[0] * size[1], -1, dtype=np.int64)
    r = int(math.ceil(zoom / FINE / 2 + 0.2))
    n = np.arange(len(X))
    for dx in range(-r, r + 1):
        for dy in range(-r, r + 1):
            xx, yy = X + dx, Y + dy
            ok = (xx >= 0) & (xx < size[0]) & (yy >= 0) & (yy < size[1])
            np.maximum.at(flat, (yy * size[0] + xx)[ok], n[ok])
    hit = flat >= 0
    picture.reshape(-1, 3)[hit] = col[flat[hit]]
    return Image.fromarray(picture)


def look(name, spec, spots, folder):
    stand = standing(spec)
    fly = {k: {"rot": v} for k, v in spec.get("fly", spec["stand"]).items()}
    plain, glow = textures(name, spec, spots, sp.COATS[name][0])
    sheet = Image.new("RGB", (1800, 1280))
    sheet.paste(view(plain, glow, stand, 62, 14), (0, 0))
    sheet.paste(view(plain, glow, fly, 30, 28), (900, 0))
    at = bd.chain(stand)["head"][1]
    sheet.paste(view(plain, glow, stand, 50, 8, zoom=13 if spec["eye"][2] < 2 else 15, middle=(at[0], at[1], at[2] - 5)), (0, 640))
    for n, coat in enumerate(sp.COATS[name][1:]):
        p, g = textures(name, spec, spots, coat, "fall" if n else "spring")
        sheet.paste(view(p, g, stand, 62, 14, (450, 640)), (900 + 450 * n, 640))
    sheet.save(Path(folder) / f"{name}.png")


def build(names, folder=None):
    out = bd.RES / "textures/entity/dragon/wild"
    out.mkdir(parents=True, exist_ok=True)
    for name in names:
        spec, spots = make(name)
        write(name, spec)

        def save(pictures, file):
            for picture, end in zip(pictures, ("", "_glow")):
                Image.fromarray(picture).save(out / f"{name}_{file}{end}.png", optimize=folder is None)
        if folder:
            look(name, spec, spots, folder)
            continue
        plants = any(c["skin"] in GARDEN for b in bd.BONES for c in b["cubes"])
        for coat in sp.COATS[name]:
            save(textures(name, spec, spots, coat, garden=False if plants else None), coat["name"])
        if plants:
            for season in sp.SEASONS:
                save(textures(name, spec, spots, sp.COATS[name][0], season, True)[:1], season)


if __name__ == "__main__":
    args = sys.argv[1:]
    folder = args[args.index("--look") + 1] if "--look" in args else None
    names = [a for a in args if a in SPECIES] or list(SPECIES)
    build(names, folder)
