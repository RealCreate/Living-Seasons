package net.livingseasons.worldgen.nether;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static net.livingseasons.worldgen.nether.NetherNoise.blend;
import static net.livingseasons.worldgen.nether.NetherNoise.step;
import static net.livingseasons.worldgen.nether.NetherNoise.sum;

/**
 * The shape of our Nether: climate, lava lakes and rivers, plateaus, great halls and the pillars between floor and ceiling.
 * Only arithmetic on the seed, so chunks, decorations and tests can ask about any place without making it.
 *
 * <p>The land lies between bedrock at 0 and at 127 as always, and nothing here reaches the free space above the roof.
 * Once released, every number in here is frozen: a change would tear the land at the edge of what is explored.
 */
public final class NetherLand {
	public static final int LAVA = 32, ROOF = 127;
	/** Distance in blocks between the spots where the density is worked out. */
	public static final int CELL = 4, LAYERS = ROOF / CELL + 2;
	/** How many blocks of distance to the open one unit of density stands for. */
	private static final double SOFT = 13;
	private static final int PILLARS = 76, SPIKES = 26;
	/** Fortresses reach up to 116 blocks from their middle. */
	private static final int FORT_ROOM = 82, FORT_EDGE = 142;
	/** How far the shore of a fortress's lake winds in and out. */
	private static final int FORT_WINDS = 34;

	/**
	 * What one column of land is like.
	 *
	 * @param heat     -1 cold to 1 hot
	 * @param damp     -1 dry to 1 damp
	 * @param strange  picks between two kinds of land with the same climate
	 * @param rare     picks where biomes of other mods go
	 * @param lake     1 on a lava lake, 0 on land
	 * @param river    0 in the middle of a lava river, 1 away from it
	 * @param floor    height of the ground before the rough edges
	 * @param ceiling  height of the ceiling before the rough edges
	 * @param rough    how far rock juts out, 0 to 1
	 * @param massif   1 where solid rock fills the space from floor to ceiling
	 * @param fort     1 in the middle of a fortress's place
	 */
	public record Column(int x, int z, double heat, double damp, double strange, double rare, double lake, double river, double floor, double ceiling,
			double rough, double massif, double fort) {
	}

	/** A pillar from floor to ceiling, wider at both ends. */
	private record Pillar(double x, double z, double thin, double wide) {
	}

	/** A fortress and whether a valley lies around it instead of a lake. */
	private record Place(int x, int z, boolean valley) {
	}

	private final long key;
	final NetherForts forts;
	private final Map<Long, List<Place>> places = new ConcurrentHashMap<>();
	private final Map<Long, Optional<Pillar>> pillars = new ConcurrentHashMap<>();

	private static volatile NetherLand last;

	/** @param seed the world's seed, or its lower 48 bits */
	public static NetherLand of(long seed, boolean yungsForts) {
		long low = seed & 0xFFFFFFFFFFFFL;
		NetherLand land = last;
		if (land == null || land.seed != low || land.yungsForts != yungsForts) {
			last = land = new NetherLand(low, yungsForts);
		}
		return land;
	}

	private final long seed;
	private final boolean yungsForts;

	private NetherLand(long seed, boolean yungsForts) {
		this.seed = seed;
		this.yungsForts = yungsForts;
		this.key = NetherNoise.mix(seed + 0x4E657468L);
		this.forts = new NetherForts(seed, yungsForts);
	}

	public long key() {
		return key;
	}

	// ---------------------------------------------------------------- climate

	private double heat(double x, double z) {
		return Math.clamp(1.9 * sum(key + 1, x, z, 620, 3), -1, 1);
	}

	private double damp(double x, double z) {
		return Math.clamp(1.9 * sum(key + 2, x, z, 620, 3), -1, 1);
	}

	private double wild(double x, double z) {
		return step(0.1, 0.3, sum(key + 4, x, z, 640, 3));
	}

	private List<Place> fortsAround(int x, int z) {
		int square = 128, sx = Math.floorDiv(x, square), sz = Math.floorDiv(z, square);
		return places.computeIfAbsent((long) sx << 32 | sz & 0xffffffffL, k -> forts.near(sx * square + square / 2, sz * square + square / 2, square / 2 + FORT_EDGE + 2 * FORT_WINDS).stream()
				.map(fort -> {
					// Leave a fortress in the valley or lake that is there already. Elsewhere half of them get a valley and half a lake.
					boolean lake = wild(fort.x(), fort.z()) > 0.5, valley = heat(fort.x(), fort.z()) < -0.25 && Math.abs(damp(fort.x(), fort.z())) < 0.25;
					return new Place(fort.x(), fort.z(), !lake && (valley || NetherNoise.roll(key + 5, fort.x(), fort.z()) < 0.45));
				}).toList());
	}

	public Column column(int x, int z) {
		// Borders that wind a little.
		double bx = x + 9 * NetherNoise.at(key + 6, x / 31.0, z / 31.0), bz = z + 9 * NetherNoise.at(key + 7, x / 31.0, z / 31.0);
		double heat = heat(bx, bz), damp = damp(bx, bz), strange = Math.clamp(2 * sum(key + 3, bx, bz, 520, 2), -1, 1);
		double rare = Math.clamp(2 * sum(key + 8, bx, bz, 560, 2), -1, 1), lake = wild(bx, bz), fort = 0;
		List<Place> around = fortsAround(x, z);
		double winds = around.isEmpty() ? 0 : FORT_WINDS * (NetherNoise.at(key + 9, x / 83.0, z / 83.0) + 0.4 * NetherNoise.at(key + 9, x / 29.0, z / 29.0));
		for (Place place : around) {
			double near = 1 - step(FORT_ROOM, FORT_EDGE, Math.hypot(bx - place.x, bz - place.z) + winds);
			if (near > 0) {
				fort = Math.max(fort, near);
				lake = blend(lake, place.valley ? 0 : 1, near);
				if (place.valley) {
					heat = blend(heat, -0.65, near);
					damp = blend(damp, 0, near);
					rare = blend(rare, -0.5, near);
				}
			}
		}
		double cold = step(0.12, 0.38, -heat), hot = step(0.12, 0.38, heat), dry = step(0.12, 0.38, -damp), wet = step(0.12, 0.38, damp);
		double valley = cold * (1 - wet), basalt = hot * dry, crags = hot * (1 - dry) * (1 - wet) * step(-0.12, 0.12, -strange);
		double ash = (1 - cold) * (1 - hot) * dry, frost = cold * dry * step(-0.1, 0.1, -strange);

		// Plateaus and lowlands.
		double lift = 1.7 * sum(key + 10, x, z, 410, 3), low = NetherNoise.at(key + 11, x / 47.0, z / 47.0), fine = NetherNoise.at(key + 12, x / 17.0, z / 17.0);
		double floor = 51 + 15 * lift;
		floor = blend(floor, 41 + 6 * lift, Math.max(valley - frost, 0));
		floor = blend(floor, 38 + 6 * lift, basalt);
		floor = blend(floor, 44 + 7 * lift + 3 * Math.abs(NetherNoise.at(key + 13, (x + z) / 60.0, (x - z) / 26.0)), ash);
		floor = blend(floor, 58 + 17 * lift, crags);
		floor += 3 * low * (1 - ash) + 1.2 * fine;
		double tread = 9, steps = Math.max(step(-0.05, 0.2, sum(key + 14, x, z, 480, 2)) * (1 - ash) * (1 - valley), Math.max(crags, 0.8 * frost));
		double level = Math.floor(floor / tread), part = floor / tread - level;
		floor = blend(floor, tread * (level + step(0.36, 0.64, part)) + 0.8 * fine, steps);

		// Canyons with a river of lava at the bottom.
		double winding = Math.abs(sum(key + 15, x + 14 * low, z - 14 * low, 760, 2)), width = 0.016 + 0.009 * NetherNoise.at(key + 16, x / 300.0, z / 300.0);
		double river = step(width, width + 0.06, winding);
		river = Math.max(river, fort);
		double bed = 25 + 1.5 * fine;
		if (floor > bed) {
			floor = blend(bed, floor, river);
		}

		// Lakes with a few islands.
		double islands = step(0.24, 0.42, NetherNoise.at(key + 17, x / 58.0, z / 58.0) + 0.25 * low * low) * (1 - fort);
		floor = blend(floor, Math.max(16 + 4 * low, 16 + 23 * islands + 2 * fine), lake);

		double ceiling = 107 + 9 * NetherNoise.at(key + 18, x / 210.0, z / 210.0) + 4 * NetherNoise.at(key + 19, x / 39.0, z / 39.0);
		double hall = step(0.12, 0.4, sum(key + 20, x, z, 330, 2)) * (1 - lake) * (1 - fort) * (1 - valley);
		ceiling = Math.max(ceiling - 27 * hall, floor + 25);
		ceiling = blend(ceiling, Math.max(ceiling, 113), Math.max(lake * 0.8, fort));

		// Solid rock between the halls. Rivers cut through it, and tunnels.
		double massif = step(0.2, 0.36, sum(key + 21, x, z, 350, 2)) * (1 - lake) * Math.min(1, river * 1.4) * (1 - fort) * (1 - 0.7 * valley);
		floor += 48 * massif;
		ceiling = Math.min(ceiling, 119) - 32 * massif;
		double rough = blend(0.35 + 0.65 * step(-0.1, 0.35, sum(key + 22, x, z, 300, 2)), 0.25, Math.max(Math.max(ash, 0.6 * lake), 0.7 * fort));
		return new Column(x, z, heat, damp, strange, rare, lake, river, floor, ceiling, rough, massif, fort);
	}

	// ---------------------------------------------------------------- rock

	private Optional<Pillar> pillar(int sx, int sz) {
		return pillars.computeIfAbsent((long) sx << 32 | sz & 0xffffffffL, k -> {
			long h = NetherNoise.hash(key + 30, sx, sz);
			double x = (sx + 0.15 + 0.7 * NetherNoise.roll(h, 1, 0)) * PILLARS, z = (sz + 0.15 + 0.7 * NetherNoise.roll(h, 2, 0)) * PILLARS;
			Column at = column((int) x, (int) z);
			if (NetherNoise.roll(h, 3, 0) > 0.55 || at.fort > 0.05 || at.massif > 0.2 || at.river < 0.8) {
				return Optional.empty();
			}
			double size = NetherNoise.roll(h, 4, 0), thin = 3.5 + 6.5 * size * size;
			return Optional.of(new Pillar(x, z, thin, thin + 7 + 7 * NetherNoise.roll(h, 5, 0)));
		});
	}

	/** How thick rock is here, in units of {@link #SOFT} blocks: above 0 is solid. Fills one value per layer. */
	public void densities(Column c, double[] out) {
		int x = c.x, z = c.z;
		Pillar[] close = new Pillar[9];
		int count = 0, sx = Math.floorDiv(x, PILLARS), sz = Math.floorDiv(z, PILLARS);
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				Pillar p = pillar(sx + i, sz + j).orElse(null);
				if (p != null && Math.hypot(p.x - x, p.z - z) < p.wide + 8) {
					close[count++] = p;
				}
			}
		}
		// Rock hanging from the ceiling, like teeth.
		double hang = 0;
		int hx = Math.floorDiv(x, SPIKES), hz = Math.floorDiv(z, SPIKES);
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				long h = NetherNoise.hash(key + 31, hx + i, hz + j);
				if (NetherNoise.roll(h, 1, 0) < 0.42) {
					double away = Math.hypot((hx + i + NetherNoise.roll(h, 2, 0)) * SPIKES - x, (hz + j + NetherNoise.roll(h, 3, 0)) * SPIKES - z);
					double wide = 6 + 7 * NetherNoise.roll(h, 4, 0), t = 1 - away / wide;
					if (t > 0) {
						hang = Math.max(hang, t * t * (12 + 26 * NetherNoise.roll(h, 5, 0)));
					}
				}
			}
		}
		hang *= 1 - c.fort;
		double ceiling = c.ceiling - Math.min(hang, Math.max(0, c.ceiling - Math.max(c.floor, LAVA) - 14));
		// Natural bridges of rock that wind through the air.
		double line = Math.abs(sum(key + 36, x, z, 230, 2)), arch = 0, over = 0;
		if (line < 0.05 && c.fort < 0.4) {
			double some = step(0.02, 0.2, NetherNoise.at(key + 37, x / 190.0, z / 190.0)) * (1 - c.fort / 0.4);
			arch = (6.5 * Math.sqrt(1 - line / 0.05)) * some - 1;
			over = Math.max(c.floor + 21, 54 + 10 * NetherNoise.at(key + 38, x / 95.0, z / 95.0));
		}
		for (int i = 0; i < LAYERS; i++) {
			int y = i * CELL;
			double big = NetherNoise.at(key + 32, x / 74.0, y / 40.0, z / 74.0), small = NetherNoise.at(key + 33, x / 27.0, y / 17.0, z / 27.0);
			double jut = c.rough * (1.25 * big + 0.5 * small);
			double d = Math.max((c.floor - y) / SOFT, (y - ceiling) / SOFT) + jut;
			if (arch > 0) {
				d = Math.max(d, (arch - Math.abs(y - over) + 1.5 * small) / SOFT * 1.8);
			}
			for (int k = 0; k < count; k++) {
				Pillar p = close[k];
				double middle = (c.floor + c.ceiling) / 2, half = Math.max(12, (c.ceiling - c.floor) / 2), t = Math.min(1.2, Math.abs(y - middle) / half);
				double radius = p.thin + (p.wide - p.thin) * t * t * t + 2.2 * small;
				d = Math.max(d, (radius - Math.hypot(p.x - x, p.z - z)) / SOFT * 1.6);
			}
			if (c.massif > 0.05) {
				// Tunnels, so that nobody has to dig through.
				double a = NetherNoise.at(key + 34, x / 62.0, y / 34.0, z / 62.0), b = NetherNoise.at(key + 35, x / 62.0, y / 34.0, z / 62.0);
				double tunnel = (Math.hypot(a, b) - 0.17) * 5;
				if (y > LAVA + 4) {
					d = Math.min(d, tunnel);
				}
			}
			d = Math.max(d, (7 - y) / 6.0);
			d = Math.max(d, (y - 119) / 5.0);
			out[i] = Math.clamp(d, -1.4, 1.4);
		}
	}

	/** The density at any height, from the layers above and below it. */
	public static double between(double[] layers, int y) {
		int i = Math.clamp(Math.floorDiv(y, CELL), 0, LAYERS - 2);
		double t = Math.clamp(y / (double) CELL - i, 0, 1);
		return layers[i] + t * (layers[i + 1] - layers[i]);
	}

	// ---------------------------------------------------------------- the finished ground

	private static final int REMEMBERED = 4096;
	private final Map<Long, double[]> corners = new ConcurrentHashMap<>();

	private double[] corner(int x, int z) {
		if (corners.size() > REMEMBERED) {
			corners.clear();
		}
		return corners.computeIfAbsent((long) x << 32 | z & 0xffffffffL, k -> {
			double[] out = new double[LAYERS];
			densities(column(x, z), out);
			return out;
		});
	}

	/** Whether the generator puts rock here, before caves and structures. */
	public boolean solid(int x, int y, int z) {
		int x0 = Math.floorDiv(x, CELL) * CELL, z0 = Math.floorDiv(z, CELL) * CELL, i = Math.clamp(y / CELL, 0, LAYERS - 2);
		double u = (x - x0) / (double) CELL, v = (z - z0) / (double) CELL, w = y / (double) CELL - i, out = 0;
		for (int k = 0; k < 4; k++) {
			double[] c = corner(x0 + (k & 1) * CELL, z0 + (k >> 1) * CELL);
			out += ((k & 1) == 0 ? 1 - u : u) * (k >> 1 == 0 ? 1 - v : v) * (c[i] + w * (c[i + 1] - c[i]));
		}
		return out > 0;
	}

	/** Height of the highest block of ground that has at least {@code room} blocks of air above it, or -1. Lava is not ground. */
	public int ground(int x, int z, int room) {
		int open = 0, best = -1;
		for (int y = ROOF - 5; y >= LAVA - 1; y--) {
			if (solid(x, y, z)) {
				if (open >= room) {
					best = y;
				}
				open = 0;
			} else {
				open++;
			}
		}
		return best;
	}

	/** Height of the lowest block of ceiling over a spot in the open. */
	public int ceiling(int x, int y, int z) {
		while (y < ROOF - 4 && !solid(x, y, z)) {
			y++;
		}
		return y;
	}
}
