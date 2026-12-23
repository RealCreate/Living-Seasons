package net.livingseasons.worldgen.rocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Carves one boulder or rock formation out of smooth noise. Like the trees, it only depends on its seed, so a rock is
 * the same on every Minecraft version. Block names come from the rock's {@link Kind}.
 */
public final class RockGrower {
	public enum Shape { BOULDER, PILE, SPIRE, HOODOO, ARCH, SLAB }

	/**
	 * @param stones main stone first, then the ones that show up in bands and patches
	 * @param cover block for the upward faces, or null
	 * @param min smallest radius
	 * @param max largest radius, most rocks are nearer the smallest
	 */
	public record Kind(String name, Shape shape, double min, double max, boolean banded, String cover, double coverShare, String... stones) {
	}

	/** Blocks relative to the ground at the centre; block i is {@code names[i]} at x, y, z in {@code cells[i * 3 ...]}. */
	public record Rock(int[] cells, String[] names, int reach, int top) {
	}

	private static final Map<String, Kind> KINDS = new LinkedHashMap<>();

	private static void add(String name, Shape shape, double min, double max, boolean banded, String cover, double share, String... stones) {
		KINDS.put(name, new Kind(name, shape, min, max, banded, cover, share, stones));
	}

	static {
		add("mossy_boulder", Shape.BOULDER, 1.6, 6.5, false, "moss_block", 0.55, "stone", "mossy_cobblestone", "andesite");
		add("mossy_pile", Shape.PILE, 2, 5, false, "moss_block", 0.6, "stone", "mossy_cobblestone", "cobblestone");
		add("granite_boulder", Shape.BOULDER, 1.8, 7, false, "grass_block", 0.25, "granite", "stone", "granite");
		add("mountain_boulder", Shape.BOULDER, 2, 9, false, "grass_block", 0.3, "stone", "andesite", "tuff");
		add("mountain_pile", Shape.PILE, 2.5, 6.5, false, "grass_block", 0.3, "stone", "andesite", "cobblestone");
		add("mountain_slab", Shape.SLAB, 5, 12, true, "grass_block", 0.7, "stone", "andesite", "tuff");
		add("stone_spire", Shape.SPIRE, 3.5, 8, true, "grass_block", 0.35, "stone", "andesite", "tuff");
		add("stone_arch", Shape.ARCH, 6, 13, true, "grass_block", 0.6, "stone", "andesite", "tuff");
		add("snowy_boulder", Shape.BOULDER, 1.8, 8, false, "snow_block", 0.9, "stone", "andesite", "tuff");
		add("snowy_spire", Shape.SPIRE, 3, 8, true, "snow_block", 0.8, "stone", "tuff", "deepslate");
		add("ice_spire", Shape.SPIRE, 2, 6, false, "snow_block", 0.5, "packed_ice", "packed_ice", "blue_ice");
		add("sandstone_boulder", Shape.BOULDER, 1.6, 7, true, null, 0, "sandstone", "smooth_sandstone", "sandstone");
		add("sandstone_arch", Shape.ARCH, 6, 14, true, null, 0, "sandstone", "smooth_sandstone", "cut_sandstone");
		add("sandstone_hoodoo", Shape.HOODOO, 2, 4.5, true, null, 0, "sandstone", "smooth_sandstone", "sandstone");
		add("red_hoodoo", Shape.HOODOO, 2, 5, true, null, 0, "terracotta", "orange_terracotta", "red_sandstone", "white_terracotta", "brown_terracotta");
		add("red_arch", Shape.ARCH, 7, 14, true, null, 0, "red_sandstone", "orange_terracotta", "terracotta");
		add("red_boulder", Shape.BOULDER, 1.6, 7, true, null, 0, "red_sandstone", "smooth_red_sandstone", "terracotta");
		add("savanna_boulder", Shape.PILE, 2, 6, false, "coarse_dirt", 0.2, "granite", "terracotta", "granite");
		add("jungle_spire", Shape.SPIRE, 4, 9, true, "moss_block", 0.8, "stone", "mossy_cobblestone", "tuff");
		add("sea_stack", Shape.SPIRE, 4, 10, true, "grass_block", 0.8, "stone", "andesite", "tuff");
		add("basalt_boulder", Shape.BOULDER, 1.6, 5, false, "moss_block", 0.4, "tuff", "deepslate", "cobbled_deepslate");
		add("basalt_spire", Shape.SPIRE, 3, 8, true, null, 0, "smooth_basalt", "blackstone", "tuff");
		add("chalk_boulder", Shape.BOULDER, 1.6, 6, false, "grass_block", 0.25, "calcite", "diorite", "calcite");
		add("chalk_arch", Shape.ARCH, 5, 11, true, null, 0, "calcite", "diorite", "calcite");
		add("amethyst_spire", Shape.SPIRE, 2, 5.5, false, null, 0, "amethyst_block", "amethyst_block", "calcite");
		add("amethyst_boulder", Shape.BOULDER, 1.6, 4.5, false, "grass_block", 0.3, "calcite", "amethyst_block", "smooth_basalt");
	}

	public static Map<String, Kind> kinds() {
		return KINDS;
	}

	public static Kind kind(String name) {
		Kind k = KINDS.get(name);
		if (k == null) {
			throw new IllegalArgumentException("Unknown rock " + name);
		}
		return k;
	}

	/** A solid, as "how deep inside": above 0 is rock. Measured in blocks, roughly. */
	private interface Solid {
		double depth(double x, double y, double z);
	}

	public static Rock grow(Kind kind, long seed, double size) {
		SplittableRandom random = new SplittableRandom(seed);
		double u = random.nextDouble();
		double r = (kind.min + (kind.max - kind.min) * u * u) * size;
		Solid solid;
		int reach, top, bottom;
		switch (kind.shape) {
			case BOULDER -> {
				solid = boulder(random, 0, r * 0.32, 0, r);
				reach = (int) Math.ceil(r * 1.35);
				top = (int) Math.ceil(r * 1.4);
				bottom = (int) -Math.ceil(r * 0.8);
			}
			case PILE -> {
				List<Solid> parts = new ArrayList<>();
				int count = 3 + random.nextInt(4);
				for (int i = 0; i < count; i++) {
					double a = random.nextDouble() * Math.PI * 2, d = i == 0 ? 0 : r * (0.7 + random.nextDouble() * 0.9);
					double pr = r * (i == 0 ? 1 : 0.4 + random.nextDouble() * 0.45);
					boolean onTop = i == 1 && random.nextBoolean();
					parts.add(boulder(random, onTop ? r * 0.2 : Math.cos(a) * d, onTop ? r * 1.15 : pr * 0.35, onTop ? 0 : Math.sin(a) * d, pr));
				}
				solid = (x, y, z) -> {
					double best = -99;
					for (Solid p : parts) {
						best = Math.max(best, p.depth(x, y, z));
					}
					return best;
				};
				reach = (int) Math.ceil(r * 2.6);
				top = (int) Math.ceil(r * 2.2);
				bottom = (int) -Math.ceil(r * 0.8);
			}
			case SPIRE -> {
				double h = r * (2.2 + random.nextDouble() * 1.8), leanX = (random.nextDouble() - 0.5) * 0.35, leanZ = (random.nextDouble() - 0.5) * 0.35;
				double squash = 0.7 + random.nextDouble() * 0.5;
				solid = (x, y, z) -> {
					double t = Math.max(0, y / h);
					double cx = x - leanX * y, cz = (z - leanZ * y) / squash;
					double ledge = 0.18 * r * noise(seed + 5, 0, y / 3.2, 0);
					double rad = r * Math.pow(Math.max(0, 1 - t), 0.62) * (y < 0 ? 1.1 : 1) + ledge * Math.min(1, 2 - 2 * t);
					return t >= 1 ? -99 : rad - Math.sqrt(cx * cx + cz * cz);
				};
				reach = (int) Math.ceil(r * 1.6 + h * 0.18);
				top = (int) Math.ceil(h);
				bottom = -6;
			}
			case HOODOO -> {
				double h = r * (2.6 + random.nextDouble() * 1.6), cap = h * 0.8;
				solid = (x, y, z) -> {
					double t = y / h;
					double neck = r * (0.95 - 0.55 * Math.sin(Math.PI * Math.min(1, Math.max(0, t) / 0.95 * 0.75)));
					double rad = y > cap ? r * 1.05 * Math.sqrt(Math.max(0, 1 - Math.pow((y - cap) / (h - cap), 2))) + 0.2 : neck + r * 0.28 * noise(seed + 5, 0, y / 2.1, 0);
					return y > h ? -99 : (y < 1 ? rad + (1 - y) * 0.35 : rad) - Math.sqrt(x * x + z * z);
				};
				reach = (int) Math.ceil(r * 1.9 + 2);
				top = (int) Math.ceil(h);
				bottom = -5;
			}
			case ARCH -> {
				double turn = random.nextDouble() * Math.PI, c = Math.cos(turn), s = Math.sin(turn);
				double thick = r * (0.26 + random.nextDouble() * 0.12), rise = 0.85 + random.nextDouble() * 0.45;
				solid = (x, y, z) -> {
					double along = x * c + z * s, across = -x * s + z * c;
					double ring = Math.sqrt(along * along + y * y / (rise * rise));
					double foot = 1 + 0.55 * Math.max(0, 1 - Math.max(0, y) / (r * 0.6));
					return thick * foot - Math.sqrt((ring - r) * (ring - r) + across * across * 0.8);
				};
				reach = (int) Math.ceil(r + thick * 1.9 + 1);
				top = (int) Math.ceil(r * rise + thick * 1.5);
				bottom = -5;
			}
			case SLAB -> {
				double turn = random.nextDouble() * Math.PI * 2, c = Math.cos(turn), s = Math.sin(turn);
				double tilt = 0.45 + random.nextDouble() * 0.45, thick = r * (0.2 + random.nextDouble() * 0.12), wide = 0.55 + random.nextDouble() * 0.3;
				solid = (x, y, z) -> {
					double along = x * c + z * s, across = -x * s + z * c;
					double px = along * Math.cos(tilt) + y * Math.sin(tilt), py = -along * Math.sin(tilt) + y * Math.cos(tilt);
					double edge = 1 - (px * px) / (r * r) - (across * across) / (r * r * wide * wide);
					double body = Math.min(edge * r * 0.6, thick * (1.25 - 0.45 * px / r) - Math.abs(py));
					double foot = r * 0.32 - Math.sqrt(x * x + z * z) - Math.max(0, y) * 0.8;
					return Math.max(body, foot);
				};
				reach = (int) Math.ceil(r * 1.2);
				top = (int) Math.ceil(r * 1.1);
				bottom = (int) -Math.ceil(r * 0.9);
			}
			default -> throw new IllegalStateException();
		}
		return build(kind, seed, solid, reach, top, bottom, Math.min(1.6, 0.3 + r * 0.14));
	}

	/** A weathered boulder: a squashed ball with a few flat broken faces. */
	private static Solid boulder(SplittableRandom random, double ox, double oy, double oz, double r) {
		double sx = 0.85 + random.nextDouble() * 0.35, sy = 0.62 + random.nextDouble() * 0.36, sz = 0.85 + random.nextDouble() * 0.35;
		double turn = random.nextDouble() * Math.PI, c = Math.cos(turn), s = Math.sin(turn);
		int cuts = 3 + random.nextInt(3);
		double[][] faces = new double[cuts][];
		for (int i = 0; i < cuts; i++) {
			double a = random.nextDouble() * Math.PI * 2, up = random.nextDouble() * 1.1 - 0.25, n = Math.sqrt(1 + up * up);
			faces[i] = new double[] {Math.cos(a) / n, up / n, Math.sin(a) / n, r * (0.62 + random.nextDouble() * 0.25)};
		}
		return (x0, y0, z0) -> {
			double x = ((x0 - ox) * c + (z0 - oz) * s) / sx, y = (y0 - oy) / sy, z = ((z0 - oz) * c - (x0 - ox) * s) / sz;
			double d = r - Math.sqrt(x * x + y * y + z * z);
			for (double[] f : faces) {
				d = Math.min(d, f[3] - (x * f[0] + y * f[1] + z * f[2]));
			}
			return d;
		};
	}

	private static Rock build(Kind kind, long seed, Solid solid, int reach, int top, int bottom, double rough) {
		int w = reach * 2 + 1, h = top - bottom + 2;
		boolean[] full = new boolean[w * w * h];
		int count = 0;
		for (int y = 0; y < h; y++) {
			for (int z = 0; z < w; z++) {
				for (int x = 0; x < w; x++) {
					double px = x - reach, py = y + bottom + 0.5, pz = z - reach;
					double d = solid.depth(px, py, pz);
					if (d > -rough && d + rough * noise(seed, px / 3.7, py / 3.7, pz / 3.7) + rough * 0.4 * noise(seed + 1, px / 1.7, py / 1.7, pz / 1.7) > 0) {
						full[(y * w + z) * w + x] = true;
						count++;
					}
				}
			}
		}
		int[] cells = new int[count * 3];
		String[] names = new String[count];
		int i = 0, highest = 0;
		for (int y = 0; y < h; y++) {
			for (int z = 0; z < w; z++) {
				for (int x = 0; x < w; x++) {
					if (!full[(y * w + z) * w + x]) {
						continue;
					}
					int px = x - reach, py = y + bottom, pz = z - reach;
					cells[i * 3] = px;
					cells[i * 3 + 1] = py;
					cells[i * 3 + 2] = pz;
					highest = Math.max(highest, py);
					boolean open = y + 1 >= h || !full[((y + 1) * w + z) * w + x];
					names[i++] = open && py >= 0 && kind.cover != null && 0.5 + 0.5 * noise(seed + 2, px / 3.0, py / 3.0, pz / 3.0) < kind.coverShare
						? kind.cover : stone(kind, seed, px, py, pz);
				}
			}
		}
		return new Rock(cells, names, reach, highest);
	}

	private static String stone(Kind kind, long seed, int x, int y, int z) {
		String[] s = kind.stones;
		if (kind.banded) {
			// Layers a few blocks thick, gently tilted and wavy.
			double level = y + 1.6 * noise(seed + 3, x / 9.0, y / 9.0, z / 9.0) + x * 0.08;
			double pick = 0.5 + 0.5 * noise(seed + 4, 0, level / 2.3, 0);
			return pick < 0.5 ? s[0] : s[1 + (int) Math.min(s.length - 2, (pick - 0.5) * 2.6 * (s.length - 1))];
		}
		double pick = noise(seed + 3, x / 3.4, y / 3.4, z / 3.4);
		return pick > 0.38 ? s[2] : pick < -0.3 ? s[1] : s[0];
	}

	/** Smooth value noise from -1 to 1. */
	public static double noise(long seed, double x, double y, double z) {
		int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
		double fx = smooth(x - ix), fy = smooth(y - iy), fz = smooth(z - iz);
		double out = 0;
		for (int c = 0; c < 8; c++) {
			int dx = c & 1, dy = c >> 1 & 1, dz = c >> 2;
			out += hash(seed, ix + dx, iy + dy, iz + dz) * (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
		}
		return out;
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}

	private static double hash(long seed, int x, int y, int z) {
		long h = seed * 0x9E3779B97F4A7C15L ^ x * 0xC2B2AE3D27D4EB4FL ^ y * 0x165667B19E3779F9L ^ z * 0x27D4EB2F165667C5L;
		h = (h ^ (h >>> 29)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 32)) * 0x94D049BB133111EBL;
		return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-52 - 1;
	}

	private RockGrower() {
	}
}
