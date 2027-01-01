#!/usr/bin/env python3
"""Puts the animals into the mod: their shapes, their skins and their spawn eggs."""
import json
import shutil
import tempfile
from pathlib import Path

from PIL import Image

import build_animals as b

ASSETS = Path(__file__).parents[2] / "src/main/resources/assets/livingseasons"
EGG = [(6, 9), (5, 10), (4, 11), (3, 12), (3, 12), (2, 13), (2, 13), (2, 13), (2, 13), (2, 13), (2, 13), (3, 12), (3, 12), (4, 11), (6, 9)]
# Fur from light to dark, then the face: letters for colours, dots for fur. Rows from the top, 12 wide.
EGGS = {
    "deer": ("c07a45 a8622f 8a4d24", dict(w="efe0c6", k="17110d", b="e6d3b3", d="6b4a2c", n="2a1c14"),
        ["d..........d", "dd........dd", ".d........d.", "............", "............", "..k......k..", "..kw....wk..", "............", "....bbbb....", "....bnnb....", "....bnnb....", ".....bb.....", "............"]),
    "bear": ("8a5a34 744826 5a361c", dict(k="120c08", w="e9dcc8", b="b98a5a", n="1d130d", e="4a2c17"),
        [".ee......ee.", ".e........e.", "............", "............", "...k....k...", "............", "....bbbb....", "...bbnnbb...", "...bbnnbb...", "....bbbb....", "............", "............"]),
    "squirrel": ("d4733a bb5a26 97431a", dict(k="140d09", w="fbf1e2", e="7d3516", n="2a1710", h="e2c4a0"),
        ["..e......e..", "..e......e..", "............", "............", "..hk....kh..", "..kk....kk..", "...wwwwww...", "...wwnnww...", "....wwww....", "...wwwwww...", "...wwwwww...", "....wwww...."]),
    "hedgehog": ("8b745a 6b5743 4d3d2e", dict(k="120d0a", b="d9c2a0", n="17110e", w="e6d8c0", s="cbb795"),
        ["....s..s....", "..s......s..", ".....s......", ".s......s.s.", "...bbbbbb...", "..bbbbbbbb..", "..bkbbbbkb..", "..bkbbbbkb..", "..bbbnnbbb..", "...bbnnbb...", "....bbbb....", "............"]),
    "songbird": ("8a7a5c 74654a 5a4d38", dict(r="d9601f", o="e87a33", k="120d0a", b="33302c", w="efe9dc", g="9fb0b8"),
        ["............", "............", "...gg..gg...", "..grrrrrrg..", "..krrbbrrk..", "..krobborr..", ".grroooorrg.", ".grroooorrg.", "..rroooorr..", "...rrrrrr...", "...wwwwww...", "....wwww...."]),
    "wild_goose": ("a0917c 877863 6a5c4b", dict(o="f08a2c", d="c9661a", k="120d0a", w="efe8dc", l="c2b49f"),
        ["............", "............", "............", "..k......k..", "..k......k..", "....oooo....", "...oooooo...", "...oddddo...", "....oooo....", "............", "...wwwwww...", "....wwww...."]),
    "barn_owl": ("dcab62 c08f4a 97703a", dict(w="fbf4e6", k="17110d", b="e0b487", r="a87a48"),
        ["............", "..ww....ww..", ".wwwwrrwwww.", ".wwwwwwwwww.", ".wkkwwwwkkw.", ".wkkwbbwkkw.", ".wwwwbbwwww.", "..wwwbbwww..", "..rwwwwwwr..", "...rwwwwr...", "....wwww....", "............"]),
    "stork": ("fdfaf3 ece7dc d2ccbf", dict(r="d8432a", d="ad2f1c", k="1a1816", g="33302e"),
        ["............", "............", "............", "..k......k..", "..k.rrrr.k..", "....rrrr....", ".....rr.....", ".....dd.....", ".....rr.....", "gg...dd...gg", "ggg......ggg", ".gggggggggg.", "..gggggggg.."]),
    "moose": ("5f4533 4a3426 352419", dict(a="c9b083", d="9d855a", k="120c09", b="9b8874", n="1a120d"),
        ["aa.a....a.aa", "aaaaa..aaaaa", ".aaddaaddaa.", "...dd..dd...", "............", "...k....k...", "............", "....bbbb....", "...bbbbbb...", "...bnbbnb...", "...bbbbbb...", "....bbbb....", ".....bb....."]),
    "penguin": ("2f343d 23272e 171a1f", dict(w="f4f4f1", g="efad38", o="e58a3a", k="0b0c0e", e="6d7480"),
        ["............", "............", "..k......k..", "..e......e..", ".gg..oo..gg.", ".gg.oooo.gg.", "..gg.oo.gg..", "..gwwwwwwg..", "..wwwwwwww..", "..wwwwwwww..", "..wwwwwwww..", "...wwwwww...", "....wwww...."]),
    "seal": ("a3abaf 899194 6c7478", dict(k="121314", s="545c61", w="d6dad8", n="1c1c1d", h="efece4"),
        ["....s.......", "..s.....s...", ".....s......", "............", "..kk....kk..", "..kk....kk..", "............", "...wwnnww...", "h.wwwnnwww.h", ".hwwwwwwwwh.", "h.wwwwwwww.h", "...wwwwww...", "............"]),
    "puffin": ("2a2d34 1e2026 121318", dict(w="f3f2ee", k="0b0b0d", r="c8381f", o="ec7328", y="f0cf5e", b="5b6a80"),
        ["............", "............", "..wwwwwwww..", ".wwr.bb.rww.", ".wwk.bb.kww.", ".wwr.yy.rww.", ".wwwwyywwww.", "..wwwoowww..", "....woow....", "....woow....", "...wwoowww..", "..wwwwwwww..", "...wwwwww..."]),
    "arctic_hare": ("fbfdfd e8ecee ccd3d7", dict(k="14151a", p="e3bcb0", n="c08d84", g="dde2e5"),
        ["..k......k..", "..kp....pk..", "...p....p...", "...p....p...", "............", "............", "..kk....kk..", "..kk....kk..", "............", ".....nn.....", "....gnng....", ".....gg.....", "............"]),
    "snowy_owl": ("fbfcfc e9ecee ccd2d6", dict(y="f4c21b", k="141417", f="b3aba1", g="8c857d"),
        ["....f..f....", "..f......f..", "............", "..gg....gg..", ".yyy....yyy.", ".ykk.kk.kky.", ".....kk.....", "......k.....", "............", "..f......f..", "....f..f....", ".f..f..f..f.", "............"]),
    "crocodile": ("7d8a4c 5f6e3a 434f2a", dict(k="10120a", y="d9b43a", t="f2ead2", d="36401f", b="c9c38f"),
        ["............", ".yy......yy.", ".yk......ky.", "............", "...d.dd.d...", "....dddd....", "....k..k....", "............", ".t.t.tt.t.t.", "bbbbbbbbbbbb", "bbbbbbbbbbbb", ".bbbbbbbbbb.", "............"]),
    "otter": ("8a6446 6d4c34 503625", dict(k="120c09", b="d6bd9c", n="1d1310", e="4a3120"),
        ["............", ".e........e.", "............", "............", "..kk....kk..", "..kk....kk..", "............", "....bnnb....", "...bbnnbb...", "..bbbbbbbb..", "..bbbbbbbb..", "...bbbbbb...", "....bbbb...."]),
    "beaver": ("94683f 754e2e 543620", dict(k="120c08", o="ef8a2a", n="1c120c", b="c29b6c", e="4a2e1b"),
        ["..e......e..", "..e......e..", "............", "............", "..kk....kk..", "............", "...bbnnbb...", "..bbbnnbbb..", "..bbbbbbbb..", "....oooo....", "....oooo....", "....o..o....", "............"]),
    "duck": ("2f8a5a 1f6b45 154c33", dict(y="eec23a", d="c89a24", k="0c100d", w="f3f0e8", c="7a4630"),
        ["............", "............", "............", "..k......k..", "..k......k..", "....yyyy....", "...yyyyyy...", "...ydyydy...", "....yyyy....", "wwwwwwwwwwww", "cccccccccccc", "cccccccccccc", ".cccccccccc."]),
    "swan": ("fdfdfb ebebe8 cfd0d0", dict(o="ee7d2b", d="bf5a19", k="131316"),
        ["............", "............", "............", "..kk....kk..", "..kkk..kkk..", "....kkkk....", "....okko....", "...oooooo...", "...oodkoo...", "....oooo....", "............", "............", "............"]),
    "heron": ("a9b4bd 8a96a1 68747f", dict(w="f2f2f0", k="15171b", y="e3b33d", d="b98824"),
        ["..kkkkkkkk..", ".kkkwwwwkkk.", "..wwwwwwww..", "..yk.ww.ky..", "..kk.yy.kk..", "....wyyw....", "....wyyw....", ".....yy.....", ".....dd.....", ".....dd.....", "...w....w...", "..w.w..w.w..", "............"]),
    "kingfisher": ("2f9fd6 1f78b8 175789", dict(o="ea7d2c", d="c9601a", k="101216", w="f4f0e6", l="8fd8f2"),
        ["..l..l..l...", "...l..l..l..", "............", ".okk....kko.", ".okk.kk.kko.", ".oo..kk..oo.", ".ww..kk..ww.", "...wwkkww...", "...oodkoo...", "..oooooooo..", "..oooooooo..", "..oooooooo..", "...oooooo..."]),
}


def egg(name, fur, colours, face):
    ramp = [tuple(b.rgb(c)) for c in fur.split()]
    im = Image.new("RGBA", (16, 16))
    for row, (first, last) in enumerate(EGG):
        for x in range(first, last + 1):
            y = row + 1
            c = ramp[0 if x + row < 11 else 1 if x + row < 20 else 2]
            f = face[row - 1] if 1 <= row <= len(face) else "." * 12
            if 2 <= x <= 13 and f[x - 2] in colours:
                c = tuple(v * (1 if x + row < 20 else .88) for v in b.rgb(colours[f[x - 2]]))
            if x in (first, last) or row in (0, len(EGG) - 1):
                c = tuple(v * .55 for v in c)
            im.putpixel((x, y), (*(int(v) for v in c), 255))
    name += "_spawn_egg"
    im.save(ASSETS / f"textures/item/{name}.png")
    model = f"livingseasons:item/{name}"
    (ASSETS / f"items/{name}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": model}}, indent=2) + "\n")
    (ASSETS / f"models/item/{name}.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": model}}, indent=2) + "\n")


with tempfile.TemporaryDirectory() as t:
    t = Path(t)
    for f in (b.deer, b.bear, b.squirrel, b.hedgehog, b.songbirds, b.goose, b.owl, b.stork, b.nest, b.moose, b.penguins, b.seal, b.puffin, b.hare, b.snowy_owl, b.crocodile, b.otter, b.beaver, b.ducks, b.swan, b.heron, b.kingfisher):
        f(t)
    skins = ASSETS / "textures/entity/wild"
    skins.mkdir(parents=True, exist_ok=True)
    for p in sorted(t.glob("*.png")):
        shutil.copy(p, skins / p.name)
    for p in sorted(t.glob("*.json")):
        shutil.copy(p, ASSETS / f"creatures/wild_{p.name}")
for name, (fur, colours, face) in EGGS.items():
    egg(name, fur, colours, face)
