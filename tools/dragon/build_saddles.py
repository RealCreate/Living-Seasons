#!/usr/bin/env python3
"""Makes the dragon saddles: their shape (assets/livingseasons/dragon/saddle.json), the textures of all looks, and the items.

Run from anywhere: python3 tools/dragon/build_saddles.py
Needs Pillow. Everything is drawn by this file; there is no other source for the pictures.

All looks share the seats, the bags and the straps, and each adds some parts of its own (the bones look_*). The cloth is
painted in gray on a texture of its own, because the game gives it the color that it was dyed in. Places are those of the
body bone of build_dragon.py: 16 to a block, y down, the head towards -z, and the back of the dragon at about y = -8.
"""
import json
import math
from pathlib import Path

from PIL import Image

import build_dragon as bd
from build_dragon import bone, box, pair
from paint import hash3, pick, ramp, smooth

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
DATA = RES / "data"
SIZE, HEIGHT = 128, 128
LOOKS = {
    "traveler": dict(leather=ramp("2f1a10", "4a2a18", "6b3f24", "8a5631", "a9713f", "c9935a"), metal=ramp("5f4314", "8f6b1f", "c99a34", "f2cd62", "fff0b0"),
                     bag=ramp("3b2415", "5c3a20", "7d5330", "9a6c42", "b98a5a", "d3a877"), trim=ramp("8a6a3a", "c7a566", "eedba4"), wood=ramp("3a2413", "58391e", "785128", "946a38"), glow=None),
    "northern": dict(leather=ramp("16110f", "261d19", "3a2d26", "52413a", "6d5a4f", "8b776a"), metal=ramp("2b3036", "4a525b", "78838e", "aab6c1", "e4eef5"),
                     bag=ramp("201916", "352a24", "4d3f36", "68584c", "857465", "a29283"), trim=ramp("6e7c88", "aebcc6", "eef4f7"), wood=ramp("2a1c14", "42301f", "5d4630", "7a6044"), glow=None),
    "royal": dict(leather=ramp("22060b", "3d0c14", "5e141f", "80202c", "a5343c", "c9565a"), metal=ramp("7a4f0e", "b07a1a", "e6b335", "ffdf70", "fff8cf"),
                  bag=ramp("2a0a12", "46121c", "681c29", "8a2a37", "ab414a", "cb6266"), trim=ramp("b07a1a", "ffd65c", "fff3b8"), wood=ramp("2c1410", "472019", "663023", "844332"), glow=None),
    "voidforged": dict(leather=ramp("0a0712", "150f22", "221937", "33274f", "493a6b", "65548c"), metal=ramp("2a1f45", "483670", "7258a3", "a78cd8", "e6d8ff"),
                       bag=ramp("0e0a18", "1a1429", "2a2140", "3c3058", "524474", "6e5e95"), trim=ramp("c46a10", "ffb03a", "fff0b0"), wood=ramp("120d1e", "1e1732", "2e2549", "413563"), glow=ramp("d8700f", "ffa42e", "ffd471", "fff8dc")),
}
# What the cloth looks like before anyone dyes it.
CLOTH = {"traveler": 0xA8432F, "northern": 0x4F6E8C, "royal": 0x7A1FA0, "voidforged": 0x3A2A8C}


def shape():
    # The wings grow out of the shoulders at z = -14 to -9 and their skin runs along the back from there to the hips, at
    # y = -7. So nothing may stand out over the sides at that height: the cloth hangs down in front of the wings and
    # again below them, and what is on the back stays narrow.
    s = bone("saddle", None, (0, 0, 0))
    box(s, (-9.5, -10, -20), (19, 1, 5), "blanket")
    box(s, (-5.5, -9.8, -15), (11, 1, 9), "blanket")
    box(s, (-7, -9, -6), (14, 2, 20), "blanket")
    pair("apron_*", "saddle", (9.3, -10, -20), (0, 0, -0.05), [((0, 0, 0), (1, 10, 5), "drop")])
    pair("drop_*", "saddle", (8.1, -4, -5.5), (0, 0, -0.02), [((0, 0, 0), (1, 12, 8), "drop")])
    box(s, (-7.5, -7.5, -1), (15, 15, 3), "girth")
    box(s, (-8.5, -5, -20.5), (17, 2, 5), "strap")
    # The front seat is on the shoulders, between the wings, with a pommel to hold on to.
    box(s, (-5, -11, -15), (10, 2, 9), "seat")
    box(s, (-3, -14, -17), (6, 5, 2), "leather")
    box(s, (-2, -16, -17), (4, 2, 2), "metal")
    cantle = bone("cantle", "saddle", (0, -10, -7))
    cantle["rot"][0] = -0.18
    box(cantle, (-5, -5, 0), (10, 5, 2), "back")
    # The second seat: on a frame, so that whoever sits there sees over the one in front.
    box(s, (-5, -13, -4), (10, 5, 8), "frame")
    box(s, (-5, -15, -4.5), (10, 2, 8), "cushion")
    pair("grip_*", "saddle", (5, -15, -4), (0, 0, 0), [((0, -2, 0), (1, 1, 6), "metal"), ((0, -1, 0), (1, 5, 1), "metal"), ((0, -1, 5), (1, 5, 1), "metal")])
    rest = bone("rest", "saddle", (0, -13, 3.5))
    rest["rot"][0] = -0.12
    box(rest, (-5, -9, 0), (10, 9, 2), "back")
    # The bags stand behind it on a board, before the tail begins, and a roll of cloth lies on them.
    box(s, (-7.5, -10, 5), (15, 1, 9), "frame")
    pair("bag_*", "saddle", (4.4, -12, 9.5), (0, 0, 0.05), [((-3.5, -6, -4), (7, 8, 8), "bag"), ((-4, -7, -4.5), (8, 3, 9), "flap"), ((2.9, -2, -1), (1, 3, 2), "metal")])
    box(s, (-7, -23, 7), (14, 5, 5), "roll")
    # Stirrups.
    pair("stirrup_*", "saddle", (10, -9, -18.5), (0, 0, -0.05), [((0.6, 0, 0.5), (1, 9, 1), "strap"), ((0, 9, -1), (2, 1, 4), "metal"), ((0, 6, -1), (2, 3, 1), "metal"), ((0, 6, 2), (2, 3, 1), "metal")])
    shape_looks()


def shape_looks():
    # A lantern, a coil of rope and a pan.
    t = bone("look_traveler", "saddle", (0, 0, 0))
    box(t, (-0.5, -25, 14), (1, 17, 1), "wood")
    box(t, (-0.5, -25, 15), (1, 1, 4), "wood")
    lamp = bone("lamp", "look_traveler", (0, -24, 18))
    box(lamp, (-2, 1, -2), (4, 1, 4), "metal")
    box(lamp, (-1.5, 2, -1.5), (3, 4, 3), "lamp")
    box(lamp, (-2, 6, -2), (4, 1, 4), "metal")
    coil = bone("coil", "look_traveler", (-8.7, -13.5, 9.5))
    box(coil, (-1, -3, -3), (2, 6, 6), "rope")
    # Fur, round shields and tusks.
    n = bone("look_northern", "saddle", (0, 0, 0))
    box(n, (-5.5, -12, -14.5), (11, 1, 8), "fur")
    pair("mane_*", "look_northern", (5.5, -12, -14.5), (0, 0, 0.1), [((-0.5, 0, 0), (1, 3, 8), "furry")])
    box(n, (-6, -23.5, 3), (12, 3, 4), "fur")
    pair("shield_*", "look_northern", (8.6, -13.5, 9.5), (0, 0, 0.05), [((0, -5, -5), (1, 10, 10), "shield"), ((0.6, -1.5, -1.5), (1, 3, 3), "metal")])
    pair("tusk_*", "look_northern", (3, -12, -16.5), (0.5, 0, 0.55), [((-1, -6, -1), (2, 6, 2), "bone")])
    pair("tusk_tip_*", "tusk_*", (0, -6, 0), (0.55, 0, -0.5), [((-0.5, -5, -0.5), (1, 5, 1), "bone")])
    # A crown on the high back, and two banners in the wind.
    r = bone("look_royal", "saddle", (0, 0, 0))
    box(r, (-6, -24, 4.5), (12, 2, 2), "metal")
    box(r, (-1.5, -29, 4), (3, 5, 3), "jewel")
    pair("point_*", "look_royal", (4, -24, 5.5), (0, 0, 0.18), [((-1, -3, -1), (2, 3, 2), "metal"), ((-0.5, -5, -0.5), (1, 2, 1), "metal")])
    pair("pole_*", "look_royal", (6.8, -10, 13.5), (-0.28, 0, 0.16), [((-0.5, -22, -0.5), (1, 23, 1), "metal"), ((-1, -24, -1), (2, 2, 2), "metal")])
    pair("banner_*", "pole_*", (0, -21, 0.5), (0.28, 0, -0.1), [((0, 0, 0), (0, 11, 14), "banner", ["east"])])
    # Crystals of amber grow out of dark plates.
    v = bone("look_voidforged", "saddle", (0, 0, 0))
    box(v, (-4, -17, -18), (8, 7, 1), "plate")
    for name, x, y, z, rx, rz, h in (("a", 0, -22, 5, -0.25, 0, 9), ("b", 3.5, -21, 5, -0.25, 0.4, 7), ("c", -3.5, -21, 5, -0.25, -0.4, 7), ("d", 6, -18, 5, -0.2, 0.8, 5), ("e", -6, -18, 5, -0.2, -0.8, 5)):
        shard = bone("shard_" + name, "look_voidforged", (x, y, z))
        shard["rot"][:] = [rx, 0, rz]
        box(shard, (-1, -h, -1), (2, h, 2), "crystal")
        box(shard, (-0.5, -h - 2, -0.5), (1, 2, 1), "crystal")
    pair("plate_*", "look_voidforged", (10.1, -10.4, -20.5), (0, 0, -0.12), [((0, 0, 0), (1, 6, 6), "plate")])
    pair("guard_*", "look_voidforged", (9, -4, -5.5), (0, 0, -0.06), [((0, 0, 0), (1, 5, 4), "plate"), ((0, 1, 4), (1, 5, 4), "plate")])


# --- Painting ---

def noise(p, seed=0):
    return hash3(math.floor(p[0] * 1.01 + 40), math.floor(p[1] * 1.01 + 40), math.floor(p[2] * 1.01 + 40), seed)


def paint(look, skin, face, p, here):
    """Gives the plain color, the light, and the gray of the cloth."""
    k = dict(LOOKS[look], glow=LOOKS[look]["glow"] or LOOKS["voidforged"]["glow"])
    x, y, z = p
    i, j, w, h = here
    rim = min(i, w - 1 - i, j, h - 1 - j)
    fine, broad = noise(p, 7), smooth(x / 4, y / 4, z / 4, 17)
    side = face not in ("top", "belly")
    light = 0.9 if face == "top" else -0.9 if face == "belly" else 0.9 if j == 0 else -0.7 if j == h - 1 else 0
    if skin in ("leather", "seat", "back"):
        t = 1.5 + 1.3 * broad + 0.7 * fine + light
        if skin == "seat" and face == "top":
            # Worn smooth in the middle, by many hours in the air.
            t += 1.2 * max(0, 1 - math.hypot((i + 0.5) / w - 0.5, (j + 0.5) / h - 0.5) * 2.6) - 0.5
        if rim == 0 and w > 4 and h > 3:
            return pick(k["leather"], 0.6 + fine * 0.8 + (1 if j == 0 else 0)), None, None
        if rim == 1 and w > 6 and h > 4:
            if (i + j) % 2 == 0:
                return pick(k["trim"], 0.6 + fine), None, None
            t -= 0.8
        if skin == "back" and face in ("north", "south") and w >= 10:
            cx, cy = abs(i + 0.5 - w / 2), abs(j + 0.5 - h / 2)
            if look == "voidforged" and (abs(cx + cy - 2.5) < 0.55 or cx < 1 and cy < 1):
                return pick(k["trim"], 1 + fine), (*pick(k["glow"], 1.4 + 1.2 * fine), 255), None
            if look != "voidforged" and cx + cy < 2.6:
                return pick(k["metal"], 1.2 + 1.8 * (1 - (cx + cy) / 2.6) + (0.8 if j < h / 2 else -0.4)), None, None
            # Quilted.
            if (i + j) % 4 == 0 or (i - j) % 4 == 0:
                t -= 0.9
            elif (i + j) % 4 == 2 and (i - j) % 4 == 2:
                t += 0.8
        return pick(k["leather"], t), None, None
    if skin in ("strap", "girth"):
        if skin == "girth" and side and face in ("west", "east") and h > 8 and 3 <= j <= 6 and not (j in (4, 5) and i == 1):
            return pick(k["metal"], 1.6 + fine + (1 if j == 3 else -0.8 if j == 6 else 0)), None, None
        hole = i == w // 2 and j % 3 == 1 and w > 1
        return pick(k["leather"], 0.2 if hole else 1.2 + fine + (0.7 if i == 0 else -0.4 if i == w - 1 else 0)), None, None
    if skin == "metal":
        return pick(k["metal"], 1.1 + 1.4 * fine * broad + light * 1.3 + (0.5 if i == 0 else -0.5 if i == w - 1 and w > 1 else 0)), None, None
    if skin in ("frame", "wood"):
        plank = (j if side else i) % 4
        t = 1.2 + 1.2 * smooth(x / 9, y / 2, z / 9, 27) + 0.6 * fine + light * 0.6
        if plank == 3 and skin == "frame":
            t = 0.1 + 0.5 * fine
        if skin == "frame" and side and (i in (0, w - 1)) and j < h:
            return pick(k["metal"], 1 + fine + (1 if j == 0 else 0)), None, None
        return pick(k["wood"], t), None, None
    if skin == "bag":
        t = 1.4 + 1.5 * broad + 0.7 * fine + light - (0.5 if side and j > h * 0.6 else 0)
        if side and rim == 0:
            return pick(k["bag"], 0.6 + fine), None, None
        if side and rim == 1 and (i + j) % 2 == 0:
            return pick(k["trim"], 0.4 + fine), None, None
        if side and abs(i + 0.5 - w / 2) < 1:
            return pick(k["leather"], 0.9 + fine), None, None
        return pick(k["bag"], t), None, None
    if skin == "flap":
        if side and j == h - 1:
            return pick(k["metal"], 1.4 + fine) if i % 3 == 1 else pick(k["leather"], 0.4 + fine), None, None
        t = 2 + 1.4 * broad + 0.7 * fine + light * 0.8
        if not side and (abs(i + 0.5 - w / 2) < 1 or rim == 0):
            return pick(k["leather"], 1 + fine + (1 if rim == 0 else 0)), None, None
        return pick(k["bag"], t), None, None
    if skin in ("blanket", "drop", "cushion", "roll", "banner"):
        return cloth(look, k, skin, face, p, here, rim, fine)
    if skin == "lamp":
        warm = ramp("c96a12", "ffb03a", "ffe08a", "fffbe0")
        frame = i in (0, w - 1) and j in (0, h - 1)
        c = pick(warm, 1 + 2 * (1 - abs(j + 0.5 - h / 2) / h * 2) + fine)
        return (pick(k["metal"], 1), None, None) if frame else (c, (*c, 255), None)
    if skin == "rope":
        r = math.hypot(i + 0.5 - w / 2, j + 0.5 - h / 2)
        if face in ("west", "east"):
            if r > 3.2 or r < 1:
                return None, None, None
            return pick(ramp("7a5f33", "a68850", "cbb079", "e6d3a0"), 0.6 + (2 if (i + j) % 2 else 0.6) + fine), None, None
        return pick(ramp("7a5f33", "a68850", "cbb079"), (i + j) % 3), None, None
    if skin in ("fur", "furry"):
        if skin == "furry" and side and j >= h - 2 - (1 if hash3(i, 3, w, 5) > 0.5 else 0) and hash3(i, j, w, 6) > 0.35 + 0.2 * (h - 1 - j):
            return None, None, None
        tuft = smooth(i / 1.3, j / 2.6, z, 33)
        t = 0.4 + 3.2 * tuft + 0.9 * fine + light * 0.6
        return pick(ramp("6d6153", "8d8070", "ada08e", "cdc2b0", "e8e0d2", "fbf7ee"), t), None, None
    if skin == "shield":
        r = math.hypot(i + 0.5 - w / 2, j + 0.5 - h / 2)
        if face not in ("west", "east"):
            return None, None, None
        if r > 5.1:
            return None, None, None
        if r > 4:
            return pick(k["metal"], 1.2 + (1.5 if j < h / 2 else 0) + fine), None, None
        quarter = (i < w / 2) != (j < h / 2)
        if quarter:
            return None, None, max(0, min(255, int(150 + 50 * fine + 25 * (i % 3 == 0) * -1)))
        return pick(ramp("a89b86", "c6baa4", "e2d8c5"), 0.4 + 2 * fine - (0.8 if i % 3 == 0 else 0)), None, None
    if skin == "bone":
        return pick(ramp("a5977a", "c9bd9f", "e8dfc6", "fdf9ec"), 0.8 + 1.4 * fine + light * 0.6 + (0.6 if i == 0 else 0)), None, None
    if skin == "jewel":
        if rim == 0 and h > 3:
            return pick(k["metal"], 2 + fine + light), None, None
        return pick(ramp("8a0f2a", "d8214a", "ff6b86", "ffd6dd"), 0.8 + 2.4 * fine), None, None
    if skin == "crystal":
        up = 1 - (j + 0.5) / h if side else 0.5
        c = pick(k["glow"], 0.2 + 2 * up + 0.8 * fine + (0.8 if i == 0 else 0))
        return c, (*c, int(150 + 105 * up)), None
    if skin == "plate":
        if rim == 0:
            return pick(k["metal"], 1.4 + fine + light), None, None
        if w > 3 and h > 3 and (i + 2 * j) % 5 == 0 and rim == 1:
            c = pick(k["glow"], 0.8 + 1.6 * fine)
            return c, (*c, 230), None
        return pick(k["leather"], 1.6 + 1.6 * broad + 0.7 * fine + light), None, None
    raise ValueError(skin)


def cloth(look, k, skin, face, p, here, rim, fine):
    x, y, z = p
    i, j, w, h = here
    weave = 8 if (i + j) % 2 else 0
    if skin == "drop":
        if face not in ("west", "east"):
            return None, None, 120
        fringe = {"traveler": 2, "northern": 3, "royal": 3, "voidforged": 2}[look]
        # The lower edge: fringes, or points.
        if look in ("traveler", "royal"):
            if j >= h - fringe:
                return (pick(k["trim"], 0.3 + 1.6 * fine + (0.6 if j == h - fringe else 0)), None, None) if i % 2 == 0 or j == h - fringe else (None, None, None)
        else:
            tooth = abs((i % 6) - 2.5)
            if j >= h - fringe - 1 and j - (h - fringe - 1) > 2.6 - tooth:
                return None, None, None
        body = h - fringe
        edge = min(i, w - 1 - i, body - 1 - j)
        gray = 168 + 34 * math.sin(i * 1.05 + 0.8 * math.sin(j * 0.4)) * (0.35 + 0.65 * j / h) + 22 * fine - weave - (30 if edge == 0 else 0)
        # The pattern in the middle of the cloth, sewn on.
        cx, cy = i + 0.5 - w / 2, j + 0.5 - body / 2
        if edge == 1:
            return pick(k["trim"], 0.8 + 1.2 * fine), glow(k, fine) if look == "voidforged" and (i + j) % 3 == 0 else None, None
        sign = {
            # A compass star.
            "traveler": abs(cx) * abs(cy) < 0.8 and abs(cx) + abs(cy) < 4,
            # A knot.
            "northern": abs(max(abs(cx), abs(cy)) - 2.5) < 0.6 or abs(abs(cx) - abs(cy)) < 0.3 and abs(cx) < 2,
            # A lily.
            "royal": (abs(cx) < 0.9 and -4 < cy < 3) or abs(math.hypot(abs(cx) - 2.2, cy + 0.6) - 1.4) < 0.6 or abs(cy - 1.5) < 0.5 and abs(cx) < 2.6,
            # A ring with an eye.
            "voidforged": abs(math.hypot(cx, cy) - 3.2) < 0.55 or math.hypot(cx, cy) < 1,
        }[look]
        if sign:
            return pick(k["trim"], 0.9 + 1.4 * fine + (0.5 if cy < 0 else 0)), glow(k, fine) if look == "voidforged" else None, None
        return None, None, clamp(gray)
    if skin == "blanket":
        gray = 176 + 20 * smooth(x / 3, y, z / 5, 41) + 18 * fine - weave
        if face == "top" and min(j, h - 1 - j) == 1 or face == "south" and j == 0:
            return pick(k["trim"], 0.7 + 1.3 * fine), None, None
        return None, None, clamp(gray - (40 if rim == 0 and face != "top" else 0))
    if skin == "cushion":
        if face == "top":
            bx, by = (i + 0.5) % 5 - 2.5, (j + 0.5) % 4 - 2
            if abs(bx) < 0.6 and abs(by) < 0.6:
                return pick(k["metal"], 3), None, None
            gray = 150 + 16 * min(3, math.hypot(bx, by)) + 16 * fine - weave
        else:
            if j == h - 1:
                return pick(k["trim"], 0.5 + 1.4 * fine), None, None
            gray = 170 + 16 * fine - weave
        return None, None, clamp(gray)
    if skin == "roll":
        if face in ("west", "east"):
            r = math.hypot(i + 0.5 - w / 2, j + 0.5 - h / 2)
            return None, None, clamp(120 + (70 if int(r * 1.4 + math.atan2(j - h / 2, i - w / 2) / math.tau) % 2 else 0) + 14 * fine)
        if i in (2, 3, w - 4, w - 3):
            return pick(k["leather"], 1.6 + fine + (1 if i in (2, w - 4) else 0) + (0.8 if j == 0 else 0)), None, None
        gray = {"top": 215, "belly": 105}.get(face, 205 - 22 * j) + 14 * fine - weave
        return None, None, clamp(gray)
    # A banner with a swallow tail.
    if skin == "banner":
        far = i / w if True else 0
        if (i > w - 5 and abs(j + 0.5 - h / 2) < (i - (w - 5)) * 1.1) or (w - 1 - i > w - 5 and False):
            return None, None, None
        if j in (0, h - 1):
            return pick(k["trim"], 1 + 1.3 * fine), None, None
        if abs(i + 0.5 - 4) + abs(j + 0.5 - h / 2) < 2.6:
            return pick(k["metal"], 1.6 + 1.8 * fine), None, None
        return None, None, clamp(178 + 38 * math.sin(i * 0.95 + j * 0.25) + 14 * fine - weave)


def glow(k, fine):
    return (*pick(k["glow"], 0.8 + 1.8 * fine), 235)


def clamp(v):
    return max(0, min(255, int(v)))


def textures(spots):
    folder = ASSETS / "textures/entity/dragon/saddle"
    folder.mkdir(parents=True, exist_ok=True)
    for look in LOOKS:
        plain, tinted, shine = (Image.new("RGBA", (SIZE, HEIGHT)) for _ in range(3))
        for group in spots:
            b, _, c = group[0]
            at = bd.flat(b["name"])
            for face, px, py, p, here in bd.texels(c):
                color, light, gray = paint(look, c["skin"], face, tuple(a + q for a, q in zip(at, p)), here)
                if color:
                    plain.putpixel((px, py), (*color, 255))
                if light:
                    shine.putpixel((px, py), light)
                if gray is not None:
                    tinted.putpixel((px, py), (gray, gray, gray, 255))
        plain.save(folder / f"{look}.png")
        tinted.save(folder / f"{look}_cloth.png")
        shine.save(folder / f"{look}_glow.png")


# --- Items ---

ICON = [
    "................",
    "...........bb...",
    "..........bBBb..",
    "..pp......bBBb..",
    ".pPPp....lbBBb..",
    ".pPLLl..llLbbgg.",
    "..lLLLllLLLgGGg.",
    "..lLLLLLLLlgGGGg",
    ".ccllllllllgGGGg",
    ".cCCCCCCCCCgGmGg",
    ".cCCCtCCCCCcggg.",
    "..cCtttCCCCc....",
    "..cCCtCCCCCc....",
    "..cCCCCCCCCc....",
    "..t.t.t.t.t.....",
    "................",
]


def icon(look):
    k = LOOKS[look]
    plain, tinted = Image.new("RGBA", (16, 16)), Image.new("RGBA", (16, 16))
    for y, row in enumerate(ICON):
        for x, ch in enumerate(row):
            fine = hash3(x, y, 3, 77)
            lit = 0.6 if y and ICON[y - 1][x] != ch else 0
            if ch == ".":
                continue
            if ch in "cC":
                g = clamp((205 if ch == "C" else 120) + 34 * fine - (14 if (x + y) % 2 else 0))
                tinted.putpixel((x, y), (g, g, g, 255))
                continue
            color = {"l": lambda: pick(k["leather"], 0.6 + fine), "L": lambda: pick(k["leather"], 2.4 + 1.6 * fine + lit), "p": lambda: pick(k["metal"], 0.6 + fine), "P": lambda: pick(k["metal"], 2.6 + fine),
                     "b": lambda: pick(k["leather"], 0.4 + fine), "B": lambda: pick(k["leather"], 2 + 1.6 * fine + lit), "g": lambda: pick(k["bag"], 0.3 + fine), "G": lambda: pick(k["bag"], 2.6 + 1.6 * fine + lit),
                     "m": lambda: pick(k["metal"], 3), "t": lambda: pick(k["trim"], 0.9 + 1.4 * fine)}[ch]()
            plain.putpixel((x, y), (*color, 255))
    extra = {
        "traveler": [(12, 0, "f2cd62"), (12, 1, "ffe08a")],
        "northern": [(1, 2, "fdf9ec"), (0, 1, "e8dfc6"), (2, 5, "fbf7ee"), (3, 5, "cdc2b0"), (4, 6, "e8e0d2"), (5, 6, "ada08e"), (3, 6, "fbf7ee"), (11, 0, "e8e0d2"), (12, 0, "cdc2b0")],
        "royal": [(10, 0, "e6b335"), (11, 0, "ff6b86"), (12, 0, "ffdf70"), (13, 0, "e6b335")],
        "voidforged": [(10, 0, "ffa42e"), (11, 0, "fff8dc"), (12, 0, "ffd471"), (13, 1, "ffa42e"), (1, 3, "ffd471")],
    }[look]
    for x, y, c in extra:
        plain.putpixel((x, y), (*ramp(c)[0], 255))
    return plain, tinted


NAMES = {"traveler": "Traveler's Dragon Saddle", "northern": "Northern Dragon Saddle", "royal": "Royal Dragon Saddle", "voidforged": "Voidforged Dragon Saddle"}
# What turns any dragon saddle into this one. What is in the bags stays there.
TURNS = {"traveler": "minecraft:leather", "northern": "minecraft:iron_block", "royal": "minecraft:gold_block", "voidforged": "livingseasons:ender_amber"}
TEXTS = {
    "livingseasons.dragon_saddle.tip": "Two seats and bags for a grown dragon of your own",
    "livingseasons.dragon_saddle.tip2": "Can be dyed. Keeps what is in its bags.",
    "livingseasons.dragon_saddle.bags": "%s's Saddlebags",
    "livingseasons.dragon_saddle.card": "%s on the bags: open them",
    "livingseasons.dragon_saddle.controls": "%s opens the saddlebags",
    "livingseasons.dragon_saddle.gunner": "Whoever sits behind can press %s too: the dragon breathes where they look",
}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n")


def items():
    ids = [f"livingseasons:{look}_dragon_saddle" for look in LOOKS]
    write(DATA / "livingseasons/tags/item/dragon_saddles.json", {"values": ids})
    recipes = {"traveler_dragon_saddle": {
        "type": "minecraft:crafting_shaped", "category": "equipment",
        "key": {"L": "minecraft:leather", "W": "#minecraft:wool", "C": "minecraft:chest", "S": "minecraft:saddle", "D": "livingseasons:dragon_scale"},
        "pattern": ["LWL", "CSC", "DLD"], "result": {"id": "livingseasons:traveler_dragon_saddle"}}}
    for look in LOOKS:
        name = f"{look}_dragon_saddle"
        plain, tinted = icon(look)
        folder = ASSETS / "textures/item"
        plain.save(folder / f"{name}.png")
        tinted.save(folder / f"{name}_cloth.png")
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"livingseasons:item/{name}_cloth", "layer1": f"livingseasons:item/{name}"}})
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"livingseasons:item/{name}", "tints": [{"type": "minecraft:dye", "default": CLOTH[look] - 0x1000000}]}})
        others = [i for i in ids if i != f"livingseasons:{name}"]
        recipes[name if look != "traveler" else "traveler_dragon_saddle_again"] = {"type": "minecraft:crafting_transmute", "category": "equipment", "group": "dragon_saddle", "input": others,
                                                                                  "material": TURNS[look], "result": {"id": f"livingseasons:{name}"}}
        recipes[f"{name}_dyed"] = {"type": "minecraft:crafting_dye", "dye": "#minecraft:dyes", "group": "dyed_dragon_saddle", "result": {"id": f"livingseasons:{name}"}, "target": f"livingseasons:{name}"}
    for name, recipe in recipes.items():
        write(DATA / f"livingseasons/recipe/{name}.json", recipe)
        part = {"items": "livingseasons:dragon_scale"} if name == "traveler_dragon_saddle" else {"items": "#livingseasons:dragon_saddles"}
        write(DATA / f"livingseasons/advancement/recipes/{name}.json", {
            "parent": "minecraft:recipes/root",
            "criteria": {"has_part": {"conditions": {"items": [part]}, "trigger": "minecraft:inventory_changed"},
                         "has_the_recipe": {"conditions": {"recipes": f"livingseasons:{name}"}, "trigger": "minecraft:recipe_unlocked"}},
            "requirements": [["has_the_recipe", "has_part"]], "rewards": {"recipes": [f"livingseasons:{name}"]}})
    path = ASSETS / "lang/en_us.json"
    lang = json.loads(path.read_text())
    lang.update({f"item.livingseasons.{look}_dragon_saddle": name for look, name in NAMES.items()})
    lang.update(TEXTS)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    bd.BONES.clear()
    bd.SIZE, bd.HEIGHT = SIZE, HEIGHT
    shape()
    spots = bd.layout()
    bd.write_shape("dragon/saddle.json")
    textures(spots)
    items()
