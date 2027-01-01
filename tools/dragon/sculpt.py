"""Turns the boxes of a dragon into round shapes: one smooth skin from the nose to the tip of the tail, legs with muscles,
toes, curved horns and claws, and eyes that stand out. Used by build_species.py.

The boxes of species_shapes.py are the armature. Every one becomes a soft lump, lumps melt into each other, and rings are
cast around them along the spine. What belongs to two bones is stretched between them by the game (Sculpture.java), so a
neck bends like a neck. Sheets (fins, feathers, sails) stay what they are.

All places are in the space of the whole model at rest, in its units.
"""
import json
import math

import numpy as np

import build_dragon as bd
import species_paint as sp

FLESH = ("hide", "snout", "plate", "down", "ruff", "fuzz", "jaw", "moss", "skull", "armor")
HORN = ("beak", "horn", "horntip", "claw", "tooth", "bone", "gold")
FINE = 2
# Lumps that no box gives: muscles, brows, cheeks. (bone, middle, half sizes, skin); what is not in the middle is also made on the right.
CLAY = {
    "galewing": [
        ("body", (0, 4, -8), (3.6, 5, 8), "plate"),            # the keel of a bird that flies well
        ("body", (4.5, -4, -6), (4.2, 4.5, 7), "hide"),            # muscles of the wings
        ("head", (2.5, -3.0, -4.5), (1.7, 1.3, 4.6), "hide"),      # brows
        ("head", (2.9, 1.0, -2.2), (1.7, 2.4, 3.6), "hide"),       # cheeks
        ("head", (0, 0.1, -18.6), (1.5, 1.35, 2.0), "snout"),      # the tip of the nose
        ("head", (1.0, -0.9, -17.6), (0.7, 0.6, 1.3), "snout"),    # nostrils
    ],
    "rimefeather": [
        ("head", (0, -0.3, -2.6), (9.0, 8.4, 1.9), "ruff"),        # the disc of feathers around the face of an owl
        ("head", (3.4, -4.6, -6.5), (2.4, 1.2, 3.2), "down"),
        ("body", (0, 2, -13), (7.4, 7.5, 6), "down"),
    ],
    "ashmane": [
        ("head", (4.0, -4.6, -8), (2.0, 1.6, 4.5), "bone"),        # heavy brows
        ("head", (4.6, 1.0, -3.5), (2.6, 3.4, 4.5), "hide"),
        ("head", (2.6, -1.9, -17.6), (1.5, 1.1, 1.5), "snout"),
        ("body", (5.5, 1, -13), (6.0, 8.5, 7), "hide"),            # the chest of a lion
    ],
    "dunestrider": [
        ("head", (2.5, -3.2, -5.5), (1.5, 1.1, 3.8), "hide"),
        ("head", (1.6, -0.9, -15.6), (1.0, 0.8, 1.4), "snout"),
        ("body", (3.2, 1.5, -11), (3.2, 7, 5), "hide"),
    ],
    "mossback": [
        ("head", (4.8, -3.6, -8.5), (2.4, 1.5, 3.2), "hide"),
        ("head", (3.2, -1.0, -15.6), (1.8, 1.4, 1.5), "snout"),
        ("body", (10, 2, -11), (5.5, 8, 7), "hide"),
        ("body", (9.5, 2, 11), (5.5, 8, 7.5), "hide"),
    ],
    "elder": [
        ("head", (3.6, 1.2, -3.0), (2.3, 2.9, 4.0), "skull"),
        ("head", (2.0, -2.4, -19.0), (1.4, 1.2, 1.9), "snout"),
        ("body", (4.8, 0, -14), (5.6, 8.6, 7), "hide"),
        ("body", (5.6, -5.5, -11), (4.8, 5, 8), "hide"),
        ("body", (4.5, -4, 4), (4.5, 4.5, 6), "hide"),
    ],
    "hatched": [
        ("head", (3.0, -3.3, -5.6), (1.7, 1.2, 3.8), "hide"),
        ("head", (3.5, 0.8, -2.4), (2.1, 2.7, 3.4), "hide"),
        ("head", (1.9, -1.9, -16.0), (1.3, 1.1, 1.6), "snout"),
        ("body", (4.2, 0, -13), (5.0, 8.0, 6.5), "hide"),
        ("body", (5.0, -5, -10), (4.5, 4.5, 7), "hide"),
    ],
}
# Bones that have to sit deeper, because the round head is narrower than its boxes.
MOVED = {"hatched": {"brow": (-1.1, 0.9, 0)}, "elder": {"brow": (-0.9, 0.9, 0)}}
# Crystals and the like: bones whose boxes stand on each other and become one point.
STACKS = {"elder": ("blade", "nose", "crystal")}
# What looks right as it is.
PLAIN = {"elder": ("heart", "arc", "relic", "saddle", "beard", "whisker")}
# Sheets that the round shape does without.
GONE = {"rimefeather": ("mask",)}
SHARDS = ("mane",) + tuple(f"kind{i}" for i in range(7))
GARDEN = ("moss", "leaf", "vine", "cap", "stem")
ROUND = ("bud", "stone", "leaf", "cap", "stem", "bark", "lantern")
SIDES = 14
# Cut like wood: square pieces with slanted corners and flat faces. Without it everything is round and smooth.
CUT = True
# Separate blocks with hard corners, each of them slanted, as they are carved for a mask. It is a kind of CUT.
SQUARE = True


class Shape:
    def __init__(self, name, spec):
        self.name, self.spec = name, spec
        self.twin = False      # whether what is made now also comes on the right
        self.by = {b["name"]: b for b in bd.BONES}
        for n, (x, y, z) in MOVED.get(name, {}).items():
            for side, k in (("left", 1), ("right", -1)):
                p = self.by[f"{n}_{side}"]["pivot"]
                p[0], p[1], p[2] = p[0] + k * x, p[1] + y, p[2] + z
        self.bind = {k: (np.array(m, float), np.array(o, float)) for k, (m, o) in bd.chain({}).items()}
        self.verts, self.quads, self.charts, self.lumps = [], [], {}, []
        self.piece, self.blocks = None, []

    # --- Lumps ---

    def lump(self, bone, at, half, skin, soft=2.4):
        m, o = self.bind[bone]
        soft = 7 if CUT else soft
        self.lumps.append(dict(bone=bone, at=m @ np.array(at, float) + o, half=np.array(half, float), skin=skin, soft=soft))

    def field(self, p, lumps, k):
        """How far outside of the melted lumps a place is."""
        d = None
        for l in lumps:
            q = np.abs(p - l["at"])
            a, b, c = l["half"]
            end = min(c, 0.9 * max(a, b))
            z = np.maximum(q[..., 2] - c + end, 0) / end
            e = l["soft"]
            across = ((q[..., 0] / a) ** e + (q[..., 1] / b) ** e) ** (1 / e)
            one = (np.sqrt(across ** 2 + z ** 2) - 1) * min(a, b)
            if d is None:
                d = one
            else:
                h = np.maximum(k - np.abs(d - one), 0) / np.maximum(k, 1e-6)
                d = np.minimum(d, one) - h * h * k / 4
        return d

    # --- Building ---

    def vertex(self, at, bones):
        self.verts.append((np.array(at, float), bones, self.twin))
        return len(self.verts) - 1

    def quad(self, corners, bone, skin):
        self.quads.append(dict(at=corners, bone=bone, skin=skin, piece=self.piece))

    def rings(self, rings, owners, skins, start=None, end=None):
        """Joins rings of corners. owners: the bone whose picture is used after each ring. start and end: a place where it closes."""
        for i in range(len(rings) - 1):
            a, b = rings[i], rings[i + 1]
            for j in range(len(a)):
                k = (j + 1) % len(a)
                self.quad((a[j], a[k], b[k], b[j]), owners[i], skins[i])
        for tip, ring, owner, skin, turn in ((start, rings[0], owners[0], skins[0], True), (end, rings[-1], owners[-1], skins[-1], False)):
            if tip is not None:
                for j in range(len(ring)):
                    k = (j + 1) % len(ring)
                    self.quad((ring[k], ring[j], tip, tip) if turn else (ring[j], ring[k], tip, tip), owner, skin)

    def spine(self):
        """Nose, neck, body and tail in one piece."""
        chain = []
        for n in ("head",) + tuple(f"neck{i}" for i in range(12, 0, -1)) + ("body",) + tuple(f"tail{i}" for i in range(1, 16)):
            if n in self.by:
                chain.append(n)
        for n in chain:
            for c in self.by[n]["cubes"]:
                if (c["skin"] in FLESH or c["skin"] in HORN and c["skin"] not in ("beak", "gold") and n in ("head", "body")) and not c["faces"]:
                    half = np.array(c["size"]) / 2
                    self.lump(n, np.array(c["at"]) + half, half * (1.03, 1.03, 1), c["skin"])
        for n, at, half, skin in CLAY.get(self.name, []):
            if n in chain:
                self.lump(n, at, half, skin)
                if at[0]:
                    self.lump(n, (-at[0], *at[1:]), half, skin)
        # Muscles where the legs begin.
        for n in ("thigh", "arm"):
            for side in ("left", "right"):
                b = self.by.get(f"{n}_{side}")
                if b and b["cubes"][0]["size"][1] > b["cubes"][0]["size"][0]:
                    w, h, d = b["cubes"][0]["size"]
                    s = 1 if side == "left" else -1
                    self.lump("body", (b["pivot"][0] - s * 0.8, b["pivot"][1] + 0.5, b["pivot"][2]), (w * 0.55, h * 0.36, d * 0.72), "hide")
        if SQUARE:
            return self.slabs(chain)
        joints = [self.bind[n][1][2] for n in chain]
        lumps = self.lumps
        front = min(l["at"][2] - l["half"][2] for l in lumps if l["bone"] == "head")
        back = max(l["at"][2] + l["half"][2] for l in lumps)
        # Where the rings are: close at the head, far apart at the tail.
        zs, z = [], front + 0.35
        step = lambda z: 1.35 if z < joints[0] + 2 else 2.2 if z < joints[chain.index("body") - 1] + 2 else 2.6 if z < joints[chain.index("body") + 1] else 3.2
        while z < back - 1.2:
            zs.append(z)
            z += step(z)
        if CUT:
            zs = self.cuts(front, back, chain, joints)
        zs = np.array(zs)
        # The line through the middle, from the lumps.
        mids = []
        for z in zs:
            w = np.array([max(0.0, 1 - max(0, abs(z - l["at"][2]) - l["half"][2]) / 2) * l["half"][0] * l["half"][1] for l in lumps]) + 1e-9
            mids.append(sum(a * l["at"][1] for a, l in zip(w, lumps)) / w.sum())
        mids = np.array(mids)
        for _ in range(2):
            mids[1:-1] = (mids[:-2] + 2 * mids[1:-1] + mids[2:]) / 4
        turn = np.arange(SIDES) * 2 * np.pi / SIDES
        way = np.stack([np.sin(turn), -np.cos(turn), 0 * turn], -1)
        far = np.linspace(34, 0.2, 340)
        p = way[None, :, None, :] * far[None, None, :, None] + np.stack([0 * zs, mids, zs], -1)[:, None, None, :]
        k = np.where(zs < joints[0] + 1, 1.5, 3.4)[:, None, None]
        d = self.field(p, lumps, k)
        hit = d < 0
        first = np.where(hit.any(-1), hit.argmax(-1), len(far) - 1)
        r = far[first]
        # Steps between the boxes are smoothed out along the animal.
        head = (zs < joints[0])[:, None]
        for _ in range(3):
            q = r.copy()
            q[1:-1] = (r[:-2] + 2 * r[1:-1] + r[2:]) / 4
            r = np.where(head, 0.75 * r + 0.25 * q, q)
        if CUT:
            way, r = self.sections(zs, mids, lumps, np.where(zs < joints[0] + 1, 1.0, 2.0))
        rings, owners, skins = [], [], []
        for i, z in enumerate(zs):
            at = way[i] + (0, 0, z) if CUT else way * r[i][:, None] + (0, mids[i], z)
            on = self.holders(z, chain, joints)
            rings.append([self.vertex(v, on) for v in at])
            n = self.owner(z + 0.01, chain, joints)
            owners.append(n)
            skins.append(None)
        # A ring whose picture changes ends at the next one, so that its owner is that of its middle.
        owners = [self.owner((zs[min(i, len(zs) - 2)] + zs[min(i + 1, len(zs) - 1)]) / 2, chain, joints) for i in range(len(zs))]
        nose = self.vertex((0, mids[0], front), [("head", 1)])
        end = self.vertex((0, mids[-1], back), self.holders(back, chain, joints))
        self.rings(rings, owners, skins, nose, end)

    def cuts(self, front, back, chain, joints):
        """Where it is cut: at every joint, so that it bends there and is straight between, and a few times along the body and the head."""
        b = chain.index("body")
        head, neck, hip = joints[0], joints[b - 1], joints[b + 1] if b + 1 < len(joints) else back - 1
        n = max(3, round((head - front) / 4.4))
        zs = [front + 0.3 + (head - front - 0.3) * k / n for k in range(n)]
        zs += joints[:b]
        m = max(3, round((hip - neck) / 5.5))
        zs += [neck + (hip - neck) * k / m for k in range(1, m)]
        zs += joints[b + 1:]
        if back - zs[-1] > 5:
            zs.append(back - 1.5)
        return sorted(zs)

    def sections(self, zs, mids, lumps, k):
        """Eight corners for each cut: a flat back, straight sides, a flat belly, and slanted faces between them."""
        far = np.linspace(34, 0.2, 340)

        def reach(way, high):
            p = np.stack([way[0] * far[None] + 0 * zs[:, None], high[:, None] + way[1] * far[None], zs[:, None] + 0 * far[None]], -1)
            hit = self.field(p, lumps, k[:, None]) < 0
            return far[np.where(hit.any(-1), hit.argmax(-1), len(far) - 1)]
        up, down = reach((0, -1), mids), reach((0, 1), mids)
        upper, lower = mids - 0.6 * up, mids + 0.58 * down
        a, b = reach((1, 0), upper), reach((1, 0), lower)
        rows = []
        for i in range(len(zs)):
            t, l, w, v = mids[i] - up[i], mids[i] + down[i], a[i], b[i]
            rows.append([(0.68 * w, t, 0), (w, upper[i], 0), (v, lower[i], 0), (0.66 * v, l, 0), (-0.66 * v, l, 0), (-v, lower[i], 0), (-w, upper[i], 0), (-0.68 * w, t, 0)])
        return np.array(rows), None

    def block(self, bone, at, size, skin, front=(1, 1), back=(1, 1), top=1.0, bottom=1.0, hold=0.5, along=2):
        """One slanted block. front and back: how wide and high its ends are; top and bottom: how wide it is there; hold: what stays level (0 its top, 1 its bottom)."""
        at, size = np.array(at, float), np.array(size, float)
        u, v = [k for k in range(3) if k != along]
        rings = []
        m, o = self.bind[bone]
        self.piece = len(self.quads) + 1
        for end, (a, b) in ((0, front), (1, back)):
            middle, half = at[u] + size[u] / 2, size[u] / 2 * a
            high = size[v] * b
            low = at[v] + (size[v] - high) * hold
            ring = []
            for x, y in ((-top, 0), (top, 0), (bottom, 1), (-bottom, 1)):
                q = np.zeros(3)
                q[u], q[v], q[along] = middle + x * half, low + y * high, at[along] + size[along] * end
                ring.append(q)
            rings.append(ring)
        self.blocks.append(dict(bone=bone, along=along, rings=np.array(rings)))
        rows = [[self.vertex(m @ q + o, [(bone, 1)]) for q in ring] for ring in rings]
        ends = [self.vertex(m @ np.mean(ring, 0) + o, [(bone, 1)]) for ring in rings]
        self.rings(rows, [bone] * 2, [skin] * 2, *ends)
        self.piece = None
        return self.blocks[-1]

    def side(self, block, y, z):
        """How far out the left side of a block is at a place."""
        a, b = block["rings"]
        t = np.clip((z - a[0][2]) / (b[0][2] - a[0][2]), 0, 1)
        ring = a + (b - a) * t
        k = np.clip((y - ring[1][1]) / (ring[2][1] - ring[1][1]), 0, 1)
        return ring[1][0] + (ring[2][0] - ring[1][0]) * k

    def slabs(self, chain):
        """The spine from separate blocks: every box of the armature, slanted towards what comes after it."""
        b = chain.index("body")
        body = [c for c in self.by["body"]["cubes"] if c["skin"] in FLESH and not c["faces"]]
        ahead, behind = min(c["at"][2] for c in body), max(c["at"][2] + c["size"][2] for c in body)
        for i, n in enumerate(chain):
            cubes = [c for c in self.by[n]["cubes"] if (c["skin"] in FLESH or c["skin"] in HORN and n in ("head", "body") and c["skin"] not in ("beak", "gold")) and not c["faces"]]
            after = chain[i - 1] if i < b else chain[i + 1] if b < i < len(chain) - 1 else None
            for k, c in enumerate(cubes):
                at, size, skin = c["at"], c["size"], c["skin"]
                soft = skin in ("moss", "armor", "ruff")
                if n == "head":
                    first = k == 0
                    self.skull = self.block(n, at, size, skin, (0.8, 0.8), (1, 1), 0.84, 1, 1) if first else getattr(self, "skull", None)
                    if not first:
                        self.block(n, at, size, skin, (0.74, 0.72) if skin == "snout" else (0.7, 0.6), (1, 1), 0.8, 1, 1)
                elif n == "body":
                    front = 0.8 if at[2] - ahead < 4 else 0.92
                    end = 0.8 if behind - at[2] - size[2] < 4 else 0.92
                    if skin == "plate":
                        self.block(n, at, size, skin, (0.8, 1), (0.8, 1), 1, 0.72)
                    elif soft:
                        self.block(n, at, size, skin, (0.84, 0.75), (0.84, 0.75), 0.8, 1, 1)
                    else:
                        self.block(n, at, size, skin, (front, front), (end, end), 0.86, 0.84, 0.35)
                else:
                    share = 0.8
                    if k == 0 and after:
                        share = min(1, self.by[after]["cubes"][0]["size"][0] / size[0]) * 0.96 if after != "head" else 0.9
                    elif k == 0:
                        share = 0.45
                    small, full = (share, share), (1.04, 1.04)
                    self.block(n, at, size, skin, *((small, full) if i < b else (full, small)), 0.8, 0.9 if skin != "moss" else 1)
        for n, at, half, skin in CLAY.get(self.name, []):
            if n in chain and at[0]:
                at, half = np.array(at, float), np.array(half, float) * (1, 0.9, 0.95)
                self.twin = True
                self.block(n, at - half, half * 2, skin, (0.6, 0.55), (0.8, 0.8), 0.62, 0.8, 0.6)
                self.twin = False

    def owner(self, z, chain, joints):
        """Necks hang on their back end and tails on their front end."""
        b = chain.index("body")
        for i in range(b):
            if z < joints[i]:
                return chain[i]
        for i in range(len(chain) - 1, b, -1):
            if z > joints[i]:
                return chain[i]
        return "body"

    def holders(self, z, chain, joints):
        """Up to two bones that hold a place, half and half at a joint."""
        b = chain.index("body")
        edges = joints[:b] + joints[b + 1:]
        i = min(range(len(edges)), key=lambda n: abs(edges[n] - z))
        room = [abs(edges[n] - edges[i]) for n in (i - 1, i + 1) if 0 <= n < len(edges)]
        reach = min(min(room) / 2, 5)
        before, after = chain[i], chain[i + 1]
        if before == "head":
            reach = 2.0
        t = (z - edges[i]) / reach
        t = min(1, max(0, 0.5 + 0.5 * t))
        t = t * t * (3 - 2 * t)
        return [(n, w) for n, w in ((before, 1 - t), (after, t)) if w > 0.01]

    def tube(self, stops, sides, skin, axis, close=True, rough=0.0):
        """A limb. stops: (bone that it is measured on, place on it, half sizes, bones that hold it, skin or None). axis: along which it runs."""
        u, v = [k for k in range(3) if k != axis]
        rings, owners, skins = [], [], []
        luck = np.random.default_rng(len(self.verts))
        for bone, at, (ru, rv), on, *own in stops:
            m, o = self.bind[bone]
            ring = []
            if CUT:
                sides = 8 if sides >= 7 and not (SQUARE and rough == 0) else 4
            for j in range(sides):
                a = 2 * math.pi * (j + 0.5 * (sides % 2 == 0 and sides < 8)) / sides
                q = np.array(at, float)
                wide = 1 + rough * (luck.random() * 2 - 1)
                x, y = math.cos(a), math.sin(a)
                if CUT:
                    x, y = [(0.88 * math.copysign(1, x), 0.88 * math.copysign(1, y))] [0] if sides == 4 else ((1, 0.62), (0.62, 1), (-0.62, 1), (-1, 0.62), (-1, -0.62), (-0.62, -1), (0.62, -1), (1, -0.62))[j]
                q[u] += x * ru * wide
                q[v] += y * rv * wide
                q[axis] += rough * (luck.random() - 0.5) * 2 * min(ru, rv)
                ring.append(self.vertex(m @ q + o, on))
            rings.append(ring)
            owners.append(bone)
            skins.append(own[0] if own else skin)
        ends = []
        for k in (0, -1):
            bone, at, (ru, rv), on, *_ = stops[k]
            m, o = self.bind[bone]
            q = np.array(at, float)
            before = np.array(stops[1 if k == 0 else -2][1], float)
            way = np.sign(q[axis] - before[axis]) if stops[1 if k == 0 else -2][0] == bone else (1 if k else -1)
            q[axis] += way * min(ru, rv) * (0.45 if close else 0.05)
            ends.append(self.vertex(m @ q + o, on))
        self.rings(rings, owners, skins, *ends)

    def legs(self, hind):
        a, b, c = ("thigh", "shin", "foot") if hind else ("arm", "forearm", "hand")
        for side in ("left",):
            a_, b_, c_ = (self.by.get(f"{n}_{side}") for n in (a, b, c))
            if not c_:
                continue
            A, B, C = f"{a}_{side}", f"{b}_{side}", f"{c}_{side}"
            skin = a_["cubes"][0]["skin"]
            w, _, d = a_["cubes"][0]["size"]
            lw, _, ld = b_["cubes"][0]["size"]
            long, low = b_["pivot"][1], c_["pivot"][1]
            w, d, lw, ld = w / 2, d / 2, lw / 2, ld / 2
            one, two = lambda n: [(n, 1)], lambda n, m, t: [(n, 1 - t), (m, t)]
            kw, kd = lw * 1.15, max(ld * 1.15, d * 0.6)
            stops = [(A, (-w * 0.7, -d * 0.6, 0), (w * 0.6, d * 0.65), one(A)), (A, (-w * 0.3, -d * 0.05, 0), (w * 1.0, d * 1.05), one(A)), (A, (-w * 0.05, long * 0.3, 0), (w * 1.05, d * 1.08), one(A)),
                     (A, (0, long * 0.58, 0), (w * 0.85, d * 0.84), one(A)), (A, (0, long * 0.82, 0), (kw, kd), two(A, B, 0.15)), (B, (0, 0, 0), (kw * 1.05, kd * 1.02), two(A, B, 0.5)),
                     (B, (0, low * 0.16, 0), (lw * 1.1, ld * 1.15), two(A, B, 0.85)), (B, (0, low * 0.34, 0.25 * ld), (lw * 1.12, ld * 1.2), one(B)), (B, (0, low * 0.62, 0), (lw * 0.9, ld * 0.86), one(B)),
                     (B, (0, low * 0.88, 0), (lw * 0.8, ld * 0.74), two(B, C, 0.1)), (C, (0, 0.3, 0), (lw * 0.9, ld * 0.85), two(B, C, 0.6))]
            if SQUARE:
                thigh, shin = a_["cubes"][0], b_["cubes"][0]
                # The hip slants out to its widest place, then in to the knee.
                (x, y, z), (w, h, l) = thigh["at"], thigh["size"]
                self.block(A, (x, y, z), (w, h * 0.34, l), skin, (0.62, 0.66), (1.06, 1.06), 1, 1, 0.5, 1)
                self.block(A, (x, y + h * 0.34, z), (w, h * 0.66, l), skin, (1.06, 1.06), (0.66, 0.7), 1, 1, 0.5, 1)
                self.block(B, shin["at"], shin["size"], skin, (1.08, 1.12), (0.78, 0.74), 1, 1, 0.5, 1)
                self.paw(C, c_, skin)
                continue
            if CUT:
                stops = [stops[k] for k in (0, 1, 3, 5, 7, 9, 10)]
            self.tube(stops, 8, skin, 1)
            self.paw(C, c_, skin)

    def paw(self, C, bone, skin):
        box = bone["cubes"][0]
        fw, fh, fl = box["size"]
        x0, y0, z0 = box["at"]
        sole = y0 + fh
        on = [(C, 1)]
        claws = [c for c in bone["cubes"][1:] if c["skin"] == "claw"]
        half = fh / 2
        if SQUARE:
            # A wedge that rises to the ankle, and a block for each toe.
            self.block(C, (x0 + fw * 0.06, y0 - 0.4, z0 + fl * 0.3), (fw * 0.88, fh + 0.4, fl * 0.7), skin, (1.05, 0.55), (0.7, 1), 0.72, 1, 1)
            wide = fw / max(1, len(claws))
            for c in claws:
                x = c["at"][0] + 0.5
                self.block(C, (x * 1.05 - wide * 0.36, sole - fh * 0.62, z0 - 0.2), (wide * 0.72, fh * 0.62, fl * 0.45), skin, (0.85, 0.75), (1, 1), 0.72, 1, 1)
                self.block(C, (x * 1.05 - 0.6, sole - fh * 0.45, z0 - 3.0), (1.2, fh * 0.45, 3.2), "claw", (0.2, 0.2), (1, 1), 0.7, 1, 1)
            return
        # The middle of the foot and the heel.
        mid = lambda z, w, h: (C, (0, sole - h, z), (w, h), on)
        back = z0 + fl
        front = z0 + fl * 0.35
        self.tube([mid(back - 0.6, fw * 0.24, half * 0.6), mid(back - fl * 0.22, fw * 0.36, half * 0.95), mid(z0 + fl * 0.5, fw * 0.44, half), mid(front, fw * 0.4, half * 0.72)], 8, skin, 2)
        n = max(1, len(claws))
        r = min(half * 0.72, fw / n * 0.52)
        for c in claws:
            x = c["at"][0] + 0.5
            out = x * 0.9
            toe = lambda z, k, s: (C, (out * 0.75 + (x * 1.12 - out * 0.75) * k, sole - r * s, z), (r * s, r * s), on)
            self.tube([toe(z0 + fl * 0.5, 0, 0.9), toe(z0 + fl * 0.22, 0.6, 0.98), toe(z0 - 0.1, 0.95, 1.08), toe(z0 - 1.0, 1.0, 0.8)], 6, skin, 2)
            x *= 1.14
            self.tube([(C, (x, sole - r * 1.25, z0 - 0.6), (r * 0.62, r * 0.62), on), (C, (x, sole - r * 1.05, z0 - 2.1), (r * 0.42, r * 0.45), on), (C, (x, sole - r * 0.35, z0 - 3.3), (0.12, 0.14), on)], 5, "claw", 2, False)

    def arms(self, tag=""):
        """The bones of a wing: round, with thick joints."""
        W, M, T = (f"{n}{tag}_left" for n in ("wing", "mid", "tip"))
        if W not in self.by:
            return
        box = self.by[W]["cubes"][0]
        skin, t = box["skin"], box["size"][1] / 2
        arm, mid = self.by[M]["pivot"][0], self.by[T]["pivot"][0]
        last = self.by[T]["cubes"][0]
        reach = last["at"][0] + last["size"][0]
        on = lambda n: [(n, 1)]
        self.tube([(W, (-2, 0, 0), (t * 1.15, t * 1.3), on(W)), (W, (2, 0, 0), (t * 1.12, t * 1.35), on(W)), (W, (arm * 0.3, 0, 0), (t * 0.95, t * 1.1), on(W)), (W, (arm * 0.62, 0, 0), (t * 0.68, t * 0.72), on(W)),
                   (W, (arm * 0.9, 0, 0), (t * 0.72, t * 0.74), on(W)), (W, (arm + 0.6, 0, 0), (t * 0.7, t * 0.7), on(W))], 8, skin, 0)
        self.tube([(M, (-0.6, 0, 0), (t * 0.72, t * 0.74), on(M)), (M, (mid * 0.1, 0, 0), (t * 0.74, t * 0.84), on(M)), (M, (mid * 0.25, 0, 0), (t * 0.66, t * 0.8), on(M)), (M, (mid * 0.6, 0, 0), (t * 0.46, t * 0.5), on(M)),
                   (M, (mid * 0.92, 0, 0), (t * 0.5, t * 0.54), on(M)), (M, (mid + 0.5, 0, 0), (t * 0.5, t * 0.5), on(M))], 8, skin, 0)
        self.tube([(T, (-0.4, 0, 0), (t * 0.42, t * 0.42), on(T)), (T, (reach * 0.3, 0, 0), (t * 0.3, t * 0.3), on(T)), (T, (reach * 0.7, 0, 0), (t * 0.2, t * 0.2), on(T)), (T, (reach, 0, 0), (0.1, 0.1), on(T))], 6, last["skin"], 0, False)

    def long(self, c):
        """Whether a box is a point and not a ring or a knob."""
        size = sorted(c["size"])
        return c["skin"] in HORN and (c["skin"] != "gold" or size[2] >= 2.2 * size[1])

    def stacks(self, done):
        for b in bd.BONES:
            n = b["name"]
            if not n.startswith(STACKS.get(self.name, ("-",))):
                continue
            done.add(n)
            self.twin = False
            rows = []
            for c in sorted(b["cubes"], key=lambda c: -c["at"][1] - c["size"][1]):
                foot = c["at"][1] + c["size"][1]
                if rows and rows[-1][-1]["at"][1] >= foot - 2.1 and rows[-1][-1]["at"][1] <= foot + 2.1:
                    rows[-1].append(c)
                else:
                    rows.append([c])
            for row in rows:
                stops = []
                for c in row:
                    half = np.array(c["size"]) / 2
                    mid = np.array(c["at"]) + half
                    stops.append((n, (mid[0], c["at"][1] + c["size"][1] - 0.3, mid[2]), (max(half[2], 0.6) * 1.1, max(half[0], 0.6) * 1.15), [(n, 1)], c["skin"]))
                c = row[-1]
                last = stops[-1]
                if c["size"][1] > 3:
                    stops.append((n, (last[1][0], c["at"][1] + c["size"][1] * 0.45, last[1][2] + 0.3), tuple(0.75 * v for v in last[2]), last[3], c["skin"]))
                broken = len(row) == 2 and {"horn", "mane"} == {x["skin"] for x in row}
                stops.append((n, (last[1][0], c["at"][1] - 0.4, last[1][2] + (0.5 if not broken else 0)), (0.1, 0.1) if not broken else tuple(0.6 * v for v in last[2]), last[3], c["skin"]))
                self.tube(stops, 6, None, 1, False)

    def spikes(self, done):
        """Horns, teeth and claws. A row of bones becomes one horn."""
        for b in bd.BONES:
            n = b["name"]
            if n in done or n.endswith("_right") or n.startswith(PLAIN.get(self.name, ("-",))) or not any(self.long(c) and not c["faces"] for c in b["cubes"]):
                continue
            row = [b]
            while True:
                on = [x for x in bd.BONES if x["parent"] == row[-1]["name"] and len(x["cubes"]) == 1 and x["cubes"][0]["skin"] in HORN and abs(x["pivot"][0]) + abs(x["pivot"][1]) < 0.1 and x["pivot"][2] > 1]
                if not on or len(b["cubes"]) != 1:
                    break
                row.append(on[0])
            done.update(x["name"] for x in row)
            line = [c for c in b["cubes"] if c["skin"] in HORN]
            if len(row) == 1 and len(line) > 1 and all(int(np.argmax(c["size"])) == 2 and abs(c["at"][0] + c["size"][0] / 2) + abs(c["at"][1] + c["size"][1] / 2) < 0.1 for c in line):
                self.twin = n.endswith("_left")
                stops = []
                for k, c in enumerate(line):
                    r, after = c["size"][0] * 0.56, line[k + 1]["size"][0] * 0.56 if k + 1 < len(line) else 0.1
                    for t in (0, 0.5) + ((1,) if k + 1 == len(line) else ()):
                        q = r + (after - r) * t
                        stops.append((n, (0, 0, c["at"][2] + c["size"][2] * t), (q, q), [(n, 1)], c["skin"]))
                self.tube(stops, 6, None, 2, False)
                continue
            self.twin = n.endswith("_left")
            for cube in [c for c in b["cubes"] if self.long(c)] if len(row) == 1 else [None]:
                stops = []
                for i, x in enumerate(row):
                    c = cube or x["cubes"][0]
                    axis = int(np.argmax(c["size"]))
                    u, v = [k for k in range(3) if k != axis]
                    half = np.array(c["size"]) / 2
                    mid = np.array(c["at"]) + half
                    if i + 1 < len(row):
                        after = np.array(row[i + 1]["cubes"][0]["size"])[:2].min() / 2
                    else:
                        after = 0.1
                    if axis == 1 and c["skin"] == "tooth" or axis == 2 and c["skin"] == "claw":
                        # Teeth grow out of the round lip.
                        there = self.bind[x["name"]][1] + mid
                        heads = [l for l in self.lumps if l["bone"] == "head"]
                        if SQUARE and c["skin"] == "tooth" and x["parent"] in ("head", "jaw"):
                            p = there - self.bind[x["parent"]][1]
                            on = [k for k in self.blocks if k["bone"] == x["parent"] and k["rings"][0][0][2] <= p[2] <= k["rings"][1][0][2] and k["along"] == 2]
                            lip = [(self.side(k, 99 if x["parent"] == "head" else -99, p[2]), k) for k in on]
                            if lip:
                                far, k = max(lip, key=lambda v: v[0])
                                mid = mid - ((p[0] - min(p[0], far - 0.55)), 0.5 if x["parent"] == "head" else -0.3, 0)
                                c = dict(c, at=(mid - half).tolist())
                        elif c["skin"] == "tooth" and x["parent"] == "head" and heads:
                            there[1] -= half[1]
                            moved = 0
                            while self.field(there, heads, 1.5) > -0.45 and moved < 16:
                                there = there - (0.2 * np.sign(there[0]), 0.12, 0)
                                mid = mid - (0.2 * np.sign(there[0]), 0.12, 0)
                                moved += 1
                            c = dict(c, at=(mid - half).tolist())
                    a, e = c["at"][axis], c["at"][axis] + c["size"][axis]
                    if axis == 2 and mid[2] < 0 and abs(a) > abs(e) + 1:
                        a, e = e, a      # it grows to the front
                    first = [half[u], half[v]]
                    for t in (0, 0.5) + ((1,) if i + 1 == len(row) else ()):
                        if i and t == 0:
                            a = 0
                        q = mid.copy()
                        q[axis] = a + (e - a) * t
                        on = [(x["name"], 1)] if t or not i else [(row[i - 1]["name"], 0.5), (x["name"], 0.5)]
                        stops.append((x["name"], q, [f * 1.12 + (min(after * 1.12, f) - f * 1.12) * t ** 1.2 for f in first], on, c["skin"]))
                self.tube(stops, 6, None, int(np.argmax((cube or b["cubes"][0])["size"])), False)

    def things(self, done):
        """Stones, leaves, mushrooms, ears: each box becomes a round thing of its own."""
        forms = {"bud": ((0.04, 0.5), (0.3, 1.05), (0.7, 1.05), (0.96, 0.5)), "stone": ((0.03, 0.62), (0.22, 0.98), (0.62, 1.04), (0.9, 0.72)), "leaf": ((0.03, 0.55), (0.25, 1.0), (0.6, 1.08), (0.88, 0.7)), "cap": ((0.0, 0.5), (0.05, 0.62), (0.16, 1.12), (0.5, 1.02), (0.8, 0.66), (0.97, 0.3)),
                 "stem": ((0, 1.1), (0.5, 0.75), (1, 0.8)), "bark": ((0, 1.5), (0.2, 1.0), (0.6, 0.75), (1, 0.85)), "lantern": ((0.04, 0.45), (0.25, 0.92), (0.5, 1.05), (0.75, 0.92), (0.96, 0.45)),
                 "ear": ((0, 0.9), (0.3, 1.25), (0.65, 0.95), (1, 0.15))}
        for b in bd.BONES:
            if b["name"].endswith("_right"):
                continue
            if b["name"] == "saddle":
                self.straps(b)
                continue
            if b["name"].startswith(PLAIN.get(self.name, ("-",)) + STACKS.get(self.name, ("-",))):
                continue
            loose = b["name"] not in done
            for c in b["cubes"]:
                skin = c["skin"]
                plate = skin in ("armor", "gold") and not self.long(c) and b["name"] not in ("head", "body")
                if c["faces"] or not (skin in ROUND or plate or loose and skin in FLESH):
                    continue
                self.twin = b["name"].endswith("_left")
                if SQUARE and skin in ("stone", "leaf", "cap", "stem", "bark", "bud") + FLESH and skin != "gold":
                    wide = {"stone": (0.66, 1.0), "leaf": (0.78, 0.9), "cap": (0.62, 1), "stem": (0.8, 1), "bark": (0.75, 1.1), "bud": (0.8, 0.8)}.get(skin)
                    if wide:
                        self.block(b["name"], c["at"], c["size"], skin, (wide[0],) * 2, (wide[1],) * 2, 1, 1, 0.5, 1)
                    else:
                        self.block(b["name"], c["at"], c["size"], skin, (1, 1), (0.6, 0.6) if c["size"][2] > 5 and not plate else (0.85, 0.85), 0.85, 0.95)
                    continue
                form = ((0.03, 0.75), (0.25, 1.0), (0.75, 1.0), (0.97, 0.75)) if plate else forms.get(skin, forms["ear"])
                axis = 1 if skin in ("leaf", "cap", "stem", "bark", "stone") else int(np.argmin(c["size"]) if skin == "gold" else np.argmax(c["size"]))
                u, v = [k for k in range(3) if k != axis]
                half = np.array(c["size"]) / 2
                up = axis == 1       # y points down, so that what stands begins at its foot
                stops = []
                for t, wide in form:
                    q = np.array(c["at"]) + half
                    q[axis] = c["at"][axis] + c["size"][axis] * (1 - t if up else t)
                    stops.append((b["name"], q, (half[u] * wide * 1.06, half[v] * wide * 1.06), [(b["name"], 1)]))
                self.tube(stops, {"stone": 7, "leaf": 9, "cap": 10}.get(skin, 6), skin, axis, skin != "cap" and not plate, {"stone": 0.13, "leaf": 0.1}.get(skin, 0))

    def beak(self):
        """The beak of a bird of prey, bent down at its end."""
        for c in self.by["head"]["cubes"]:
            if c["skin"] == "beak":
                w, h, d = (v / 2 for v in c["size"])
                y, z = c["at"][1] + h, c["at"][2] + 2 * d
                on = [("head", 1)]
                self.twin = False
                self.tube([("head", (0, y - 0.5 * h, z + 2), (w * 1.05, h * 1.25), on), ("head", (0, y - 0.3 * h, z - d * 0.4), (w * 0.95, h * 1.15), on), ("head", (0, y + 0.15 * h, z - d * 1.3), (w * 0.72, h * 0.9), on),
                           ("head", (0, y + 0.9 * h, z - d * 2.0), (w * 0.4, h * 0.6), on), ("head", (0, y + 2.0 * h, z - d * 2.1), (0.12, 0.15), on)], 8, "beak", 2, False)

    def thorns(self):
        """Spines on the back: the pieces of each one become a curved thorn."""
        for b in bd.BONES:
            row = []
            for c in b["cubes"]:
                if c["skin"] == "spike":
                    row.append([c])
                elif c["skin"] == "spiketip" and row:
                    row[-1].append(c)
            for parts in row:
                self.twin = False
                on, n = [(b["name"], 1)], b["name"]
                low = parts[0]
                foot, z = low["at"][1] + low["size"][1], low["at"][2]
                w, top = low["size"][0] / 2, min(c["at"][1] for c in parts)
                end = parts[-1]["at"][2] + parts[-1]["size"][2] + 0.8
                h = foot - top
                self.tube([(n, (0, foot + 0.3, z + 2.2), (3.6, w * 1.15), on, "spike"), (n, (0, foot - h * 0.35, z + 2.9), (2.5, w * 0.95), on, "spike"),
                           (n, (0, foot - h * 0.68, z + 4.0), (1.5, w * 0.6), on, "spiketip"), (n, (0, top - 0.5, end), (0.12, 0.1), on, "spiketip")], 6, None, 1, False)

    def straps(self, b):
        """The girth of a saddle lies on the round belly."""
        self.twin = False
        m, o = self.bind[b["name"]]
        for c in [c for c in b["cubes"] if c["skin"] == "strap"]:
            z0, z1 = c["at"][2], c["at"][2] + c["size"][2]
            mid = np.array([0, c["at"][1] + c["size"][1] / 2, 0])
            a = np.arange(16) * 2 * np.pi / 16
            way = np.stack([np.sin(a), -np.cos(a), 0 * a], -1)
            far = np.linspace(34, 0.2, 500)
            body = [l for l in self.lumps if l["bone"] == "body"]
            rings = []
            for z, out in ((z0 + 0.3, 0.1), (z0, 0.75), (z1, 0.75), (z1 - 0.3, 0.1)):
                p = way[:, None] * far[None, :, None] + mid + (0, 0, z) + o
                r = far[(self.field(p, body, 3.4) < 0).argmax(-1)] + out
                rings.append([self.vertex(v, [(b["name"], 1)]) for v in way * r[:, None] + mid + (0, 0, z) + o])
            self.rings(rings, [b["name"]] * 4, ["strap"] * 4)
        b["cubes"] = [c for c in b["cubes"] if c["skin"] != "strap"]

    def jaw(self):
        b = self.by["jaw"]
        m, o = self.bind["jaw"]
        boxes = [c for c in b["cubes"] if c["skin"] in FLESH and not c["faces"]]
        keep, self.lumps = self.lumps, []
        for c in boxes:
            half = np.array(c["size"]) / 2
            self.lump("jaw", np.array(c["at"]) + half, half * (1.0, 1.15, 1), "jaw", 2.8)
        if SQUARE:
            self.lumps = keep
            for c in boxes:
                self.block("jaw", c["at"], c["size"], "jaw", (0.74, 0.7), (1, 1), 1, 0.78, 0)
            return
        front, back = min(c["at"][2] for c in boxes), max(c["at"][2] + c["size"][2] for c in boxes)
        zs = np.linspace(front + 0.4, back - 0.6, 4 if CUT else 9)
        y = np.mean([c["at"][1] + c["size"][1] / 2 for c in boxes])
        a = np.arange(10) * 2 * np.pi / 10
        way = np.stack([np.sin(a), -np.cos(a), 0 * a], -1)
        far = np.linspace(12, 0.15, 160)
        p = way[None, :, None] * far[None, None, :, None] + np.stack([0 * zs, 0 * zs + y, zs], -1)[:, None, None] + o
        hit = self.field(p, self.lumps, 1.2) < 0
        r = far[np.where(hit.any(-1), hit.argmax(-1), len(far) - 1)]
        r[1:-1] = (r[:-2] + 2 * r[1:-1] + r[2:]) / 4
        rings = [[self.vertex(v + o, [("jaw", 1)]) for v in way * r[i][:, None] + (0, y, z)] for i, z in enumerate(zs)]
        if CUT:
            way, _ = self.sections(zs + o[2], 0 * zs + y + o[1], self.lumps, 0 * zs + 0.6)
            rings = [[self.vertex(v + (0, 0, z + o[2]), [("jaw", 1)]) for v in way[i]] for i, z in enumerate(zs)]
        self.rings(rings, ["jaw"] * len(zs), ["jaw"] * len(zs), self.vertex(o + (0, y, front), [("jaw", 1)]), self.vertex(o + (0, y, back), [("jaw", 1)]))
        self.lumps = keep

    def eyes(self):
        """Balls in the head, and lids that are drawn over them."""
        ez, ey, big = self.spec["eye"]
        m, o = self.bind["head"]
        if SQUARE:
            # The eye is painted on the side of the skull. The lid is a slab over it.
            high, long = self.spec.get("painted", (big + 0.7, big * 1.45 + 0.6))
            lid, where = self.by["lid_left"], lambda y, z: self.side(self.skull, y, z)
            lid["pivot"] = [where(ey, ez), ey - high, ez]
            self.by["lid_right"]["pivot"] = [-lid["pivot"][0], *lid["pivot"][1:]]
            self.bind["lid_left"] = m, o + lid["pivot"]
            self.piece = "lid"
            rows = [[self.vertex(np.array((where(y, z) + out, y, z)) + o, [("lid_left", 1)]) for y, z in ((ey - high, ez - long), (ey - high, ez + long), (ey + high, ez + long), (ey + high, ez - long))] for out in (-0.3, 0.4)]
            tip = self.vertex(np.mean([self.verts[i][0] for i in rows[1]], 0), [("lid_left", 1)])
            self.rings(rows, ["lid_left"] * 2, ["lid"] * 2, None, tip)
            self.piece = None
            return
        big *= 1.15
        far = np.linspace(14, 0, 300)
        lumps = [l for l in self.lumps if l["bone"] == "head"]
        spots = [(0, 0), (big, 0), (-big, 0), (0, big * 1.2), (0, -big * 1.2)]
        x = np.mean([far[(self.field(np.stack([far, 0 * far + ey + dy, 0 * far + ez + dz], -1) + o, lumps, 1.5) < 0).argmax()] for dy, dz in spots])
        self.eye_x = x
        lid = self.by["lid_left"]
        lid["pivot"] = [x, ey - big - 0.3, ez]
        self.by["lid_right"]["pivot"] = [-x, ey - big - 0.3, ez]
        self.bind["lid_left"] = m, o + lid["pivot"]
        if self.spec.get("painted"):
            # The eye is a picture on the skin, so the lid is a piece of skin over it.
            there = lambda y, z: far[(self.field(np.stack([far, 0 * far + y, 0 * far + z], -1) + o, lumps, 1.5) < 0).argmax()]
            high, long = self.spec["painted"]
            rings = []
            for wide, out in ((1.0, 0.1), (0.8, 0.42), (0.4, 0.55), (0.02, 0.58)):
                ring = []
                for j in range(12):
                    a = 2 * np.pi * j / 12
                    y, z = ey + math.sin(a) * high * wide, ez + math.cos(a) * long * wide
                    ring.append(self.vertex(np.array((there(y, z) + out, y, z)) + o, [("lid_left", 1)]))
                rings.append(ring)
            self.rings(rings, ["lid_left"] * 4, ["lid"] * 4)
            return
        for bone, skin, at, grow in (("head", "eyeball", (x, ey, ez), 1.0), ("lid_left", "lid", (0, big + 0.3, 0), 1.16)):
            rings = []
            for out, wide in ((-0.6, 1.0), (0.22, 0.95)) if CUT else ((-0.25, 1.0), (0.28, 0.93), (0.62, 0.62)):
                ring = []
                for j in range(10):
                    a = 2 * np.pi * j / 10
                    q = np.array(at) + (out * big * 0.85 * (1.25 if grow > 1 else 1), np.sin(a) * big * wide * grow, np.cos(a) * big * 1.3 * wide * grow)
                    ring.append(self.vertex(self.bind[bone][0] @ q + self.bind[bone][1], [(bone, 1)]))
                rings.append(ring)
            tip = self.vertex(self.bind[bone][0] @ (np.array(at) + ((0.24 if CUT else 0.78) * big * 0.85 * (1.25 if grow > 1 else 1), 0, 0)) + self.bind[bone][1], [(bone, 1)])
            self.rings(rings, [bone] * len(rings), [skin] * len(rings), None, tip)

    # --- Pictures ---

    def finish(self):
        """Mirrors what was made on the left only, and gives every bone a place in the picture."""
        V = np.array([v for v, *_ in self.verts])
        self.normals = np.zeros_like(V)
        # Corners of pieces that end in the same place are not shared, so that edges between pieces stay sharp.
        for q in self.quads:
            a, b, c, d = (V[i] for i in q["at"])
            n = np.cross(c - a, d - b)
            if np.linalg.norm(n) < 1e-9:
                n = np.cross(b - a, c - a)
            q["normal"] = n
        # All pieces are closed: turn their faces outwards, piece by piece.
        self.turn(V)
        for q in self.quads:
            for i in set(q["at"]):
                self.normals[i] += q["normal"]
            q["normal"] = q["normal"] / max(1e-9, np.linalg.norm(q["normal"]))
        self.normals /= np.maximum(1e-9, np.linalg.norm(self.normals, axis=1))[:, None]
        for q in self.quads:
            m, o = self.bind[q["bone"]]
            q["local"] = (V[list(q["at"])] - o) @ m
            n = q["normal"] @ m
            side = n * (1.15, 1, 0.85 if q["bone"] in ("head", "body", "jaw") or q["bone"].startswith(("neck", "tail")) else 1)
            k = int(np.argmax(np.abs(side)))
            q["face"] = (("west", "east"), ("top", "belly"), ("north", "south"))[k][int(n[k] > 0)]
            self.charts.setdefault((q["bone"], q["skin"], q["piece"]), []).append(q)
        if CUT:
            self.split()
        for b in bd.BONES:
            b["solid"] = b["cubes"]
            b["cubes"] = [c for c in b["cubes"] if c["faces"] or b["name"].startswith(("saddle",) + PLAIN.get(self.name, ())) or c["skin"] not in SHARDS + FLESH + HORN + ROUND + ("lid", "spike", "spiketip")]
            b["cubes"] = [c for c in b["cubes"] if c["skin"] not in GONE.get(self.name, ())]
        for (bone, skin, _), quads in self.charts.items():
            p = np.concatenate([q["local"] for q in quads])
            lo, hi = np.floor(p.min(0) - 0.01), np.ceil(p.max(0) + 0.01)
            c = dict(at=lo.tolist(), size=[int(v) for v in hi - lo], skin="sculpt", faces=None, mirror=False, quads=quads, bone=bone)
            self.by[bone]["cubes"].append(c)
            for q in quads:
                q["cube"] = c

    def turn(self, V):
        piece = list(range(len(V)))

        def root(i):
            while piece[i] != i:
                piece[i] = piece[piece[i]]
                i = piece[i]
            return i
        for q in self.quads:
            for i in q["at"][1:]:
                piece[root(i)] = root(q["at"][0])
        volume = {}
        for q in self.quads:
            a, b, c, d = (V[i] for i in q["at"])
            volume[root(q["at"][0])] = volume.get(root(q["at"][0]), 0) + np.dot(a, np.cross(b, c)) + np.dot(a, np.cross(c, d))
        # An eye is open at its back; its faces look away from the head.
        for q in self.quads:
            r = root(q["at"][0])
            wrong = volume[r] < 0
            if q["skin"] in ("eyeball", "lid"):
                wrong = sum(q2["normal"][0] for q2 in self.quads if root(q2["at"][0]) == r) < 0 if "ok" not in q else False
            if wrong:
                q["flip"] = True
        for q in self.quads:
            if q.get("flip"):
                q["at"] = q["at"][::-1]
                q["normal"] = -q["normal"]

    def places(self):
        """Where the corners of every quad are in the picture, once it is laid out."""
        for q in self.quads:
            c = q["cube"]
            for name, a, b, cc, ua, va, ub, vb in bd.face_quads(c):
                if bd.SEEN.get(name, name) == q["face"]:
                    a, b, cc = np.array(a, float), np.array(b, float), np.array(cc, float)
                    fu = (q["local"] - b) @ (a - b) / max(1e-9, (a - b) @ (a - b))
                    fv = (q["local"] - b) @ (cc - b) / max(1e-9, (cc - b) @ (cc - b))
                    q["uv"] = np.stack([ua + (ub - ua) * fu, va + (vb - va) * fv], -1)
                    break

    def surface(self, c, face, place):
        """For every pixel of a face: where it is on the skin, and which way it looks."""
        high, wide = place[0].stop - place[0].start, place[1].stop - place[1].start
        at, look, known = np.zeros((high, wide, 3)), np.zeros((high, wide, 3)), np.zeros((high, wide), bool)
        for q in c["quads"]:
            if q["face"] != face:
                continue
            uv = q["uv"] * FINE - (place[1].start, place[0].start)
            n = int(np.ceil(max(np.ptp(uv[:, 0]), np.ptp(uv[:, 1])) * 1.6)) + 2
            s, t = np.meshgrid(np.linspace(0, 1, n), np.linspace(0, 1, n))
            w = np.stack([(1 - s) * (1 - t), s * (1 - t), s * t, (1 - s) * t], -1).reshape(-1, 4)
            flat = np.repeat(q["normal"][None], 4, 0) if CUT else self.normals[list(q["at"])]
            x, y = np.clip((w @ uv[:, 0]).astype(int), 0, wide - 1), np.clip((w @ uv[:, 1]).astype(int), 0, high - 1)
            at[y, x], look[y, x], known[y, x] = w @ q["local"], w @ flat, True
        for _ in range(5):
            for dy, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
                there = np.zeros_like(known)
                src = tuple(slice(max(0, -d), n - max(0, d)) for d, n in zip((dy, dx), known.shape))
                dst = tuple(slice(max(0, d), n - max(0, -d)) for d, n in zip((dy, dx), known.shape))
                there[dst] = known[src] & ~known[dst]
                moved, turned = np.zeros_like(at), np.zeros_like(look)
                moved[dst], turned[dst] = at[src], look[src]
                at[there], look[there] = moved[there], turned[there]
                known |= there
        return at, look, known

    def paint(self, c, painter, put, garden=None):
        """Colors one piece. painter: gives the Skin for a kind of skin at all pixels of a face. put: writes it at a place, where it is asked to, with a shade.
        garden: only what grows on it (True), only the rest (False), or all of it."""
        bone = c["bone"]
        flat = np.array(bd.flat(bone), float)
        m, o = self.bind[bone]
        own = [l for l in self.lumps if l["bone"] == bone]
        for name, a, b, cc, ua, va, ub, vb in bd.face_quads(c):
            face = bd.SEEN.get(name, name)
            place = (slice(round(min(va, vb) * FINE), round(max(va, vb) * FINE)), slice(round(min(ua, ub) * FINE), round(max(ua, ub) * FINE)))
            at, look, known = self.surface(c, face, place)
            if not known.any():
                continue
            high, wide = known.shape
            lo, size = np.array(c["at"]), np.array(c["size"], float)
            p = at - lo
            upright = face not in ("top", "belly")
            i = p[..., 2] if face in ("west", "east") else p[..., 0]
            j = p[..., 1] if upright else p[..., 2]
            w = size[2] if face in ("west", "east") else size[0]
            h = size[1] if upright else size[2]
            x, y, z = (at[..., k] + flat[k] for k in range(3))
            skin = c["quads"][0]["skin"]
            skin = c["quads"][0]["skin"]
            if skin is None and own:
                space = at @ m.T + o
                near = np.stack([self.field(space, [l], 1) for l in own], -1).argmin(-1)
                which = np.array([l["skin"] for l in own])[near]
            else:
                which = np.full(known.shape, skin or "hide")
                if skin is None:
                    which[:] = "hide"
            for s in np.unique(which):
                if garden is not None and (s in GARDEN) != garden:
                    continue
                mask = (which == s) & known
                r = painter(str(s), face, x, y, z, i, j, w, h, bone)
                put(place, r, r.keep & mask, 1 if s == "eyeball" else self.shade(at @ m.T + o, look, bone)[..., None], (x, y, z))

    def shade(self, p, n, bone):
        """Darker in the folds: where something else is close above the skin. The slanted faces of a cut shape catch the light at its edges."""
        edge = np.ones(p.shape[:-1])
        if CUT:
            a = np.sort(np.abs(n), -1)
            slanted = a[..., 1] > 0.38
            edge = np.where(slanted & (n[..., 1] < 0.2), 1.2, np.where(slanted, 0.86, 1.0))
        if not self.lumps or bone.startswith(("wing", "mid", "tip")):
            return edge
        total = np.zeros(p.shape[:-1])
        for far, much in ((1.2, 0.5), (3, 0.35)):
            d = self.field(p + n * far, self.lumps, 1.5)
            total += much * np.clip(1 - d / far, 0, 1)
        return edge * np.round((1 - 0.42 * np.clip(total * 1.5 - 0.3, 0, 1)) * 12) / 12

    def split(self):
        """Gives every face corners of its own, so that the light breaks at the edges."""
        verts, normals = [], []
        for q in self.quads:
            at = []
            for i in q["at"]:
                at.append(len(verts))
                verts.append(self.verts[i])
                normals.append(q["normal"])
            q["at"] = tuple(at)
        self.verts, self.normals = verts, np.array(normals)

    def mesh(self):
        """What the game reads: bones, corners (place, normal, one or two bones with their share) and quads (corners, place in the picture)."""
        names, corners, quads = [], [], []
        index = lambda n: names.index(n) if n in names else (names.append(n), len(names) - 1)[1]
        other = lambda n: n.replace("_left", "_right")
        for v, n in zip(self.verts, self.normals):
            on = (v[1] * 2)[:2]
            first = on[0][1] / (on[0][1] + on[1][1]) if len(v[1]) > 1 else 1
            corners.append([*np.round(v[0], 3).tolist(), *np.round(n, 3).tolist(), index(on[0][0]), index(on[1][0]), round(first, 3)])
        twin, lost = {}, set()
        for i, (v, n) in enumerate(zip(self.verts, self.normals)):
            if v[2]:
                c = corners[i]
                on = [b for b in (other(names[c[6]]), other(names[c[7]])) if b in self.by]
                if not on:
                    lost.add(i)
                    continue
                twin[i] = len(corners)
                corners.append([-c[0], c[1], c[2], -c[3], c[4], c[5], index(on[0]), index(on[-1]), c[8]])
        stumps = {}
        for q in self.quads:
            uv = np.round(q["uv"], 3).tolist()
            quads.append([*q["at"], *sum(uv, [])])
            if not self.verts[q["at"][0]][2]:
                continue
            if not lost.intersection(q["at"]):
                quads.append([*(twin[i] for i in reversed(q["at"])), *sum(reversed(uv), [])])
            elif len(lost.intersection(q["at"])) == 2:
                # Where a horn broke off. It is closed with a flat end.
                edge = [(twin[i], p) for i, p in zip(q["at"], uv) if i in twin]
                stumps.setdefault(q["bone"], []).append(edge)
        for edges in stumps.values():
            around = [corners[i] for e in edges for i, _ in e]
            middle = [sum(c[k] for c in around) / len(around) for k in range(6)]
            corners.append([*(round(v, 3) for v in middle), *around[0][6:]])
            for (a, p), (b, r) in edges:
                quads.append([b, a, len(corners) - 1, len(corners) - 1, *r, *p, *p, *p])
        return names, corners, quads

    def write(self, name, size):
        """The file that the game reads."""
        names, corners, quads = self.mesh()
        tidy = lambda v: int(v) if float(v).is_integer() else round(float(v), 4)
        row = lambda v: json.dumps([tidy(x) for x in v], separators=(",", ":"))
        ribs = any(c["skin"] == "sail1" for b in bd.BONES for c in b["cubes"])
        (bd.RES / f"dragon/{name}_skin.json").write_text('{"size":%s,"ribs":%s,"bones":%s,\n"corners":[\n%s\n],\n"quads":[\n%s\n]}\n' % (json.dumps(size), json.dumps(ribs), json.dumps(names), ",\n".join(map(row, corners)), ",\n".join(map(row, quads))))
        print(name, len(corners), "corners", len(quads), "quads")


def sculpt(name, spec):
    s = Shape(name, spec)
    s.spine()
    s.jaw()
    s.beak()
    s.twin = True
    s.legs(True)
    s.legs(False)
    s.arms()
    done = {"head", "body", "jaw", "saddle", "ridge"} | {b["name"] for b in bd.BONES if b["name"].startswith(("neck", "foot", "hand", "tip", "lid"))}
    s.stacks(done)
    s.spikes(done)
    for n in ("thigh", "shin", "foot", "arm", "forearm", "hand", "wing", "mid", "tip"):
        done.update((n + "_left", n + "_right"))
    done.update(b["name"] for b in bd.BONES if b["name"].startswith("tail"))
    s.things(done)
    s.thorns()
    s.twin = True
    s.eyes()
    s.finish()
    return s
