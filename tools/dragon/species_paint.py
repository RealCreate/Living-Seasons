"""The colors and patterns of the wild dragons. Used by build_species.py. Every species has three coats: two common and one rare."""
import numpy as np

import species_more
from build_elder import cloud, hash3, rgb, smooth, step


def r(text):
    return text.split()


# Dark to light. hide, belly, horn, sail (skin of wings, fins and feathers), mark (its pattern), glow, eye.
COATS = {
    "mossback": [
        dict(name="oak", hide=r("2a2118 3a2e21 4c3d2c 5f4e39 746148 8b775a"), belly=r("5d5138 776a4a 90825e a89a74"), horn=r("33271a 4c3b27 6a5438 8a7150"),
             sail=r("3a4d20 4f6629 678136 839c48"), mark=r("6a5a40 85734f 9f8c63"), glow=r("8fc93a c3f060 efffb0"), eye="ffc84a"),
        dict(name="slate", hide=r("23282b 30373a 3f484b 50595b 646e6e 7c8683"), belly=r("4c5654 63706c 7d8b85 9aa8a0"), horn=r("3a342c 544b3f 736857 948973"),
             sail=r("2f4a36 3f6146 527a58 6b956d"), mark=r("55605f 6d7977 88958f"), glow=r("4cc9a8 86f0cf d8fff0"), eye="7fe8c6"),
        dict(name="birch", hide=r("8a8478 a29c8f b9b3a5 cdc8ba dfdbce efece2"), belly=r("8f7d62 a99678 c3b08f dccaa8"), horn=r("2b2622 45403a 8f897d d6d0c2"),
             sail=r("66702a 838c37 a1a74a bfc163"), mark=r("2a2724 3d3934 57524a"), glow=r("ffb03a ffd873 fff4c8"), eye="ff9a3a")],
    "galewing": [
        dict(name="storm", hide=r("1f2c40 2a3a53 374a68 475d7f 5b7398 7690b2"), belly=r("aab6c2 c2ccd5 d8e0e6 eef3f6"), horn=r("2c2f38 4a4e5a 757a88 a9aebb"),
             sail=r("2b3d5c 3b5276 506b94 6f8db4"), mark=r("e0a92e f4c84f ffe48a"), glow=r("7fd0ff b8e8ff ffffff"), eye="ffd84a"),
        dict(name="dawn", hide=r("6b3340 84434d 9e5759 b86f67 d08b7b e4aa95"), belly=r("e2c2a2 eed4b6 f7e5cc fff4e2"), horn=r("3e2a33 5e424a 8a6869 b99690"),
             sail=r("8a3f52 a85661 c57472 df9988"), mark=r("ffe0a0 fff0c8 ffffff"), glow=r("ffb27a ffd8a8 fff6e0"), eye="7fe0ff"),
        dict(name="cirrus", hide=r("a8b4c4 bcc7d4 cfd8e2 e0e7ee eff3f7 ffffff"), belly=r("d8dee6 e6ebf0 f2f5f8 ffffff"), horn=r("6a5a34 92803f c2a850 eed783"),
             sail=r("9fb6d0 b6cadf cfdeec e8f1f8"), mark=r("4c7fc0 6fa3de 9cc6f4"), glow=r("6fd8ff b0f0ff ffffff"), eye="4aa8ff")],
    "tidewyrm": [
        dict(name="lagoon", hide=r("08323a 0d444c 145a61 1e7378 2f8e8e 4cabA6"), belly=r("a8b89a c0ceb0 d6e1c8 eaf1de"), horn=r("a83a44 cc5450 e87a66 ffab90"),
             sail=r("0f4f66 176a80 24889a 3dabb4"), mark=r("ffb454 ffcf80 ffe9b8"), glow=r("22d8c8 74fbe4 e4fff8"), eye="ffdf5a"),
        dict(name="abyss", hide=r("0b0f2a 121840 1b2457 27336f 37468a 4d5fa6"), belly=r("5c6796 7885b0 98a4c8 bcc6e0"), horn=r("5a2a86 7d44ac a468cc cf98ea"),
             sail=r("161c54 232d74 344396 4c60b8"), mark=r("3c4fa8 566cc8 7c92e6"), glow=r("3ca0ff 7fd4ff e8fbff"), eye="8ff4ff"),
        dict(name="pearl", hide=r("a99aa8 c0b1bc d5c8d0 e6dce1 f3edf0 ffffff"), belly=r("d9c4c0 e8d8d3 f4e9e5 fffaf7"), horn=r("d08a2e e8ac4a f8cd76 fff0b8"),
             sail=r("c08aa8 d3a4bd e4c0d2 f4deE8"), mark=r("8fc4cc aedbe0 d0f0f2"), glow=r("ff9ad0 ffc8e6 fff0fa"), eye="ff7ab8")],
    "dunestrider": [
        dict(name="amber", hide=r("8a5a2c a4703a bd884c d2a162 e4bb80 f2d4a2"), belly=r("e0c79a ecd8b0 f6e8c8 fff6e0"), horn=r("3a2a20 5a4433 846a50 b0967a"),
             sail=r("b04a1c cc6424 e68434 f8aa50"), mark=r("6a3818 83491f 9c5c2a"), glow=r("ffa028 ffcc58 fff2b8"), eye="33d6c4"),
        dict(name="canyon", hide=r("5c1f16 782c1e 943d29 ae5237 c66c4b da8c68"), belly=r("d8a880 e6bf9a f2d6b6 fdecd4"), horn=r("e0d0b0 ecdfc6 f6eedc ffffff"),
             sail=r("0f6a70 188a8c 2caca6 58cdc0"), mark=r("2a1210 3c1a16 50241d"), glow=r("2ad8c8 7cf5e4 e6fffa"), eye="ffd23c"),
        dict(name="salt", hide=r("9a948c b2aca4 c8c3bb dad6cf eae7e2 faf8f5"), belly=r("dcd4ca e9e3da f4f0ea ffffff"), horn=r("26222a 3c3742 5c5664 868092"),
             sail=r("3a2c5c 523f7e 7058a2 957cc6"), mark=r("1f1b24 302a38 453e50"), glow=r("a878ff cda8ff f4e8ff"), eye="b070ff")],
    "rimefeather": [
        dict(name="snow", hide=r("93a5b8 abbccb c3d1dc d8e3ea eaf1f5 ffffff"), belly=r("c9d6df dbe5eb ebf2f5 ffffff"), horn=r("1e2430 333b4a 556072 8390a2"),
             sail=r("8ba3ba aabecf cbdae4 f0f6f9"), mark=r("3a4656 526073 6f7f93"), glow=r("6cc8ff aee6ff f4feff"), eye="58d0ff"),
        dict(name="dusk", hide=r("2a3040 384054 49526a 5d6782 76819b 939db4"), belly=r("98a2b6 b2bccc cbd4e0 e6ecf3"), horn=r("14161e 262a36 444a5a 6d7488"),
             sail=r("333b52 48526e 63708e 8793ae"), mark=r("c8d2e0 dde5ee f4f8fc"), glow=r("8a9cff bcc8ff f0f3ff"), eye="ffc04a"),
        dict(name="aurora", hide=r("8fb8b4 a9ccc8 c2dedb d9ecea ecf7f5 ffffff"), belly=r("cfe4e0 e0efec eff8f6 ffffff"), horn=r("2a2440 423a60 665c8a 9489b8"),
             sail=r("5cc0a8 74a8d8 9a86e0 d8b8f8"), mark=r("7a5cc8 9a7ce0 c0a6f4"), glow=r("4cf0b0 90b8ff f0d8ff"), eye="c070ff")],
    "lanternwing": [
        dict(name="moss", hide=r("35402a 45543a 58694a 6f815d 8a9b75 a8b792"), belly=r("c8bf9a dad2b0 eae4c8 f8f4e0"), horn=r("3c3024 5a4a38 80705a aa9a80"),
             sail=r("7a8a4a 98a860 b8c680 d8e2a8"), mark=r("8a4a78 b06a98 d894ba"), glow=r("ffc23c ffe27c fffbd8"), eye="ffdf6a"),
        dict(name="berry", hide=r("3a2140 4e2f55 65406c 7f5686 9c72a2 ba94be"), belly=r("e0bccc eccedb f6e0e9 fff2f7"), horn=r("241a30 3c2e4c 5e4e70 88789a"),
             sail=r("8a3a78 a85294 c876b2 e6a4d0"), mark=r("ffb870 ffd09a ffe8c8"), glow=r("ff7ad8 ffb4ee fff0fc"), eye="8af0ff"),
        dict(name="ghost", hide=r("9aa4a8 b2bcc0 c9d2d5 dce3e5 ecf1f2 ffffff"), belly=r("dfe8e8 ebf2f2 f6fafa ffffff"), horn=r("4a5a60 6a7c82 90a2a8 bccacf"),
             sail=r("a8c8c8 c0dada d8eaea f0fafa"), mark=r("3a5a68 54788a 78a0b0"), glow=r("5cf0e0 a4fff2 f0fffc"), eye="38b8c8")],
    "ashmane": [
        dict(name="ash", hide=r("4a4543 5f5956 766f6b 8e8681 a69e98 bfb8b1"), belly=r("2a2220 3a2f2c 4c3e39 60504a"), horn=r("141011 241d1d 3a3030 574a48"),
             sail=r("2a1a18 3f2420 5a302a 783f34"), mark=r("1a1515 262020 352d2c"), glow=r("ff4a10 ff8c1e ffd860"), eye="ff9c20"),
        dict(name="obsidian", hide=r("100d14 1a1620 262030 352d42 473d57 5e526f"), belly=r("3c1420 54202c 6e2e38 8a4046"), horn=r("6a5c50 8c7c6c b0a08c d6c8b2"),
             sail=r("1c1022 2c1834 40244a 583464"), mark=r("5a1a24 7a2830 9a3a3c"), glow=r("ff2a3a ff6a4a ffc88a"), eye="ff4a3a"),
        dict(name="gilded", hide=r("3e1210 541a15 6c241c 853125 9e4232 b85a45"), belly=r("a87428 c4923a dcb055 f2d07c"), horn=r("8a6218 b08426 d6aa40 f8d878"),
             sail=r("5a1210 7c1c16 a02c1e c4482c"), mark=r("1c0a0a 2c1210 3e1a16"), glow=r("ffa61e ffd24e fff8c8"), eye="fff07a")],
    "cloudcoil": [
        dict(name="blossom", hide=r("b88a9a cca3af debcc4 ecd3d7 f6e6e8 fff7f7"), belly=r("e8c48a f2d8a6 faeac6 fffae6"), horn=r("6a4426 8e6238 b8874e e0b474"),
             sail=r("c8486e e06a8c f494ac ffc4d0"), mark=r("e092a4 eaa8b6 f4c0ca"), glow=r("ff7aa8 ffc0d4 fff4f8"), eye="58c8a0"),
        dict(name="jade", hide=r("12483c 1a5e4c 257760 379278 52ad92 78c8ae"), belly=r("d0bc7c e0d098 eee2b8 faf4da"), horn=r("7a5a1c a07c2c c8a244 f0cc6c"),
             sail=r("c89a30 deb648 f0d070 fff0a8"), mark=r("0c382e 134a3c 1c5e4c"), glow=r("58f0b0 a4ffd8 f0fff8"), eye="ffb830"),
        dict(name="ink", hide=r("0c0e16 161923 222633 313646 434a5c 5a6276"), belly=r("a8a4a0 c0bcb8 d8d5d0 f0eeea"), horn=r("b8b4b0 d0ccc8 e6e3e0 ffffff"),
             sail=r("c8ccd4 dadde4 ebedf1 ffffff"), mark=r("6a7288 868ea2 a6adbe"), glow=r("c8d8ff e4ecff ffffff"), eye="ff4a4a")],
}

COATS |= species_more.COATS

SEASONS = {  # moss, leaves of the sapling, flowers and mushrooms
    "spring": (r("3f6a24 52832e 689e3c 82b84e"), r("d87aa0 ec9aba f8bcd2 ffdce8"), r("ffe05a ff8ab8 ffffff")),
    "summer": (r("2f5520 3e6c29 508534 669c42"), r("2f6a24 3f842f 54a03e 6eba52"), r("ff5a4a ffd23c 7a9cff")),
    "fall": (r("5a5422 70682a 887c34 a0913f"), r("b8381c d85a1e f08428 ffb440"), r("e07a28 c84a30 f0c050")),
    "winter": (r("a8b8c0 c4d2d8 dee8ec ffffff"), r("c4d2d8 dee8ec eef4f6 ffffff"), r("a02c30 d8e8f0 ffffff")),
}

LEATHER = r("3e2416 5a3621 7a4a2a 9a6239")
METAL = r("7a5a1a a87c28 d8aa40 f8d878")


def pick(ramp, t):
    colors = rgb(ramp)
    t = np.asarray(t, dtype=float)
    return colors[np.clip(np.floor(t), 0, len(colors) - 1).astype(int)]


class Skin:
    def __init__(self, color):
        n = color.shape[:2]
        self.color = color
        self.glow = np.zeros((*n, 3))
        self.shine = np.zeros(n)
        self.keep = np.ones(n, dtype=bool)

    def dye(self, where, ramp, t):
        self.color[where] = pick(ramp, np.broadcast_to(np.asarray(t, dtype=float), where.shape))[where]

    def light(self, where, ramp, t, strength=1.0):
        shape = where.shape
        self.glow[where] = pick(ramp, np.broadcast_to(np.asarray(t, dtype=float), shape))[where]
        self.shine[where] = np.broadcast_to(np.asarray(strength, dtype=float), shape)[where]


# --- Hide ---

def hide(c, name, face, x, y, z, i, j, w, h, bone):
    upright = face not in ("top", "belly")
    across = y if upright else x
    size = {"mossback": 4.0, "ashmane": 3.0, "lanternwing": 2.0}.get(name, 2.0)
    row = np.floor(across / size)
    along = z / (size * 1.5) + (row % 2) * 0.5
    u, v = along - np.floor(along), across / size - row
    edge = np.hypot((u - 0.35) * 1.5, (v - 0.5) * 1.15)
    broad = cloud(x / 9, y / 9, z / 11, 5)
    own = hash3(np.floor(along), row, np.zeros_like(x), 7)
    t = 1.5 + 2.4 * broad + 0.7 * own - 1.1 * step(0.55, 0.75, edge) + 0.5 * (1 - step(0.12, 0.3, edge))
    t = t + {"top": 0.4, "belly": -0.6}.get(face, 0)
    if upright:
        t = t + 0.9 * (1 - j / h) - 0.8 * (j / h)
    s = Skin(pick(c["hide"], t))
    limb = bone.startswith(("arm", "forearm", "hand", "thigh", "shin", "foot", "paw", "wing", "mid"))
    # The light underside, with a soft border.
    if (upright or face == "belly") and not limb and name not in ("mossback", "ashmane"):
        low = (j / h if upright else np.ones_like(x)) + 0.18 * (smooth(x / 2, y / 2, z / 2, 9) - 0.5)
        under = low > {"cloudcoil": 0.72, "galewing": 0.6, "tidewyrm": 0.68}.get(name, 0.66)
        seam = (z - np.floor(z / 4) * 4) < 0.6
        s.dye(under, c["belly"], 1.2 + 2 * broad + 0.6 * own - 1.1 * seam - 0.6 * (face == "belly"))
    pattern(s, c, name, face, x, y, z, i, j, w, h, bone, broad, own, edge, upright, limb)
    return s


def pattern(s, c, name, face, x, y, z, i, j, w, h, bone, broad, own, edge, upright, limb):
    yes = np.ones_like(x, dtype=bool)
    if name == "mossback":
        crack = np.abs(cloud(x / 7, y / 7, z / 7, 201) - 0.5) < 0.03
        s.dye(crack, c["hide"], 0)
        s.light(crack & (cloud(x / 12, y / 12, z / 12, 203) > 0.56), c["glow"], 0.5 + 2 * own, 0.7)
        patch = cloud(x / 5, y / 5, z / 5, 202)
        s.dye((patch > 0.62) & ~crack, c["mark"], 3 * (patch - 0.6) * 6)
    elif name == "galewing":
        # Bars like those of a falcon, darker to the back.
        bars = (z + 1.5 * np.sin(x / 2 + y / 3)) % 7
        if face == "top" or upright:
            up = (j / h if upright else 0 * x) < 0.42
            s.dye(up & (bars < 1.6) & ~limb, c["hide"], 0.3 + own)
        if limb and bone.startswith(("wing", "mid")):
            s.dye(np.minimum(i, w - i) < 1.2, c["mark"], 1 + own)
        if bone == "head" and upright:
            s.dye((np.abs(y - _head(bone)[1] - 1.8 - 0.3 * (z - _head(bone)[2])) < 0.8), c["mark"], 1 + own)
    elif name == "tidewyrm":
        wave = y - 7 + 1.8 * np.sin(z / 5) + 0.8 * np.sin(z / 2.3)
        if upright and not limb:
            s.dye((np.abs(wave + 3) < 1.0), c["mark"], 1 + own)
        dots = hash3(np.floor(x / 2), np.floor(y / 2), np.floor(z / 2), 211)
        near = np.hypot((y / 2 % 1) - 0.5, (z / 2 % 1) - 0.5) < 0.42
        s.light(near & (dots > 0.93) & (s.color[..., 0] < 400) & (face != "belly"), c["glow"], 1 + 2 * own, 0.95)
        if upright and not limb:
            line = (np.abs(wave - 0.6) < 0.55) & (np.floor(z) % 5 < 3)
            s.light(line, c["glow"], 1.4, 0.9)
        net = np.abs(cloud(x / 5, y / 5, z / 5, 212) - 0.5) < 0.035
        s.dye(net & (face == "top"), c["sail"], 2.5)
    elif name == "dunestrider":
        # Stripes that run down from the back, and rings on the legs and the tail.
        st = (z + 2.2 * smooth(x / 3, y / 3, z / 5, 221) + 0.25 * np.abs(y)) % 8
        if limb or bone.startswith("tail"):
            ring = ((y if limb else z) + smooth(x, y, z, 222)) % 5 < 1.5
            s.dye(ring, c["mark"], 1.5 * own + 1 * broad)
        else:
            deep = 0.62 - 0.3 * hash3(np.floor((z + 100) / 8), 0 * x, 0 * x, 223)
            s.dye((st < 2.0) & ((j / h if upright else 0 * x) < deep) & (face != "belly"), c["mark"], 1.5 * own + broad)
        if limb:
            s.dye((y > 14), c["mark"], own)
    elif name == "lanternwing":
        if upright and bone.startswith(("body", "tail")):
            s.light((np.abs(j - h * 0.45) < 0.8) & (np.floor(z / 2) % 2 == 0), c["glow"], 1.5, 0.85)
        if bone == "head" and face == "top":
            d = np.abs(np.abs(x) - 3 - 0.12 * (z - _head(bone)[2]))
            s.dye(d < 0.8, c["mark"], 1.5 + own)
    elif name == "ashmane":
        # Burnt legs, face and tail, with a fire under the cracks.
        burnt = np.zeros_like(x)
        if bone.startswith(("forearm", "hand", "shin", "foot")):
            burnt = burnt + 1
        if bone.startswith(("arm", "thigh")):
            burnt = burnt + step(0.35, 0.9, j / h)
        if bone == "head":
            burnt = burnt + step(0.7, 0.2, (z - _head(bone)[2] + 10) / 12)
        if bone.startswith("tail"):
            burnt = burnt + int(bone[4]) / 7
        if bone.startswith(("wing", "mid")):
            burnt = burnt + 0.8
        gone = burnt + 0.5 * (cloud(x / 4, y / 4, z / 4, 231) - 0.5) > 0.5
        s.dye(gone, c["mark"], 0.6 + 1.8 * broad + 0.8 * own)
        heat = cloud(x / 13, y / 13, z / 13, 232) + 0.16 * gone + (0.1 if face == "belly" else 0)
        line = np.abs(cloud(x / 8, y / 8, z / 8, 233) - 0.5)
        s.light((line < 0.05 * np.clip(heat * 3 - 1.45, 0, 0.6) * (bone != "head")), c["glow"], 2.9 - line * 90, 1)
    elif name == "cloudcoil":
        # Large, fine scales with a bright rim, and small clouds along the side.
        rim = (edge > 0.55) & (edge < 0.8)
        if face != "belly":
            s.dye(rim & (own > 0.35) & ((j / h if upright else 0 * x) < 0.6), c["mark"], 0.6 + 2 * own)
        if upright and not limb and bone != "head":
            a = np.hypot(((z + 200) % 12 - 6) / 1.5, (j - h * 0.62)) if True else 0
            curl = np.abs(a - 1.9 + 0.5 * np.arctan2(j - h * 0.62, ((z + 200) % 12 - 6)) / np.pi) < 0.42
            s.light(curl, c["glow"], 1.3 + own, 0.8)
            s.dye(curl, c["sail"], 2 + own)


HEAD = [0, 0, 0]
HEADB = [0, 0, 0]


def _head(bone):
    return HEAD


def eye(s, c, face, y, z, at, name):
    """at: where its middle is from the root of the head, and how large it is."""
    if face not in ("west", "east"):
        return
    ez, ey = z - HEAD[2] - at[0], y - HEAD[1] - at[1]
    big = at[2]
    t = ez / (big * 1.45)
    soft = name in ("lanternwing", "mossback", "rimefeather")
    if soft:
        d = np.hypot(ez / 1.1, ey)
        inside, around = d < big, d < big + 0.75
        lid = ey < -big * (0.45 if name == "mossback" else 0.72)
    else:
        top, low = -big * (1 - t * t) + 0.3 * t, big * 0.8 * (1 - t * t)
        inside = (np.abs(t) < 1) & (ey > top - ez * 0.14) & (ey < low - ez * 0.14)
        around = (np.abs(ez) < big * 1.45 + 0.8) & (ey > top - 0.9 - ez * 0.14) & (ey < low + 0.7 - ez * 0.14)
        lid = np.zeros_like(inside)
    s.color[around] = rgb(c["hide"])[0] * 0.55
    s.shine[around] = 0
    seen = inside & ~lid
    base = rgb([c["eye"]])[0]
    s.color[seen] = base
    s.glow[seen] = base
    bright = np.hypot(ez + big * 0.4, ey + big * 0.4) < big * 0.38
    s.shine[seen] = 0.85
    pupil = seen & ((np.hypot(ez, ey) < big * 0.6) if soft else (np.abs(ez + 0.1) < max(0.3, big * 0.24)))
    if name == "mossback":
        pupil = seen & (np.abs(ey) < big * 0.35) & (np.abs(ez) < big * 0.75)
    s.color[pupil] = (14, 9, 14)
    s.shine[pupil] = 0
    s.color[seen & bright] = 255
    s.glow[seen & bright] = 255
    s.shine[seen & bright] = 1


# --- Wings, feathers and fins ---

def edge_of(skin, u, v, w, h, cut=1.0):
    """How far a place on a sail is from its edge (negative is off it), and whether a finger runs there."""
    if skin.endswith("1"):
        reach = h * (0.86 + 0.12 * u / w - 0.2 * cut * np.sin(np.pi * u / w))
        return reach - v, u > w - 1
    if skin.endswith("2"):
        t = (u / w * 2) % 1
        reach = h * (0.96 + 0.02 * u / w - 0.14 * cut * np.sin(np.pi * t))
        return reach - v, (u > w - 0.8) | (np.abs(u - w / 2) < 0.55)
    q, a = np.hypot(u, v), np.degrees(np.arctan2(v, u))
    t = (a / 30) % 1
    # An ellipse, because the last sail can be longer than deep.
    full = 1 / np.maximum(1e-6, np.hypot(np.cos(np.radians(a)) / w, np.sin(np.radians(a)) / h))
    reach = full * (0.98 - 0.2 * cut * np.sin(np.pi * t))
    line = np.minimum(t, 1 - t) * np.radians(30) * q
    return reach - q, (line < 0.6) & (q > 2) & (a > 8)


def sail(c, name, skin, i, j, w, h):
    left, finger = edge_of(skin, i, j, w, h, 1.15 if name == "ashmane" else 0.8)
    across = i + {"1": 0, "2": 28, "3": 62}[skin[-1]]
    grain = smooth(across / 3, j / 5, 0.5, 301)
    a = cloud(across / 12, j / 12, 0.5, 302)
    s = Skin(pick(c["sail"], 0.3 + 2.6 * a + 1.3 * j / h * (name != "ashmane") + 0.5 * grain))
    if name == "ashmane":
        # Holes with glowing rims, as if sparks had burnt through.
        hole = smooth(across / 5, j / 6, 2.5, 303)
        near = np.where(j > h * 0.3, (0.84 - hole) * 26, 99)
        left = np.minimum(left, near)
        vein = np.abs(cloud(across / 9, j / 14, 1.5, 304) - 0.5)
        s.light(vein < 0.022, c["glow"], 1.4, 0.75)
        s.light(left < 1.3, c["glow"], 2.2, 1)
        s.light((left >= 1.3) & (left < 3.4 + 2 * grain), c["glow"], 0.6 + grain, 0.7)
    elif name == "galewing":
        band = j / h + 0.06 * np.sin(across / 5)
        s.dye((band > 0.62) & (band < 0.72), c["mark"], 1.4 + grain)
        s.dye((band > 0.78), c["hide"], 0.4 + 1.5 * grain)
        s.dye(left < 1.2, c["mark"], 2)
        vein = np.abs(((across * 0.8 + j * 0.45) % 7) - 3.5) < 0.35
        s.dye(vein & (band < 0.6), c["sail"], 0.4)
        s.light((np.abs(band - 0.67) < 0.02) & (np.floor(across) % 4 < 2), c["glow"], 1.5, 0.6)
    s.dye(finger, c["horn"], 1 + 1.6 * grain)
    s.keep = left > 0
    return s


def feather(c, name, skin, i, j, w, h):
    """Rows of feathers: small ones at the arm, long quills behind."""
    n = skin[-1]
    if n == "3":
        # A fan of long quills, spread from the wrist.
        q, a = np.hypot(i, j), np.degrees(np.arctan2(j, i))
        k, t = np.floor(a / 11.25), (a / 11.25) % 1
        reach = 1 / np.maximum(1e-6, np.hypot(np.cos(np.radians(a)) / w, np.sin(np.radians(a)) / h))
        left = reach * (0.99 - 0.07 * (k % 2) - 0.32 * np.abs(t - 0.5) ** 1.6 * 2) - q
        shaft = np.abs(t - 0.5) * np.radians(11.25) * q < 0.4
        gap = (np.minimum(t, 1 - t) < 0.09) & (q > reach * 0.5)
        far, line = q / reach, np.minimum(t, 1 - t) * q * np.radians(11.25) < 0.45
    else:
        k, t = np.floor(i / 3.6), (i / 3.6) % 1
        long = h * (0.93 + (0.05 if n == "2" else 0.06 * i / w) - 0.05 * (k % 2))
        left = long - 5 * np.abs(t - 0.5) ** 1.5 * 2 - j
        shaft, gap = np.abs(t - 0.5) < 0.13, (np.minimum(t, 1 - t) < 0.1) & (j > h * 0.62)
        far, line = j / h, np.minimum(t, 1 - t) < 0.12
    own = hash3(k, 0 * k, 0 * k + int(n), 311)
    s = Skin(pick(c["sail"], 1.2 + 2.6 * far + 0.7 * own - 1.1 * line))
    # The bars of an owl.
    bars = (far * 9 + own * 0.5) % 2 < 0.75
    s.dye(bars & (far > 0.42) & ~shaft, c["mark"], 0.8 + 1.4 * own)
    s.dye(shaft & (far > 0.3), c["belly"], 3)
    # Covers: two rows of small feathers over the quills.
    x, z = i if n != "3" else np.degrees(np.arctan2(j, i)) / 5, j if n != "3" else np.hypot(i, j)
    for row, deep in ((1, 0.44), (0, 0.25)):
        q, t2 = np.floor(x / 2.6 + row * 0.5), (x / 2.6 + row * 0.5) % 1
        over = z < h * deep - 2.2 * np.abs(t2 - 0.5) ** 1.5 * 2.8
        s.dye(over, c["hide"], 3.6 + 1.6 * hash3(q, 0 * q + row, 0 * q, 312) - 1.4 * (np.minimum(t2, 1 - t2) < 0.14))
        rim = over & (z > h * deep - 3)
        s.dye(rim & (np.abs(t2 - 0.5) < 0.25), c["mark"], 1 + row)
    s.light((far > 0.93) & ~gap, c["glow"], 1.6, 0.55)
    s.keep = (left > 0) & ~gap
    return s


def fin(c, name, skin, face, x, y, z, i, j, w, h):
    """Upright sheets: fins, crests, frills. Rays from the edge that they grow from, with skin between them."""
    grain = smooth(x, y / 2, z / 2, 321)
    if skin in ("fan", "frill", "mask"):
        dx, dy = i / w, (j - h / 2) / (h / 2)
        q, a = np.hypot(dx, dy * 0.8), np.degrees(np.arctan2(dy, dx))
        t = ((a + 180) / 22.5) % 1
        ray = np.minimum(t, 1 - t) < 0.12
        left = 0.98 - 0.16 * np.sin(np.pi * t) - q
        out = q
    elif skin in ("fluke", "flipper", "vane"):
        # From the root at the left, drawn out to the back.
        if skin == "flipper":
            lead, trail = 0.42 * (i / w) ** 1.7 * h, h * (0.62 + 0.38 * np.sin(np.pi * np.clip(i / w * 0.75 + 0.1, 0, 1)))
            left = np.minimum(j - lead, np.minimum(trail - j, (w - i) * 0.9)) / h
        elif skin == "fluke":
            lead, trail = h * (i / w) ** 1.3 * 0.72, h * (0.45 + 0.55 * (i / w) ** 0.8)
            left = np.minimum(j - lead, trail - j) / h
        else:
            left = np.minimum(np.sin(np.pi * np.clip(j / h, 0, 1) ** 1.4) * 0.98 - i / w, 1)
        t = (np.degrees(np.arctan2(j + 2, i + 2)) / 11) % 1
        ray = np.minimum(t, 1 - t) < 0.13
        out = np.hypot(i / w, j / h) * 0.8
    elif skin == "crest":
        # A sail on the head, highest behind the middle.
        t0 = np.clip(j / w if False else i / w, 0, 1)
        high = h * (np.clip(t0 * 1.25, 0, 1) ** 0.75) * np.where(t0 > 0.8, 1 - (t0 - 0.8) * 1.6, 1)
        up = h - j
        t = (np.degrees(np.arctan2(up, i + 1.5)) / 9) % 1
        ray = np.minimum(t, 1 - t) < 0.14
        left = (high * (1 - 0.09 * np.sin(np.pi * t)) - up) / h
        out = up / h
    else:
        # A fin on the back: its rays lean to the tail.
        up = h - j
        t = ((i - up * 0.5) / 3.2) % 1
        ray = np.minimum(t, 1 - t) < 0.17
        left = (h * (0.82 + 0.16 * smooth(z / 3, 0 * z, 0 * z, 323) - 0.24 * np.sin(np.pi * t)) - up) / h
        out = up / h
    s = Skin(pick(c["sail"], 0.4 + 3.1 * out + 0.8 * grain))
    s.dye(ray, c["horn"] if skin != "fin" or name != "tidewyrm" else c["sail"], 0.8 + 1.6 * out + 0.6 * grain)
    if skin in ("crest", "frill", "vane"):
        band = (np.abs(out - 0.62) < 0.07) | (np.abs(out - 0.36) < 0.035)
        s.dye(band & ~ray, c["mark"], 1 + 2 * grain)
    if skin in ("fan", "fluke", "flipper", "fin") and name == "tidewyrm":
        s.light((left < 0.06) & (left > 0), c["glow"], 1.6, 0.85)
        s.light((np.abs(((out * 6) % 1) - 0.5) < 0.12) & ~ray & (hash3(np.floor(x), np.floor(y), np.floor(z), 324) > 0.6), c["glow"], 1, 0.8)
    if skin == "mask":
        s = Skin(pick(c["belly"], 3.4 - 1.2 * ray + 0.6 * grain))
        s.dye((left < 0.13), c["mark"], 0.6 + 2 * grain)
    if skin == "frill":
        s.light((left < 0.05) & (left > 0), c["glow"], 1.2, 0.7)
    s.keep = left > 0
    return s


def sun(c, x, y, z, i, j, w, h):
    """The sail of the dunestrider: a half sun with rays."""
    t0 = i / w
    high = h * np.sin(np.pi * np.clip(t0 * 0.96 + 0.05, 0, 1)) ** 0.62
    up = h - j
    a = np.degrees(np.arctan2(up, i - w * 0.48))
    t = (a / 12) % 1
    ray = np.minimum(t, 1 - t) < 0.12
    q = np.hypot(up / h, (i - w * 0.48) / (w * 0.52))
    s = Skin(pick(c["sail"], 0.4 + 2.9 * q + 0.8 * smooth(i / 2, j / 2, 0.5, 331)))
    s.dye(ray & (q > 0.3), c["horn"], 1 + 1.2 * q)
    s.light(q < 0.3, c["glow"], 2.6 - 5 * q, 0.85)
    s.light((np.abs(q - 0.42) < 0.035) | (np.abs(q - 0.62) < 0.025) & (t > 0.3) & (t < 0.7), c["glow"], 1.4, 0.8)
    s.dye(np.abs(q - 0.8) < 0.05, c["mark"], 1.2)
    s.keep = up < high * (1 - 0.07 * np.sin(np.pi * t))
    return s


def moth(c, name, skin, i, j, w, h):
    """The round, soft wings of the lanternwing, with an eye on each."""
    # The first pair is wide to the front, the second one hangs behind.
    y0 = 0.45 if skin == "moth1" else 0.12
    u, v = i / w, (j / h - y0)
    a = np.degrees(np.arctan2(v, u))
    if skin == "moth1":
        reach = np.interp(a, (-90, -50, -28, -10, 15, 40, 65, 90), (0.10, 0.36, 0.80, 0.99, 0.93, 0.76, 0.58, 0.42))
        ex, ey = 0.62, -0.05
    else:
        reach = np.interp(a, (-90, -25, 0, 25, 50, 75, 90), (0.06, 0.4, 0.8, 0.95, 0.98, 0.88, 0.72))
        ex, ey = 0.46, 0.38
    wavy = 0.028 * np.sin(np.radians(a) * 13)
    q = np.hypot(u, v)
    left = reach + wavy - q
    out = q / np.maximum(reach, 0.05)
    grain = smooth(i / 1.5, j / 1.5, 0.5, 341)
    s = Skin(pick(c["sail"], 3.4 - 2.6 * out + 1.2 * grain))
    vein = np.abs(((a + 90) / 15 % 1) - 0.5) < 0.06
    s.dye(vein & (q > 0.12), c["sail"], 0.3)
    s.dye((np.abs(out - 0.8) < 0.045), c["mark"], 0.6 + grain)
    s.dye(out > 0.92, c["hide"], 1.5 + grain)
    dot = (np.abs(out - 0.92) < 0.05) & (((a + 90) / 9 % 1) < 0.5)
    s.light(dot, c["glow"], 1.4, 0.8)
    d = np.hypot((u - ex) * w, (v - ey) * h)
    s.dye(d < 5, c["mark"], 0.4)
    s.dye(d < 4.2, c["mark"], 2)
    s.light((d < 3.2), c["glow"], 2.8 - d * 0.6, 0.95)
    s.color[d < 1.2] = (24, 14, 26)
    s.shine[d < 1.2] = 0
    s.keep = left > 0
    return s


def strands(c, name, skin, face, x, y, z, i, j, w, h):
    """Hair, quills and tufts: long strokes that run to the back and end in points."""
    mid = {"hair": 0.5, "mane": 0.5}.get(skin, 0.5)
    lane = np.floor(j / 1.5)
    own = hash3(lane, np.floor(x) * 0 + np.floor(y / 40), 0 * x, 351)
    bow = 1 - np.abs(j / h - mid) * 1.1
    tip = w * np.clip(0.42 + 0.58 * own, 0, 1) * np.clip(bow + 0.25, 0, 1)
    out = i / w
    keep = i < tip
    if skin in ("tuft", "mane2", "plume", "feeler"):
        if skin == "feeler":
            keep = (np.abs(j - h / 2) < h / 2 * (0.95 - 0.35 * out)) & ((np.floor(i) % 2 == 0) | (np.abs(j - h / 2) < 0.8))
        else:
            spread = np.sin(np.pi * np.clip(out * 0.86 + 0.1, 0, 1)) ** 0.8
            keep = np.abs(j - h / 2) < h / 2 * spread * (0.72 + 0.28 * own)
    if skin in ("mane", "mane2"):
        s = Skin(pick(c["mark"], 0.5 + 2.2 * own))
        heat = np.clip(out * 1.35 - 0.2 + 0.35 * (own - 0.5), 0, 1)
        s.light(heat > 0.3, c["glow"], heat * 3.1 - 0.5, np.clip(heat * 1.4, 0, 1))
        s.dye(heat > 0.3, c["glow"], heat * 3.1 - 0.5)
    elif skin in ("plume", "feeler"):
        s = Skin(pick(c["sail"], 1 + 2.8 * out + own))
        s.dye(np.abs(j - h / 2) < 0.5, c["horn"], 2)
        s.dye((out > 0.75), c["mark"], 1.5 * own)
    else:
        s = Skin(pick(c["sail"], 0.4 + 2.6 * out + 1.2 * own))
        s.light(out > 0.82, c["glow"], 1.4, 0.45)
    s.keep = keep
    return s


def quill(c, i, j, w, h):
    """One long feather, shaft in the middle."""
    d = np.abs(i - w / 2) / (w / 2)
    out = j / h
    width = np.clip(out * 6, 0.25, 1) * np.where(out > 0.8, np.sqrt(np.clip((1 - out) / 0.2, 0, 1)), 1)
    s = Skin(pick(c["sail"], 1.6 + 1.8 * out + 0.7 * smooth(i, j / 3, 0.5, 361) - 0.8 * (d > 0.8)))
    s.dye(((out * 8) % 2 < 0.7) & (out > 0.3), c["mark"], 1 + d)
    s.dye(d < 0.14, c["belly"], 3)
    eye_at = np.hypot((i - w / 2) / 1.0, (out - 0.86) * h)
    s.light(eye_at < 2.3, c["glow"], 2.8 - eye_at, 0.9)
    s.keep = d < width
    return s


# --- Everything else ---

def garden(season, skin, face, x, y, z, i, j, w, h):
    moss, leaf, bloom = SEASONS[season]
    grain, fine = cloud(x / 4, y / 4, z / 4, 401), hash3(np.floor(x * 2), np.floor(y * 2), np.floor(z * 2), 402)
    if skin == "moss":
        s = Skin(pick(moss, 0.3 + 2.8 * grain + 1.1 * fine + {"top": 0.5, "belly": -1}.get(face, 0) - 0.8 * (j / h if face not in ("top", "belly") else 0)))
        dot = hash3(np.floor(x), np.floor(y), np.floor(z), 403)
        if season != "winter":
            s.dye(dot > 0.965, bloom, (dot - 0.965) * 85)
        if face not in ("top", "belly"):
            # It hangs down in fringes.
            s.keep = j < h * (0.55 + 0.45 * hash3(np.floor(x + z), 0 * x, 0 * x, 404)) + 0.5
        elif face == "belly":
            s.keep[:] = False
        return s
    if skin == "leaf":
        s = Skin(pick(leaf, 0.2 + 2.7 * grain + 1.3 * fine + {"top": 0.6, "belly": -1}.get(face, 0)))
        s.keep = hash3(np.floor(x), np.floor(y), np.floor(z), 405) > (0.62 if season == "winter" else 0.13)
        return s
    if skin == "vine":
        lane = np.floor(i / 1.6)
        s = Skin(pick(moss, 1 + 2 * hash3(lane, 0 * lane, 0 * lane, 406) + fine))
        s.keep = (j < h * (0.4 + 0.6 * hash3(lane, 0 * lane, 0 * lane, 407))) & ((i % 1.6) < 1.2)
        return s
    if skin.startswith("plant"):
        kind = int(skin[5])
        up = 1 - j / h
        u = i / w - 0.5
        s = Skin(pick(moss, 1.2 + 2.4 * up + fine))
        if kind == 0:  # a fern
            t = np.abs(u) * 2
            s.keep = (np.abs(up - (0.95 * (1 - (1 - np.minimum(t * 1.15, 1)) ** 2) ** 0.5) * (0.9 - 0.5 * t)) < 0.13) | (np.abs(np.abs(u) * 2 - (1 - up) * 0.75 - 0.02) < 0.12) & (up < 0.7)
        elif kind == 1:  # flowers on stems
            s.keep = np.zeros_like(x, dtype=bool)
            for n, (cu, cv) in enumerate(((-0.32, 0.72), (0.02, 0.88), (0.3, 0.62))):
                s.keep |= (np.abs(u - cu * (0.5 + 0.5 * up / cv)) < 0.05) & (up < cv)
                d = np.hypot((u - cu) * w, (up - cv + 0.08) * h)
                s.keep |= d < 1.5
                s.dye(d < 1.5, bloom, n)
                s.dye(d < 0.6, r("fff0a0"), 0)
            s.keep |= (up < 0.3) & ((i * 1.0 % 2) < 1.1)
        else:  # grass
            lane = np.floor(i)
            s.keep = up < 0.35 + 0.6 * hash3(lane, 0 * lane, 0 * lane + 3, 408)
            if season != "winter":
                s.dye(up > 0.72, bloom, 2 * fine)
        return s
    if skin == "cap":
        s = Skin(pick(r("8a2a20 a83a2a c44e38 dc6c50") if season != "winter" else r("7a4a3a 94604c b07c64 cc9c84"), 0.6 + 2 * grain + 1.2 * (face == "top")))
        s.dye((hash3(np.floor(x / 2), np.floor(y / 2), np.floor(z / 2), 409) > 0.72) & (face != "belly"), r("f0e4cc fff8e8"), 2 * fine)
        if face == "belly":
            s.dye(np.ones_like(x, dtype=bool), r("cdbb98 e4d6b8"), (np.floor(i) % 2))
        if season == "winter" and face == "top":
            s.dye(fine > 0.2, moss, 2 + 2 * grain)
        return s
    return Skin(pick(r("b8a684 d0c0a0 e6d9bd"), 3 * smooth(x, y / 3, z, 410)))


def paint(name, c, season, skin, face, x, y, z, i, j, w, h, bone, spec):
    if bone == "headb":
        # A second head is painted like the first one. Its marks are measured from its own middle.
        x, y, z = x - HEADB[0] + HEAD[0], y - HEADB[1] + HEAD[1], z - HEADB[2] + HEAD[2]
        bone = "head"
    name = species_more.LIKE.get(name, name)
    rim = np.minimum(np.minimum(i, w - i), np.minimum(j, h - j))
    broad, fine = smooth(x / 5, y / 5, z / 6, 92), hash3(np.floor(x * 2), np.floor(y * 2), np.floor(z * 2), 91)
    if skin in ("moss", "leaf", "vine", "cap", "stem") or skin.startswith("plant"):
        return garden(season, skin, face, x, y, z, i, j, w, h)
    if skin == "hide":
        s = hide(c, name, face, x, y, z, i, j, w, h, bone)
        if bone == "head" and h > 5:
            eye(s, c, face, y, z, spec["eye"], name)
        return s
    if skin == "lid":
        return Skin(pick(c["hide"], 1.2 + 1.2 * broad + 0.6 * fine - 1.2 * (h - j < 0.55)))
    if skin == "snout":
        s = hide(c, name, face, x, y, z, i, j, w, h, bone)
        s.shine[:] = 0
        if face == "belly":
            return Skin(pick(r("5a2030 742c3c 8c3c4a"), 3 * broad))
        if face == "north" and h > 2 and not (name == "cloudcoil" and h > 4):
            hole = (np.abs(np.abs(i - w / 2) - w * 0.27) < 0.6) & (np.abs(j - h * 0.32) < 0.6)
            s.color[hole] = (16, 10, 14)
        if face in ("west", "east"):
            s.dye(h - j < 0.55, c["hide"], 0)
        return s
    if skin in ("down", "ruff", "fuzz"):
        # Short feathers that lie over each other like shingles.
        size = 2.4 if skin != "ruff" else 3.2
        upright = face not in ("top", "belly")
        a, b = (y, z) if upright else (x, z)
        row = np.floor(b / size)
        t = (a / (size * 0.8) + (row % 2) * 0.5) % 1
        v = b / size - row
        own = hash3(np.floor(a / (size * 0.8) + (row % 2) * 0.5), row, 0 * x + (1 if upright else 2), 93)
        rim2 = v - (1 - 0.6 * np.abs(t - 0.5) ** 1.4 * 2.6)
        s = Skin(pick(c["hide"], 2.6 + 1.6 * broad + 1.1 * own - 1.5 * (np.abs(rim2) < 0.14) + (0.5 * (1 - j / h) - 0.6 * j / h if upright else 0.4 if face == "top" else -0.8)))
        if skin == "ruff":
            s.dye(np.abs(rim2) < 0.13, c["mark"], 1.4 + own)
        elif skin == "down" and face != "belly":
            spot = (own > 0.72) & (np.abs(t - 0.5) < 0.24) & (np.abs(v - 0.55) < 0.24) & ((j / h if upright else 0 * x) < 0.6)
            s.dye(spot, c["mark"], 1 + own)
        elif skin == "fuzz":
            s = Skin(pick(c["belly"], 0.6 + 2.2 * smooth(x / 1.2, y / 2.5, z / 1.2, 94) + 0.8 * fine))
        if bone == "head" and h > 5:
            eye(s, c, face, y, z, spec["eye"], name)
        return s
    if skin in ("plate", "jaw"):
        if skin == "jaw" and face == "top":
            return Skin(pick(r("5a2030 742c3c 8c3c4a"), 3 * broad))
        seam = (z - np.floor(z / 4) * 4) < 0.7
        return Skin(pick(c["belly"], 1.2 + 2 * broad + 0.7 * fine - 1.2 * seam))
    if skin == "bone":
        s = Skin(pick(c["horn"], 0.6 + 2 * broad + 0.8 * fine + 0.9 * (rim < 0.6) + (0.4 if face == "top" else 0)))
        crack = np.abs(cloud(x / 4, y / 4, z / 4, 95) - 0.5) < 0.02
        s.light(crack, c["glow"], 1.2, 0.8)
        return s
    if skin == "stone":
        s = Skin(pick(r("4a4c4c 5e6160 747876 8c908c a4a8a2") if c["name"] != "birch" else r("7c7468 948c7e aca494 c4bcac d8d2c4"), 0.5 + 3 * cloud(x / 3, y / 3, z / 3, 96) + 0.9 * (rim < 0.6) + (0.7 if face == "top" else -0.3)))
        return s
    if skin == "bark":
        s = Skin(pick(c["horn"], 0.6 + 2.6 * smooth(x * 1.2, y / 5, z * 1.2, 97) + 0.6 * fine))
        return s
    if skin == "horn":
        ring = (z % 3) < 0.8
        t = 0.7 + 1.5 * broad + 0.9 * fine - 0.7 * ring + 0.5 * (j < 1)
        if name == "tidewyrm":
            t = 0.8 + 1.8 * broad + 1.3 * (fine > 0.8)
        return Skin(pick(c["horn"], t))
    if skin == "horntip":
        s = Skin(pick(c["horn"], 2.4 + 1.2 * fine))
        if name == "ashmane":
            s.light(np.ones_like(x, dtype=bool), c["glow"], 0.6 + 1.6 * fine, 0.75)
        elif name == "tidewyrm":
            s.light(fine > 0.55, c["glow"], 2.2, 0.6)
        return s
    if skin == "beak":
        return Skin(pick(c["horn"], 0.6 + 1.6 * fine + 1.2 * (j < 0.6)))
    if skin == "claw":
        return Skin(pick(c["horn"], 0.4 + 1.2 * fine + 1.2 * (j < 0.6)))
    if skin == "tooth":
        return Skin(pick(r("d8cfb8 ece4d0 fff8ea"), 3 * fine))
    if skin == "whisker":
        s = Skin(pick(c["sail"], 2.5 + fine))
        s.light(fine > 0.4, c["glow"], 1.5, 0.6)
        return s
    if skin == "lantern":
        s = Skin(pick(c["glow"], 0.8 + 2 * (1 - np.hypot(i / w - 0.5, j / h - 0.5) * 1.6) + 0.5 * fine))
        s.light(np.ones_like(x, dtype=bool), c["glow"], 0.8 + 2.2 * (1 - np.hypot(i / w - 0.5, j / h - 0.5) * 1.5) + 0.4 * fine, 1)
        rib = np.minimum(i, w - i) < 0.6
        s.dye(rib, c["horn"], 1)
        s.shine[rib] = 0
        return s
    if skin == "leather":
        s = Skin(pick(LEATHER, 1.2 + 2 * broad + 0.6 * fine))
        s.dye((rim > 0.5) & (rim < 1.0) & (min(w, h) > 3), LEATHER, 0)
        return s
    if skin == "strap":
        return Skin(pick(LEATHER, 0.4 + 1.6 * broad + 0.8 * fine))
    if skin == "metal":
        return Skin(pick(METAL, 0.6 + 1.6 * fine + 1.2 * (j < 1)))
    if skin.startswith("sail"):
        return sail(c, name, skin, i, j, w, h)
    if skin.startswith("feather"):
        return feather(c, name, skin, i, j, w, h)
    if skin.startswith("moth"):
        return moth(c, name, skin, i, j, w, h)
    if skin == "sun":
        return sun(c, x, y, z, i, j, w, h)
    if skin == "quill":
        return quill(c, i, j, w, h)
    if skin in ("hair", "mane", "mane2", "tuft", "plume", "feeler"):
        return strands(c, name, skin, face, x, y, z, i, j, w, h)
    if skin in ("fin", "fan", "frill", "mask", "crest", "fluke", "flipper", "vane"):
        return fin(c, name, skin, face, x, y, z, i, j, w, h)
    raise ValueError(skin)
