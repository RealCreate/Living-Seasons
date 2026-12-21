package net.livingseasons.world;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.season.SeasonData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Replaces vanilla's "ice and snow" tick. Vanilla calls it for random columns of chunks near players
 * (about once per chunk per second at default settings), so this is naturally spread out and cheap.
 */
public final class SurfaceSim {
	private SurfaceSim() {
	}

	public static void tickColumn(ServerLevel level, BlockPos randomPos) {
		SeasonData data = SeasonServer.data(level);
		RandomSource random = level.getRandom();
		int updates = SeasonsConfig.INSTANCE.surfaceUpdatesPerTick;
		for (int i = 0; i < updates; i++) {
			int x = i == 0 ? randomPos.getX() : (randomPos.getX() & ~15) + random.nextInt(16);
			int z = i == 0 ? randomPos.getZ() : (randomPos.getZ() & ~15) + random.nextInt(16);
			column(level, data, x, z, random);
		}
	}

	private static void column(ServerLevel level, SeasonData data, int x, int z, RandomSource random) {
		SeasonsConfig cfg = SeasonsConfig.INSTANCE;
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
		BlockPos below = top.below();
		Holder<Biome> biomeHolder = level.getBiome(top);
		Biome biome = biomeHolder.value();
		boolean raining = level.isRaining();
		boolean freezing = Climate.isFreezing(level, top);
		BlockState belowState = level.getBlockState(below);
		boolean waterBelow = belowState.is(Blocks.WATER) && level.getFluidState(below).isSourceOfType(Fluids.WATER);
		Season season = SeasonClock.season();

		// --- Water and ice ---
		if (freezing) {
			if (waterBelow) {
				WaterSim.freeze(level, below, biomeHolder);
			}
		} else if (belowState.is(Blocks.ICE) || belowState.is(ModBlocks.THIN_ICE)) {
			WaterSim.thaw(level, below, belowState, random);
		}

		// --- Snow ---
		if (biome.hasPrecipitation()) {
			if (raining && freezing) {
				SnowSim.snowfall(level, x, z, random);
			} else if (!freezing) {
				SnowSim.melt(level, x, z, random, raining);
			}
		}

		// --- Fall leaves ---
		if (cfg.fallingLeafPiles && (season == Season.FALL || season == Season.SUMMER && SeasonClock.seasonProgress() > 0.8f)) {
			LeafSim.tick(level, x, z, random);
		}

		// --- Water through the year ---
		if (waterBelow && !freezing) {
			if (cfg.meltwaterAndFloods && season == Season.SPRING && SeasonClock.seasonProgress() < 0.55f) {
				WaterSim.flood(level, data, below, biomeHolder, random);
			} else if (cfg.pondsDryInSummer && season == Season.SUMMER && !raining && SeasonClock.summerDryness() > 0.35f
				&& Climate.temperature(level, top) > 0.5f && level.canSeeSky(top)) {
				WaterSim.evaporate(level, below, biomeHolder, random);
			}
		}

		BiomeEvents.tick(level, data, x, z, top, belowState, biomeHolder, raining, random);

		// Keep vanilla behaviour for rain/snow falling on blocks (cauldrons filling and so on).
		if (raining) {
			Biome.Precipitation precipitation = biome.getPrecipitationAt(below, level.getSeaLevel());
			if (precipitation != Biome.Precipitation.NONE) {
				belowState.getBlock().handlePrecipitation(belowState, level, below, precipitation);
			}
		}
	}
}
