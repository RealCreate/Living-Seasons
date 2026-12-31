#!/usr/bin/env python3
"""Makes the hatched dragon: its shape (assets/livingseasons/dragon/model.json) and the textures of all varieties.

Run from anywhere: python3 tools/dragon/build_dragon.py
Needs Pillow. Everything is drawn by this file; there is no other source for the pictures.

The shape is a tree of bones with boxes, in the game's own model units: 16 to a block, y down, the head towards -z and
the ground at y = 24. The game reads it in DragonModel.java. A box is painted by where each of its pixels lies on the
animal, so scales, belly plates and glowing marks run on over the joints.
"""
import json
import math
from pathlib import Path

from PIL import Image

from paint import KINDS, paint, ramp

RES = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"
SIZE = 256
HEIGHT = 144
FACES = ("down", "up", "west", "north", "east", "south")
# Boxes with these skins that have the same size share their place in the texture.
SHARED = {"spike", "spiketip", "claw", "tooth", "horntip", "bud"}

# --- Shape ---

BONES = []


def bone(name, parent, pivot, rot=(0, 0, 0)):
    b = {"name": name, "parent": parent, "pivot": list(pivot), "rot": list(rot), "cubes": []}
    BONES.append(b)
    return b


def box(b, at, size, skin, faces=None, mirror=False):
    b["cubes"].append({"at": list(at), "size": list(size), "skin": skin, "faces": faces, "mirror": mirror})


def spike(b, y, z, h, wide=2):
    """A spine on the back that leans to the tail. y is the skin it grows from."""
    low = h // 2 + 1
    box(b, (-wide / 2, y - low + 1, z), (wide, low, 5), "spike")
    box(b, (-wide / 4 if wide > 1 else -0.5, y - h + 1, z + 2), (max(1, wide // 2), h - low, 3), "spiketip")
    box(b, (-0.5, y - h - 1, z + 4), (1, 2, 2), "spiketip")


def pair(name, parent, pivot, rot, boxes):
    """A bone on the left (+x) and its mirror image on the right, which shares the texture."""
    for side, s in (("left", 1), ("right", -1)):
        p = parent.replace("*", side)
        b = bone(name.replace("*", side), p, (pivot[0] * s, pivot[1], pivot[2]), (rot[0], rot[1] * s, rot[2] * s))
        for at, size, skin, *faces in boxes:
            x = at[0] if s > 0 else -at[0] - size[0]
            box(b, (x, at[1], at[2]), size, skin, faces[0] if faces else None, s < 0)


def shape():
    body = bone("body", None, (0, -3, 0))
    box(body, (-8, -8, -20), (16, 16, 18), "hide")
    box(body, (-7, -7, -2), (14, 14, 16), "hide")
    box(body, (-5, 7, -19), (10, 3, 16), "plate")
    box(body, (-9, -9, -17), (18, 7, 11), "hide")
    # The spines where people sit are a bone of their own: a dragon saddle covers them.
    ridge = bone("ridge", "body", (0, 0, 0))
    for i, (z, h) in enumerate(((-18, 5), (-12, 7), (-6, 7), (6, 5), (11, 4))):
        spike(ridge, -7 if z > 0 else -9 if -17 <= z <= -8 else -8, z, h)
    saddle = bone("saddle", "body", (0, -7, -1))
    box(saddle, (-5, -2, -3), (10, 2, 9), "leather")
    box(saddle, (-5, -5, 4), (10, 3, 2), "leather")
    box(saddle, (-2, -4, -4), (4, 3, 2), "metal")
    box(saddle, (-8, -1, 0), (16, 16, 3), "strap")
    # The neck, from the shoulders to the head.
    parent, pivot = "body", (0, -3, -18)
    for i, (w, l) in enumerate(((11, 8), (10, 8), (9, 7), (8, 7), (8, 6)), 1):
        n = bone(f"neck{i}", parent, pivot)
        box(n, (-w / 2, -w / 2, -l), (w, w, l + 2), "hide")
        spike(n, -w / 2, -l + 2, 5)
        parent, pivot = f"neck{i}", (0, 0, -l)
    head = bone("head", "neck5", (0, 0, -5))
    box(head, (-5, -5, -8), (10, 9, 10), "hide")
    box(head, (-4, -2, -18), (8, 5, 10), "snout")
    box(head, (-3, -4, -12), (6, 2, 5), "hide")
    box(head, (-3, -3, -18), (6, 1, 3), "snout")
    jaw = bone("jaw", "head", (0, 3, -2))
    box(jaw, (-4, 0, -5), (8, 3, 6), "jaw")
    box(jaw, (-3, 0, -15), (6, 2, 10), "jaw")
    pair("brow_*", "head", (4, -4, -8), (0.15, -0.2, 0), [((-1, -1, -2), (3, 2, 7), "horn")])
    # Eyelids. They lie over the painted eyes, and DragonModel closes them.
    pair("lid_*", "head", (5, -4, -8), (0, 0, 0), [((-0.75, 0, 0), (1, 4, 5), "lid")])
    pair("fang_*", "head", (2.75, 2.75, -16), (0, 0, 0), [((0, 0, 0), (1, 2, 1), "tooth"), ((0, 0, 4), (1, 1, 1), "tooth")])
    pair("cheek_*", "head", (5, 1, 0), (0, 0.45, 0), [((-1, -3, 0), (1, 7, 7), "fin", ["east"])])
    # Every variety has its own horns; the game shows one set.
    pair("swept_*", "head", (3.5, -4, 0), (0.45, 0.25, 0), [((-1.5, -1.5, -1), (3, 3, 8), "horn")])
    pair("swept_tip_*", "swept_*", (0, 0, 7), (-0.35, -0.1, 0), [((-1, -1, 0), (2, 2, 8), "horn")])
    pair("swept_end_*", "swept_tip_*", (0, 0, 8), (-0.3, -0.15, 0), [((-0.5, -0.5, 0), (1, 1, 5), "horntip")])
    pair("crown_*", "head", (3.5, -4, -1), (0.75, 0.3, 0), [((-1, -1, 0), (2, 2, 11), "horn"), ((-0.5, -0.5, 11), (1, 1, 4), "horntip")])
    pair("crown_side_*", "head", (4.5, -1, 0), (0.25, 0.6, 0), [((-1, -1, 0), (2, 2, 7), "horn"), ((-0.5, -0.5, 7), (1, 1, 3), "horntip")])
    pair("crown_top_*", "head", (1.5, -5, -2), (1.15, 0.12, 0), [((-0.5, -0.5, 0), (1, 1, 9), "horntip")])
    pair("antler_*", "head", (3, -4, -1), (0.85, 0.45, 0), [((-1, -1, 0), (2, 2, 9), "horn")])
    pair("antler_fork_*", "antler_*", (0, 0, 8), (0.45, 0.5, 0), [((-0.5, -0.5, 0), (1, 1, 7), "horntip"), ((-1.5, -1.5, 5), (3, 3, 3), "bud")])
    pair("antler_back_*", "antler_*", (0, 0, 8), (-0.55, -0.1, 0), [((-1, -1, 0), (2, 2, 7), "horn"), ((-1.5, -1.5, 6), (3, 3, 3), "bud")])
    pair("antler_low_*", "antler_*", (0, 0, 4), (1.1, -0.4, 0), [((-0.5, -0.5, 0), (1, 1, 5), "horntip"), ((-1, -1, 4), (2, 2, 2), "bud")])
    pair("ram_*", "head", (4, -3, 0), (0.5, 0.7, 0), [((-2, -2, -1), (4, 4, 7), "horn")])
    pair("ram_mid_*", "ram_*", (0, 0, 5), (-1.1, 0.1, 0), [((-1.5, -1.5, 0), (3, 3, 7), "horn")])
    pair("ram_end_*", "ram_mid_*", (0, 0, 6), (-1.2, -0.5, 0), [((-1, -1, 0), (2, 2, 6), "horntip")])
    pair("fin_*", "head", (4.5, -2, -1), (0.25, 0.55, 0.2), [((0, -8, 0), (1, 14, 12), "fin", ["east"])])
    crest = bone("fin_top", "head", (0, -5, -7))
    box(crest, (0, -8, 0), (1, 9, 14), "fin", ["east"])
    # The tail.
    parent, pivot = "body", (0, -2, 13)
    for i, (w, l) in enumerate(((11, 9), (9, 9), (8, 9), (7, 9), (6, 9), (5, 9), (4, 9), (3, 9)), 1):
        t = bone(f"tail{i}", parent, pivot)
        box(t, (-w / 2, -w / 2, 0), (w, w, l + 1), "hide")
        if i < 8:
            spike(t, -w / 2, 1, 5 if i < 4 else 4 if i < 6 else 3, 2 if i < 5 else 1)
        parent, pivot = f"tail{i}", (0, 0, l)
    spade = bone("tail_spade", "tail8", (0, 0, 2))
    box(spade, (-8, 0, 0), (16, 0, 18), "spade", ["up"])
    club = bone("tail_spikes", "tail8", (0, 0, 3))
    box(club, (-2.5, -2.5, 0), (5, 5, 8), "horn")
    pair("tail_spikes_*", "tail_spikes", (2, 0, 3), (0, 1.0, 0), [((-1, -1, 0), (2, 2, 7), "horntip")])
    for name, r in (("tail_spikes_up", 1.0), ("tail_spikes_down", -1.0)):
        b = bone(name, "tail_spikes", (0, -2 if r > 0 else 2, 3), (r, 0, 0))
        box(b, (-1, -1, 0), (2, 2, 7), "horntip")
    fan = bone("tail_fan", "tail8", (0, 0, -8))
    box(fan, (0, -10, 0), (1, 20, 24), "fan", ["east"])
    # Legs. DragonModel bends them so that the feet stand on the ground; it knows how long they are from these places.
    pair("arm_*", "body", (8, 2, -13), (0.35, 0, -0.08), [((-3, -3, -3), (6, 15, 7), "hide")])
    pair("forearm_*", "arm_*", (0, 11, 0), (-0.7, 0, 0.08), [((-2, -1, -2), (4, 14, 5), "hide")])
    pair("hand_*", "forearm_*", (0, 12, 0.5), (0.35, 0, 0), [((-3, -1, -5), (6, 3, 8), "hide"),
        ((-3, 0, -8), (1, 2, 3), "claw"), ((-0.5, 0, -8), (1, 2, 3), "claw"), ((2, 0, -8), (1, 2, 3), "claw")])
    pair("thigh_*", "body", (7, 0, 8), (-0.55, 0, -0.06), [((-3, -4, -5), (7, 17, 10), "hide")])
    pair("shin_*", "thigh_*", (0.5, 12, 1), (1.05, 0, 0.06), [((-2.5, -2, -2.5), (5, 15, 6), "hide")])
    pair("foot_*", "shin_*", (0, 12, 1), (-0.5, 0, 0), [((-3.5, -1, -7), (7, 3, 10), "hide"),
        ((-3.5, 0, -10), (1, 2, 3), "claw"), ((-0.5, 0, -10), (1, 2, 3), "claw"), ((2.5, 0, -10), (1, 2, 3), "claw")])
    # Wings: three long bones, each with a sail behind it. The sails are bones of their own, so that the game can fold them.
    pair("wing_*", "body", (7, -7, -12), (0, 0, 0), [((-2, -2.5, -2.5), (24, 5, 5), "hide")])
    pair("sail1_*", "wing_*", (0, 0, 0), (0, 0, 0), [((-1, 0, 2), (23, 0, 32), "sail1", ["up"])])
    pair("mid_*", "wing_*", (22, 0, 0), (0, 0, 0), [((-2, -2, -2), (28, 4, 4), "hide"), ((-1, -1, -7), (2, 2, 6), "horntip")])
    pair("sail2_*", "mid_*", (0, 0, 0), (0, 0, 0), [((0, 0, 1), (26, 0, 36), "sail2", ["up"])])
    pair("tip_*", "mid_*", (26, 0, 0), (0, 0, 0), [((-1, -1, -1), (32, 2, 2), "horn")])
    pair("sail3_*", "tip_*", (0, 0, 0), (0, 0, 0), [((0, 0, 0), (32, 0, 36), "sail3", ["up"])])


# --- Layout of the texture ---

def used(c):
    """What a box covers of its place in the texture, seen from its corner."""
    w, h, d = c["size"]
    if c["faces"] == ["up"]:
        return d + w, 0, w, d
    if c["faces"] == ["east"]:
        return d + w, d, d, h
    if c["faces"] == ["north"]:
        return d, d, w, h
    return 0, 0, 2 * (w + d), h + d


def layout():
    todo, twins = [], {}
    for b in BONES:
        for i, c in enumerate(b["cubes"]):
            if c["mirror"]:
                twins[(b["name"].replace("right", "left"), i)] = c
            else:
                todo.append((b, i, c))
    # Boxes that look the same share their place.
    shared = {}
    spots = []
    for b, i, c in todo:
        key = (c["skin"], tuple(c["size"]), str(c["faces"])) if c["skin"] in SHARED else (b["name"], i)
        shared.setdefault(key, []).append((b, i, c))
    order = sorted(shared.values(), key=lambda v: (-used(v[0][2])[3], -used(v[0][2])[2]))
    # Skyline packing.
    sky = [0] * SIZE
    for group in order:
        dx, dy, w, h = used(group[0][2])
        best = min(((max(sky[x:x + w]), x) for x in range(SIZE - w + 1)))
        y, x = best
        assert y + h <= HEIGHT, f"The texture is full at {group[0][0]['name']}"
        for k in range(x, x + w):
            sky[k] = y + h
        for b, i, c in group:
            c["uv"] = [x - dx, y - dy]
            if (b["name"], i) in twins:
                twins[(b["name"], i)]["uv"] = c["uv"]
        spots.append(group)
    print("texture filled to", max(sky), "of", HEIGHT)
    return spots


def face_quads(c):
    """The corners of every face as the game makes them (ModelPart.Cube), with the texture box u0 v0 u1 v1."""
    x0, y0, z0 = c["at"]
    w, h, d = c["size"]
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    if c["mirror"]:
        x0, x1 = x1, x0
    t = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)]
    l = [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
    u, v = c["uv"]
    u1, u2, u22, u3, u4 = u + d, u + d + w, u + d + 2 * w, u + 2 * d + w, u + 2 * d + 2 * w
    v1, v2 = v + d, v + d + h
    quads = {"down": ((l[1], l[0], t[0], t[1]), (u1, v, u2, v1)), "up": ((t[2], t[3], l[3], l[2]), (u2, v1, u22, v)),
             "west": ((t[0], l[0], l[3], t[3]), (u, v1, u1, v2)), "north": ((t[1], t[0], t[3], t[2]), (u1, v1, u2, v2)),
             "east": ((l[1], t[1], t[2], l[2]), (u2, v1, u3, v2)), "south": ((l[0], l[1], l[2], l[3]), (u3, v1, u4, v2))}
    for name in c["faces"] or FACES:
        (a, b, cc, dd), (ua, va, ub, vb) = quads[name]
        if ua != ub and va != vb:
            # a is at (ub, va), b at (ua, va), cc at (ua, vb)
            yield name, a, b, cc, ua, va, ub, vb


# The game's "down" is the side with the smallest y, which is the top of the animal because y points down.
SEEN = {"down": "top", "up": "belly"}


def texels(c):
    for name, a, b, cc, ua, va, ub, vb in face_quads(c):
        nu, nv = abs(ub - ua), abs(vb - va)
        for i in range(nu):
            for j in range(nv):
                fu, fv = (i + 0.5) / nu, (j + 0.5) / nv
                p = tuple(b[k] + (a[k] - b[k]) * fu + (cc[k] - b[k]) * fv for k in range(3))
                px = min(ua, ub) + (i if ub > ua else nu - 1 - i)
                py = min(va, vb) + (j if vb > va else nv - 1 - j)
                yield SEEN.get(name, name), px, py, p, (i, j, nu, nv)


# --- Bones in space ---

def rot_matrix(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    return ((cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx),
            (sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx),
            (-sy, cy * sx, cy * cx))


def mul(m, p):
    return tuple(sum(m[i][k] * p[k] for k in range(3)) for i in range(3))


def chain(pose):
    """name -> function from a point on the bone to a point in the world, for a pose of added turns."""
    by = {b["name"]: b for b in BONES}
    done = {}

    def frame(name):
        if name in done:
            return done[name]
        b = by[name]
        add = pose.get(name, {})
        m = rot_matrix(*(b["rot"][k] + add.get("rot", (0, 0, 0))[k] for k in range(3)))
        sc = add.get("scale", (1, 1, 1))
        m = tuple(tuple(m[i][k] * sc[k] for k in range(3)) for i in range(3))
        o = tuple(b["pivot"][k] + add.get("move", (0, 0, 0))[k] for k in range(3))
        if b["parent"]:
            pm, po = frame(b["parent"])
            o = tuple(a + q for a, q in zip(po, mul(pm, o)))
            m = tuple(tuple(sum(pm[i][k] * m[k][j] for k in range(3)) for j in range(3)) for i in range(3))
        done[name] = m, o
        return done[name]

    for b in BONES:
        frame(b["name"])
    return done


def flat(name):
    """Where a bone's middle is when nothing is turned: the canvas that markings are painted on."""
    by = {b["name"]: b for b in BONES}
    at = [0, 0, 0]
    while name:
        at = [a + p for a, p in zip(at, by[name]["pivot"])]
        name = by[name]["parent"]
    return at


def textures(kind, spots):
    plain = Image.new("RGBA", (SIZE, HEIGHT))
    glow = Image.new("RGBA", (SIZE, HEIGHT))
    for group in spots:
        b, _, c = group[0]
        at = flat(b["name"])
        for face, px, py, p, here in texels(c):
            color, light = paint(kind, c["skin"], face, tuple(a + q for a, q in zip(at, p)), here, b["name"])
            if color:
                plain.putpixel((px, py), (*color, 255))
                if light and light[3] > 25:
                    glow.putpixel((px, py), light)
        if b["name"] == "head" and c["skin"] == "hide" and c["size"][2] == 10:
            eyes(kind, c, plain, glow)
    return plain, glow


def eyes(kind, c, plain, glow):
    """A slit eye on both sides of the head, under the brow."""
    color = ramp(KINDS[kind]["eye"])[0]
    white = tuple((v + 255 * 2) // 3 for v in color)
    for face, px, py, p, _ in texels(c):
        if face not in ("west", "east"):
            continue
        z, y = math.floor(p[2]), math.floor(p[1])
        if -7 <= z <= -4 and -3 <= y <= -1 and not (y == -1 and z in (-7, -4)):
            slit = z == -6 and y != -1
            plain.putpixel((px, py), (20, 10, 20, 255) if slit else (*color, 255))
            glow.putpixel((px, py), (0, 0, 0, 0) if slit else (*(white if y == -3 or z == -5 else color), 255))
        elif -8 <= z <= -3 and -4 <= y <= 0:
            plain.putpixel((px, py), (*KINDS[kind]["hide"][0], 255))
            glow.putpixel((px, py), (0, 0, 0, 0))


def tidy(v):
    return int(v) if float(v).is_integer() else round(v, 4)


def write_shape(file="dragon/model.json"):
    out = []
    for b in BONES:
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
        out.append(entry)
    path = RES / file
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("[\n" + ",\n".join(json.dumps(e) for e in out) + "\n]\n")


def build(kinds=KINDS):
    shape()
    spots = layout()
    write_shape()
    folder = RES / "textures/entity/dragon"
    folder.mkdir(parents=True, exist_ok=True)
    for kind in kinds:
        plain, glow = textures(kind, spots)
        plain.save(folder / f"{kind}.png")
        glow.save(folder / f"{kind}_glow.png")


if __name__ == "__main__":
    build()
