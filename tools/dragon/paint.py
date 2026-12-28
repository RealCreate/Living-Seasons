"""Colors and markings of every variety of the hatched dragon. Used by build_dragon.py."""
import math


def ramp(*colors):
    return [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in colors]


# Dark to light. hide: back and sides, belly: plates, sail: skin of the wings, horn, glow: marks from dim to bright, eye.
KINDS = {
    "void": dict(hide=ramp("0d0a14", "15101f", "1f182e", "2b213f", "3a2d55", "4d3d6e"), belly=ramp("2a1b40", "3b2659", "4f3476", "664693"),
                 sail=ramp("150a24", "201036", "2f184e", "42226b"), horn=ramp("1b1428", "322642", "564766", "85769a"),
                 glow=ramp("7a1fd0", "b23cf5", "e07bff", "ffd9ff"), eye="ff7bf5", horns="swept", tail="spade"),
    "ember": dict(hide=ramp("120c0b", "1d1412", "2b1d19", "3b2822", "4f352b", "664536"), belly=ramp("4a1a0e", "6b2611", "8f3614", "b04c1b"),
                  sail=ramp("260b07", "3d110a", "5c1a0d", "7d2610"), horn=ramp("1c1513", "37291f", "5c4634", "8c6d4d"),
                  glow=ramp("d1330a", "ff6a12", "ffae2b", "fff2a0"), eye="ffd23c", horns="swept", tail="spikes"),
    "frost": dict(hide=ramp("5f7f9c", "7a9ab6", "97b5cd", "b4cee0", "d1e4ef", "eef8fc"), belly=ramp("a3c4d8", "bfdae8", "d9ecf4", "f3fbfe"),
                  sail=ramp("3f6d9b", "5688b5", "74a5cd", "98c3e2"), horn=ramp("4a78a6", "75a6cf", "a9d2ec", "e2f6ff"),
                  glow=ramp("38a8ff", "66ccff", "a8ebff", "f2ffff"), eye="4fd8ff", horns="crown", tail="spikes"),
    "bloom": dict(hide=ramp("16301c", "1f4225", "2b572f", "3b6e39", "528746", "71a259"), belly=ramp("8c9a55", "a9b56a", "c5cd86", "dfe2a8"),
                  sail=ramp("275229", "356a33", "48843f", "639f4d"), horn=ramp("3b2818", "573d24", "7a5834", "a07b4c"),
                  glow=ramp("e0408f", "ff6cb4", "ffa4d4", "fff0c2"), eye="ff8ccb", horns="antler", tail="spade"),
    "sun": dict(hide=ramp("a87f4d", "c39d68", "d9b985", "e9d1a3", "f5e5c3", "fffaea"), belly=ramp("b9772a", "d3943a", "e8b355", "f8d27d"),
                sail=ramp("a65a1c", "c47426", "de9136", "f0ae50"), horn=ramp("8a5a17", "bb8325", "e3b140", "ffe28a"),
                glow=ramp("ff9d1e", "ffc83a", "ffe676", "fffbe0"), eye="ffdf4d", horns="crown", tail="fan"),
    "soul": dict(hide=ramp("14191b", "1e2528", "2b3437", "3a4548", "4d5a5c", "667476"), belly=ramp("8c897a", "aaa794", "c8c5b0", "e3e0cd"),
                 sail=ramp("12262a", "1a373c", "244b51", "306269"), horn=ramp("7c7867", "a39f8b", "c7c3ae", "e8e5d5"),
                 glow=ramp("12a79c", "24dccb", "7cfbe8", "eafffb"), eye="4dfff0", horns="ram", tail="spade"),
    "tide": dict(hide=ramp("0a1c38", "0f294d", "163a66", "1f4d80", "2d659c", "4582b8"), belly=ramp("5f97a8", "7fb5bf", "a3cfd2", "c9e8e4"),
                 sail=ramp("0d2f5a", "134678", "1c6196", "2a80b2"), horn=ramp("1b4a66", "2b6d87", "4696a8", "7cc4c8"),
                 glow=ramp("0c86ff", "1cc4ff", "6cf0ff", "e4ffff"), eye="7af6ff", horns="fin", tail="fan"),
}


# --- Noise ---

def hash3(x, y, z, seed=0):
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    n = ((n ^ (n >> 16)) * 2246822519) & 0xffffffff
    return ((n ^ (n >> 15)) & 0xffff) / 65535


def smooth(x, y, z, seed=0):
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = (f * f * (3 - 2 * f) for f in (x - ix, y - iy, z - iz))
    out = 0
    for dx, wx in ((0, 1 - fx), (1, fx)):
        for dy, wy in ((0, 1 - fy), (1, fy)):
            for dz, wz in ((0, 1 - fz), (1, fz)):
                out += wx * wy * wz * hash3(ix + dx, iy + dy, iz + dz, seed)
    return out


def cells(x, y, z, seed=0):
    """How far the nearest and the second nearest of scattered points are, and a number of the nearest."""
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    best, second, who = 9, 9, 0
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                a, b, c = ix + dx, iy + dy, iz + dz
                d = math.dist((x, y, z), (a + hash3(a, b, c, seed + 1), b + hash3(a, b, c, seed + 2), c + hash3(a, b, c, seed + 3)))
                if d < best:
                    best, second, who = d, best, hash3(a, b, c, seed + 4)
                elif d < second:
                    second = d
    return best, second, who


def pick(colors, t):
    return colors[max(0, min(len(colors) - 1, int(math.floor(t))))]


def lit(k, t, alpha):
    """A glowing pixel: t from dim to bright, alpha how much it glows."""
    return (*pick(k["glow"], t), int(255 * max(0, min(1, alpha))))


# --- Marks that glow, on hide ---

def marks(name, k, p, face):
    x, y, z = p
    side = abs(x) if face in ("top", "belly") else 9
    if name == "void":
        h = hash3(math.floor(x), math.floor(y), math.floor(z), 5)
        cloud = smooth(x / 7, y / 7, z / 9, 6)
        if h > 0.985 - 0.05 * max(0, cloud - 0.5):
            return lit(k, 3 if h > 0.993 else 2, 1)
        if cloud > 0.66:
            return lit(k, (cloud - 0.66) * 6, 0.12 + (cloud - 0.66) * 1.7)
    elif name == "ember":
        a, b, _ = cells(x / 8, y / 8, z / 8, 11)
        heat = smooth(x / 12, y / 12, z / 12, 12) + (0.25 if face == "belly" else 0)
        width = 0.01 + 0.085 * heat
        if b - a < width:
            return lit(k, 3.2 * (1 - (b - a) / width) + 0.4, 1)
        if b - a < width * 1.9 and heat > 0.5:
            return lit(k, 0, 0.45)
    elif name == "frost":
        a, b, who = cells(x / 6, y / 6, z / 6, 21)
        if b - a < 0.07:
            return lit(k, 1.5 + 1.5 * who, 0.85)
        if who > 0.8 and face != "belly":
            return lit(k, 1 + 2 * (1 - a), 0.45)
    elif name == "bloom":
        a, b, who = cells(x / 6.5, y / 6.5, z / 6.5, 31)
        if who > 0.45:
            if a < 0.13:
                return lit(k, 3, 1)
            if a < 0.3:
                return lit(k, 1.4 + who, 0.95)
    elif name == "sun":
        if face != "belly":
            s = (z + abs(y + 3) * 0.9 + 100) % 11
            if s < 2 and abs(y + 3) < 7.5 and side > 3:
                return lit(k, 1.2 + 1.6 * (1 - abs(y + 3) / 8), 1)
        if hash3(math.floor(x), math.floor(y), math.floor(z), 41) > 0.985:
            return lit(k, 2, 0.8)
    elif name == "soul":
        if face in ("west", "east"):
            s = (z - (y + 3) * 0.45 + 100) % 7
            if s < 1.6 and abs(y + 2) < 7:
                return lit(k, 1 + 1.6 * smooth(x / 3, y / 3, z / 3, 51), 0.9)
        cloud = smooth(x / 5, y / 4, z / 9, 52)
        if cloud > 0.7:
            return lit(k, 0.5, (cloud - 0.7) * 3)
    elif name == "tide":
        if face in ("west", "east"):
            wave = y + 3 + 1.6 * math.sin(z / 4.2)
            if abs(wave) < 0.7:
                return lit(k, 2, 1)
            if (abs(wave - 4) < 0.6 or abs(wave + 4) < 0.6) and math.floor(z) % 4 == 0:
                return lit(k, 2.6, 1)
        a, _, who = cells(x / 4.5, y / 4.5, z / 4.5, 61)
        if a < 0.17 and who > 0.5 and face != "belly":
            return lit(k, 1 + 2 * who, 0.9)
    return None


# --- Wings ---

def sail_edge(skin, u, v):
    """How far a place on a sail is from its ragged edge, in pixels: negative is off the sail. And how near a bone it is."""
    if skin == "sail1":
        reach = 27 + 5 * (u / 23) - 7 * math.sin(math.pi * u / 23)
        return reach - v, 1 if u > 21.5 else 0
    if skin == "sail2":
        reach = 33 + 3 * (u / 26) - 9 * math.sin(math.pi * u / 26)
        return reach - v, 1 if u > 24.8 else 0
    r, a = math.hypot(u, v), math.degrees(math.atan2(v, u))
    fingers = ((0, 32), (30, 36), (60, 37), (90, 35))
    for (a0, r0), (a1, r1) in zip(fingers, fingers[1:]):
        if a <= a1:
            t = (a - a0) / (a1 - a0)
            reach = r0 + (r1 - r0) * t - 8.5 * math.sin(math.pi * t)
            near = min(a - a0 if a0 else 99, a1 - a) * math.pi / 180 * r
            return reach - r, 1 if near < 0.75 and r > 3 else 0
    return -1, 0


def sail(name, k, skin, u, v):
    left, bone = sail_edge(skin, u, v)
    if name == "soul":
        # Torn by age.
        left -= 5 * smooth(u / 2.2, v / 6, 0, 71)
        if smooth(u / 3, v / 4, 3, 72) > 0.8 and left < 14:
            return None, None
    if left < 0:
        return None, None
    # One surface over the three sails, so that the pattern runs on.
    across = u + {"sail1": 0, "sail2": 22, "sail3": 48}[skin]
    grain = smooth(across / 3, v / 5, 7, 73)
    body = pick(k["sail"], 0.3 + v / 14 + grain * 1.3)
    rim = max(0, 1 - left / 9)
    glow = None
    if bone:
        return pick(k["horn"], 1 + grain * 1.5), lit(k, 1, 0.25 + 0.5 * v / 36) if name != "frost" else lit(k, 2, 0.6)
    if name == "void":
        cloud = smooth(across / 11, v / 8, 1, 81) * 0.7 + smooth(across / 4, v / 4, 1, 82) * 0.3
        h = hash3(int(across), int(v), 3, 83)
        if h > 0.965:
            glow = lit(k, 3 if h > 0.985 else 2, 1)
        elif cloud > 0.45:
            glow = lit(k, (cloud - 0.45) * 9, 0.25 + (cloud - 0.45) * 2.2)
        if left < 1.2:
            glow = lit(k, 1, 0.8)
    elif name == "ember":
        a, b, _ = cells(across / 7, v / 10, 0.5, 84)
        if left < 1.3:
            glow = lit(k, 3, 1)
        elif left < 5 + 3 * grain:
            glow = lit(k, 2.6 - left / 3, 0.95 - left / 12)
        elif b - a < 0.09:
            glow = lit(k, 1.8 - (b - a) * 10, 0.95)
    elif name == "frost":
        a, b, who = cells(across / 6, v / 9, 0.5, 85)
        if b - a < 0.08:
            glow = lit(k, 2 + rim, 0.9)
        elif left < 1.3:
            glow = lit(k, 3, 1)
        elif who > 0.55:
            glow = lit(k, 1 + who, 0.2 + 0.4 * rim)
    elif name == "bloom":
        s = (v * 0.75 + across * 0.55) % 8
        a, _, who = cells(across / 9, v / 9, 0.5, 86)
        if left < 4 and left > 0 and grain > 0.35:
            glow = lit(k, 2.4 - left / 2.5, 0.9)
        elif who > 0.35 and a < 0.11:
            glow = lit(k, 3, 1)
        elif who > 0.35 and a < 0.27:
            glow = lit(k, 1.2 + who, 0.95)
        elif s < 1:
            body = pick(k["sail"], 3.5)
            glow = lit(k, 0, 0.18)
    elif name == "sun":
        cx, cy = 48, -6
        ang = math.degrees(math.atan2(v - cy, across - cx))
        r = math.hypot(v - cy, across - cx)
        if ang % 15 < 5 - r / 16:
            glow = lit(k, 3 - r / 18, 0.95)
        if abs(r - 17) < 0.7 or left < 1.3:
            glow = lit(k, 2.5, 1)
    elif name == "soul":
        wisp = smooth(across / 3.2, v / 11, 2, 87)
        if left < 1.2:
            glow = lit(k, 2, 1)
        elif wisp > 0.55:
            glow = lit(k, (wisp - 0.5) * 7, 0.2 + v / 45 + (wisp - 0.55))
    elif name == "tide":
        wave = v + 2.6 * math.sin(across / 4.5) + 1.2 * math.sin(across / 1.9)
        if wave % 9 < 1.1:
            glow = lit(k, 1.2 + v / 18, 0.9)
        elif left < 1.3:
            glow = lit(k, 2.4, 1)
        else:
            a, _, who = cells(across / 5, v / 5, 0.5, 88)
            if a < 0.16 and who > 0.5:
                glow = lit(k, 3, 1)
    return body, glow


# --- Every pixel ---

def paint(name, skin, face, p, here, bone):
    """p: where the pixel is on the animal. here: its column, row and the size of the face it is on. Gives the plain color and the glowing one."""
    k = KINDS[name]
    x, y, z = p
    i, j, w, h = here
    rim = min(i, w - 1 - i, j, h - 1 - j)
    fine = hash3(math.floor(x * 1.01), math.floor(y * 1.01), math.floor(z * 1.01), 91)
    broad = smooth(x / 5, y / 5, z / 6, 92)
    if skin in ("sail1", "sail2", "sail3"):
        return sail(name, k, skin, i + 0.5, j + 0.5)
    if skin == "hide":
        row = math.floor(y / 2) if face not in ("top", "belly") else math.floor(x / 2)
        scale = (math.floor(z) + (row % 2) * 2) % 4
        t = 1.3 + 1.6 * broad + 0.8 * fine
        t += {"top": 0.5, "belly": -0.3}.get(face, 0)
        t += -0.9 if scale == 0 else 0.5 if scale == 1 else 0
        if face not in ("top", "belly"):
            t += 0.9 if j == 0 else -0.8 if j == h - 1 else 0
        if face == "belly" and w > 5 and not bone.startswith(("wing", "mid", "arm", "thigh")):
            seam = math.floor(z) % 4 == 0
            return pick(k["belly"], (0 if seam else 1.3) + 1.4 * broad + 0.5 * fine), lit(k, 1, 0.55) if seam and name != "frost" else None
        return pick(k["hide"], t), marks(name, k, p, face)
    if skin == "lid":
        return pick(k["hide"], 0.4 if j == h - 1 else 1.4 + 1.3 * broad + 0.7 * fine), None
    if skin in ("plate", "jaw"):
        seam = math.floor(z) % 4 == 0
        if skin == "jaw" and face == "top":
            return (92, 28, 40), lit(k, 1, 0.5)
        return pick(k["belly"], (0 if seam else 1.4) + 1.3 * broad + 0.5 * fine), lit(k, 1.5, 0.8) if seam and skin == "plate" else None
    if skin == "snout":
        if face == "north":
            hole = j == 1 and i in (1, w - 2)
            return pick(k["hide"], 0 if hole else 3), lit(k, 1.5, 0.8) if hole else None
        if face == "belly":
            return (92, 28, 40), None
        return pick(k["hide"], 2 + 1.4 * broad + fine + (0.8 if j == 0 else 0) - (1.2 if j == h - 1 else 0)), None
    if skin == "spike":
        top = 1 - j / max(1, h - 1) if face not in ("top", "belly") else 1
        return pick(k["horn"], 0.4 + 2.6 * top + 0.6 * fine), lit(k, 0.2 + top, 0.6 * top) if top > 0.5 else None
    if skin == "spiketip":
        return pick(k["horn"], 2 + fine), lit(k, 1.1 + 1.3 * fine, 0.9)
    if skin == "horn":
        ring = math.floor(z) % 3 == 0
        return pick(k["horn"], 0.6 + 1.5 * broad + fine - (0.8 if ring else 0) + (0.7 if j == 0 else 0)), lit(k, 1, 0.55) if ring and name in ("ember", "soul", "frost", "void") else None
    if skin == "horntip":
        return pick(k["horn"], 2.4 + fine), lit(k, 1.5 + fine, 0.7) if name != "bloom" else None
    if skin == "bud":
        return pick(k["glow"], 0.4 + fine * 1.2 + (0.8 if rim else 0)), lit(k, 0.8 + (1.6 if rim else 0) + 0.5 * fine, 1)
    if skin == "claw":
        return pick(k["horn"], 1.5 + fine + (1 if j == 0 else 0)), None
    if skin == "tooth":
        return (236, 230, 214), None
    if skin == "leather":
        edge = rim == 0
        return ((62, 36, 22) if edge else pick(ramp("7a4a2a", "8a5631", "9a6239"), 3 * broad * fine + fine)), None
    if skin == "strap":
        inside = h == 16 and w <= 3 and rim == 0
        return pick(ramp("4a2c1b", "5a3621", "6a4128"), 0.5 + 2 * fine) if not inside else (52, 31, 19), None
    if skin == "metal":
        return pick(ramp("8f6b1f", "c99a34", "f2cd62"), 0.6 + 1.5 * fine + (0.6 if j == 0 else 0)), None
    if skin in ("fin", "fan", "spade"):
        if skin == "spade":
            cu, cv = abs(i + 0.5 - w / 2) / (w / 2), (j + 0.5) / h
            if name == "bloom":
                keep = cu < math.sin(math.pi * min(1, cv * 1.02) ** 0.75) * 0.95
            else:
                keep = cu < (cv / 0.38 if cv < 0.38 else ((1 - cv) / 0.62) ** 0.9)
            mid, out = cu, max(cu, cv)
        else:
            # A fan spreads from the middle of the edge it grows from.
            du, dv = (i + 0.5) / w, (j + 0.5 - h / 2) / (h / 2)
            r, a = math.hypot(du, dv * 0.75), math.degrees(math.atan2(dv, du))
            ray = (a + 180) % 24
            keep = r < 0.96 - 0.16 * abs(ray - 12) / 12 if skin == "fan" else r < 0.98 - 0.2 * abs(ray - 12) / 12
            mid, out = (0 if ray < 3.5 else 0.5), r
        if not keep:
            return None, None
        if mid < 0.13:
            return pick(k["horn"], 1.5 + fine), lit(k, 1.5, 0.8)
        return pick(k["sail"], 0.8 + 2.4 * out + 0.8 * fine), lit(k, 3 * out - 0.6 + fine * 0.6, 0.15 + 0.7 * out * out)
    raise ValueError(skin)

