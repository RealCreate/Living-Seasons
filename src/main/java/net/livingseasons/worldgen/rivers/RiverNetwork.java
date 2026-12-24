package net.livingseasons.worldgen.rivers;

import net.livingseasons.worldgen.nether.NetherNoise;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rivers of one world. Land is covered with a loose grid of spots. From every spot water runs to a neighbour that is
 * nearer to the sea, so all rivers end in the sea, and those that meet go on together as a wider one. Only some spots far
 * from the sea have a spring; those without a way to the sea have none.
 *
 * <p>Everything follows from the seed and the shape of the continents, so any chunk can ask about any place.
 */
public final class RiverNetwork {
	/** How far inland a place is, in the units of vanilla's continents: the sea ends at about -0.19. */
	public interface Continents {
		double at(int x, int z);
	}

	/** Rivers end here, in open water. */
	private static final double SEA = -0.27;
	/** Springs are at least this far inland. */
	private static final double SPRING = 0.02;
	/** The longest way from a spring to the sea, in spots. */
	private static final int LONGEST = 44;
	/** And the furthest that it leads along either axis. */
	private static final int FURTHEST = 40;
	/** How many spots away the next one can be, where all neighbours lie further from the sea. */
	private static final int JUMP = 3;
	private static final int TILE = 1024;
	/** How far bends move a river sideways, in blocks. */
	private static final int BEND = 240;

	/** A place that water can run through. */
	private record Spot(int i, int j, double x, double z) {
	}

	/** A short straight piece of a river, with half its width at both ends. */
	private record Piece(double x, double z, double dx, double dz, double from, double to) {
	}

	private final long seed;
	private final double spacing, reach, width, springs;
	private final Continents continents;
	private final Map<Long, Double> inland = new ConcurrentHashMap<>();
	private final Map<Long, Long> next = new ConcurrentHashMap<>();
	private final Map<Long, Piece[]> tiles = new ConcurrentHashMap<>();

	/**
	 * @param spacing blocks between two spots
	 * @param reach how wide a river's valley is: from the bank to where it ends
	 * @param width 1 is a normal width
	 * @param springs the share of spots inland that have one
	 */
	public RiverNetwork(long seed, double spacing, double reach, double width, double springs, Continents continents) {
		this.seed = seed;
		this.spacing = spacing;
		this.reach = reach;
		this.width = width;
		this.springs = springs;
		this.continents = continents;
	}

	/**
	 * How far up its valley a place is: 0 in the river, 0.05 at its bank, then growing to 1 at the end of the valley. More
	 * than that where no river is near.
	 */
	public double valley(int x, int z) {
		Piece[] pieces = tile(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE));
		if (pieces.length == 0) {
			return 2;
		}
		// Bends: large ones, and smaller ones on top.
		double px = x + 170 * NetherNoise.at(seed + 1, x / 700.0, z / 700.0) + 60 * NetherNoise.at(seed + 2, x / 210.0, z / 210.0);
		double pz = z + 170 * NetherNoise.at(seed + 3, x / 700.0, z / 700.0) + 60 * NetherNoise.at(seed + 4, x / 210.0, z / 210.0);
		double best = 2;
		for (Piece p : pieces) {
			double ax = px - p.x, az = pz - p.z;
			double t = Math.clamp((ax * p.dx + az * p.dz) / (p.dx * p.dx + p.dz * p.dz), 0, 1);
			double away = ax - t * p.dx, off = az - t * p.dz, half = p.from + t * (p.to - p.from);
			double limit = half + best * reach;
			double square = away * away + off * off;
			if (square < limit * limit) {
				double d = Math.sqrt(square);
				best = Math.min(best, d < half ? 0.05 * Math.pow(d / half, 3) : 0.05 + (d - half) / reach);
			}
		}
		return best;
	}

	private Piece[] tile(int tx, int tz) {
		long key = key(tx, tz);
		Piece[] pieces = tiles.get(key);
		if (pieces == null) {
			pieces = trace(tx, tz);
			tiles.put(key, pieces);
		}
		return pieces;
	}

	/** All rivers that can matter inside one tile. */
	private Piece[] trace(int tx, int tz) {
		double near = reach + BEND + 40, minX = tx * TILE - near, minZ = tz * TILE - near, maxX = (tx + 1) * TILE + near, maxZ = (tz + 1) * TILE + near;
		// Count the springs above every spot. Each spring that can get here is in this square.
		int far = FURTHEST;
		int i0 = (int) Math.floor(minX / spacing) - far, i1 = (int) Math.ceil(maxX / spacing) + far;
		int j0 = (int) Math.floor(minZ / spacing) - far, j1 = (int) Math.ceil(maxZ / spacing) + far;
		Map<Long, Integer> water = new HashMap<>();
		List<Long> way = new ArrayList<>();
		for (int i = i0; i <= i1; i++) {
			for (int j = j0; j <= j1; j++) {
				if (NetherNoise.roll(seed + 5, i, j) >= springs || inland(i, j) < SPRING) {
					continue;
				}
				way.clear();
				long at = key(i, j);
				boolean sea = false;
				Set<Long> been = new HashSet<>();
				while (way.size() < LONGEST && Math.max(Math.abs((int) (at >> 32) - i), Math.abs((int) at - j)) <= FURTHEST && been.add(at)) {
					way.add(at);
					long to = next(at);
					if (to == at) {
						sea = inland((int) (at >> 32), (int) at) < SEA;
						break;
					}
					at = to;
				}
				if (sea) {
					way.forEach(s -> water.merge(s, 1, Integer::sum));
				}
			}
		}
		List<Piece> pieces = new ArrayList<>();
		for (Map.Entry<Long, Integer> entry : water.entrySet()) {
			long at = entry.getKey(), to = next(at);
			if (to == at) {
				continue;
			}
			Spot a = spot(at), b = spot(to);
			double mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2, half = half(entry.getValue());
			long after = next(to);
			// From the middle of this stretch, round the next spot, to the middle of the stretch after it. So rivers join smoothly.
			if (after != to) {
				Spot c = spot(after);
				curve(pieces, mx, mz, b.x, b.z, (b.x + c.x) / 2, (b.z + c.z) / 2, half, half(water.get(to)));
			} else {
				curve(pieces, mx, mz, (mx + b.x) / 2, (mz + b.z) / 2, b.x, b.z, half, half * 1.5);
			}
			if (isSource(at, water)) {
				curve(pieces, a.x, a.z, (a.x + mx) / 2, (a.z + mz) / 2, mx, mz, 3 * width, half);
			}
		}
		pieces.removeIf(p -> Math.max(p.x, p.x + p.dx) < minX || Math.min(p.x, p.x + p.dx) > maxX || Math.max(p.z, p.z + p.dz) < minZ
				|| Math.min(p.z, p.z + p.dz) > maxZ);
		return pieces.toArray(Piece[]::new);
	}

	/** Whether no other river runs into this spot. */
	private boolean isSource(long at, Map<Long, Integer> water) {
		int i = (int) (at >> 32), j = (int) at;
		for (int di = -JUMP; di <= JUMP; di++) {
			for (int dj = -JUMP; dj <= JUMP; dj++) {
				long other = key(i + di, j + dj);
				if (other != at && water.containsKey(other) && next(other) == at) {
					return false;
				}
			}
		}
		return true;
	}

	private double half(int springs) {
		return width * Math.min(44, 9 + 9 * Math.sqrt(springs));
	}

	private static void curve(List<Piece> out, double ax, double az, double bx, double bz, double cx, double cz, double from, double to) {
		int n = 8;
		double x = ax, z = az;
		for (int k = 1; k <= n; k++) {
			double t = (double) k / n, u = 1 - t;
			double nx = u * u * ax + 2 * u * t * bx + t * t * cx, nz = u * u * az + 2 * u * t * bz + t * t * cz;
			if (Math.abs(nx - x) + Math.abs(nz - z) > 1e-6) {
				out.add(new Piece(x, z, nx - x, nz - z, from + (to - from) * (k - 1) / n, from + (to - from) * t));
				x = nx;
				z = nz;
			}
		}
	}

	private static long key(int i, int j) {
		return (long) i << 32 | j & 0xffffffffL;
	}

	private Spot spot(long key) {
		int i = (int) (key >> 32), j = (int) key;
		return new Spot(i, j, (i + 0.02 + 0.96 * NetherNoise.roll(seed + 6, i, j)) * spacing, (j + 0.02 + 0.96 * NetherNoise.roll(seed + 7, i, j)) * spacing);
	}

	private double inland(int i, int j) {
		return inland.computeIfAbsent(key(i, j), k -> {
			Spot s = spot(k);
			return continents.at((int) s.x, (int) s.z);
		});
	}

	/** Where water goes from a spot: the neighbour nearest to the sea, or the closest spot further away that is nearer to it. Itself where it ends. */
	private long next(long at) {
		Long known = next.get(at);
		if (known != null) {
			return known;
		}
		int i = (int) (at >> 32), j = (int) at;
		double here = inland(i, j);
		long to = at;
		if (here >= SEA) {
			for (int ring = 1; ring <= JUMP && to == at; ring++) {
				double lowest = here;
				for (int di = -ring; di <= ring; di++) {
					for (int dj = -ring; dj <= ring; dj++) {
						if (Math.max(Math.abs(di), Math.abs(dj)) == ring) {
							double there = inland(i + di, j + dj);
							if (there < lowest) {
								lowest = there;
								to = key(i + di, j + dj);
							}
						}
					}
				}
			}
		}
		next.put(at, to);
		return to;
	}
}
