package net.livingseasons.worldgen;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** Looks up biomes straight from the generator, by quart position (block / 4). */
@FunctionalInterface
public interface BiomeLookup {
	Holder<Biome> at(int quartX, int quartY, int quartZ);
}
