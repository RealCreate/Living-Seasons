package net.livingseasons.worldgen.rocks;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Pillars of rock that the sea has cut off from a coast: steep, layered cliffs that are worn thin at the waterline,
 * stand on a wider foot, and have soil and grass only on top. One tall stack, often with lower ones beside it.
 */
final class SeaStack {
	/** How far a group reaches from its middle, at most. */
	static final int REACH = 16;
	private static final int FOOT = 5;
	private static final String[] STONES = {"stone", "stone", "andesite", "stone", "tuff"};

	/** One pillar. {@code top} is its height over the water, before the tilt of its top. */
	private record Pillar(double x, double z, double radius, double top, double tiltX, double tiltZ, double squash) {
	}

	private SeaStack() {
	}

	/** @param water how far the sea's surface is above the ground, 0 or less on dry land */
	static RockGrower.Rock grow(long seed, int water) {
		SplittableRandom random = new SplittableRandom(seed);
		int sea = Math.max(0, Math.min(40, water));
		List<Pillar> pillars = pillars(random);
		int w = REACH * 2 + 1, bottom = -FOOT, h = sea + 32 - bottom;
		boolean[] full = new boolean[w * w * h];
		for (int y = 0; y < h; y++) {
			for (int z = 0; z < w; z++) {
				for (int x = 0; x < w; x++) {
					full[(y * w + z) * w + x] = solid(pillars, seed, x - REACH, y + bottom, z - REACH, sea);
				}
			}
		}
		List<String> names = new ArrayList<>();
		List<int[]> cells = new ArrayList<>();
		int highest = 0;
		for (int y = 0; y < h; y++) {
			for (int z = 0; z < w; z++) {
				for (int x = 0; x < w; x++) {
					if (full[(y * w + z) * w + x]) {
						int py = y + bottom;
						cells.add(new int[] {x - REACH, py, z - REACH});
						names.add(block(full, pillars, seed, w, h, x, y, z, sea - bottom));
						highest = Math.max(highest, py);
						if (names.getLast().equals("grass_block") && y + 1 < h && random.nextInt(4) == 0) {
							cells.add(new int[] {x - REACH, py + 1, z - REACH});
							names.add(random.nextInt(5) == 0 ? "fern" : "short_grass");
						}
					}
				}
			}
		}
		int[] flat = new int[cells.size() * 3];
		for (int i = 0; i < cells.size(); i++) {
			System.arraycopy(cells.get(i), 0, flat, i * 3, 3);
		}
		return new RockGrower.Rock(flat, names.toArray(String[]::new), REACH, highest);
	}

	private static List<Pillar> pillars(SplittableRandom random) {
		List<Pillar> out = new ArrayList<>();
		double u = random.nextDouble(), r = 3.4 + 3 * u * Math.sqrt(u);
		out.add(pillar(random, 0, 0, r, r * (1.9 + random.nextDouble() * 1.3) + 3));
		double turn = random.nextDouble() * Math.PI * 2;
		int more = random.nextInt(4) - 1;
		for (int i = 0; i < more; i++) {
			// Lower ones, down to rocks that barely break the surface.
			double size = r * (0.35 + random.nextDouble() * 0.3), far = Math.min(r + size + 0.5 + random.nextDouble() * 2.5, REACH - size * 1.4);
			out.add(pillar(random, Math.cos(turn) * far, Math.sin(turn) * far, size, size * (0.4 + random.nextDouble() * 3)));
			turn += Math.PI * (0.6 + random.nextDouble() * 0.7);
		}
		return out;
	}

	private static Pillar pillar(SplittableRandom random, double x, double z, double radius, double top) {
		return new Pillar(x, z, radius, top, (random.nextDouble() - 0.5) * 0.5, (random.nextDouble() - 0.5) * 0.5, 0.8 + random.nextDouble() * 0.45);
	}

	private static boolean solid(List<Pillar> pillars, long seed, int x, int y, int z, int sea) {
		double up = y + 0.5 - sea;
		for (Pillar p : pillars) {
			double dx = x - p.x, dz = (z - p.z) / p.squash, far = Math.sqrt(dx * dx + dz * dz);
			if (far > p.radius * 1.9 + 2) {
				continue;
			}
			double top = p.top + p.tiltX * dx + p.tiltZ * dz + 0.8 * RockGrower.noise(seed + 1, x / 4.5, 0, z / 4.5);
			if (up > top) {
				continue;
			}
			// Nearly upright over the water, a notch where the waves work, and a slope of debris under it.
			double wide = p.radius * (1 - 0.24 * Math.max(0, up) / Math.max(1, p.top));
			wide -= Math.min(1, p.radius * 0.17) * Math.exp(-(up - 0.6) * (up - 0.6) / 3);
			wide += Math.min(p.radius * 0.6, Math.max(0, -up - 2) * 0.2);
			wide -= Math.max(0, 1.2 - (top - up)) * 0.5;
			// Upright cracks and buttresses, then layers that stick out a little.
			wide += p.radius * 0.34 * RockGrower.noise(seed + 2, x / 3.4, y / 24.0, z / 3.4);
			wide += 0.55 * RockGrower.noise(seed + 3, 0, (y + x * 0.12) / 2.4, 0);
			if (far < wide) {
				return true;
			}
		}
		return false;
	}

	private static String block(boolean[] full, List<Pillar> pillars, long seed, int w, int h, int x, int y, int z, int sea) {
		int over = 0;
		while (over < 3 && y + over + 1 < h && full[((y + over + 1) * w + z) * w + x]) {
			over++;
		}
		int up = y - sea;
		if (up >= 3 && over < 3 && onTop(pillars, x - REACH, up + over, z - REACH)) {
			if (over == 0) {
				return "grass_block";
			}
			// Soil under the grass, but bare rock where the cliff shows.
			if (x > 0 && z > 0 && x < w - 1 && z < w - 1 && full[(y * w + z) * w + x - 1] && full[(y * w + z) * w + x + 1]
					&& full[(y * w + z - 1) * w + x] && full[(y * w + z + 1) * w + x]) {
				return "dirt";
			}
		}
		int px = x - REACH, pz = z - REACH;
		if (up >= -1 && up <= 1 && RockGrower.noise(seed + 4, px / 2.6, up / 2.0, pz / 2.6) > 0.05) {
			return up == 1 ? "tuff" : "mossy_cobblestone";
		}
		// Layers a few blocks thick, gently tilted.
		double level = up + px * 0.12 + 1.2 * RockGrower.noise(seed + 5, px / 9.0, 0, pz / 9.0);
		double pick = 0.5 + 0.5 * RockGrower.noise(seed + 6, 0, level / 2.6, 0);
		return STONES[(int) Math.min(STONES.length - 1, pick * STONES.length)];
	}

	/** Whether a spot is the top of its pillar and not a ledge further down. */
	private static boolean onTop(List<Pillar> pillars, int x, int up, int z) {
		for (Pillar p : pillars) {
			double dx = x - p.x, dz = (z - p.z) / p.squash;
			if (dx * dx + dz * dz < p.radius * p.radius * 1.7 && up > p.top + p.tiltX * dx + p.tiltZ * dz - 3.2) {
				return true;
			}
		}
		return false;
	}
}
