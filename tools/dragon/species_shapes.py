"""The shapes and resting poses of the wild dragons. Used by build_species.py.

Units and axes are those of build_dragon.py: 16 to a block, y down, the head towards -z, the ground at y = 24. Every
species uses the same names for the same parts, so that one class in the game (SpeciesModel) can move them all:
body, neck1.., head, jaw, tail1.., spine1.. (the long body of a serpent), arm/forearm/hand, thigh/shin/foot,
wing/mid/tip with sail1 to sail3, a second pair of wings with a b, and loose parts that sway in the wind (hair, ear).
"""
import math

import build_dragon as bd
from build_dragon import BONES, bone, box, pair


def limbs(name, parent, pivot, segs, overlap=2, skin="hide", down=0, extra=None):
    """A row of bones that hang one on the other. segs: (wide, high, long)."""
    sign = -1 if name == "neck" else 1
    for i, (w, h, l) in enumerate(segs, 1):
        b = bone(f"{name}{i}", parent, pivot)
        z = -l if sign < 0 else 0
        box(b, (-w / 2, -h / 2 + down, z - (overlap if sign > 0 else 0)), (w, h, l + overlap), skin)
        if extra:
            extra(i, b, w, h, l)
        parent, pivot = f"{name}{i}", (0, 0, sign * l)
    return parent, pivot


def leg(hind, at, thick, upper, lower, foot, claws=3, skin="hide", low=None):
    """A leg of three bones. thick: (wide, deep) of the upper part; foot: (wide, high, long)."""
    a, b, c = ("thigh", "shin", "foot") if hind else ("arm", "forearm", "hand")
    w, d = thick
    lw, ld = low or (max(2, round(w * 0.65)), max(2, round(d * 0.6)))
    pair(f"{a}_*", "body", at, (0, 0, 0), [((-w / 2, -d / 2, -d / 2), (w, upper + round(d / 2) + 1, d), skin)])
    pair(f"{b}_*", f"{a}_*", (0, upper, 0), (0, 0, 0), [((-lw / 2, -1, -ld / 2), (lw, lower + 1, ld), skin)])
    fw, fh, fl = foot
    boxes = [((-fw / 2, -1, -fl * 0.65), (fw, fh, fl), skin)]
    if claws:
        step = (fw - 1) / max(1, claws - 1)
        boxes += [((-fw / 2 + k * step, fh - 3, -fl * 0.65 - 2), (1, 2, 3), "claw") for k in range(claws)]
    pair(f"{c}_*", f"{b}_*", (0, lower, 0), (0, 0, 0), boxes)


def wing(at, arm, mid, tip, thick, deep, tag="", skin="sail", bony="hide", parent="body", claw=True):
    # As deep everywhere: the game stretches one skin over the bones, and its edge must not jump at a joint.
    deep = (max(deep),) * 3
    pair(f"wing{tag}_*", parent, at, (0, 0, 0), [((-2, -thick / 2, -thick / 2), (arm + 2, thick, thick), bony)])
    pair(f"sail{tag}1_*", f"wing{tag}_*", (0, 0.1, 0), (0, 0, 0), [((-1, 0, 1), (arm + 1, 0, deep[0]), skin + "1", ["up"])])
    extra = [((-1, -1, -thick / 2 - 5), (2, 2, 7), "horntip")] if claw else []
    pair(f"mid{tag}_*", f"wing{tag}_*", (arm, 0, 0), (0, 0, 0), [((-1, -thick / 2 + 0.5, -thick / 2 + 0.5), (mid + 1, thick - 1, thick - 1), bony)] + extra)
    pair(f"sail{tag}2_*", f"mid{tag}_*", (0, 0.1, 0), (0, 0, 0), [((0, 0, 1), (mid, 0, deep[1]), skin + "2", ["up"])])
    pair(f"tip{tag}_*", f"mid{tag}_*", (mid, 0, 0), (0, 0, 0), [((-1, -0.5, -0.5), (max(2, tip - 3), 1, 1), "horn" if skin == "sail" else bony)])
    pair(f"sail{tag}3_*", f"tip{tag}_*", (0, 0.1, 0), (0, 0, 0), [((0, 0, 0), (tip, 0, deep[2]), skin + "3", ["up"])])


def horns(name, parent, at, parts, rot):
    """A horn that curves from piece to piece: (thickness, length, turn up, turn out)."""
    here, where = parent, at
    for i, (w, l, up, out) in enumerate(parts):
        pair(f"{name}{i}_*", here, where, rot if i == 0 else (up, out, 0),
             [((-w / 2, -w / 2, -1), (w, w, l + 1), "horn" if i < len(parts) - 1 else "horntip")])
        here, where = f"{name}{i}_*", (0, 0, l - 0.5)


def saddle(at, wide, girth):
    """A saddle on the back. wide and girth: the body there."""
    s = bone("saddle", "body", at)
    box(s, (-5, -2, -5), (10, 2, 10), "leather")
    box(s, (-5, -5, 4), (10, 3, 2), "leather")
    box(s, (-2, -4, -5), (4, 3, 2), "metal")
    box(s, (-wide / 2 - 0.5, -0.5, -1), (wide + 1, girth, 3), "strap")


def plane_up(b, at, size, skin):
    """An upright sheet that stands along the animal."""
    box(b, (at[0], at[1], at[2]), (1, size[0], size[1]), skin, ["east"])


def fold(side, lift=0.0, back=-1.0, mid=2.35, tip=-2.5, roll=-0.75):
    k = 1 if side == "left" else -1
    return {f"wing_{side}": (0.25 + lift, k * back, k * roll), f"mid_{side}": (0, k * mid, k * 0.12), f"tip_{side}": (0, k * tip, k * -0.06)}


def spread(side, lift=-0.14, tag=""):
    k = 1 if side == "left" else -1
    return {f"wing{tag}_{side}": (0, k * 0.12, k * lift), f"mid{tag}_{side}": (0, -k * 0.22, k * 0.1), f"tip{tag}_{side}": (0, -k * 0.16, k * 0.12)}


def tucked(arm=(1.3, -1.45, 1.15), hind=(0.9, 0.7, 0.45)):
    """Legs in the air."""
    pose = {}
    for side in ("left", "right"):
        pose |= {f"{n}_{side}": (t, 0, 0) for n, t in zip(("arm", "forearm", "hand", "thigh", "shin", "foot"), (arm or ()) + hind)} if arm else \
            {f"{n}_{side}": (t, 0, 0) for n, t in zip(("thigh", "shin", "foot"), hind)}
    return pose


def curve(name, turns, yaw=0.0):
    return {f"{name}{i}": (t, yaw, 0) for i, t in enumerate(turns, 1)}


def both(f, *a, **k):
    return f("left", *a, **k) | f("right", *a, **k)


# --- The eight ---

def mossback():
    """A walking hill. Heavy and low, with a garden on its back that follows the seasons."""
    b = bone("body", None, (0, 1, 0))
    box(b, (-13, -8, -20), (26, 17, 40), "hide")
    box(b, (-15, -6, -15), (30, 12, 30), "hide")
    box(b, (-10, 8, -17), (20, 3, 33), "plate")
    box(b, (-14, -11, -18), (28, 6, 36), "moss")
    box(b, (-11, -14, -14), (22, 4, 28), "moss")
    box(b, (-7, -16, -8), (14, 3, 17), "moss")
    # Slabs of stone that look out of the moss, like a wall around the garden.
    for i, (x, y, z, w, h, d) in enumerate(((11, -13, -12, 5, 6, 7), (12, -12, -3, 5, 6, 8), (11, -13, 7, 5, 6, 7))):
        pair(f"slab{i}_*", "body", (x, y, z), (0, 0, 0.35), [((-1, -1, 0), (w, h, d), "stone")])
    g = bone("garden", "body", (0, 0, 0))
    for x, y, z, w, h, turn in ((-9, -14, -8, 9, 8, 0.7), (8, -14, 3, 8, 7, 0.4), (-8, -14, 9, 8, 8, 1.1), (6, -14, -11, 7, 6, 0.9), (1, -16, 7, 8, 8, 0.3), (-3, -16, -8, 7, 7, 0.6)):
        n = f"plant{x}_{z}".replace("-", "m")
        for q in (0, 1):
            p = bone(f"{n}_{q}", "garden", (x, y, z), (0, turn + q * math.pi / 2, 0))
            box(p, (-w / 2, -h, 0), (w, h, 1), f"plant{(x * 7 + z) % 3}", ["north"])
    for x, y, z, s in ((-11, -11, 1, 2), (10, -11, -7, 1), (-5, -14, 13, 1)):
        m = bone(f"cap{x}_{z}".replace("-", "m"), "garden", (x, y, z), (0.1, 0.5, -0.12))
        box(m, (-1, -4 - s, -1), (2, 5 + s, 2), "stem")
        box(m, (-3 - s / 2, -6 - s, -3 - s / 2), (6 + s, 3, 6 + s), "cap")
    t = bone("sapling", "garden", (2, -15, 0), (-0.08, 0.3, 0.1))
    box(t, (-1.5, -13, -1.5), (3, 14, 3), "bark")
    box(t, (-7, -21, -7), (14, 8, 14), "leaf")
    box(t, (-5, -26, -5), (10, 6, 10), "leaf")
    box(t, (3, -16, -9), (7, 5, 7), "leaf")
    s = bone("saddle", "body", (0, -14, -13))
    box(s, (-5, -1, -4), (10, 2, 9), "leather")
    box(s, (-5, -4, 4), (10, 4, 2), "leather")
    box(s, (-16, 1, -1), (32, 18, 3), "strap")

    def ridge(i, b, w, h, l):
        box(b, (-w / 2 - 0.5, -h / 2 - 1, -l - 0.5), (w + 1, 4, l), "moss")
    end, at = limbs("neck", "body", (0, 0, -19), ((16, 14, 8), (14, 12, 7)), 3, extra=ridge)
    h = bone("head", end, (at[0], at[1], at[2] + 1))
    box(h, (-7, -6, -11), (14, 11, 12), "hide")
    box(h, (-6, -2, -18), (12, 6, 8), "snout")
    box(h, (-8, -8, -9), (16, 4, 9), "moss")
    box(h, (-3, -5, -17), (6, 3, 3), "horn")
    j = bone("jaw", "head", (0, 4, -2))
    box(j, (-5, 0, -14), (10, 3, 15), "jaw")
    horns("root", "head", (6, -5, -4), ((4, 8, 0, 0), (3, 7, 0.7, -0.5), (2, 6, 0.6, -0.5)), (0.35, 0.95, 0))
    pair("twig_*", "root1_*", (0, -1, 3), (1.1, 0.5, 0), [((-0.5, -0.5, 0), (1, 1, 6), "horntip")])
    pair("beard0_*", "jaw", (3, 3, -9), (0, 0.4, 0), [((0, 0, -3), (1, 7, 8), "vine", ["east"])])

    def knobs(i, b, w, h, l):
        box(b, (-w / 2 - 0.5, -h / 2 - 1, 0), (w + 1, 4, l), "moss")
        if i in (2, 4):
            pair(f"stub{i}_*", f"tail{i}", (w / 2, 0, 2), (0, 0.9, 0), [((-1, -1, 0), (3, 3, 5), "stone")])
    end, at = limbs("tail", "body", (0, 0, 18), ((16, 13, 8), (13, 11, 8), (10, 9, 8), (8, 7, 7), (6, 5, 7)), 2, extra=knobs)
    e = bone("club", end, at)
    box(e, (-6, -4, 0), (12, 8, 11), "stone")
    box(e, (-5, -5, 1), (10, 2, 9), "moss")
    leg(False, (11, 4, -12), (9, 10), 10, 7, (10, 4, 11), 3, low=(8, 8))
    leg(True, (11, 4, 12), (10, 12), 10, 7, (10, 4, 12), 3, low=(8, 8))
    return dict(size=(256, 1.5), hip=(-13, 12), eye=(-6, -1, 1.5),
                stand=curve("neck", (-0.18, 0.05)) | {"head": (0.2, 0, 0)} | curve("tail", (-0.35, -0.12, 0.1, 0.15, 0.15)))


def galewing():
    """Wings with a dragon between them. Two legs, a long neck and a sail on its head to steer by."""
    b = bone("body", None, (0, -3, 0))
    box(b, (-5, -6, -14), (10, 9, 6), "hide")
    box(b, (-6, -6, -9), (12, 12, 11), "hide")
    box(b, (-5, -5, 1), (10, 10, 11), "hide")
    box(b, (-3, 3, -13), (6, 2, 5), "plate")
    box(b, (-4, 5, -8), (8, 2, 10), "plate")
    box(b, (-7, -7, -11), (14, 7, 9), "hide")
    saddle((0, -6, 0), 12, 13)

    def crest(i, b, w, h, l):
        if i > 3:
            plane_up(b, (-0.5, -h / 2 - 4, -l), (5, l + 2), "fin")
    end, at = limbs("neck", "body", (0, -2, -11), ((9, 9, 7), (8, 8, 7), (7, 7, 7), (6, 6, 7), (6, 6, 6)), 2, extra=crest)
    h = bone("head", end, at)
    box(h, (-4, -4, -7), (8, 8, 9), "hide")
    box(h, (-2, -1, -20), (4, 3, 14), "snout")
    box(h, (-3, -2, -13), (6, 5, 7), "snout")
    box(h, (-1, -3, -12), (2, 2, 7), "horn")
    j = bone("jaw", "head", (0, 2, -3))
    box(j, (-3, 0, -8), (6, 2, 9), "jaw")
    box(j, (-1.5, 0, -16), (3, 1, 9), "jaw")
    c = bone("crest", "head", (0, -3, -8))
    plane_up(c, (-0.5, -15, 0), (18, 26), "crest")
    horns("spur", "head", (3, -2, 0), ((2, 9, 0, 0), (1, 8, -0.2, -0.15)), (0.35, 0.35, 0))
    limbs("tail", "body", (0, -1, 11), ((8, 7, 9), (7, 6, 9), (6, 5, 9), (5, 4, 9), (4, 4, 9), (3, 3, 9), (2, 2, 9)), 1)
    pair("vane_*", "tail7", (0.5, 0, 0), (0, 0.38, 0.25), [((0, 0, 0), (9, 0, 24), "vane", ["up"])])
    pair("rudder_*", "tail1", (3, -1, 0), (0, 0.5, 0.2), [((0, 0, 0), (9, 0, 16), "vane", ["up"])])
    leg(True, (5, 3, 3), (6, 9), 12, 10, (6, 3, 9), 3, low=(3, 4))
    wing((6, -5, -8), 26, 36, 46, 5, (26, 28, 30))
    stand = {"body": (-0.42, 0, 0)} | curve("neck", (-0.35, -0.3, 0.05, 0.4, 0.5)) | {"head": (0.45, 0, 0)} | curve("tail", (0.0, 0.05, 0.1, 0.12, 0.1, 0.06, 0.03))
    fly = curve("neck", (-0.08, 0.02, 0.04, 0.02, 0.02))
    return dict(size=(256, 1.15), hip=(0, 3), eye=(-3.2, -1, 1.2), stand=stand | both(fold, -0.1, -0.85, 2.45, -2.6, -0.95), fly=fly | both(spread) | tucked(None, (1.25, 0.25, 0.9)))


def tidewyrm():
    """The garden of the reef: four great flippers, a long neck, and coral that grows on its head and back."""
    b = bone("body", None, (0, 8, 0))
    box(b, (-10, -8, -16), (20, 16, 17), "hide")
    box(b, (-9, -7, 0), (18, 14, 15), "hide")
    box(b, (-7, 7, -14), (14, 3, 26), "plate")
    box(b, (-11, -5, -13), (22, 9, 20), "hide")
    for i, (x, z, hh) in enumerate(((0, -12, 9), (0, -5, 11), (0, 3, 10), (0, 10, 7))):
        f = bone(f"dorsal{i}", "body", (0, -7, z))
        plane_up(f, (-0.5, -hh, -1), (hh + 1, 10), "fin")
    saddle((0, -8, -5), 20, 16)

    def frill(i, b, w, h, l):
        plane_up(b, (-0.5, -h / 2 - 5, -l), (6, l + 1), "fin")
    end, at = limbs("neck", "body", (0, -1, -14), ((14, 13, 8), (12, 11, 8), (10, 10, 8), (9, 9, 8), (8, 8, 7)), 2, extra=frill)
    h = bone("head", end, at)
    box(h, (-5, -5, -9), (10, 10, 11), "hide")
    box(h, (-4, -1, -20), (8, 5, 12), "snout")
    box(h, (-3, -3, -14), (6, 3, 6), "hide")
    j = bone("jaw", "head", (0, 4, -3))
    box(j, (-4, 0, -16), (8, 3, 17), "jaw")
    pair("tooth_*", "head", (3, 4, -19), (0, 0, 0), [((0, 0, 0), (1, 3, 1), "tooth"), ((0, 0, 4), (1, 2, 1), "tooth"), ((0, 0, 8), (1, 2, 1), "tooth")])
    pair("gill_*", "head", (5, 0, 0), (0.1, 0.7, 0.1), [((0, -8, 0), (1, 16, 13), "fan", ["east"])])
    horns("coral", "head", (3, -5, -2), ((3, 6, 0, 0), (2, 6, 0.4, 0.3), (2, 5, 0.3, -0.4)), (1.0, 0.45, 0))
    pair("coral_a_*", "coral0_*", (0, 0, 4), (-0.9, 0.2, 0), [((-1, -1, 0), (2, 2, 7), "horn"), ((-1.5, -1.5, 6), (3, 3, 2), "horntip")])
    pair("coral_b_*", "coral1_*", (0, 0, 3), (0.9, 0.7, 0), [((-1, -1, 0), (2, 2, 5), "horn"), ((-1.5, -1.5, 4), (3, 3, 2), "horntip")])
    for i, (x, z, r) in enumerate(((7, -10, 0.5), (6, 6, 0.4))):
        pair(f"reef{i}_*", "body", (x, -7, z), (1.25, r, 0), [((-1.5, -1.5, -1), (3, 3, 6), "horn"), ((-2, -2, 5), (4, 4, 2), "horntip")])
        pair(f"reefb{i}_*", f"reef{i}_*", (0, 0, 2), (0.3, 0.9, 0), [((-1, -1, 0), (2, 2, 5), "horn"), ((-1.5, -1.5, 4), (3, 3, 2), "horntip")])

    def keel(i, b, w, h, l):
        if i < 8:
            plane_up(b, (-0.5, -h / 2 - 4, 0), (5, l + 1), "fin")
    end, at = limbs("tail", "body", (0, -1, 13), ((14, 11, 9), (12, 9, 9), (10, 8, 9), (8, 7, 9), (7, 6, 9), (5, 5, 9), (4, 4, 9), (3, 3, 8)), 2, extra=keel)
    pair("fluke_*", end, (0, 0, 2), (0, 0.25, 0.12), [((0, 0, 0), (20, 0, 24), "fluke", ["up"])])
    pair("arm_*", "body", (9, 4, -10), (0, 0, 0), [((-2, -2, -4), (14, 4, 8), "hide")])
    pair("forearm_*", "arm_*", (11, 0, 0), (0, 0, 0), [((0, 0, -5), (26, 0, 18), "flipper", ["up"]), ((-1, -1, -4), (16, 2, 4), "hide")])
    pair("thigh_*", "body", (8, 4, 9), (0, 0, 0), [((-2, -2, -3), (10, 4, 7), "hide")])
    pair("shin_*", "thigh_*", (8, 0, 0), (0, 0, 0), [((0, 0, -4), (18, 0, 14), "flipper", ["up"]), ((-1, -1, -3), (10, 2, 3), "hide")])
    flat = {}
    for s, k in (("left", 1), ("right", -1)):
        flat |= {f"arm_{s}": (0, -k * 0.35, k * 0.3), f"forearm_{s}": (0, -k * 0.25, k * 0.12), f"thigh_{s}": (0, -k * 0.6, k * 0.25), f"shin_{s}": (0, -k * 0.25, k * 0.1)}
    stand = curve("neck", (-0.45, -0.4, -0.1, 0.35, 0.4)) | {"head": (0.25, 0, 0)} | curve("tail", (0.02,) * 8) | flat
    return dict(size=(256, 1.5), hip=(0, 0), eye=(-5, -1.2, 1.6), stand=stand, fly=curve("neck", (-0.16, -0.14, 0, 0.12, 0.14)) | flat)


def dunestrider():
    """Built to run. Long legs, a deep chest, and a sail on its back that drinks the sun."""
    b = bone("body", None, (0, -9, 0))
    box(b, (-6, -6, -15), (12, 14, 16), "hide")
    box(b, (-5, -5, 0), (10, 10, 15), "hide")
    box(b, (-4, 7, -14), (8, 3, 13), "plate")
    s = bone("sunsail", "body", (0, -5, 0))
    plane_up(s, (-0.5, -19, -1), (20, 24), "sun")
    saddle((0, -6, -8), 12, 14)
    end, at = limbs("neck", "body", (0, -2, -13), ((9, 10, 7), (8, 9, 7), (7, 8, 7), (6, 7, 6)), 2)
    pair("frill_*", "neck4", (2, 0, -3), (0, 0.55, 0), [((0, -13, 0), (1, 24, 18), "frill", ["east"])])
    h = bone("head", end, at)
    box(h, (-4, -4, -8), (8, 8, 9), "hide")
    box(h, (-3, -1, -17), (6, 4, 10), "snout")
    box(h, (-2, -2, -13), (4, 2, 6), "hide")
    j = bone("jaw", "head", (0, 3, -2))
    box(j, (-3, 0, -14), (6, 2, 14), "jaw")
    horns("horn", "head", (2.5, -4, -2), ((2, 7, 0, 0), (2, 7, -0.25, 0.1), (1, 7, -0.35, 0.1)), (0.55, 0.25, 0))
    pair("cheek_*", "head", (4, 1, -1), (-0.3, 0.6, 0), [((-1, -1, 0), (2, 2, 5), "horntip")])
    end, at = limbs("tail", "body", (0, -2, 14), ((8, 8, 9), (7, 6, 9), (6, 5, 10), (5, 4, 10), (4, 3, 10), (3, 3, 10), (2, 2, 10)), 1)
    t = bone("tassel", end, at)
    plane_up(t, (-0.5, -6, -6), (12, 18), "frill")
    leg(False, (5, 3, -10), (5, 7), 15, 14, (5, 3, 8), 3, low=(3, 4))
    leg(True, (5, 0, 10), (6, 9), 16, 16, (5, 3, 9), 3, low=(3, 5))
    return dict(size=(256, 1.05), hip=(-11, 13), eye=(-4.5, -1, 1.2),
                stand=curve("neck", (-0.45, -0.3, 0.05, 0.3)) | {"head": (0.4, 0, 0)} | curve("tail", (-0.3, -0.1, 0.1, 0.18, 0.12, 0.06, 0.02)))


def rimefeather():
    """No scales at all: a hunter of the snow in white feathers, as silent as an owl."""
    b = bone("body", None, (0, -2, 0))
    box(b, (-7, -7, -17), (14, 15, 17), "down")
    box(b, (-6, -6, -1), (12, 12, 15), "down")
    box(b, (-8, -8, -18), (16, 13, 10), "ruff")
    saddle((0, -7, 0), 14, 15)
    end, at = limbs("neck", "body", (0, -3, -15), ((13, 13, 6), (12, 12, 6), (11, 11, 6)), 3, skin="ruff")
    h = bone("head", end, (at[0], at[1], at[2] + 1))
    box(h, (-6, -6, -9), (12, 11, 11), "down")
    box(h, (-3, -1, -14), (6, 5, 6), "down")
    box(h, (-1.5, 0, -16), (3, 3, 3), "beak")
    j = bone("jaw", "head", (0, 4, -4))
    box(j, (-2, 0, -9), (4, 1, 10), "jaw")
    for x, y, w in ((-6, -8, 12),):
        box(h, (x, y, -8), (w, 3, 8), "ruff")
    # The face of an owl: a ring of short feathers around the eyes.
    pair("mask_*", "head", (5, 0, -1), (0, 0.75, 0), [((0, -9, 0), (1, 18, 9), "mask", ["east"])])
    pair("ear_*", "head", (4, -5, -2), (0.75, 0.35, 0), [((-1.5, -1.5, 0), (3, 3, 7), "down")])
    pair("eartip_*", "ear_*", (0, 0, 6), (-0.2, 0, 0), [((0, -3, 0), (1, 6, 12), "plume", ["east"])])
    limbs("tail", "body", (0, -3, 13), ((9, 9, 8), (8, 8, 8), (7, 7, 8), (6, 6, 8), (5, 5, 8), (4, 4, 8)), 2, skin="down")
    for i, a in enumerate((0.0, 0.32, 0.62)):
        if i == 0:
            q = bone("train", "tail6", (0, -0.5, 2))
            box(q, (-4, 0, 0), (8, 0, 34), "quill", ["up"])
        else:
            pair(f"train{i}_*", "tail6", (0.5, -0.3 + i * 0.3, 1), (0, a, 0.1), [((-4, 0, 0), (8, 0, 32 - i * 5), "quill", ["up"])])
    pair("rudder_*", "tail2", (3, -1, 0), (0, 0.45, 0.15), [((-2, 0, 0), (8, 0, 20), "quill", ["up"])])
    leg(False, (6, 4, -11), (7, 8), 11, 9, (7, 3, 8), 3, skin="down", low=(5, 5))
    leg(True, (6, 2, 7), (8, 11), 12, 10, (7, 3, 9), 3, skin="down", low=(5, 6))
    wing((7, -6, -10), 22, 26, 30, 5, (26, 34, 36), skin="feather", bony="down", claw=False)
    return dict(size=(256, 1.2), hip=(-11, 8), eye=(-5.8, -1.2, 2.0),
                stand=curve("neck", (-0.4, -0.2, 0.15)) | {"head": (0.4, 0, 0)} | curve("tail", (-0.2, -0.05, 0.05, 0.1, 0.05, 0.02)) | both(fold, 0, -1.02, 2.3, -2.42, -0.6),
                fly=curve("neck", (-0.05, 0.0, 0.05)) | both(spread) | tucked())


def lanternwing():
    """No larger than a cat. Four soft wings, feathered feelers, and a light at the end of its tail."""
    b = bone("body", None, (0, 11, 0))
    box(b, (-5, -5, -9), (10, 10, 11), "fuzz")
    box(b, (-4, -4, 1), (8, 8, 7), "hide")
    limbs("neck", "body", (0, -2, -7), ((11, 11, 4),), 3, skin="fuzz")
    h = bone("head", "neck1", (0, -1, -4))
    box(h, (-7, -7, -10), (14, 12, 12), "hide")
    box(h, (-4, 0, -14), (8, 5, 5), "snout")
    j = bone("jaw", "head", (0, 4, -5))
    box(j, (-3, 0, -8), (6, 1, 9), "jaw")
    for i in range(3):
        pair(f"feeler{i}_*", "head" if i == 0 else f"feeler{i - 1}_*", (3, -6, -5) if i == 0 else (0, 0, 7), (1.0, 0.3, 0) if i == 0 else (-0.35, 0.12, 0),
             [((-0.5, -0.5, 0), (1, 1, 8), "horn"), ((0, -4, 1), (1, 9, 8), "feeler", ["east"])])
    pair("ear_*", "head", (6, -4, -2), (0.2, 0.9, 0.2), [((0, -4, 0), (1, 8, 11), "vane", ["east"])])
    limbs("tail", "body", (0, -1, 7), ((6, 6, 7), (5, 5, 7), (4, 4, 7), (3, 3, 7), (2, 2, 7)), 1)
    for n in (4,):
        pair("leaf_*", f"tail{n}", (0, 0, 2), (0, 0.6, 0), [((0, 0, 0), (7, 0, 11), "vane", ["up"])])
    l = bone("lantern", "tail5", (0, 0, 7))
    box(l, (-4, -4, 0), (8, 8, 9), "lantern")
    box(l, (-2, -5, 2), (4, 1, 4), "horn")
    box(l, (-3, -3, 9), (6, 6, 2), "lantern")
    leg(False, (4, 3, -5), (4, 4), 5, 4, (4, 2, 5), 2, low=(3, 3))
    leg(True, (4, 2, 5), (4, 6), 6, 4, (4, 2, 6), 2, low=(3, 3))
    pair("wing_*", "body", (4, -5, -6), (0, 0, 0), [((0, -0.5, -0.5), (20, 1, 1), "horn"), ((0, 0, -14), (32, 0, 32), "moth1", ["up"])])
    pair("wingb_*", "body", (4, -4, 0), (0, 0, 0), [((0, 0, -3), (24, 0, 28), "moth2", ["up"])])
    stand = {"head": (0.05, 0, 0)} | curve("neck", (-0.15,)) | curve("tail", (0.55, 0.35, 0.3, 0.3, 0.3))
    fly = curve("tail", (0.05, 0.05, 0.1, 0.1, 0.1)) | tucked((0.7, -0.8, 0.8), (0.8, 0.5, 0.4))
    for s, k in (("left", 1), ("right", -1)):
        stand |= {f"wing_{s}": (0.12, -k * 0.75, -k * 0.3), f"wingb_{s}": (0.1, -k * 0.95, -k * 0.14)}
        fly |= {f"wing_{s}": (0, k * 0.15, -k * 0.1), f"wingb_{s}": (0, -k * 0.25, -k * 0.05)}
    return dict(size=(256, 0.5), hip=(-6, 6), eye=(-5.6, -1, 3.0), stand=stand, fly=fly)


def ashmane():
    """The lord of the volcano. The chest of a lion, a mane of burning quills, and bone plates burnt black."""
    b = bone("body", None, (0, -4, 0))
    box(b, (-10, -10, -20), (20, 20, 18), "hide")
    box(b, (-8, -7, -3), (16, 15, 18), "hide")
    box(b, (-6, 9, -19), (12, 3, 17), "plate")
    box(b, (-11, -11, -17), (22, 10, 12), "hide")
    for i, (z, w, l) in enumerate(((-6, 14, 9), (2, 12, 8), (9, 10, 7))):
        p = bone(f"shell{i}", "body", (0, -9 if i == 0 else -7, z), (0.22, 0, 0))
        box(p, (-w / 2, -2, 0), (w, 3, l), "bone")
        box(p, (-1, -5, l - 5), (2, 4, 5), "horntip")
    saddle((0, -11, -5), 20, 20)

    def quills(i, b, w, h, l):
        for q, (a, long) in enumerate(((0, 17), (0.75, 16), (1.5, 14), (2.25, 11))):
            for sgn in ((1,) if a == 0 else (1, -1)):
                # A ring of quills around the neck, each a sheet that leans back.
                r = bone(f"quill{i}_{q}" + ("" if a == 0 else "_left" if sgn > 0 else "_right"), f"neck{i}", (sgn * math.sin(a) * w * 0.45, -math.cos(a) * h * 0.45, -l + 2), (0, 0, sgn * a))
                box(r, (0, -6, 0), (1, 9, long), "mane", ["east"], sgn < 0)
                r["rot"][0] = 0.55
    end, at = limbs("neck", "body", (0, -4, -18), ((15, 16, 8), (13, 14, 8), (12, 12, 7)), 3, extra=quills)
    h = bone("head", end, at)
    box(h, (-6, -6, -10), (12, 11, 12), "hide")
    box(h, (-5, -2, -20), (10, 6, 11), "snout")
    box(h, (-4, -4, -15), (8, 3, 7), "bone")
    box(h, (-6, -7, -9), (12, 3, 8), "bone")
    j = bone("jaw", "head", (0, 4, -3))
    box(j, (-5, 0, -16), (10, 4, 17), "jaw")
    box(j, (-1, 4, -15), (2, 3, 2), "horntip")
    pair("fang_*", "head", (3.5, 4, -19), (0, 0, 0), [((0, 0, 0), (1, 4, 2), "tooth"), ((0, 0, 5), (1, 2, 1), "tooth"), ((0, 0, 8), (1, 2, 1), "tooth")])
    # Horns that sweep down and forward beside the jaw.
    horns("horn", "head", (5, -5, -2), ((5, 8, 0, 0), (4, 8, -0.9, 0.1), (3, 8, -1.0, -0.25), (2, 7, -0.7, -0.2)), (0.5, 0.95, 0))
    horns("brow", "head", (3, -6, -3), ((3, 8, 0, 0), (2, 7, -0.25, 0)), (0.65, 0.2, 0))

    def spine(i, b, w, h, l):
        if i < 6:
            box(b, (-2, -h / 2 - 2, 1), (4, 3, 6), "bone")
    end, at = limbs("tail", "body", (0, -2, 14), ((13, 12, 9), (11, 10, 9), (9, 9, 9), (8, 7, 9), (6, 6, 9), (5, 5, 9), (4, 4, 8)), 2, extra=spine)
    for q in range(4):
        t = bone(f"brush{q}", end, (0, 0, 4), (0, 0, q * math.pi / 4))
        box(t, (0, -9, -4), (1, 18, 26), "mane2", ["east"])
    leg(False, (9, 3, -13), (9, 11), 12, 10, (10, 4, 11), 4, low=(6, 7))
    leg(True, (8, 1, 9), (10, 14), 13, 11, (9, 4, 12), 3, low=(6, 7))
    wing((9, -9, -12), 27, 34, 38, 7, (36, 40, 42))
    return dict(size=(320, 1.7), hip=(-14, 11), eye=(-5.5, -1.2, 1.9),
                stand=curve("neck", (-0.42, -0.1, 0.25)) | {"head": (0.38, 0, 0)} | curve("tail", (-0.3, -0.12, 0.05, 0.14, 0.12, 0.08, 0.04)) | both(fold, 0, -1.0, 2.3, -2.45, -0.72),
                fly=curve("neck", (-0.12, 0.02, 0.06)) | both(spread) | tucked())


def cloudcoil():
    """It has no wings and needs none. A long ribbon of a dragon that swims through the air."""
    b = bone("body", None, (0, 6, 0))
    box(b, (-6, -6, -7), (12, 12, 14), "hide")
    s = bone("saddle", "body", (0, -6, 0))
    box(s, (-4, -2, -4), (8, 2, 9), "leather")
    box(s, (-4, -5, 4), (8, 3, 2), "leather")
    box(s, (-6.5, -0.5, -1), (13, 13, 3), "strap")

    def hair(i, b, w, h, l):
        plane_up(b, (-0.5, -h / 2 - 5, -l - 1), (6, l + 4), "hair")
    end, at = limbs("neck", "body", (0, 0, -6), ((12, 12, 8), (11, 11, 8), (10, 10, 8), (9, 9, 7)), 2, extra=hair)
    h = bone("head", end, at)
    box(h, (-5, -5, -9), (10, 10, 11), "hide")
    box(h, (-4, -1, -19), (8, 5, 11), "snout")
    box(h, (-3, -3, -20), (6, 3, 4), "snout")
    j = bone("jaw", "head", (0, 4, -3))
    box(j, (-4, 0, -14), (8, 2, 15), "jaw")
    pair("tooth_*", "head", (3, 4, -18), (0, 0, 0), [((0, 0, 0), (1, 2, 1), "tooth")])
    for q, (a, hh) in enumerate(((0.35, 14), (0.95, 13), (1.6, 11))):
        pair(f"hair{q}_*", "head", (3 + q, -4 + q * 3, 0), (0.25 - q * 0.2, 0.25 + 0.12 * q, a), [((0, -6, -1), (1, hh, 18 - q * 2), "hair", ["east"])])
    horns("antler", "head", (2.5, -5, -2), ((2, 8, 0, 0), (2, 8, 0.25, -0.2), (1, 7, 0.35, -0.2)), (0.75, 0.35, 0))
    pair("tine0_*", "antler0_*", (0, 0, 6), (1.0, 0.6, 0), [((-0.5, -0.5, 0), (1, 1, 7), "horntip")])
    pair("tine1_*", "antler1_*", (0, 0, 5), (0.9, 0.6, 0), [((-0.5, -0.5, 0), (1, 1, 6), "horntip")])
    for i in range(4):
        pair(f"whisker{i}_*", "head" if i == 0 else f"whisker{i - 1}_*", (3, 1, -18) if i == 0 else (0, 0, 7), (0.1, 0.9, 0) if i == 0 else (0, -0.18, 0),
             [((-0.5, -0.5, 0), (1, 1, 7), "whisker")])
    b2 = bone("beard0", "jaw", (0, 2, -10))
    plane_up(b2, (-0.5, 0, 0), (9, 9), "hair")
    segs = [(12, 12, 9)] * 3 + [(11, 11, 9)] * 3 + [(10, 10, 9)] * 2 + [(9, 9, 9)] * 2 + [(8, 8, 9), (7, 7, 9), (6, 6, 9), (5, 5, 9), (4, 4, 9), (3, 3, 8)]

    def mane(i, b, w, h, l):
        plane_up(b, (-0.5, -h / 2 - 5, 0), (6, l + 3), "hair")
        if i in (1, 9):
            for sgn, side in ((1, "left"), (-1, "right")):
                p = bone(f"paw{i}_{side}", f"spine{i}", (sgn * (w / 2 - 1), 2, 3), (0.5, 0, -sgn * 0.5))
                box(p, (-2, -2, -2), (4, 9, 5), "hide", None, sgn < 0)
                q = bone(f"pawlow{i}_{side}", f"paw{i}_{side}", (0, 6, 0), (-1.0, 0, sgn * 0.3))
                box(q, (-1.5, 0, -1.5), (3, 8, 3), "hide", None, sgn < 0)
                r = bone(f"pawfoot{i}_{side}", f"pawlow{i}_{side}", (0, 8, 0), (0.8, 0, 0))
                box(r, (-2.5, -1, -4), (5, 2, 6), "hide", None, sgn < 0)
                for c in (-2.5, -0.5, 1.5):
                    box(r, (c if sgn > 0 else -c - 1, -0.5, -7), (1, 2, 4), "claw", None, sgn < 0)
                f = bone(f"tuft{i}_{side}", f"paw{i}_{side}", (sgn * 1.5, 1, 2), (0.3, sgn * 0.4, 0))
                box(f, (0, -4, 0), (1, 8, 12), "hair", ["east"], sgn < 0)
    end, at = limbs("spine", "body", (0, 0, 6), segs, 2, extra=mane)
    for q in range(3):
        t = bone(f"flame{q}", end, (0, 0, 2), (0, 0, q * math.pi / 3))
        box(t, (0, -9, -3), (1, 18, 28), "tuft", ["east"])
    # At rest it floats in a loose S.
    wave = {f"spine{i}": (0.17 * math.sin(i * 0.75), 0.34 * math.sin(i * 0.6 + 0.6), 0) for i in range(1, 17)}
    stand = curve("neck", (-0.35, -0.25, 0.1, 0.3)) | {"head": (0.3, 0, 0)} | wave
    return dict(size=(256, 1.2), hip=(0, 0), eye=(-5, -1.3, 1.5), stand=stand, fly=curve("neck", (-0.1, -0.05, 0.05, 0.08)))


SPECIES = dict(mossback=mossback, galewing=galewing, tidewyrm=tidewyrm, dunestrider=dunestrider, rimefeather=rimefeather,
               lanternwing=lanternwing, ashmane=ashmane, cloudcoil=cloudcoil)

# The others are in a file of their own, which adds them to these.
import species_more  # noqa: E402, F401
