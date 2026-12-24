package net.livingseasons.worldgen.relief;

import net.livingseasons.worldgen.nether.NetherNoise;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What water and frost do to a hillside. An even slope of blocks looks like a pile of layers, because every step of it runs along
 * the whole hill. This cuts gullies that run downhill and branch, leaves ribs between them, and adds rocky ledges and rough ground.
 * The hill as a whole stays as steep as it was, and flat land stays flat.
 *
 * <p>Everything follows from the seed and the land, so any chunk can ask about any place.
 */
public final class Relief {
	/** The height of the land in blocks, before this. */
	public interface Land {
		double at(int x, int z);
	}

	/** Blocks between two places where the slope of the land is measured, and how many of them a tile has. */
	private static final int GRID = 16, TILE = 16;
	/** Blocks from one gully to the next, from large ones to the small ones in their sides. */
	private static final double[] GULLIES = {340, 140, 58};
	/** How deep a gully is on a slope of 45 degrees, for each block of its width. */
	private static final double[] DEPTH = {0.13, 0.1, 0.06};
	/** Ground lower than this stays as it is, and from the second height on it changes fully. */
	public static final double LOW = 66, HIGH = 86;

	private final long seed;
	private final Land land;
	private final Map<Long, float[]> tiles = new ConcurrentHashMap<>();

	public Relief(long seed, Land land) {
		this.seed = seed;
		this.land = land;
	}

	/**
	 * How many blocks higher or lower the ground is at a place.
	 *
	 * @param height the land there without this, in blocks
	 * @param room 0 where the ground has to stay as it is, such as next to a river, 1 where it is free
	 */
	public double at(int x, int z, double height, double room) {
		room *= NetherNoise.step(LOW, HIGH, height);
		if (room <= 0) {
			return 0;
		}
		double gx = slope(x, z, 1, 0), gz = slope(x, z, 0, 1), steep = Math.hypot(gx, gz);
		// Rolling lowland gets a little of it, a mountainside all. Walls have enough shape of their own and must not tear apart.
		double much = room * NetherNoise.step(0.04, 0.45, steep) * calm(steep);
		double out = room * (0.35 + 0.65 * NetherNoise.step(0.05, 0.3, steep)) * calm(steep)
				* (3.2 * NetherNoise.at(seed + 1, x / 37.0, z / 37.0) + 3.0 * NetherNoise.at(seed + 2, x / 17.0, z / 17.0));
		if (much <= 0) {
			return out;
		}
		// Some sides are smooth and others deeply cut.
		double cut = 0.35 + 0.95 * NetherNoise.step(-0.55, 0.6, NetherNoise.at(seed + 3, x / 610.0, z / 610.0));
		double wx = x + 22 * NetherNoise.at(seed + 4, x / 90.0, z / 90.0), wz = z + 22 * NetherNoise.at(seed + 5, x / 90.0, z / 90.0);
		for (int i = 0; i < GULLIES.length; i++) {
			double size = GULLIES[i], length = Math.hypot(gx, gz);
			if (length < 1e-4) {
				break;
			}
			// Across the slope: the gullies run the other way, downhill.
			double sx = -gz / length, sz = gx / length;
			double px = wx / size, pz = wz / size, c = 0, s = 0, all = 0;
			int ix = (int) Math.floor(px), iz = (int) Math.floor(pz);
			for (int a = -1; a <= 1; a++) {
				for (int b = -1; b <= 1; b++) {
					double dx = px - (ix + a + NetherNoise.roll(seed + 10 + i, ix + a, iz + b)), dz = pz - (iz + b + NetherNoise.roll(seed + 20 + i, ix + a, iz + b));
					double near = Math.max(0, 1 - (dx * dx + dz * dz) / 1.44);
					near *= near * near;
					double turn = 2 * Math.PI * (dx * sx + dz * sz);
					c += near * Math.cos(turn);
					s += near * Math.sin(turn);
					all += near;
				}
			}
			if (all < 1e-6) {
				continue;
			}
			double deep = DEPTH[i] * size * much * cut;
			out += deep * c / all;
			// The smaller ones run down the sides of this one.
			double tilt = -deep * 2 * Math.PI / size * s / all;
			gx += tilt * sx;
			gz += tilt * sz;
		}
		return out + much * ledges(x, z);
	}

	private static double calm(double steep) {
		return 1 - 0.65 * NetherNoise.step(1.0, 1.8, steep);
	}

	/** How many blocks higher or lower a single column is, which breaks up the long steps of an even slope. */
	public double bump(int x, int z, double height, double room) {
		room *= NetherNoise.step(LOW, HIGH, height);
		if (room <= 0) {
			return 0;
		}
		double steep = Math.hypot(slope(x, z, 1, 0), slope(x, z, 0, 1)), much = room * NetherNoise.step(0.12, 0.45, steep) * calm(steep);
		return much <= 0 ? 0 : much * (2.9 * NetherNoise.at(seed + 50, x / 9.7, z / 9.7) + 1.1 * NetherNoise.at(seed + 51, x / 4.3, z / 4.3));
	}

	/**
	 * What to add to the density of a block to move the ground by so many blocks.
	 *
	 * @param above how far the block is above the ground. Caves deeper down and the sky stay as they are.
	 */
	public static double density(double bump, double above) {
		return bump == 0 ? 0 : bump * (bump > 0 ? 0.06 : 0.1) * (1 - NetherNoise.step(12, 28, Math.abs(above)));
	}

	/** Rock steps that begin and end along the slope, so there is always a way round. */
	private double ledges(double x, double z) {
		double out = 0;
		for (int i = 0; i < 2; i++) {
			double size = i == 0 ? 170 : 75, n = NetherNoise.sum(seed + 30 + i, x, z, size, 3);
			double high = NetherNoise.step(0.05, 0.6, NetherNoise.at(seed + 40 + i, x / (size * 0.8), z / (size * 0.8)));
			out += (i == 0 ? 11 : 6) * high * (NetherNoise.step(0.0, 0.09, n) - 0.5);
		}
		return out;
	}

	/** How much the land rises per block along x or z. */
	private double slope(int x, int z, int alongX, int alongZ) {
		int ix = Math.floorDiv(x, GRID), iz = Math.floorDiv(z, GRID);
		double u = (x - ix * GRID) / (double) GRID, v = (z - iz * GRID) / (double) GRID;
		double a = rise(ix, iz, alongX, alongZ), b = rise(ix + 1, iz, alongX, alongZ), c = rise(ix, iz + 1, alongX, alongZ), d = rise(ix + 1, iz + 1, alongX, alongZ);
		return a + u * (b - a) + v * (c + u * (d - c) - a - u * (b - a));
	}

	private double rise(int ix, int iz, int alongX, int alongZ) {
		return (height(ix + alongX, iz + alongZ) - height(ix - alongX, iz - alongZ)) / (2.0 * GRID);
	}

	private float height(int ix, int iz) {
		int tx = Math.floorDiv(ix, TILE), tz = Math.floorDiv(iz, TILE);
		long key = (long) tx << 32 | tz & 0xffffffffL;
		float[] tile = tiles.get(key);
		if (tile == null) {
			tile = new float[TILE * TILE];
			for (int i = 0; i < tile.length; i++) {
				tile[i] = (float) land.at((tx * TILE + i % TILE) * GRID, (tz * TILE + i / TILE) * GRID);
			}
			tiles.put(key, tile);
		}
		return tile[ix - tx * TILE + (iz - tz * TILE) * TILE];
	}
}
