package net.livingseasons.worldgen.rocks;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * A small rocky reef: one or two broad boulders that rise a few blocks out of the sea, smaller ones around them that
 * barely break the surface or stay below it, and a slope of rubble that joins them all to the sea floor.
 */
final class SeaRocks {
	/** How far a reef reaches from its middle, at most. */
	static final int REACH = 23;
	private static final int FOOT = 5, WIDE = REACH * 2 + 1, MAX_TOP = 16;
	/** Boulders of the pack that are broad enough to be the middle of a reef, as size * 100 + number. */
	private static final int[] BROAD = {3003, 3008, 3011, 3013, 3016, 3020, 3023, 4003, 4013, 4020, 2001, 2011, 2016};
	private static final int[] SMALL = {2003, 2008, 2013, 2020, 2023, 3010, 3014, 3018, 3022, 3024, 4010, 4014, 4018, 4022, 4024,
			3002, 3015, 3017, 3019, 3021, 2010, 2014, 2018};

	/** One boulder, turned and set down: its lowest corner in the reef's own grid. */
	private record Piece(BoulderShape shape, int turn, int x, int y, int z) {
		int sizeX() {
			return (turn & 1) == 0 ? shape.width() : shape.length();
		}

		int sizeZ() {
			return (turn & 1) == 0 ? shape.length() : shape.width();
		}

		boolean full(int gx, int gy, int gz) {
			int a = gx - x, b = gz - z, w = shape.width(), l = shape.length();
			return switch (turn) {
				case 0 -> shape.full(a, gy - y, b);
				case 1 -> shape.full(b, gy - y, l - 1 - a);
				case 2 -> shape.full(w - 1 - a, gy - y, l - 1 - b);
				default -> shape.full(w - 1 - b, gy - y, a);
			};
		}
	}

	private SeaRocks() {
	}

	/** @param water how far the sea's surface is above the ground */
	static RockGrower.Rock grow(long seed, int water) {
		SplittableRandom random = new SplittableRandom(seed);
		int sea = Math.max(0, Math.min(40, water)) + FOOT, h = sea + MAX_TOP;
		List<Piece> pieces = pieces(random, sea);
		boolean[] full = new boolean[WIDE * WIDE * h];
		for (Piece p : pieces) {
			for (int y = Math.max(0, p.y); y < Math.min(h, p.y + p.shape.height()); y++) {
				for (int z = Math.max(0, p.z); z < Math.min(WIDE, p.z + p.sizeZ()); z++) {
					for (int x = Math.max(0, p.x); x < Math.min(WIDE, p.x + p.sizeX()); x++) {
						if (p.full(x, y, z) && far(x, z) < REACH + 0.5) {
							full[at(x, y, z)] = true;
						}
					}
				}
			}
		}
		boolean[] rubble = rubble(full, pieces, seed, sea, h);
		dropLoose(full, h);
		boolean[] soil = soil(full, seed, sea, h);
		List<int[]> cells = new ArrayList<>();
		List<String> names = new ArrayList<>();
		int highest = 0;
		for (int y = 0; y < h; y++) {
			for (int z = 0; z < WIDE; z++) {
				for (int x = 0; x < WIDE; x++) {
					if (!full[at(x, y, z)]) {
						continue;
					}
					boolean open = y + 1 >= h || !full[at(x, y + 1, z)];
					cells.add(new int[] {x - REACH, y - FOOT, z - REACH});
					String name = soil[z * WIDE + x] && y >= sea + 2 && open ? "grass_block"
							: soil[z * WIDE + x] && y >= sea + 2 && !full[at(x, Math.min(h - 1, y + 2), z)] && inside(full, x, y, z) ? "dirt"
							: rubble[at(x, y, z)] ? loose(seed, x, y, z, open) : stone(seed, x, y - sea, z, open);
					names.add(name);
					highest = Math.max(highest, y - FOOT);
					if (name.equals("grass_block") && y + 1 < h && random.nextInt(3) == 0) {
						cells.add(new int[] {x - REACH, y + 1 - FOOT, z - REACH});
						names.add(random.nextInt(6) == 0 ? "fern" : "short_grass");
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

	private static List<Piece> pieces(SplittableRandom random, int sea) {
		List<Piece> out = new ArrayList<>();
		int broad = random.nextInt(4) == 0 ? 2 : 1;
		double turn = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < broad; i++) {
			double far = broad == 1 ? random.nextDouble() * 3 : 7;
			out.add(piece(random, BROAD[random.nextInt(BROAD.length)], turn + i * Math.PI, far, sea, sea + (i == 0 ? 4 : 2) + random.nextInt(4)));
		}
		int small = 4 + random.nextInt(5);
		for (int i = 0; i < small; i++) {
			// The further out, the lower.
			double far = 9 + random.nextDouble() * 9;
			out.add(piece(random, SMALL[random.nextInt(SMALL.length)], turn + i * 2.4 + random.nextDouble(), far, sea,
					sea + 5 - (int) ((far - 9) * 0.45) - random.nextInt(4)));
		}
		return out;
	}

	private static Piece piece(SplittableRandom random, int id, double angle, double far, int sea, int top) {
		BoulderShape shape = BoulderShape.of(id / 100, id % 100);
		Piece p = new Piece(shape, random.nextInt(4), 0, Math.min(top - shape.height(), sea - 4), 0);
		return new Piece(shape, p.turn, REACH + (int) Math.round(Math.cos(angle) * far) - p.sizeX() / 2, p.y,
				REACH + (int) Math.round(Math.sin(angle) * far) - p.sizeZ() / 2);
	}

	/** Fills the space under the boulders and slopes off to the sea floor around them. Stays under the surface. */
	private static boolean[] rubble(boolean[] full, List<Piece> pieces, long seed, int sea, int h) {
		boolean[] out = new boolean[full.length];
		int[] height = new int[WIDE * WIDE];
		for (int z = 0; z < WIDE; z++) {
			for (int x = 0; x < WIDE; x++) {
				double best = 0;
				for (Piece p : pieces) {
					double dx = Math.max(0, Math.max(p.x + 2 - x, x - (p.x + p.sizeX() - 3)));
					double dz = Math.max(0, Math.max(p.z + 2 - z, z - (p.z + p.sizeZ() - 3)));
					double base = Math.min(sea - 2, Math.max(FOOT + 1, p.y + p.shape.height() * 0.45));
					best = Math.max(best, base - 1.5 * Math.sqrt(dx * dx + dz * dz));
				}
				best += 2.6 * RockGrower.noise(seed + 1, x / 6.0, 0, z / 6.0) + 1.2 * RockGrower.noise(seed + 6, x / 2.4, 0, z / 2.4);
				// Down to the ground before the edge of the reef.
				best = Math.min(best, FOOT - 1 + (REACH - far(x, z) - 2 + 3 * RockGrower.noise(seed + 7, x / 7.0, 0, z / 7.0)) * 2);
				height[z * WIDE + x] = (int) Math.min(sea - 2, best);
			}
		}
		for (int z = 0; z < WIDE; z++) {
			for (int x = 0; x < WIDE; x++) {
				for (int y = 0; y < Math.min(h, height[z * WIDE + x]); y++) {
					if (!full[at(x, y, z)]) {
						full[at(x, y, z)] = true;
						out[at(x, y, z)] = true;
					}
				}
			}
		}
		return out;
	}

	/** Removes everything that is not joined to the ground, so nothing hangs in the air or in the water. */
	private static void dropLoose(boolean[] full, int h) {
		boolean[] joined = new boolean[full.length];
		int[] queue = new int[full.length];
		int count = 0, layer = WIDE * WIDE;
		for (int i = 0; i < layer; i++) {
			if (full[i]) {
				joined[i] = true;
				queue[count++] = i;
			}
		}
		for (int next = 0; next < count; next++) {
			int i = queue[next], x = i % WIDE, z = i / WIDE % WIDE, y = i / layer;
			int[] near = {x > 0 ? i - 1 : i, x < WIDE - 1 ? i + 1 : i, z > 0 ? i - WIDE : i, z < WIDE - 1 ? i + WIDE : i, y > 0 ? i - layer : i, y < h - 1 ? i + layer : i};
			for (int n : near) {
				if (full[n] && !joined[n]) {
					joined[n] = true;
					queue[count++] = n;
				}
			}
		}
		System.arraycopy(joined, 0, full, 0, full.length);
	}

	/** Columns whose top is flat and dry enough for soil. Lone ledges stay bare. */
	private static boolean[] soil(boolean[] full, long seed, int sea, int h) {
		int[] top = new int[WIDE * WIDE];
		for (int z = 0; z < WIDE; z++) {
			for (int x = 0; x < WIDE; x++) {
				int y = h - 1;
				while (y >= 0 && !full[at(x, y, z)]) {
					y--;
				}
				top[z * WIDE + x] = y;
			}
		}
		boolean[] out = new boolean[WIDE * WIDE];
		for (int z = 2; z < WIDE - 2; z++) {
			for (int x = 2; x < WIDE - 2; x++) {
				int y = top[z * WIDE + x], even = 0;
				for (int dz = -2; dz <= 2; dz++) {
					for (int dx = -2; dx <= 2; dx++) {
						if (Math.abs(top[(z + dz) * WIDE + x + dx] - y) <= 1) {
							even++;
						}
					}
				}
				out[z * WIDE + x] = y >= sea + 2 && even >= 16 + 5 * RockGrower.noise(seed + 2, x / 4.0, 0, z / 4.0);
			}
		}
		return out;
	}

	private static boolean inside(boolean[] full, int x, int y, int z) {
		return x > 0 && z > 0 && x < WIDE - 1 && z < WIDE - 1 && full[at(x - 1, y, z)] && full[at(x + 1, y, z)]
				&& full[at(x, y, z - 1)] && full[at(x, y, z + 1)];
	}

	/** Dark and mossy where the waves reach, weathered stone above, worn by the sea below. */
	private static String stone(long seed, int x, int up, int z, boolean open) {
		double patch = RockGrower.noise(seed + 3, x / 3.6, up / 2.6, z / 3.6), fine = RockGrower.noise(seed + 4, x / 1.7, up / 1.7, z / 1.7);
		if (up >= -2 && up <= 1 && patch + 0.4 * fine > (up == 1 ? 0.3 : -0.1)) {
			return open && fine > 0 ? "mossy_cobblestone" : up <= 0 ? "tuff" : "mossy_cobblestone";
		}
		if (up > 1) {
			return open && patch > 0.45 ? "moss_block" : patch < -0.35 ? "andesite" : fine > 0.6 ? "cobblestone" : "stone";
		}
		return patch < -0.3 ? "tuff" : patch > 0.4 ? "andesite" : "stone";
	}

	private static String loose(long seed, int x, int y, int z, boolean open) {
		double patch = RockGrower.noise(seed + 5, x / 3.0, y / 3.0, z / 3.0);
		return patch < -0.15 && open ? "gravel" : patch > 0.4 ? "mossy_cobblestone" : patch > 0.15 ? "cobblestone" : patch < -0.4 ? "andesite" : "stone";
	}

	private static double far(int x, int z) {
		return Math.sqrt((x - REACH) * (x - REACH) + (z - REACH) * (z - REACH));
	}

	private static int at(int x, int y, int z) {
		return (y * WIDE + z) * WIDE + x;
	}
}
