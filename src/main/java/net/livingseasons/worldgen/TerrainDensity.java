package net.livingseasons.worldgen;

/** The generator's terrain density at a single block: above zero is solid ground, zero and below is air or water. */
@FunctionalInterface
public interface TerrainDensity {
	double at(int x, int y, int z);
}
