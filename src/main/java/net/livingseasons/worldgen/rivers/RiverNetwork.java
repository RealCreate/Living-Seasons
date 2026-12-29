package net.livingseasons.worldgen.rivers;

import net.livingseasons.worldgen.nether.NetherNoise;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;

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

	/** How high the land would be at a place if no river cut through it, in blocks above the lowland. */
	public interface Mountains {
		double at(int x, int z);
	}

	/** Where a river runs through a mountain in a cave: the two mouths and how long it is, in blocks. */
	public record Tunnel(int x0, int z0, int x1, int z1, int length) {
		/** How far the closer mouth is. */
		public double away(int x, int z) {
			return Math.min(Math.hypot(x0 - x, z0 - z), Math.hypot(x1 - x, z1 - z));
		}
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

	/** A mountain over a river is at least this high everywhere, and somewhere this high. */
	private static final double ROOF = 18, MOUNTAIN = 36;
	/** The shortest and the longest cave of a river. In wider mountains it comes out into a gorge and goes in again. */
	private static final double SHORTEST = 90, LONGEST_CAVE = 430;
	/** How wide a valley is at most where a river goes into a mountain, like reach. */
	private static final double GORGE = 300;
	/** So many times as many springs lie in mountains as elsewhere. */
	private static final double MORE = 4;
	/** Places along a stretch of river where the mountain over it is measured. */
	private static final int LOOKS = 48;

	/** A place that water can run through. */
	private record Spot(int i, int j, double x, double z) {
	}

	/** A short straight piece of a river, with half its width at both ends. */
	private record Piece(double x, double z, double dx, double dz, double from, double to, boolean under) {
	}

	/** The rivers near a tile, under the open sky and in caves. */
	private record Tile(Piece[] open, Piece[] under, List<Tunnel> tunnels) {
	}

	/** The part of a stretch that lies in a cave, from 0 to 1 along it. */
	private record Under(double from, double to, Tunnel tunnel) {
	}

	private final long seed;
	private final double spacing, reach, width, springs;
	private final Continents continents;
	private final Map<Long, Double> high = new ConcurrentHashMap<>();
	private final Map<Long, Double> inland = new ConcurrentHashMap<>();
	private final Map<Long, Long> next = new ConcurrentHashMap<>();
	private final @Nullable Mountains mountains;
	private final Map<Long, Optional<Under>> unders = new ConcurrentHashMap<>();
	private final Map<Long, Tile> tiles = new ConcurrentHashMap<>();

	/**
	 * @param spacing blocks between two spots
	 * @param reach how wide a river's valley is: from the bank to where it ends
	 * @param width 1 is a normal width
	 * @param springs the share of spots inland that have one
	 * @param mountains what rivers go through in caves, or null if they cut through all of it
	 */
	public RiverNetwork(long seed, double spacing, double reach, double width, double springs, Continents continents, @Nullable Mountains mountains) {
		this.mountains = mountains;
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
		Tile tile = tile(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE));
		Piece[] pieces = tile.open;
		if (pieces.length == 0) {
			return 2;
		}
		double px = x + bendX(x, z), pz = z + bendZ(x, z);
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
		if (best > 0.05 && best < 2 && tile.under.length > 0 && reach > GORGE) {
			// In a wide valley a mountain would only begin far behind the mouth of a cave. So the valley gets narrow there.
			double near = nearest(tile.under, px, pz)[0] / (0.5 * reach);
			if (near < 1) {
				double narrow = Math.pow(1 - near * near, 2);
				best = Math.min(2, 0.05 + (best - 0.05) * (1 + (reach / GORGE - 1) * narrow));
			}
		}
		return best;
	}

	/** How far away the closest piece of a river is, and half its width there. */
	private static double[] nearest(Piece[] pieces, double px, double pz) {
		double best = Double.MAX_VALUE, half = 0;
		for (Piece p : pieces) {
			double ax = px - p.x, az = pz - p.z;
			double t = Math.clamp((ax * p.dx + az * p.dz) / (p.dx * p.dx + p.dz * p.dz), 0, 1);
			double d = Math.hypot(ax - t * p.dx, az - t * p.dz);
			if (d < best) {
				best = d;
				half = p.from + t * (p.to - p.from);
			}
		}
		return new double[] {best, half};
	}

	/** Bends: large ones, and smaller ones on top. */
	private double bendX(double x, double z) {
		return 170 * NetherNoise.at(seed + 1, x / 700.0, z / 700.0) + 60 * NetherNoise.at(seed + 2, x / 210.0, z / 210.0);
	}

	private double bendZ(double x, double z) {
		return 170 * NetherNoise.at(seed + 3, x / 700.0, z / 700.0) + 60 * NetherNoise.at(seed + 4, x / 210.0, z / 210.0);
	}

	/**
	 * The river that runs through a cave under a place: how far away its middle is and half its width, or null where none is within
	 * some blocks of its banks.
	 */
	public double @Nullable [] under(int x, int z, double beyond) {
		Piece[] pieces = tile(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE)).under;
		if (pieces.length == 0) {
			return null;
		}
		double[] river = nearest(pieces, x + bendX(x, z), z + bendZ(x, z));
		return river[0] > river[1] + beyond ? null : river;
	}

	/** The caves of rivers that begin within a distance. */
	public List<Tunnel> tunnels(int x, int z, int distance) {
		Set<Tunnel> found = new LinkedHashSet<>();
		for (int tx = Math.floorDiv(x - distance, TILE); tx <= Math.floorDiv(x + distance, TILE); tx++) {
			for (int tz = Math.floorDiv(z - distance, TILE); tz <= Math.floorDiv(z + distance, TILE); tz++) {
				for (Tunnel tunnel : tile(tx, tz).tunnels) {
					if (tunnel.away(x, z) <= distance) {
						found.add(tunnel);
					}
				}
			}
		}
		return List.copyOf(found);
	}

	private Tile tile(int tx, int tz) {
		long key = key(tx, tz);
		Tile tile = tiles.get(key);
		if (tile == null) {
			tile = trace(tx, tz);
			tiles.put(key, tile);
		}
		return tile;
	}

	/** All rivers that can matter inside one tile. */
	private Tile trace(int tx, int tz) {
		double near = reach + BEND + 40, minX = tx * TILE - near, minZ = tz * TILE - near, maxX = (tx + 1) * TILE + near, maxZ = (tz + 1) * TILE + near;
		// Count the springs above every spot. Each spring that can get here is in this square.
		int far = FURTHEST;
		int i0 = (int) Math.floor(minX / spacing) - far, i1 = (int) Math.ceil(maxX / spacing) + far;
		int j0 = (int) Math.floor(minZ / spacing) - far, j1 = (int) Math.ceil(maxZ / spacing) + far;
		Map<Long, Integer> water = new HashMap<>();
		List<Long> way = new ArrayList<>();
		for (int i = i0; i <= i1; i++) {
			for (int j = j0; j <= j1; j++) {
				if (!spring(i, j)) {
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
		List<Tunnel> tunnels = new ArrayList<>();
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
				Under under = null;
				// Only what can matter here: looking at the mountains takes a while.
				if (mountains != null && Math.max(mx, Math.max(b.x, c.x)) >= minX && Math.min(mx, Math.min(b.x, c.x)) <= maxX
						&& Math.max(mz, Math.max(b.z, c.z)) >= minZ && Math.min(mz, Math.min(b.z, c.z)) <= maxZ) {
					// Where another river joins, both are out in the open.
					under = under(at, new double[] {mx, mz, b.x, b.z, (b.x + c.x) / 2, (b.z + c.z) / 2}, water.get(to) > entry.getValue() ? 0.45 : 0.95);
				}
				if (under != null) {
					tunnels.add(under.tunnel);
				}
				curve(pieces, mx, mz, b.x, b.z, (b.x + c.x) / 2, (b.z + c.z) / 2, half, half(water.get(to)), under);
			} else {
				curve(pieces, mx, mz, (mx + b.x) / 2, (mz + b.z) / 2, b.x, b.z, half, half * 1.5, null);
			}
			if (isSource(at, water)) {
				curve(pieces, a.x, a.z, (a.x + mx) / 2, (a.z + mz) / 2, mx, mz, 3 * width, half, null);
			}
		}
		pieces.removeIf(p -> Math.max(p.x, p.x + p.dx) < minX || Math.min(p.x, p.x + p.dx) > maxX || Math.max(p.z, p.z + p.dz) < minZ
				|| Math.min(p.z, p.z + p.dz) > maxZ);
		return new Tile(pieces.stream().filter(p -> !p.under).toArray(Piece[]::new), pieces.stream().filter(Piece::under).toArray(Piece[]::new), List.copyOf(tunnels));
	}

	/**
	 * Where a stretch of river lies in a cave, or null if no mountain worth it stands in its way. It only depends on the stretch, so it
	 * is the same from every side.
	 *
	 * @param c the start, the bend and the end of the stretch
	 * @param last how far along the stretch a cave may go
	 */
	private @Nullable Under under(long key, double[] c, double last) {
		Optional<Under> known = unders.get(key);
		if (known == null) {
			known = Optional.ofNullable(findUnder(c, last));
			unders.put(key, known);
		}
		return known.orElse(null);
	}

	private @Nullable Under findUnder(double[] c, double last) {
		double[][] at = new double[LOOKS + 1][];
		double[] high = new double[LOOKS + 1], far = new double[LOOKS + 1];
		for (int k = 0; k <= LOOKS; k++) {
			at[k] = place(c, (double) k / LOOKS);
			far[k] = k == 0 ? 0 : far[k - 1] + Math.hypot(at[k][0] - at[k - 1][0], at[k][1] - at[k - 1][1]);
			high[k] = (double) k / LOOKS < 0.05 || (double) k / LOOKS > last ? 0 : mountains.at((int) at[k][0], (int) at[k][1]);
		}
		int from = -1, to = -1;
		for (int k = 0; k <= LOOKS; k++) {
			if (high[k] < ROOF) {
				continue;
			}
			int end = k, top = k;
			while (end < LOOKS && high[end + 1] >= ROOF) {
				end++;
				top = high[end] > high[top] ? end : top;
			}
			int begin = k;
			k = end;
			// The middle of a wide mountain, around its highest part.
			while (far[end] - far[begin] > LONGEST_CAVE) {
				if (far[top] - far[begin] > far[end] - far[top]) {
					begin++;
				} else {
					end--;
				}
			}
			if (high[top] >= MOUNTAIN && far[end] - far[begin] >= SHORTEST && (from < 0 || far[end] - far[begin] > far[to] - far[from])) {
				from = begin;
				to = end;
			}
		}
		return from < 0 ? null : new Under((double) from / LOOKS, (double) to / LOOKS,
				new Tunnel((int) at[from][0], (int) at[from][1], (int) at[to][0], (int) at[to][1], (int) (far[to] - far[from])));
	}

	/** A place along a stretch, with its bends. */
	private double[] place(double[] c, double t) {
		double u = 1 - t, px = u * u * c[0] + 2 * u * t * c[2] + t * t * c[4], pz = u * u * c[1] + 2 * u * t * c[3] + t * t * c[5], x = px, z = pz;
		// Backwards through the bends: closer with every step.
		for (int i = 0; i < 24; i++) {
			double nx = px - bendX(x, z), nz = pz - bendZ(x, z);
			x += 0.6 * (nx - x);
			z += 0.6 * (nz - z);
		}
		return new double[] {x, z};
	}

	/** Whether a river begins here. Where rivers go through mountains, more of them also begin there. */
	private boolean spring(int i, int j) {
		double roll = NetherNoise.roll(seed + 5, i, j);
		if (roll >= (mountains == null ? springs : springs * MORE) || inland(i, j) < SPRING) {
			return false;
		}
		return roll < springs || high.computeIfAbsent(key(i, j), k -> {
			double[] at = place(new double[] {spot(k).x, spot(k).z, spot(k).x, spot(k).z, spot(k).x, spot(k).z}, 0);
			return mountains.at((int) at[0], (int) at[1]);
		}) >= MOUNTAIN;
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

	private static void curve(List<Piece> out, double ax, double az, double bx, double bz, double cx, double cz, double from, double to, @Nullable Under under) {
		int n = 8;
		double[] stops = DoubleStream.concat(IntStream.rangeClosed(1, n).mapToDouble(k -> (double) k / n), under == null ? DoubleStream.empty() : DoubleStream.of(under.from, under.to))
				.sorted().distinct().toArray();
		double x = ax, z = az, before = 0;
		for (double t : stops) {
			double u = 1 - t;
			double nx = u * u * ax + 2 * u * t * bx + t * t * cx, nz = u * u * az + 2 * u * t * bz + t * t * cz;
			if (Math.abs(nx - x) + Math.abs(nz - z) > 1e-6) {
				out.add(new Piece(x, z, nx - x, nz - z, from + (to - from) * before, from + (to - from) * t, under != null && before >= under.from && t <= under.to));
				x = nx;
				z = nz;
			}
			before = t;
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
