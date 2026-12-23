package net.livingseasons.worldgen;

/** The generator's terrain density at a single block: above zero is solid ground, zero and below is air or water. */
@FunctionalInterface
public interface TerrainDensity {
	/** Terrain noise is worked out on layers this far apart. */
	int CELL = 8;
	/** The search for the ground starts this far above a height nearby. */
	int SEARCH = 32;

	double at(int x, int y, int z);

	/**
	 * The highest solid block of a column, without generating it. Much faster than asking the generator, and exact to about a block.
	 *
	 * @param near   a height nearby, or the world's top to search from the sky down
	 * @param bottom lowest and highest block of the world
	 */
	default int ground(int x, int z, int near, int bottom, int top) {
		// Terrain noise is worked out on the corners of 4 by 8 blocks and blended in between: stay on those corners.
		int cx = x & ~3;
		int cz = z & ~3;
		int y = Math.min(near + SEARCH, top) - bottom & ~(CELL - 1);
		double above = at(cx, bottom + y, cz);
		if (above > 0) {
			// Higher than expected: climb out into the air.
			double below = above;
			while (above > 0 && bottom + y + CELL <= top) {
				below = above;
				y += CELL;
				above = at(cx, bottom + y, cz);
			}
			return above > 0 ? top : surface(bottom + y - CELL, below, above);
		}
		while (y >= CELL) {
			y -= CELL;
			double below = at(cx, bottom + y, cz);
			if (below > 0) {
				return surface(bottom + y, below, above);
			}
			above = below;
		}
		return bottom;
	}

	private static int surface(int y, double below, double above) {
		return y + (int) (CELL * below / (below - above));
	}
}
