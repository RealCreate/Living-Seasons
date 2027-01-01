#!/usr/bin/env python3
"""Puts the animals into the mod: their shapes, their skins and their spawn eggs."""
import json
import shutil
import tempfile
from pathlib import Path

from PIL import Image

import build_animals as b
import farm
import sea
import warm
import woods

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
    "humpback_whale": ("2c333d 20262f 151a21", dict(w="e9edef", g="b9c2c8", k="0a0c0f", b="6d7b88", d="8e99a2"),
        ["....b.b.....", "..b......b..", "............", "............", ".k........k.", "............", "wwwwwwwwwwww", "dwdwdwdwdwdw", "wdwdwdwdwdwd", "dwdwdwdwdwdw", "wdwdwdwdwdwd", ".wdwdwdwdwd.", "..wwwwwwww.."]),
    "blue_whale": ("7fa3bd 5f86a3 426480", dict(l="a9c6d8", k="10171e", d="4d7190", w="c9d8e0"),
        ["..l....l....", ".....l....l.", ".l.......l..", "....l..l....", "............", ".k........k.", "dddddddddddd", "............", "wlwlwlwlwlwl", "lwlwlwlwlwlw", "wlwlwlwlwlwl", ".lwlwlwlwlw.", "..wwwwwwww.."]),
    "sperm_whale": ("6b6660 524e49 383531", dict(k="0f0e0d", w="d9d4cb", l="8b857d", r="c79a92"),
        ["............", "..l.....l...", "......l.....", "............", "...l........", ".........l..", "............", ".k........k.", "............", "....wwww....", "...wrrrrw...", "...wrrrrw...", "....wwww...."]),
    "orca": ("23262c 191b20 101216", dict(w="f7f8f8", k="050607", r="d98f8f", g="6a7078"),
        ["............", "............", "............", "www......www", ".www....www.", "..k......k..", "............", "............", "...wwwwww...", "..wrrrrrrw..", "..wwwwwwww..", "..wwwwwwww..", "...wwwwww..."]),
    "great_white_shark": ("8c98a1 707c86 525c65", dict(w="f3f4f2", k="08090b", r="b8433f", d="5f6a73", m="6b1f22"),
        ["............", "............", "..d......d..", "............", ".kk......kk.", ".kk......kk.", "............", "..wrrrrrrw..", ".wrwmwmwmrw.", ".wrmmmmmmrw.", ".wrwmwmwmrw.", "..wrrrrrrw..", "...wwwwww..."]),
    "hammerhead_shark": ("a08c6a 85734f 64563a", dict(k="0d0c0a", d="5a4c33", w="efe9da", y="e6d9a8"),
        ["............", "............", "dddddddddddd", "dddddddddddd", "yk........ky", "yk........ky", "dddddddddddd", "....d..d....", "............", "...wwwwww...", "..wwkkkkww..", "..wwwwwwww..", "...wwwwww..."]),
    "reef_shark": ("b7a685 9a8a6b 776a50", dict(k="141517", w="f1efe8", y="e9e0c0"),
        [".....kk.....", "....kkkk....", "....kkkk....", "............", "..yk....ky..", "..yk....ky..", "............", "............", "..wwwwwwww..", "..wwkkkkww..", "..wwwwwwww..", "k.wwwwwwww.k", "kk.wwwwww.kk"]),
    "whale_shark": ("4b6680 38506a 263a50", dict(w="eef3f5", k="0a0f14", l="8fa9bd"),
        ["...w..w..w..", ".w..w..w..w.", "...w..w..w..", ".w..w..w..w.", "...w..w..w..", ".w..w..w..w.", "k..........k", "............", "kkkkkkkkkkkk", "llllllllllll", "wwwwwwwwwwww", ".wwwwwwwwww.", "..wwwwwwww.."]),
    "manta_ray": ("39414f 2a303c 1b202a", dict(w="e9edf0", k="0a0c10", l="aab4bf"),
        ["............", ".w........w.", ".ww......ww.", "..ww....ww..", "............", "............", "..kk....kk..", "..kk....kk..", "k..........k", "kkllllllllkk", "kwwwwwwwwwwk", ".wwwwwwwwww.", "..wwwwwwww.."]),
    "eagle_ray": ("3a4a6e 2b3956 1c273d", dict(w="eef1f4", k="0b0e15"),
        [".w..w..w..w.", "...w..w..w..", ".w..w..w..w.", "...w..w..w..", ".w........w.", "..k......k..", "..k......k..", "....wwww....", "...wwwwww...", "...wwkkww...", "....wwww....", ".....ww.....", "............"]),
    "stingray": ("d8bd8a bda06b 94794b", dict(b="3f8fe0", k="15110b", l="ecd9b0", d="8a7047"),
        ["............", "..b......b..", ".....b......", ".b........b.", "...kk..kk...", "...kk..kk...", ".........b..", ".b..b.......", "......b...b.", "..b.........", ".....dd..b..", "..b..dd.....", ".....dd....."]),
    "moon_jellyfish": ("eaf4fb c6dbea 97b4cb", dict(p="d8a6d6", w="ffffff", l="b3cde0", d="7fa0ba"),
        ["............", "............", "...pp..pp...", "..p..pp..p..", "..p..pp..p..", "...pp..pp...", "............", "wwwwwwwwwwww", "............", ".d..d..d..d.", ".d..d..d..d.", "..d..dd..d..", "..d..dd..d.."]),
    "lions_mane_jellyfish": ("d9753a bb5526 8a3817", dict(y="f0b35e", d="7a2d12", l="e99552", k="5d200c"),
        ["............", "...l....l...", "............", ".l...ll...l.", "............", "yyyyyyyyyyyy", "kdkdkdkdkdkd", "yd.dy.yd.dyd", ".d.dy.yd.dy.", "yd.dy.yd.d.d", ".dy.dy.dy.d.", ".dy.dy.dy.d.", "..y.dy.dy..."]),
    "night_light_jellyfish": ("f08ae6 cf55cf 8f2f9b", dict(w="fff0ff", y="ffd6fa", d="6f1f80", l="ffb5f6"),
        ["....wwww....", "..ww....ww..", "..w......w..", ".....yy.....", "....yyyy....", ".....yy.....", "llllllllllll", ".d..d..d..d.", ".l..l..l..l.", ".d..d..d..d.", "..l..ll..l..", "..d..dd..d..", "..l..ll..l.."]),
    "seahorse": ("f6c445 dd9c2b a86d17", dict(k="17110a", l="ffe38f", d="99600f", o="e07f22"),
        [".d..d.......", ".dd.dd......", "............", "............", "..kk........", "..kk...ddddd", ".......ddddd", "............", "ooooooo.....", ".....o.o....", "ooooooo.oo..", ".....o.o....", "ooooooo....."]),
    "elephant": ("a39a92 857c75 655d57", dict(k="17120f", w="f5eedd", p="c99c8c", d="5b534e", l="b5aca4"),
        ["............", "dd........dd", "dpd......dpd", "dppd....dppd", "dppdk..kdppd", "dpd......dpd", ".d..llll..d.", "....dddd....", "..w.llll.w..", "..w.dddd.w..", "..w.llll.w..", "....dddd....", "....llll...."]),
    "giraffe": ("efd9a0 dcc07f b3955a", dict(b="9a5a26", d="7c4419", k="17100a", n="5f4636", w="f8ecca"),
        ["...k....k...", "...b....b...", "............", ".bb......bb.", ".bb.b..b.bb.", "..k......k..", "..k......k..", "....wwww....", "...wwwwww...", "...wnwwnw...", "...wwwwww...", "b...wwww...b", "bb...bb...bb"]),
    "zebra": ("fbfaf5 e9e7e0 cfccc4", dict(k="1b1918", n="3a3432", g="6b635e"),
        [".....kk.....", "..k..kk..k..", "..kk.kk.kk..", "............", ".kkk.kk.kkk.", "..k..kk..k..", "..k......k..", ".kkk....kkk.", "............", "..kkggggkk..", "....gggg....", "...gnggng...", "....gggg...."]),
    "lion": ("8a5427 6f4020 4d2b15", dict(g="dca75c", l="ecc07c", k="17100a", n="5b2f22", w="f6e6c8", e="c98f4b"),
        ["............", ".ee......ee.", "..egggggge..", "...gggggg...", "..gkggggkg..", "..gkggggkg..", "..ggglllgg..", "...gwnnwg...", "...wwnnww...", "...wwwwww...", "....wwww....", "............", "............"]),
    "rhino": ("a8a29b 8b857f 6a645f", dict(k="16130f", h="e9e0cc", d="c5b89c", s="5c5651", l="b9b3ac"),
        ["..s......s..", "..ss....ss..", "............", ".....hh.....", ".....hh.....", "..k.hhhh.k..", "..k.hddh.k..", "............", "....hhhh....", "....hhdh....", "...hhhddh...", "...llllll...", "...lsllsl..."]),
    "flamingo": ("ffb3bf f58c9f d5647c", dict(k="15110f", w="fff1ee", y="f9e6a8", d="e0425f"),
        ["............", "............", "............", "..yy....yy..", "..yk....ky..", "....wwww....", "....wwww....", "....wwww....", "....kkkk....", ".....kk.....", ".....kk.....", "dd........dd", "ddd......ddd"]),
    "toucan": ("26262b 1a1a1e 101013", dict(w="fbf8ee", b="3f7fd8", k="050506", o="f59a24", y="f9c440", r="d8531c"),
        ["............", "............", "..bb....bb..", ".bkkb..bkkb.", ".bkkb..bkkb.", "..bb.oo.bb..", "....oyyo....", "...woyyow...", "..wwoyyoww..", "..wwoooo.w..", "..wwoookww..", "...wwkkww...", "....wkkw...."]),
    "peacock": ("2f6fd0 1f55b0 173c80", dict(g="3fae6a", d="23804a", k="0d0f14", w="f4f4ef", y="e3b54a", t="37c7c9", n="6b5a44"),
        ["..t..tt..t..", "...t.tt.t...", "....t..t....", "............", "..ww....ww..", "..wk....kw..", "..ww.nn.ww..", ".....nn.....", "............", ".gdg.gg.gdg.", "gdydgddgdydg", "gdtdgyygdtdg", ".gdg.tt.gdg."]),
    "eagle": ("5b3d27 442c1b 2c1b10", dict(w="f8f6ef", s="d9d6cc", y="f3b92c", d="c98a17", k="140f0b", e="8a6a2a"),
        ["...wwwwww...", "..wwwwwwww..", ".wwwwwwwwww.", ".wssswwsssw.", ".wykwwwwkyw.", ".wwkwyywkww.", ".swwyyyywws.", "..swydyyws..", "..ssyddyss..", "...ssdyss...", "....s.ds....", "............", "............"]),
    "woodpecker": ("24262b 181a1e 0e0f12", dict(w="f5f1e6", r="d8261f", d="a81712", k="08090a", g="6b6f76", b="d9cdb5"),
        ["....rrrr....", "...rrrrrr...", "...rddddr...", "............", ".www....www.", ".wkw.gg.wkw.", ".www.gg.www.", "..ww.gg.ww..", ".....gg.....", "..bb.gg.bb..", "..bbbbbbbb..", ".w.bbbbbb.w.", "..w.rrrr.w.."]),
    "badger": ("8f8b86 75716c 55514d", dict(w="f5f2ea", k="1b1817", n="0e0c0b", e="c9c4ba", b="2a2624"),
        ["..e......e..", ".ekkwwwwkke.", "..kkwwwwkk..", "..kkwwwwkk..", "..kkwwwwkk..", "..wkwwwwkw..", "..wkkwwkkw..", "..wkkwwkkw..", "...wkwwkw...", "...wwnnww...", "....wnnw....", "..b..ww..b..", "..bb....bb.."]),
    "raccoon": ("9a9a98 7d7d7c 5b5b5b", dict(w="f3f1ea", k="1d1c1d", n="0d0c0c", e="d9a24a", g="55555a"),
        [".ww......ww.", ".wg......gw.", "............", "..wwww.www..", ".wwww..wwww.", ".kkkk..kkkk.", ".kkek..kekk.", ".wkkkwwkkkw.", "..wwwwwwww..", "...wwnnww...", "....wnnw....", "kkkkkkkkkkkk", "............"]),
    "lynx": ("d19a5e b57f46 8b5c2f", dict(w="f8efdf", k="17110d", n="b0695a", d="7a4a24", y="e9c64a"),
        ["..k......k..", "..k......k..", ".dd......dd.", "...d.dd.d...", "....d..d....", "..yk....ky..", "..yk....ky..", ".w..wwww..w.", ".kwwwnnwwwk.", ".kwwwwwwwwk.", "..kwwwwwwk..", ".d..wwww..d.", "...d....d..."]),
    "boar": ("6a5443 4f3d30 33261d", dict(k="130e0b", p="a8766a", d="5d332c", w="f4ead2", m="231913"),
        ["....mmmm....", ".m..mmmm..m.", ".mm..mm..mm.", "............", "..k......k..", "..k......k..", "............", "....pppp....", "..w.pppp.w..", "..wppddppw..", "..wppddppw..", "....pppp....", "............"]),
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
    for f in (b.deer, b.bear, b.squirrel, b.hedgehog, b.songbirds, b.goose, b.owl, b.stork, b.nest, b.moose, b.penguins, b.seal, b.puffin, b.hare, b.snowy_owl, b.crocodile, b.otter, b.beaver, b.ducks, b.swan, b.heron, b.kingfisher, *sea.ALL, *warm.ALL, *farm.ALL, *woods.ALL):
        f(t)
    skins = ASSETS / "textures/entity/wild"
    skins.mkdir(parents=True, exist_ok=True)
    for p in sorted(t.glob("*.png")):
        shutil.copy(p, skins / p.name)
        if "_jelly" in p.name: # light shines through
            im = Image.open(p).convert("RGBA")
            im.putalpha(im.getchannel("A").point(lambda a: a * (225 if p.name.startswith("lion") else 190) // 255))
            im.save(skins / p.name)
    for p in sorted(t.glob("*.json")):
        shutil.copy(p, ASSETS / f"creatures/wild_{p.name}")
for name, (fur, colours, face) in EGGS.items():
    egg(name, fur, colours, face)
