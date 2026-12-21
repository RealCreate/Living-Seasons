package net.livingseasons.world;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.season.SeasonData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Seasonal events that belong to one kind of biome: the desert bloom, savanna water holes, jungle
 * monsoon mud, mushrooms in wet forests, a rare dusting of snow on the badlands.
 * Runs inside the same per-column surface tick as snow and ice, so it costs nothing extra to schedule.
 */
public final class BiomeEvents {
	private BiomeEvents() {
	}

	public static void tick(ServerLevel level, SeasonData data, int x, int z, BlockPos top, BlockState belowState,
		Holder<Biome> biome, boolean raining, RandomSource random) {
		if (!SeasonsConfig.INSTANCE.biomeEvents) {
			return;
		}
		Season season = SeasonClock.season();
		BlockPos below = top.below();

		if (biome.is(ConventionalBiomeTags.IS_DESERT)) {
			desert(level, top, below, belowState, season, raining, random);
		} else if (biome.is(ConventionalBiomeTags.IS_SAVANNA)) {
			savanna(level, top, below, belowState, season, raining, random);
		} else if (biome.is(ConventionalBiomeTags.IS_BADLANDS)) {
			badlands(level, top, season, raining, random);
		}

		if (biome.is(ConventionalBiomeTags.IS_JUNGLE) || biome.is(ConventionalBiomeTags.IS_SWAMP)) {
			monsoon(level, data, top, below, belowState, biome, season, raining, random);
		}

		if ((season == Season.FALL || season == Season.SPRING) && raining
			&& (biome.is(ConventionalBiomeTags.IS_FOREST) || biome.is(ConventionalBiomeTags.IS_TAIGA)
				|| biome.is(ConventionalBiomeTags.IS_DARK_FOREST))) {
			mushrooms(level, x, z, random);
		}
	}

	/** Spring rain makes the desert bloom: cacti flower for a short while, then summer burns it off. */
	private static void desert(ServerLevel level, BlockPos top, BlockPos below, BlockState belowState, Season season, boolean raining,
		RandomSource random) {
		BlockState topState = level.getBlockState(top);
		if (season == Season.SPRING && raining) {
			if (belowState.is(Blocks.CACTUS) && topState.isAir() && random.nextInt(3) == 0) {
				level.setBlockAndUpdate(top, Blocks.CACTUS_FLOWER.defaultBlockState());
			} else if (belowState.is(BlockTags.SAND) && topState.isAir() && random.nextInt(14) == 0
				&& Blocks.SHORT_DRY_GRASS.defaultBlockState().canSurvive(level, top)) {
				level.setBlockAndUpdate(top, Blocks.SHORT_DRY_GRASS.defaultBlockState());
			}
		} else if (season == Season.SUMMER && SeasonClock.summerDryness() > 0.4f) {
			// The heat dries the bloom back up.
			BlockPos above = top;
			if (topState.is(Blocks.CACTUS_FLOWER) && random.nextInt(4) == 0) {
				level.setBlockAndUpdate(above, Blocks.AIR.defaultBlockState());
			}
		}
	}

	/** The wet season refills the water holes that the dry season emptied. */
	private static void savanna(ServerLevel level, BlockPos top, BlockPos below, BlockState belowState, Season season, boolean raining,
		RandomSource random) {
		if ((season == Season.WINTER || season == Season.SPRING) && raining && random.nextInt(12) == 0
			&& (belowState.is(Blocks.GRASS_BLOCK) || belowState.is(Blocks.DIRT) || belowState.is(Blocks.COARSE_DIRT))
			&& level.getBlockState(top).isAir() && isHollow(level, below)) {
			level.setBlockAndUpdate(below, Blocks.WATER.defaultBlockState());
		}
	}

	/** A low spot that water can't run out of: higher ground on at least three sides, lower on none. */
	private static boolean isHollow(ServerLevel level, BlockPos ground) {
		int higher = 0;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ground.getX() + d.getStepX(), ground.getZ() + d.getStepZ());
			if (h <= ground.getY()) {
				return false;
			}
			if (h > ground.getY() + 1) {
				higher++;
			}
		}
		return higher >= 3;
	}

	/** Once in a while, a winter storm leaves a dusting of snow on the red rock. It doesn't last. */
	private static void badlands(ServerLevel level, BlockPos top, Season season, boolean raining, RandomSource random) {
		BlockState topState = level.getBlockState(top);
		if (season == Season.WINTER && raining) {
			if (topState.isAir() && random.nextInt(10) == 0 && SnowColumn.canHoldSnow(level, top)) {
				level.setBlockAndUpdate(top, Blocks.SNOW.defaultBlockState());
			}
		} else if (topState.is(Blocks.SNOW) && random.nextInt(3) == 0) {
			level.setBlockAndUpdate(top, Blocks.AIR.defaultBlockState());
		}
	}

	/**
	 * Summer monsoon in jungles and swamps: rivers break their banks and the ground by the water turns to
	 * mud. In the dry winter months the jungle mud dries out again.
	 */
	private static void monsoon(ServerLevel level, SeasonData data, BlockPos top, BlockPos below, BlockState belowState, Holder<Biome> biome,
		Season season, boolean raining, RandomSource random) {
		boolean wetSeason = season == Season.SUMMER || (season == Season.SPRING && SeasonClock.seasonProgress() > 0.6f);
		if (level.getBlockState(below).is(net.minecraft.tags.BlockTags.LEAVES)) {
			// Jungles are mostly canopy: the monsoon works on the forest floor under the leaves.
			top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, top);
			below = top.below();
			belowState = level.getBlockState(below);
		}
		if (wetSeason && raining) {
			if (belowState.is(Blocks.WATER) && level.getFluidState(below).isSourceOfType(Fluids.WATER)
				&& SeasonsConfig.INSTANCE.meltwaterAndFloods) {
				WaterSim.flood(level, data, below, biome, random);
			} else if ((belowState.is(Blocks.GRASS_BLOCK) || belowState.is(Blocks.DIRT) || belowState.is(Blocks.COARSE_DIRT))
				&& random.nextInt(5) == 0 && nearWater(level, below)) {
				level.setBlockAndUpdate(below, Blocks.MUD.defaultBlockState());
			}
		} else if (season == Season.WINTER && !raining && biome.is(ConventionalBiomeTags.IS_JUNGLE)
			&& belowState.is(Blocks.MUD) && random.nextInt(8) == 0) {
			level.setBlockAndUpdate(below, Blocks.DIRT.defaultBlockState());
		}
	}

	private static boolean nearWater(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				for (int dy = -1; dy <= 0; dy++) {
					p.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
					if (level.getFluidState(p).is(Fluids.WATER)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Mushrooms pop up on the shady forest floor after wet spring and fall days. */
	private static void mushrooms(ServerLevel level, int x, int z, RandomSource random) {
		if (random.nextInt(30) != 0) {
			return;
		}
		BlockPos floor = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		if (!level.getBlockState(floor).isAir()) {
			return;
		}
		BlockState mushroom = (random.nextInt(3) == 0 ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).defaultBlockState();
		if (mushroom.canSurvive(level, floor)) {
			level.setBlock(floor, mushroom, Block.UPDATE_ALL);
		}
	}
}
