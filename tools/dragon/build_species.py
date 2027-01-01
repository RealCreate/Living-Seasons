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
import sculpt
import species_paint as sp
from species_shapes import SPECIES

FINE = 2
BOXY = "--boxy" in sys.argv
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


def boxes(b):
    """The boxes that a bone was made of, before they became round."""
    return b.get("solid", b["cubes"])


def make(name):
    bd.BONES.clear()
    bd.SHARED = SHARED
    spec = SPECIES[name]()
    lids(spec)
    bd.SIZE, spec["scale"] = spec["size"]
    bd.HEIGHT = 512
    form = None if BOXY else sculpt.sculpt(name, spec)
    spots = bd.layout()
    if form:
        form.places()
    spec["form"] = form
    high = max(c["uv"][1] + bd.used(c)[1] + bd.used(c)[3] for b in bd.BONES for c in b["cubes"])
    bd.HEIGHT = math.ceil(high / 16) * 16
    sp.HEAD[:] = bd.flat("head")
    return spec, spots


def lids(spec):
    """Eyelids: sheets over the eyes, that the game pulls down."""
    z, y, big = spec["eye"]
    head = next(b for b in bd.BONES if b["name"] == "head")
    side = head["cubes"][0]["at"][0] + head["cubes"][0]["size"][0]
    half = math.ceil(big * 1.45)
    bd.pair("lid_*", "head", (side, y - big - 0.3, z), (0, 0, 0), [((-0.75, 0, -half), (1, math.ceil(2 * big), 2 * half), "lid")])


def painter(name, spec, coat, season):
    blind = spec if sculpt.SQUARE else dict(spec, eye=(999, 999, 0.1))

    def paint(skin, face, x, y, z, i, j, w, h, bone):
        if skin == "eyeball":
            s = sp.Skin(np.zeros((*x.shape, 3)) + sp.rgb(coat["hide"])[0] * 0.5)
            sp.eye(s, coat, "east", y, z, (spec["eye"][0], spec["eye"][1], spec["eye"][2] * 1.05), name)
            return s
        return sp.paint(name, coat, season, skin, face, x, y, z, i, j, w, h, bone, blind)
    return paint


def putter(plain, glow):
    """Writes what was painted into the two pictures."""
    def put(place, s, where, shade, _):
        for picture, dye, alpha in ((plain, s.color * shade, s.keep * 1.0), (glow, s.glow, s.shine)):
            spot = where & (alpha > 0.08)
            part = picture[place]
            part[where & ~spot] = 0
            part[spot] = np.concatenate([np.clip(dye, 0, 255), np.round(255 * alpha)[..., None]], -1).astype(np.uint8)[spot]
    return put


def textures(name, spec, spots, coat, season="summer", garden=None):
    """garden: only the garden (True), only the rest (False), or all of it."""
    high, wide = bd.HEIGHT * FINE, bd.SIZE * FINE
    plain, glow = (np.zeros((high, wide, 4), dtype=np.uint8) for _ in range(2))
    for group in spots:
        b, _, c = group[0]
        if "quads" in c:
            for _, _, one in group:
                spec["form"].paint(one, painter(name, spec, coat, season), putter(plain, glow), garden)
            continue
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
    c = boxes(foot)[0]
    return c["at"][1] + c["size"][1]


def built(name, spec):
    """What the movement has to know about it, see Build.java, and how it holds itself, for the model."""
    by = {b["name"]: b for b in bd.BONES}
    body = by["body"]
    high, lean = body["pivot"][1], spec["stand"].get("body", (0, 0, 0))[0]
    legs = [(u, l, f, z) for u, l, f, z in (("arm", "forearm", "hand", spec["hip"][0]), ("thigh", "shin", "foot", spec["hip"][1])) if f + "_left" in by]
    crouch, stride, sole, aside = 0, 1, 0, 8
    for u, l, f, z in legs:
        u, l, f = (by[n + "_left"] for n in (u, l, f))
        y, back = u["pivot"][1], u["pivot"][2]
        hang = 24 - ankle(f) - (high + y * math.cos(lean) - back * math.sin(lean))
        away = z - (y * math.sin(lean) + back * math.cos(lean))
        long = l["pivot"][1] + f["pivot"][1]
        # The knees are bent a little when it stands, so that there is something left for a step and for a slope.
        crouch = max(crouch, hang - math.sqrt((0.9 * long) ** 2 - away ** 2))
        stride, sole, aside = long / 24, ankle(f), u["pivot"][0]
    low = max(c["at"][1] + c["size"][1] for c in boxes(body))

    def row(n):
        found = []
        while f"{n}{len(found) + 1}" in by:
            found.append(by[f"{n}{len(found) + 1}"])
        return found
    neck, tail = row("neck"), row("tail")
    jaw = by["jaw"]
    nose = min(c["at"][2] for c in boxes(jaw)) + jaw["pivot"][2]
    mouth = (0, jaw["pivot"][1] - 1, nose)

    def seen(pose):
        m, o = bd.chain(pose)["head"]
        return [sum(m[i][k] * mouth[k] for k in range(3)) + o[i] for i in range(3)]
    at, fly = seen(standing(spec)), seen({k: {"rot": v} for k, v in spec.get("fly", spec["stand"]).items()})
    seat = by["saddle"]["pivot"] if "saddle" in by else (0, -6, 0)
    last = tail[-1] if tail else None
    ends = [(boxes(f), by[f["name"]]["pivot"]) for f in bd.BONES if last and f["parent"] == last["name"]] + ([(boxes(last), (0, 0, 0))] if last else [])
    build = dict(scale=spec["scale"], middle=(24 - high) / 16, legs=2 * len(legs), front=-spec["hip"][0] or 6, hind=spec["hip"][1] or 6, aside=aside, ankle=sole, belly=24 - high - low - crouch, crouch=crouch, stride=stride,
                 stance=-lean, neck_from=-neck[0]["pivot"][2], neck_length=sum(-b["pivot"][2] for b in neck[1:] + [by["head"]]), tail_from=tail[0]["pivot"][2] if tail else 0, tail_bones=len(tail),
                 tail_bone=sum(c["size"][2] - 2 for b in tail for c in boxes(b)[:1]) / max(1, len(tail)), mouth_ahead=-at[2] / 16, mouth_up=(24 - at[1] - crouch) / 16, mouth_far=-fly[2] / 16,
                 seat_up=0.4 + (-seat[1] - 7) / 16, seat_back=0.05 + (-seat[2] - 1) / 16, wide=boxes(body)[0]["size"][0] / 15)
    c = boxes(jaw)[0]
    x, y, z, back = c["at"][0], c["at"][1] + c["size"][1], c["at"][2], c["at"][2] + c["size"][2]
    thick = lambda b: boxes(b)[0]["size"][1] / 2
    turns = lambda pose, n: [spec.get(pose, spec["stand"]).get(b["name"], (0, 0, 0))[0] for b in n]
    rest = dict(neck=turns("stand", neck), neck_fly=turns("fly", neck) if "fly" in spec else [0] * len(neck), head=spec["stand"].get("head", (0, 0, 0))[0], tail=turns("stand", tail),
                mouth=mouth, chin=[[x, y, z], [-x, y, z], [x, y, back], [-x, y, back]], neck_thick=[thick(neck[0]), thick(neck[-1])], tail_thick=[thick(tail[0]), thick(tail[-1])] if tail else [1, 1],
                tail_tip=max((c["at"][2] + c["size"][2] + o[2] for cubes, o in ends for c in cubes), default=0), tail_end=max((c["at"][1] + c["size"][1] + o[1] for cubes, o in ends for c in cubes), default=0))
    even = lambda v: [even(w) for w in v] if isinstance(v, (list, tuple)) else tidy(v)
    return {k: even(v) for k, v in build.items()}, {k: even(v) for k, v in rest.items()}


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
            if "quads" in c:
                continue
            cube = {"at": [tidy(v) for v in c["at"]], "size": c["size"], "uv": c["uv"]}
            if c["faces"]:
                cube["face"] = c["faces"][0]
            if c["mirror"]:
                cube["mirror"] = True
            entry["boxes"].append(cube)
        bones.append(json.dumps(entry))
    build, rest = built(name, spec)
    path = bd.RES / f"dragon/{name}.json"
    path.write_text('{\n"size": [%d, %d],\n"build": %s,\n"rest": %s,\n"bones": [\n%s\n]\n}\n' % (bd.SIZE, bd.HEIGHT, json.dumps(build), json.dumps(rest), ",\n".join(bones)))
    spec["form"].write(name, [bd.SIZE, bd.HEIGHT])


# --- A look at it, without the game ---

LIGHTS = [np.array(v) / np.linalg.norm(v) for v in ((0.2, -1, -0.7), (-0.2, -1, 0.7))]


def view(plain, glow, pose, turn, tilt, size=(900, 640), zoom=None, back=(146, 182, 224), middle=None, form=None, facets=False, without=()):
    """Draws it as the game would, roughly."""
    a = glow[..., 3:] / 255
    seen = np.concatenate([plain[..., :3] * (1 - a), glow[..., :3] * a], -1)
    solid = plain[..., 3] > 0
    gone = {"saddle"} if not SADDLED else set()
    for b in bd.BONES:
        if b["parent"] in gone or b["name"].startswith(("lid", *without)):
            gone.add(b["name"])
    frames = {k: (np.array(m), np.array(o)) for k, (m, o) in bd.chain(pose).items()}
    sheets = []      # corners, pictures of them, normals
    for b in bd.BONES:
        m, o = frames[b["name"]]
        if b["name"] in gone:
            continue
        for c in b["cubes"]:
            if "quads" in c:
                continue
            for name, p, q, r, ua, va, ub, vb in bd.face_quads(c):
                p, q, r = (np.array(v, float) for v in (p, q, r))
                at = np.array([q, p, p + r - q, r]) @ m.T + o
                n = np.cross(p - q, r - q) @ m.T
                sheets.append((at, np.array([(ua, va), (ub, va), (ub, vb), (ua, vb)], float), np.repeat([n / np.linalg.norm(n)], 4, 0), c["faces"] is not None))
    if form:
        names, corners, quads = form.mesh()
        C = np.array([c[:6] for c in corners])
        on = np.array([c[6:8] for c in corners])
        w = np.array([c[8] for c in corners])[:, None]
        rest = bd.chain({})
        P, N = np.zeros((len(C), 3)), np.zeros((len(C), 3))
        for k, n in enumerate(names):
            m0, o0 = np.array(rest[n][0]), np.array(rest[n][1])
            m, o = frames[n]
            p, d = (C[:, :3] - o0) @ m0 @ m.T + o, C[:, 3:] @ m0 @ m.T
            for side, share in ((0, w), (1, 1 - w)):
                mask = (on[:, side] == k)[:, None]
                P += mask * share * p
                N += mask * share * d
        N /= np.maximum(1e-9, np.linalg.norm(N, axis=1))[:, None]
        hidden = {k for k, n in enumerate(names) if n in gone}
        for q in quads:
            i = [int(v) for v in q[:4]]
            if on[i[0], 0] in hidden:
                continue
            n = N[i]
            if facets:
                f = np.cross(P[i[2]] - P[i[0]], P[i[3]] - P[i[1]])
                n = np.repeat([f / max(1e-9, np.linalg.norm(f))], 4, 0)
            sheets.append((P[i], np.array(q[4:]).reshape(4, 2), n, False))
    a, e = math.radians(turn), math.radians(tilt)
    right = np.array([math.cos(a), 0, math.sin(a)])
    to = np.array([math.sin(a) * math.cos(e), -math.sin(e), -math.cos(a) * math.cos(e)])
    up = np.cross(to, right)
    if up[1] > 0:
        up = -up
    every = np.concatenate([s[0] for s in sheets])
    if middle is None:
        middle = (every.min(0) + every.max(0)) / 2
    every = every - middle
    x, y = every @ right, -(every @ up)
    shift = np.zeros(2)
    if zoom is None:
        zoom = 0.92 * min(size[0] / (np.ptp(x) + 1), size[1] / (np.ptp(y) + 1))
        shift = np.array([(x.min() + x.max()) / 2, (y.min() + y.max()) / 2])
    X, Y, D, K = [], [], [], []
    for at, uv, n, thin in sheets:
        p = at - middle
        sx, sy = (p @ right - shift[0]) * zoom + size[0] / 2, (-(p @ up) - shift[1]) * zoom + size[1] / 2
        if sx.max() < 0 or sy.max() < 0 or sx.min() > size[0] or sy.min() > size[1]:
            continue
        ns = int(max(np.hypot(sx[1] - sx[0], sy[1] - sy[0]), np.hypot(sx[2] - sx[3], sy[2] - sy[3])) * 1.5) + 2
        nt = int(max(np.hypot(sx[3] - sx[0], sy[3] - sy[0]), np.hypot(sx[2] - sx[1], sy[2] - sy[1])) * 1.5) + 2
        s, t = np.meshgrid((np.arange(ns) + 0.5) / ns, (np.arange(nt) + 0.5) / nt)
        w = np.stack([(1 - s) * (1 - t), s * (1 - t), s * t, (1 - s) * t], -1).reshape(-1, 4)
        u, v = np.clip((w @ uv[:, 0] * FINE).astype(int), 0, solid.shape[1] - 1), np.clip((w @ uv[:, 1] * FINE).astype(int), 0, solid.shape[0] - 1)
        keep = solid[v, u]
        nn = w @ n
        if thin:
            nn = nn * np.sign(-nn[:, 1:2] + 1e-9)
        light = np.minimum(1, 0.4 + 0.6 * sum(np.maximum(0, nn @ l) for l in LIGHTS))
        c = seen[v, u]
        X.append((w @ sx).astype(int)[keep]), Y.append((w @ sy).astype(int)[keep]), D.append((w @ (p @ to))[keep])
        K.append((c[:, :3] * light[:, None] + c[:, 3:])[keep])
    X, Y, D, K = (np.concatenate(v) for v in (X, Y, D, K))
    ok = (X >= 0) & (X < size[0]) & (Y >= 0) & (Y < size[1])
    X, Y, D, K = X[ok], Y[ok], D[ok], K[ok]
    order = np.argsort(D, kind="stable")
    picture = np.full((size[1], size[0], 3), back, dtype=np.uint8)
    picture[Y[order], X[order]] = np.clip(K[order], 0, 255).astype(np.uint8)
    return Image.fromarray(picture)


def look(name, spec, spots, folder):
    form = spec["form"]
    stand = standing(spec)
    fly = {k: {"rot": v} for k, v in spec.get("fly", spec["stand"]).items()}
    plain, glow = textures(name, spec, spots, sp.COATS[name][0])
    sheet = Image.new("RGB", (1800, 1280))
    sheet.paste(view(plain, glow, stand, 62, 14, form=form), (0, 0))
    sheet.paste(view(plain, glow, fly, 30, 28, form=form), (900, 0))
    at = bd.chain(stand)["head"][1]
    sheet.paste(view(plain, glow, stand, 50, 8, zoom=13 if spec["eye"][2] < 2 else 15, middle=(at[0], at[1], at[2] - 5), form=form), (0, 640))
    for n, coat in enumerate(sp.COATS[name][1:]):
        p, g = textures(name, spec, spots, coat, "fall" if n else "spring")
        sheet.paste(view(p, g, stand, 62, 14, (450, 640), form=form), (900 + 450 * n, 640))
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
