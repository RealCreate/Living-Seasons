package net.livingseasons.worldgen.end;

/**
 * The outer islands of our End, as plain arithmetic without any Minecraft in it: which land lies where, and how solid each
 * place is. The middle of the End, with the dragon's island and the empty ring around it, is the game's own and not in here.
 *
 * <p>Every land has its own shape of island. Where two lands meet, their shapes blend into each other.
 */
public final class EndLand {
	/** The lands. Their order decides their place in the climate table (tools/worldgen/end.py), so only add at the end. */
	public enum Region {
		/** The game's own highlands, with end cities. */
		HIGHLANDS(74, 0.02, 46),
		CHORUS_WILDS(72, -0.10, 56),
		STARLIT_MEADOWS(76, -0.07, 38),
		CRYSTAL_CRAGS(66, -0.05, 58),
		DRAGON_SPIRES(64, -0.02, 50),
		AMBER_GROVE(74, -0.08, 46),
		DRIFTING_ISLES(70, 0.34, 26);

		/** Height of the shores, how much of the area is void, and how far the islands reach down. */
		final double base, threshold, depth;

		Region(double base, double threshold, double depth) {
			this.base = base;
			this.threshold = threshold;
			this.depth = depth;
		}
	}

	/** Nothing of ours is closer to the middle than this. */
	public static final int START = 850;
	/** Our islands grow to their full number over this many blocks beyond the start. */
	private static final double GROW = 170;
	/** Size of a land, and how wide the seam between two is. */
	private static final double CELL = 820, SEAM = 90;
	private static final Region[] REGIONS = Region.values();
	/** Needles stand in squares of this size. */
	private static final int NEEDLE = 46;

	private final long seed;
	private final int[] order;
	private final int shift;

	public EndLand(long seed) {
		this.seed = seed;
		order = new int[REGIONS.length];
		for (int i = 0; i < order.length; i++) {
			int j = (int) Math.floorMod(mix(seed + 71 * i), i + 1);
			order[i] = order[j];
			order[j] = i;
		}
		shift = (int) Math.floorMod(mix(seed ^ 0x51AB), 7);
	}

	public long seed() {
		return seed;
	}

	/** One column of the End. */
	public static final class Column {
		/** The land that has the largest share here. */
		public Region region = Region.HIGHLANDS;
		/** Above 0 inside a large island, growing to 1 away from its shore. */
		public double inland;
		double top, bottom, edge, rough, isles;
		final double[] share = new double[REGIONS.length];

		/** Height of the ground of the large island, before the small dents. */
		public double top() {
			return top;
		}
	}

	/** The land at a place, for biomes. */
	public Region region(int x, int z) {
		Column c = new Column();
		shares(x, z, c);
		return c.region;
	}

	private void shares(double x, double z, Column c) {
		// Bend the borders, so that no land has straight sides.
		double wx = x + 130 * noise(1, x / 260, 0, z / 260) + 34 * noise(2, x / 75, 0, z / 75);
		double wz = z + 130 * noise(3, x / 260, 0, z / 260) + 34 * noise(4, x / 75, 0, z / 75);
		int cx = (int) Math.floor(wx / CELL), cz = (int) Math.floor(wz / CELL);
		double[] d = new double[9];
		int[] r = new int[9];
		double near = Double.MAX_VALUE;
		int n = 0;
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				int gx = cx + i, gz = cz + j;
				double px = (gx + 0.5 + 0.33 * value(11, gx, 0, gz)) * CELL, pz = (gz + 0.5 + 0.33 * value(12, gx, 0, gz)) * CELL;
				d[n] = Math.hypot(wx - px, wz - pz);
				// Every row of seven squares has every land once, and neighbours always differ.
				r[n] = order[Math.floorMod(gx + 3 * gz + shift, 7)];
				near = Math.min(near, d[n]);
				n++;
			}
		}
		java.util.Arrays.fill(c.share, 0);
		double sum = 0;
		for (int i = 0; i < 9; i++) {
			double w = smooth(clamp(1 - (d[i] - near) / SEAM));
			c.share[r[i]] += w;
			sum += w;
		}
		int best = 0;
		for (int i = 0; i < c.share.length; i++) {
			c.share[i] /= sum;
			if (c.share[i] > c.share[best]) {
				best = i;
			}
		}
		c.region = REGIONS[best];
	}

	public Column column(int x, int z) {
		Column c = new Column();
		column(x, z, c);
		return c;
	}

	private void column(int x, int z, Column c) {
		shares(x, z, c);
		double base = 0, threshold = 0, depth = 0, hill = 0, rough = 0, isles = 0, spike = 0;
		for (Region region : REGIONS) {
			double w = c.share[region.ordinal()];
			if (w <= 0) {
				continue;
			}
			base += w * region.base;
			threshold += w * region.threshold;
			depth += w * region.depth;
			hill += w * hill(region, x, z);
			rough += w * (switch (region) {
				case CRYSTAL_CRAGS -> 9;
				case DRAGON_SPIRES -> 6;
				case DRIFTING_ISLES -> 4;
				case STARLIT_MEADOWS -> 1.2;
				default -> 3.2;
			});
			isles += w * (region == Region.DRIFTING_ISLES ? 0.30 : region == Region.DRAGON_SPIRES ? 0.72 : 0.60);
			spike += w * (region == Region.CRYSTAL_CRAGS || region == Region.DRAGON_SPIRES ? 1.6 : 1);
		}
		double r = Math.hypot(x, z);
		// Turned a little against each other and bent, or the shores would follow the grid of the noise.
		double u = 0.83 * x - 0.56 * z + 45 * noise(27, x / 110.0, 0, z / 110.0), v = 0.56 * x + 0.83 * z + 45 * noise(28, x / 110.0, 0, z / 110.0);
		double land = 0.62 * noise(21, u / 235, 0, v / 235) + 0.27 * noise(22, x / 96.0, 0, z / 96.0) + 0.11 * noise(23, u / 37, 0, v / 37);
		double edge = land - threshold - 0.9 * clamp(1 - (r - START) / GROW);
		double inland = clamp(edge / 0.26);
		// Shores rise quickly, so that islands look cut off and not like upturned plates.
		double shore = 1 - (1 - inland) * (1 - inland);
		c.inland = edge <= 0 ? 0 : inland;
		c.edge = edge;
		c.top = base + 11 * noise(24, x / 410.0, 0, z / 410.0) + hill * (0.25 + 0.75 * shore) + 3 * shore;
		// Roots of rock hang from below, longest under the middle.
		double root = Math.pow(Math.max(0, inland), 0.75);
		double hang = 0.74 + 0.34 * noise(25, x / 42.0, 0, z / 42.0) + 0.30 * spike * Math.max(0, noise(26, x / 15.0, 0, z / 15.0));
		c.bottom = Math.max(5, base + 9 * noise(24, x / 410.0, 0, z / 410.0) - 3 - depth * root * hang);
		c.rough = rough;
		c.isles = isles + 0.9 * clamp(1 - (r - START) / GROW);
	}

	private double hill(Region region, int x, int z) {
		return switch (region) {
			case HIGHLANDS -> 7 + 9 * noise(31, x / 70.0, 0, z / 70.0);
			case CHORUS_WILDS -> 10 + 13 * noise(32, x / 105.0, 0, z / 105.0) + 4 * noise(33, x / 31.0, 0, z / 31.0);
			case STARLIT_MEADOWS -> {
				// Terraces: flat steps with short slopes between them.
				double h = 11 + 13 * noise(34, x / 120.0, 0, z / 120.0) + 2.5 * noise(35, x / 40.0, 0, z / 40.0), step = 5.5;
				double k = Math.floor(h / step), f = h / step - k;
				yield (k + smooth(clamp((f - 0.62) / 0.38))) * step;
			}
			case CRYSTAL_CRAGS -> {
				double ridge = 1 - Math.abs(noise(36, x / 125.0, 0, z / 125.0) * 1.35);
				double small = 1 - Math.abs(noise(37, x / 48.0, 0, z / 48.0) * 1.3);
				yield 6 + 62 * Math.pow(clamp(ridge), 2.4) + 20 * Math.pow(clamp(small), 2) * clamp(ridge);
			}
			case DRAGON_SPIRES -> 5 + 8 * noise(38, x / 64.0, 0, z / 64.0) + needles(x, z);
			case AMBER_GROVE -> 9 + 12 * noise(39, x / 82.0, 0, z / 82.0);
			case DRIFTING_ISLES -> 4 + 5 * noise(40, x / 44.0, 0, z / 44.0);
		};
	}

	/** One needle of rock: its middle, how wide it is at the foot, and how much it rises above the land. */
	public record Needle(double x, double z, double radius, double height) {
	}

	/** The needle of a square, or null if it has none. */
	public Needle needle(int gx, int gz) {
		if (value(41, gx, 0, gz) < -0.25) {
			return null;
		}
		double tall = 0.5 + 0.5 * value(42, gx, 0, gz);
		return new Needle((gx + 0.5 + 0.28 * value(43, gx, 0, gz)) * NEEDLE, (gz + 0.5 + 0.28 * value(44, gx, 0, gz)) * NEEDLE,
			11 + 9 * tall + 2 * value(45, gx, 0, gz), 34 + 76 * tall * tall);
	}

	private double needles(double x, double z) {
		int gx = (int) Math.floor(x / NEEDLE), gz = (int) Math.floor(z / NEEDLE);
		double best = 0;
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				Needle needle = needle(gx + i, gz + j);
				if (needle == null) {
					continue;
				}
				double d = Math.hypot(x - needle.x, z - needle.z) + 2.4 * noise(46, x / 9, 0, z / 9);
				double t = clamp(1 - d / needle.radius);
				// Steep walls with a small flat top.
				best = Math.max(best, needle.height * Math.min(1, 1.18 * Math.pow(t, 0.95) * (0.55 + 0.45 * t) + 0.12 * t));
			}
		}
		return best;
	}

	/** How deep a place lies in the rock, in blocks. Below 0 is air. */
	public double density(Column c, int x, int y, int z) {
		double dent = c.rough * (0.7 * noise(51, x / 23.0, y / 17.0, z / 23.0) + 0.3 * noise(52, x / 9.0, y / 8.0, z / 9.0));
		double main = Math.min(c.top - y, y - c.bottom) + dent + Math.min(0, c.edge * 90);
		if (c.edge > 0 && c.region == Region.CRYSTAL_CRAGS && main > 0) {
			// Hollows run through the crags, open to the sides.
			double tunnel = Math.abs(noise(53, x / 46.0, y / 30.0, z / 46.0)) + Math.abs(noise(54, x / 46.0, y / 30.0, z / 46.0));
			main = Math.min(main, (tunnel - 0.16) * 34);
		}
		return Math.max(main, isles(c, x, y, z));
	}

	/** Small islands in four layers. They are everywhere, but only the Drifting Isles have many. */
	private double isles(Column c, int x, int y, int z) {
		double best = -40;
		for (int layer = 0; layer < 4; layer++) {
			double size = 46 + 9 * layer;
			double level = 42 + 34 * layer + 9 * noise(61 + layer, x / 130.0, 0, z / 130.0);
			if (Math.abs(y - level) > 34) {
				continue;
			}
			double land = 0.8 * noise(65 + layer, x / size, 0, z / size) + 0.2 * noise(69 + layer, x / 17.0, 0, z / 17.0);
			double in = land - c.isles;
			double up = level + 2.5 + 7 * clamp(in / 0.3) - y;
			double down = y - level + 26 * Math.pow(clamp(in / 0.35), 0.8) * (0.75 + 0.5 * noise(73 + layer, x / 11.0, 0, z / 11.0));
			best = Math.max(best, Math.min(up, down) + 1.6 * noise(77, x / 9.0, y / 9.0, z / 9.0) - 1.5 + Math.min(0, in * 90));
		}
		return best;
	}

	static double clamp(double v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}

	/** Smooth noise from about -1 to 1. */
	public double noise(int salt, double x, double y, double z) {
		int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
		double fx = smooth(x - ix), fy = smooth(y - iy), fz = smooth(z - iz);
		double low = flat(salt, ix, iy, iz, fx, fz);
		// Most noise here is flat, which makes half of the work unnecessary.
		return fy == 0 ? low : low + (flat(salt, ix, iy + 1, iz, fx, fz) - low) * fy;
	}

	private double flat(int salt, int ix, int iy, int iz, double fx, double fz) {
		double a = value(salt, ix, iy, iz), b = value(salt, ix + 1, iy, iz), c = value(salt, ix, iy, iz + 1), d = value(salt, ix + 1, iy, iz + 1);
		double e = a + (b - a) * fx, f = c + (d - c) * fx;
		return e + (f - e) * fz;
	}

	/** A random number from -1 to 1 that belongs to a place. */
	public double value(int salt, int x, int y, int z) {
		long h = (seed + salt * 0xD6E8FEB86659FD93L) * 0x9E3779B97F4A7C15L ^ x * 0xC2B2AE3D27D4EB4FL ^ y * 0x165667B19E3779F9L ^ z * 0x27D4EB2F165667C5L;
		return (mix(h) >>> 11) * 0x1.0p-52 - 1;
	}

	private static long mix(long h) {
		h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		return h ^ (h >>> 31);
	}
}
