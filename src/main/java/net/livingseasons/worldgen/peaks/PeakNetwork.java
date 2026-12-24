package net.livingseasons.worldgen.peaks;

import net.livingseasons.worldgen.nether.NetherNoise;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The mountains of a world with gentle slopes. Pointed summits stand on a loose grid, each joined to its nearest higher
 * neighbour by a ridge with a saddle in it. From summits and ridges the land falls quickly at first and ever slower towards
 * the foot, so a mountain begins with wide foothills and ends in a tip.
 *
 * <p>Everything follows from the seed and the places that have mountains, so any chunk can ask about any place.
 */
public final class PeakNetwork {
	/** How mountainous a place is, 0 to 1. */
	public interface Mask {
		double at(int x, int z);
	}

	private static final int TILE = 1024;
	/** How much of its height a ridge keeps between two summits. */
	private static final double SADDLE = 0.68;
	/** How far a slope reaches at most, in feet. */
	private static final double LEAST_SPUR = 0.65;

	private record Summit(double x, double z, double height) {
	}

	private record Ridge(double x, double z, double dx, double dz, double from, double to) {
	}

	private final long seed;
	private final double spacing, foot;
	private final Mask mask;
	private final Map<Long, Summit> summits = new ConcurrentHashMap<>();
	private final Map<Long, Ridge[]> tiles = new ConcurrentHashMap<>();

	/**
	 * @param spacing blocks between two summits
	 * @param foot blocks from the highest summits to where their foothills end
	 */
	public PeakNetwork(long seed, double spacing, double foot, Mask mask) {
		this.seed = seed;
		this.spacing = spacing;
		this.foot = foot;
		this.mask = mask;
	}

	/** How high the mountains are at a place: 0 without any, about 1 on the highest summits. */
	public double height(int x, int z) {
		Ridge[] ridges = tile(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE));
		if (ridges.length == 0) {
			return 0;
		}
		// Ridges wind a little, and the slopes under them have spurs and gullies, which grow with the distance from the ridge.
		double a = spacing * 1.1, b = spacing * 0.33;
		double px = x + spacing * (0.27 * NetherNoise.at(seed + 1, x / a, z / a) + 0.07 * NetherNoise.at(seed + 2, x / b, z / b));
		double pz = z + spacing * (0.27 * NetherNoise.at(seed + 3, x / a, z / a) + 0.07 * NetherNoise.at(seed + 4, x / b, z / b));
		double spur = Math.clamp(1 + 0.5 * NetherNoise.sum(seed + 5, x, z, spacing * 0.65, 3) + 0.1 * NetherNoise.at(seed + 6, x / 170.0, z / 170.0), LEAST_SPUR, 2);
		double best = 0;
		for (Ridge r : ridges) {
			double ax = px - r.x, az = pz - r.z, square = r.dx * r.dx + r.dz * r.dz;
			double t = square == 0 ? 0 : Math.clamp((ax * r.dx + az * r.dz) / square, 0, 1);
			double saddle = SADDLE * Math.min(r.from, r.to);
			double top = saddle + (t < 0.5 ? (r.from - saddle) * Math.pow(1 - 2 * t, 1.7) : (r.to - saddle) * Math.pow(2 * t - 1, 1.7));
			double away = Math.hypot(ax - t * r.dx, az - t * r.dz) * spur, wide = foot * (0.35 + 0.65 * top);
			if (away < wide) {
				double u = 1 - away / wide, v = top * (0.66 * Math.pow(u, 2) + 0.34 * Math.pow(u, 8));
				// Rounded where two slopes meet.
				double soft = Math.min(0.06, Math.min(best, v)), h = soft <= 0 ? 0 : Math.max(0, soft - Math.abs(best - v)) / soft;
				best = Math.max(best, v) + h * h * soft / 4;
			}
		}
		return Math.min(best, 1.2);
	}

	private Ridge[] tile(int tx, int tz) {
		long key = key(tx, tz);
		Ridge[] ridges = tiles.get(key);
		if (ridges == null) {
			ridges = find(tx, tz);
			tiles.put(key, ridges);
		}
		return ridges;
	}

	private Ridge[] find(int tx, int tz) {
		double near = 1.05 * foot / LEAST_SPUR + spacing * 0.5, minX = tx * TILE - near, minZ = tz * TILE - near, maxX = (tx + 1) * TILE + near, maxZ = (tz + 1) * TILE + near;
		List<Ridge> out = new ArrayList<>();
		for (int i = (int) Math.floor(minX / spacing) - 2; i <= maxX / spacing + 2; i++) {
			for (int j = (int) Math.floor(minZ / spacing) - 2; j <= maxZ / spacing + 2; j++) {
				Summit s = summit(i, j);
				if (s.height < 0.06) {
					continue;
				}
				Summit to = s;
				double closest = Double.MAX_VALUE;
				for (int k = 0; k < 9; k++) {
					Summit other = summit(i + k / 3 - 1, j + k % 3 - 1);
					double away = Math.hypot(other.x - s.x, other.z - s.z);
					if (other.height > s.height && away < closest) {
						closest = away;
						to = other;
					}
				}
				if (Math.max(s.x, to.x) >= minX && Math.min(s.x, to.x) <= maxX && Math.max(s.z, to.z) >= minZ && Math.min(s.z, to.z) <= maxZ) {
					out.add(new Ridge(s.x, s.z, to.x - s.x, to.z - s.z, s.height, to.height));
				}
			}
		}
		return out.toArray(Ridge[]::new);
	}

	private Summit summit(int i, int j) {
		return summits.computeIfAbsent(key(i, j), k -> {
			double x = (i + 0.1 + 0.8 * NetherNoise.roll(seed + 7, i, j)) * spacing, z = (j + 0.1 + 0.8 * NetherNoise.roll(seed + 8, i, j)) * spacing;
			return new Summit(x, z, Math.clamp(mask.at((int) x, (int) z), 0, 1) * (0.42 + 0.63 * NetherNoise.roll(seed + 9, i, j)));
		});
	}

	private static long key(int i, int j) {
		return (long) i << 32 | j & 0xffffffffL;
	}
}
