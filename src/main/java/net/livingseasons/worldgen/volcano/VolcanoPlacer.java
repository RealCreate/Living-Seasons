package net.livingseasons.worldgen.volcano;

import net.livingseasons.carving.FireOpal;
import net.livingseasons.worldgen.LivingWorlds;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.livingseasons.worldgen.rocks.RockGrower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The ground of a volcano: dark rock with red cinders at the top, black sand further down, streams of lava and the lake in
 * the crater. Works on one chunk at a time and only looks at the shape, so neighbouring chunks always fit.
 */
public final class VolcanoPlacer {
	/** Biomes O' Plenty has real black sand; without it, black concrete powder looks and falls the same. */
	private static final BlockState SAND = BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("biomesoplenty", "black_sand"))
			.orElse(Blocks.CONCRETE_POWDER.black()).defaultBlockState();

	private VolcanoPlacer() {
	}

	public static boolean place(WorldGenLevel level, Volcanoes volcanoes, BlockPos origin) {
		int cx = origin.getX() & ~15, cz = origin.getZ() & ~15;
		if (!volcanoes.reach(cx, cz, cx + 15, cz + 15)) {
			return false;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = cx; x < cx + 16; x++) {
			for (int z = cz; z < cz + 16; z++) {
				Volcano volcano = volcanoes.near(x, z);
				if (volcano != null) {
					column(level, volcano, x, z, p);
				}
			}
		}
		return true;
	}

	private static void column(WorldGenLevel level, Volcano v, int x, int z, BlockPos.MutableBlockPos p) {
		int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
		if (v.zone(x, z, LivingWorlds.natural(top + 1)) != Volcano.Zone.CONE) {
			return;
		}
		int lake = (int) Math.round(LivingWorlds.scaled(v.lake()));
		boolean crater = v.inCrater(x, z);
		if (crater && top < lake) {
			for (int y = lake; y > top; y--) {
				level.setBlock(p.set(x, y, z), Blocks.LAVA.defaultBlockState(), 2);
			}
		}
		// A steep side shows more than the top layer.
		int low = top;
		for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			low = Math.min(low, level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x + d[0], z + d[1]) - 1);
		}
		int deep = Math.min(16, top - low + 4);
		double bed = v.stream(x, z, 0), bank = v.stream(x, z, 1.8);
		for (int i = 0; i < deep; i++) {
			int y = top - i;
			BlockState there = level.getBlockState(p.set(x, y, z));
			BlockState now;
			if (there.isAir() || !there.getFluidState().isEmpty()) {
				// No cave may open under the lava.
				if (!crater && bed <= 0) {
					continue;
				}
				now = Blocks.BLACKSTONE.defaultBlockState();
			} else if (!WorldgenBlocks.isNatural(there) && !there.is(BlockTags.DIRT) && !there.is(SAND.getBlock()) && !there.is(Blocks.BLACKSTONE)
					&& !there.is(Blocks.SMOOTH_BASALT)) {
				continue;
			} else if (crater) {
				now = i == 0 && y < lake && v.hasOpal(x, z) ? FireOpal.ORE.defaultBlockState() : craterWall(v, x, y, z, lake);
			} else if (bed > 0) {
				now = i == 0 ? Blocks.LAVA.defaultBlockState() : i == 1 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
			} else if (bank > 0 && noise(v, 20, x, y, z, 2.2) > -0.25) {
				now = (noise(v, 21, x, y, z, 1.6) > 0.25 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState();
			} else {
				now = slope(v, x, y, z, i, top - low);
			}
			level.setBlock(p, now, 2);
		}
	}

	private static BlockState craterWall(Volcano v, int x, int y, int z, int lake) {
		double n = noise(v, 22, x, y, z, 3);
		if (y <= lake) {
			return (n > 0.2 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState();
		}
		// Glowing cracks climb a little way up from the lava, bands of old eruptions above them.
		if (n > 0.3 + (y - lake) * 0.05) {
			return Blocks.MAGMA_BLOCK.defaultBlockState();
		}
		double band = RockGrower.noise(v.seed() + 23, 0, y / 3.0 + 0.6 * noise(v, 24, x, 0, z, 9), 0);
		return (band > 0.35 ? Blocks.TUFF : band > 0 ? Blocks.SMOOTH_BASALT : band > -0.4 ? Blocks.BLACKSTONE : Blocks.DEEPSLATE).defaultBlockState();
	}

	/** Cinders and rock at the top, more and more black sand towards the foot. */
	private static BlockState slope(Volcano v, int x, int y, int z, int under, int steep) {
		double t = v.part(x, z), big = noise(v, 25, x, y, z, 22), small = noise(v, 26, x, y, z, 5);
		double sand = (t - 0.68) * 2.4 + 1.1 * big + 0.4 * small - Math.max(0, steep - 1) * 0.5;
		if (sand > 0) {
			return under < 3 ? SAND : Blocks.BLACKSTONE.defaultBlockState();
		}
		double cinder = (0.26 - t) * 6 + 0.9 * big + 0.7 * small;
		if (cinder > 0.45) {
			return (small > 0.3 ? Blocks.GRANITE : small > -0.05 ? Blocks.TERRACOTTA : small > -0.35 ? Blocks.TUFF : Blocks.SMOOTH_BASALT).defaultBlockState();
		}
		double rock = 0.6 * small + 0.6 * noise(v, 27, x, y * 2, z, 11);
		return (rock > 0.28 ? Blocks.TUFF : rock > 0 ? Blocks.SMOOTH_BASALT : rock > -0.3 ? Blocks.BLACKSTONE : Blocks.DEEPSLATE).defaultBlockState();
	}

	private static double noise(Volcano v, int salt, int x, int y, int z, double size) {
		return RockGrower.noise(v.seed() + salt, x / size, y / size, z / size);
	}
}
