"""Living Worlds 2 terrain: density functions for height, rivers and altitude-aware climate.

Heights are worked out in vanilla's "offset" unit: surface y = 128 + 128 * offset. Everything is written in the 26.3+
file format; build_worldgen.write_df translates it for 26.1 and 26.2.

The land is built in layers, all 2D and cached per column:
  1. vanilla's own continents and coasts, with its mountains flattened down to hills,
  2. rolling hills and tiered tablelands with cliffs,
  3. mountain ranges: long crest lines with side ridges, only where erosion is low and far enough inland,
  4. valleys along vanilla's ridge noise, cut through all of the above, with a river in most of them.
"""
from build_worldgen import NS, ref

SEA_OFFSET = -0.5

def y(level):
    """Offset value for a surface height."""
    return (level - 128) / 128

def nary(op, args):
    out = args[0]
    for a in args[1:]:
        out = {"type": f"minecraft:{op}", "left": out, "right": a}
    return out

def add(*a): return nary("add", a)
def mul(*a): return nary("mul", a)
def low(*a): return nary("min", a)
def high(*a): return nary("max", a)
def absolute(a): return {"type": "minecraft:abs", "input": a}
def cache(a): return {"type": "minecraft:cache", "input": a}
def clamp(a, lo, hi): return {"type": "minecraft:clamp", "input": a, "min": lo, "max": hi}
def noise(name, scale=1.0): return {"type": "minecraft:noise", "noise": ref(name), "xz_scale": scale, "y_scale": 0.0}

def volcano(part, value):
    """Adds volcanoes to one function of the terrain; the mod knows where they stand (VolcanoFunction.java)."""
    return {"type": ref("volcano"), "part": part, "input": value, "land": ref("overworld/v2/natural_land"),
            "valley": ref("overworld/v2/valley"), "continents": "minecraft:overworld/continents"}

def spline(coordinate, *points):
    """A smooth curve through (x, value) points; slopes are chosen so it never overshoots."""
    out = []
    for i, (px, v) in enumerate(points):
        d = 0.0
        if 0 < i < len(points) - 1:
            (ax, av), (bx, bv) = points[i - 1], points[i + 1]
            left, right = (v - av) / (px - ax), (bv - v) / (bx - px)
            d = 0.0 if left * right <= 0 else 2 * left * right / (left + right)
        out.append({"location": px, "value": v, "derivative": round(d, 6)})
    return {"type": "minecraft:spline", "spline": {"coordinate": coordinate, "points": out}}

def crest(name, sharpness, scale=1.0):
    """1 on the lines where a noise crosses zero, falling to 0 away from them: long mountain crests."""
    return add(1.0, mul(-1.0, low(1.0, mul(sharpness, absolute(noise(name, scale))))))

# name -> (first octave, amplitudes). Wavelength of the first octave is 2^-octave blocks.
NOISES = {
    "river_width": (-10, [1.0, 1.0, 0.5]),
    "mountain_chain": (-13, [1.0, 0.7, 0.4, 0.2, 0.1]),
    "mountain_range": (-11, [1.0, 0.6, 0.35, 0.15]),
    "mountain_crest": (-10, [1.0, 0.8, 0.35, 0.12]),
    "mountain_spur": (-8, [1.0, 0.6, 0.25]),
    "rolling_hills": (-9, [0.6, 1.0, 0.8, 0.35]),
    "tableland": (-10, [1.0, 0.7, 0.25, 0.12, 0.06]),
}

# The numbers a world's settings change (see WorldSettings.java and SettingsPack.java). Values here are the defaults.
# These are single-number functions, so SettingsPack.java can replace them:
SETTINGS = {
    "mountain_height": 3.1,
    "river_band": 0.009,        # half the width of a river bed, in valley noise units
    "river_band_low": -0.009,
    "height_scale": 1.0,        # squeezes or stretches all land above y 90 to fit the build limit
    "cave_bias": 0.2,           # vanilla 0.27, lower is bigger
}
# These are noise scales:
CONTINENT_SCALE = 0.13
EROSION_SCALE = 0.16
VALLEY_SCALE = 0.1

def functions(vanilla_offset):
    """Returns {name: function} for livingseasons:overworld/v2/<name>, in dependency order."""
    f = {}
    def r(name): return ref("overworld/v2/" + name)
    c, e = "minecraft:overworld/continents", "minecraft:overworld/erosion"

    # Valleys: distance from the nearest valley line, with a flat river bed of varying width. Where the slow river_width
    # noise is low the valley is dry: the line is lifted away from zero, which also keeps river biomes out of it.
    f["river_noise"] = cache(noise("river_width"))
    width = add(1.0, mul(-0.45, clamp(mul(1.6, r("river_noise")), 0.0, 1.0)))
    band = low(high(r("ridges_raw"), r("setting/river_band_low")), r("setting/river_band"))
    f["ridges_banded"] = cache(mul(width, add(r("ridges_raw"), mul(-1.0, band))))
    lift = clamp(mul(-0.5, add(r("river_noise"), 0.25)), 0.0, 0.12)
    # The raw noise says which side of the line we are on. The banded one is 0 across the whole river bed, which would
    # leave a slit as deep as a river along every dry valley.
    side = clamp(mul(1000000.0, r("ridges_raw")), -1.0, 1.0)
    f["ridges"] = cache(add(r("ridges_banded"), mul(side, lift)))
    f["valley"] = cache(absolute(r("ridges")))

    inland = spline(c, (-0.16, 0.0), (0.0, 0.45), (0.22, 1.0))
    # Mountains stand in long chains that cross whole continents, and in smaller massifs where erosion is lowest.
    chain = mul(spline(absolute(noise("mountain_chain")), (0.055, 1.0), (0.125, 0.6), (0.225, 0.0)),
                spline(e, (0.1, 1.0), (0.5, 0.35)))
    massif = spline(e, (-0.75, 1.0), (-0.52, 0.8), (-0.38, 0.35), (-0.22, 0.0))
    f["mountain_mask"] = cache(mul(inland, high(chain, massif)))

    # Ranges: a long main crest, side crests, spurs. The valley profile keeps the floors wide and the walls steep.
    shape = mul(add(0.2, mul(0.8, crest("mountain_range", 1.35))),
                add(0.42, mul(0.58, crest("mountain_crest", 1.5))))
    spurs = mul(0.13, crest("mountain_spur", 1.6))
    profile = spline(r("valley"), (0.0, 0.0), (0.05, 0.015), (0.14, 0.12), (0.3, 0.42), (0.55, 0.85), (0.85, 1.0))
    f["mountains"] = cache(mul(mul(r("setting/mountain_height"), r("mountain_mask")), mul(profile, add(shape, spurs))))

    # Vanilla land, with everything above about y 105 pressed down: the ranges above replace vanilla's mountains.
    # Vanilla also digs its own rivers, wider than ours in these stretched valleys. Those would be shallow seas full of forest
    # and plains biomes, so past the shore the ground stays above the water, or right at it in swamps. The river bed is below.
    v = r("offset_vanilla")
    dry_ground = add(spline(c, (-0.21, -1.6), (-0.16, y(58)), (-0.13, y(65))), mul(-3 / 128, spline(e, (0.5, 0.0), (0.58, 1.0))))
    f["land"] = cache(high(dry_ground, spline(v, (-1.6, -1.6), (y(64), y(64)), (y(90), y(88)), (y(128), y(104)), (y(256), y(126)))))

    dry = spline(c, (-0.12, 0.0), (0.02, 1.0))
    open_land = spline(r("valley"), (0.03, 0.0), (0.16, 1.0))
    hills = mul(0.11, mul(spline(e, (-0.4, 1.0), (0.1, 0.9), (0.45, 0.35), (0.7, 0.15)), add(0.35, noise("rolling_hills"))))
    # Tablelands: two steps with cliffs. Rivers that cross them become canyons.
    t = noise("tableland")
    tiers = add(mul(0.36, spline(t, (0.24, 0.0), (0.262, 0.55), (0.31, 1.0))), mul(0.34, spline(t, (0.5, 0.0), (0.525, 0.6), (0.57, 1.0))))
    rim = spline(r("valley"), (0.05, 0.0), (0.085, 0.8), (0.12, 1.0))
    flat = add(1.0, mul(-1.0, r("mountain_mask")))
    f["highland"] = cache(mul(dry, add(mul(open_land, hills), mul(mul(rim, flat), mul(tiers, spline(e, (0.42, 1.0), (0.6, 0.0)))))))

    # River bed (as wide as the river biome, which ends at 0.05), bank, flood plain, then the valley wall. Far from the line this is out of the way.
    channel = spline(r("valley"), (0.0, -0.6), (0.03, -0.545), (0.044, -0.515), (0.053, y(65)), (0.075, y(68)), (0.13, y(90)), (0.25, y(180)), (0.45, y(340)), (0.8, y(620)))
    f["natural_land"] = cache(low(spline(add(r("land"), r("highland"), r("mountains")), (-1.6, -1.6), (y(64), y(64)), (y(300), y(300)),
                                   (y(420), y(400)), (y(560), y(440)), (y(760), y(455))), channel))

    # Volcanoes stand on that land. In worlds from before they existed these functions are the same as their input.
    f["volcano"] = volcano("height", r("natural_land"))
    f["natural_offset"] = cache(r("volcano"))

    above = high(0.0, add(r("natural_offset"), -y(90)))
    f["offset"] = cache(add(low(r("natural_offset"), y(90)), mul(r("setting/height_scale"), above)))

    # Climate follows the real height of the land, so mountains in warm zones still go up through forest, meadow, bare
    # rock and snow, and peaks always get peak biomes.
    rise = high(0.0, add(r("natural_offset"), -y(165)))
    f["temperature"] = cache(volcano("heat", clamp(add(r("temperature_zones"), mul(-0.62, rise)), -1.0, 1.0)))
    f["peak"] = cache(clamp(mul(1.6, add(r("natural_offset"), -y(215))), 0.0, 1.0))
    keep = add(1.0, mul(-1.0, r("peak")))
    f["erosion"] = cache(add(mul(keep, e), mul(-0.85, r("peak"))))
    f["weirdness"] = cache(add(mul(keep, r("ridges")), mul(mul(0.66, r("peak")), clamp(mul(20.0, r("ridges")), -1.0, 1.0))))
    return f
