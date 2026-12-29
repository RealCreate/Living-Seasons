#!/usr/bin/env python3
"""Draws the robbers who camp beside the roads, 128x64 each like the companions, and their spawn egg. Run it from anywhere."""
import json
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "band"))
import build_band as b  # noqa: E402

LIVING = b.ASSETS.parent
RED, MUD, MOSS, SLATE = b.tones((138, 40, 34)), b.tones((88, 68, 48)), b.tones((74, 82, 50)), b.tones((66, 68, 78))
SAND, INK, BONE = b.tones((150, 126, 88)), b.tones((44, 40, 42)), b.tones((206, 196, 168))


def masked(face, cloth, dots=None, patch=False):
    """A face with a cloth over nose and mouth, knotted at the back."""
    def paint(side, x, y, w, h):
        if side not in ("top", "bottom") and y >= 5 and not (side == "back" and y > 6):
            return dots if dots and (x + 2 * y) % 5 == 0 else b.folds(cloth, x, y, h)
        if patch and side == "front" and (y == 2 + x // 3 or y == 4 and x in (5, 6) or y == 3 and x in (5, 6)):
            return b.INK_PATCH
        return face(side, x, y, w, h)
    return paint


b.INK_PATCH = (24, 20, 22)


def belts(inner, over=b.LEATHER):
    """A strap across the chest, with a buckle."""
    def paint(side, x, y, w, h):
        if side in ("front", "back") and y < 8 and abs((x if side == "front" else 7 - x) - y) < 2:
            return b.GOLD[1] if side == "front" and x == y == 4 else b.grain(over, x, y)
        return inner(side, x, y, w, h)
    return paint


def patched(inner, cloth, spots):
    """Sewn on patches, with a dark edge."""
    def paint(side, x, y, w, h):
        for s, x0, y0, x1, y1 in spots:
            if side == s and x0 <= x <= x1 and y0 <= y <= y1:
                return cloth[2] if x in (x0, x1) and y in (y0, y1) else cloth[0] if (x + y) % 2 else cloth[1]
        return inner(side, x, y, w, h)
    return paint


def robber(name, skin, hair, eyes, face, **parts):
    looks = {k: parts.pop(k) for k in ("long", "bald", "beard") if k in parts}
    sheet = b.person(skin, hair, eyes, **looks, **parts)
    sheet.box(b.HEAD, face(b.head(skin, hair, eyes, **looks)))
    sheet.save(f"robber/{name}.png")


def people():
    black, brown, rust = b.tones((40, 32, 32)), b.tones((84, 54, 34)), b.tones((148, 78, 40))
    shirt = b.tunic(SAND, collar=MUD, trim=MUD)
    # A red scarf and a bare head, a bald one with shoulder plates, and one in a hood.
    robber("cutthroat_0", b.SKIN, brown, (70, 90, 60), lambda f: masked(f, RED, BONE[0]), body=belts(patched(shirt, MOSS, [("front", 5, 9, 7, 11), ("back", 1, 3, 3, 5)])),
           arm=b.sleeve(SAND, b.LEATHER, glove=b.LEATHER, at=6), leg=b.trousers(MUD, b.LEATHER, at=8, cuff=INK), long=True)
    robber("cutthroat_1", b.DARK, black, (110, 80, 40), lambda f: masked(f, SLATE), body=belts(patched(b.tunic(b.LEATHER, INK, collar=INK), RED, [("front", 0, 9, 2, 11)])),
           arm=b.sleeve(b.DARK, b.LEATHER, hand=b.DARK, at=5, cuff=INK), leg=b.trousers(SLATE, INK, at=7), PADS=b.metal(b.dark(b.STEEL), b.LEATHER), bald=True)
    robber("cutthroat_2", b.TAN, rust, (64, 98, 120), lambda f: masked(f, INK, RED[1]), body=belts(patched(b.tunic(SLATE, collar=RED), MUD, [("front", 0, 2, 1, 5), ("back", 4, 8, 7, 10)]), RED),
           arm=b.sleeve(SLATE, BONE, glove=b.LEATHER, at=7), leg=b.trousers(b.dark(SAND), b.LEATHER, at=6), HAT=b.hood(MUD, deep=False))
    for i, (skin, hair, cloth, scarf) in enumerate(((b.TAN, brown, MOSS, MUD), (b.SKIN, black, MUD, RED), (b.DARK, black, b.dark(MOSS, 0.8), SAND))):
        robber(f"archer_{i}", skin, hair, (80, 104, 60), lambda f: masked(f, scarf), body=belts(b.tunic(cloth, collar=scarf, trim=b.LEATHER)),
               arm=b.sleeve(cloth, b.LEATHER, glove=b.LEATHER, at=6), leg=b.trousers(b.dark(SAND, 0.8), b.LEATHER, at=6), HAT=b.hood(cloth, deep=True), CAPE=b.cape(cloth, ragged=True), QUIVER=b.quiver)

    # The chief: a wide hat with a feather, one eye, a black beard with gold in it and a coat with fur.
    def felt(side, x, y, w, h):
        return b.grain(INK, x, y)

    def crown(side, x, y, w, h):
        return RED[1] if side not in ("top", "bottom") and y == h - 1 else b.grain(INK, x, y)

    def coat(side, x, y, w, h):
        if side == "front" and x in (3, 4) and y < 8:
            return BONE[0] if y < 5 else BONE[1]
        if side == "front" and x in (2, 5) and y < 11:
            return b.GOLD[1] if y % 3 == 1 else RED[2]
        return b.tunic(RED, INK, trim=b.GOLD)(side, x, y, w, h)
    robber("chief", b.TAN, black, (170, 120, 40), lambda f: lambda side, x, y, w, h: b.INK_PATCH if side == "front" and (y == 4 and x in (5, 6) or y == 3 and x in (5, 6, 7) or y == 2 and x in (3, 4) or y == 1 and x in (1, 2)) else f(side, x, y, w, h),
           body=coat, arm=b.sleeve(RED, glove=b.LEATHER, cuff=b.GOLD, at=9), leg=b.trousers(INK, b.LEATHER, at=6, cuff=b.GOLD, skirt=RED), beard=True, long=True,
           BRIM=felt, CROWN=crown, PLUME=lambda side, x, y, w, h: BONE[(x + y) % 3] if side not in ("left", "right") or abs(y - 2) < 3 - x // 3 else None,
           CAPE=b.cape(INK, RED, ragged=True, lining=RED), PADS=b.fur(b.dark(b.FUR, 0.75)), BEARD=b.full_beard(black, b.GOLD))


EGG = [(6, 9), (5, 10), (4, 11), (3, 12), (3, 12), (2, 13), (2, 13), (1, 14), (1, 14), (1, 14), (1, 14), (1, 14), (2, 13), (3, 12), (5, 10)]


def egg():
    """A masked face: skin above, a red scarf with dots below, a hood around it."""
    im = Image.new("RGBA", (16, 16))
    for row, (first, last) in enumerate(EGG):
        y = row + 1
        for x in range(first, last + 1):
            t = MUD if y < 5 or x - first < 2 or last - x < 2 else b.SKIN if y < 9 else RED
            shade = 0 if x < 6 and y < 9 else 2 if x > 10 or y > 13 else 1
            c = t[shade]
            if t is RED and (x + 2 * y) % 5 == 0:
                c = BONE[0]
            if y in (7, 8) and x in (5, 6, 9, 10) and t is b.SKIN:
                c = (30, 24, 22) if y == 7 else (238, 232, 220) if x in (5, 10) else (70, 90, 60)
            if x in (first, last) or row in (0, len(EGG) - 1):
                c = tuple(int(v * 0.55) for v in t[2])
            im.putpixel((x, y), (*c, 255))
    im.save(b.ASSETS / "item/robber_spawn_egg.png")
    model = "livingseasons:item/robber_spawn_egg"
    (LIVING / "items/robber_spawn_egg.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": model}}, indent=2) + "\n")
    (LIVING / "models/item/robber_spawn_egg.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": model}}, indent=2) + "\n")


people()
egg()
