package net.livingseasons.worldgen.volcano;

import net.livingseasons.worldgen.WorldSettings;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;

/** Where the volcanoes of one world stand: at most one in each square of land, where there is room for its whole cone. */
public final class Volcanoes {
	/** Far enough apart that a cone never leaves its square. */
	private static final int SQUARE = 2600, EDGE = (int) (Volcano.LARGEST * Volcano.REACH) + 8;
	/** Nobody should start the game on one. */
	private static final int FROM_START = 700;

	/** The land without volcanoes, read at any spot. */
	public interface Land {
		/** Height in blocks, how far from the middle of a valley (0 to 1) and how far inland. */
		double[] at(int x, int z);
	}

	private final long seed;
	private final double chance;
	private final Land land;
	private final Map<Long, Optional<Volcano>> found = new ConcurrentHashMap<>();

	public Volcanoes(long seed, double chance, Land land) {
		this.seed = seed;
		this.chance = chance;
		this.land = land;
	}

	/** How common volcanoes are in the world that is loading; 0 is none, as in every world made before they existed. */
	public static double chance() {
		return WorldSettings.active().volcanoes;
	}

	/** The volcano whose square this is in, if there is one. It may be too far away to matter. */
	public @Nullable Volcano near(int x, int z) {
		int sx = Math.floorDiv(x, SQUARE), sz = Math.floorDiv(z, SQUARE);
		long key = (long) sx << 32 | sz & 0xffffffffL;
		Optional<Volcano> volcano = found.get(key);
		if (volcano == null) {
			volcano = Optional.ofNullable(place(sx, sz));
			found.put(key, volcano);
		}
		return volcano.orElse(null);
	}

	/** Whether any part of a volcano can be inside this rectangle, corners included. */
	public boolean reach(int minX, int minZ, int maxX, int maxZ) {
		for (int sx = Math.floorDiv(minX, SQUARE); sx <= Math.floorDiv(maxX, SQUARE); sx++) {
			for (int sz = Math.floorDiv(minZ, SQUARE); sz <= Math.floorDiv(maxZ, SQUARE); sz++) {
				Volcano v = near(sx * SQUARE, sz * SQUARE);
				if (v != null && v.x + EDGE >= minX && v.x - EDGE <= maxX && v.z + EDGE >= minZ && v.z - EDGE <= maxZ) {
					return true;
				}
			}
		}
		return false;
	}

	private @Nullable Volcano place(int sx, int sz) {
		SplittableRandom random = new SplittableRandom(seed ^ sx * 0x9E3779B97F4A7C15L ^ sz * 0xC2B2AE3D27D4EB4FL);
		double onLand = random.nextDouble(), inSea = random.nextDouble();
		for (int i = 0; i < 14; i++) {
			int x = sx * SQUARE + EDGE + random.nextInt(SQUARE - 2 * EDGE), z = sz * SQUARE + EDGE + random.nextInt(SQUARE - 2 * EDGE);
			if ((long) x * x + (long) z * z < (long) FROM_START * FROM_START) {
				continue;
			}
			double[] here = land.at(x, z);
			boolean sea = here[2] < -0.24;
			if (sea ? inSea < 0.45 * chance && open(x, z) : onLand < 0.8 * chance && room(x, z, here)) {
				return new Volcano(x, z, random.nextLong(), Math.clamp(here[0], 30, 120));
			}
		}
		return null;
	}

	/** Fairly level land without a river where the upper half of the cone will stand. */
	private boolean room(int x, int z, double[] here) {
		if (here[2] < -0.1 || here[0] < 64 || here[0] > 125 || here[1] < 0.26) {
			return false;
		}
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			double[] near = at(x, z, a, 0.5), edge = at(x, z, a, 0.95);
			if (near[1] < 0.15 || near[0] < 62 || near[0] > here[0] + 35 || edge[0] > here[0] + 60) {
				return false;
			}
		}
		return true;
	}

	/** Open sea all around. */
	private boolean open(int x, int z) {
		for (int i = 0; i < 8; i++) {
			if (at(x, z, i * Math.PI / 4, 1.1)[0] > 58) {
				return false;
			}
		}
		return true;
	}

	private double[] at(int x, int z, double angle, double part) {
		double far = Volcano.LARGEST * part;
		return land.at(x + (int) (Math.cos(angle) * far), z + (int) (Math.sin(angle) * far));
	}
}
