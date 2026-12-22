package net.livingseasons.world;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

/** Freezing and thawing lakes, spring floods along rivers, and small ponds drying up in summer. */
public final class WaterSim {
	private WaterSim() {
	}

	private static boolean isWaterSource(ServerLevel level, BlockPos pos) {
		FluidState f = level.getFluidState(pos);
		return f.isSourceOfType(Fluids.WATER) && level.getBlockState(pos).is(Blocks.WATER);
	}

	/** Lakes freeze from the shore inward: water only freezes next to something that isn't water. New ice starts thin. */
	public static void freeze(ServerLevel level, BlockPos water) {
		if (coldEnough(level, water) && touchesShore(level, water) && level.getBrightness(LightLayer.BLOCK, water) < 10
			&& canFreeze(level, water)) {
			level.setBlockAndUpdate(water, SeasonsConfig.INSTANCE.thinIce ? ModBlocks.THIN_ICE.defaultBlockState() : Blocks.ICE.defaultBlockState());
		}
	}

	/** Water holds its warmth, so the first snow lies on the ground before the lakes freeze. */
	public static boolean coldEnough(ServerLevel level, BlockPos water) {
		ClimateZone zone = Climate.zone(level, water);
		return Climate.temperature(level, water) < (zone == ClimateZone.TEMPERATE ? 0.05f : Climate.FREEZING);
	}

	public static boolean touchesShore(ServerLevel level, BlockPos water) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (!level.isWaterAt(water.relative(d))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether water here can freeze at all in winter. Lakes and ponds do. Salt water only freezes in the
	 * polar seas, and rivers keep flowing unless they run through really cold country.
	 */
	public static boolean canFreeze(ServerLevel level, BlockPos water) {
		if (level.dimension() != Level.OVERWORLD) {
			return true;
		}
		ClimateZone here = ClimateZone.of(level.getBiome(water).value());
		if (here == ClimateZone.RIVER) {
			return Climate.zone(level, water).riversFreeze() && !nearOpenSea(level, water);
		}
		return here == ClimateZone.POLAR || here.lakesFreeze() && !nearOpenSea(level, water);
	}

	/** Per 8x8 column: is the open sea close by? Biomes never move, so each answer is only worked out once. */
	private static final Long2BooleanOpenHashMap NEAR_SEA = new Long2BooleanOpenHashMap();

	static void clearCache() {
		NEAR_SEA.clear();
	}

	/** Bays and coasts reach into land biomes, so the sea there is still the sea. */
	private static boolean nearOpenSea(ServerLevel level, BlockPos water) {
		long key = ((long) (water.getX() >> 3) << 32) | ((water.getZ() >> 3) & 0xFFFFFFFFL);
		if (NEAR_SEA.containsKey(key)) {
			return NEAR_SEA.get(key);
		}
		if (NEAR_SEA.size() > 65536) {
			NEAR_SEA.clear();
		}
		boolean near = findOpenSea(level, new BlockPos((water.getX() & ~7) + 4, water.getY(), (water.getZ() & ~7) + 4));
		NEAR_SEA.put(key, near);
		return near;
	}

	private static boolean findOpenSea(ServerLevel level, BlockPos center) {
		for (int dist = 12; dist <= 60; dist += 12) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					Holder<Biome> biome = level.getBiome(center.offset(dx * dist, 0, dz * dist));
					if (biome.is(BiomeTags.IS_OCEAN) && ClimateZone.of(biome.value()) != ClimateZone.POLAR) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Above freezing, or where water never freezes: surface ice on water thins and breaks up. */
	public static void thaw(ServerLevel level, BlockPos icePos, BlockState ice, RandomSource random) {
		if (Climate.temperature(level, icePos) < 0.25f && canFreeze(level, icePos)) {
			return;
		}
		if (!level.getFluidState(icePos.below()).is(Fluids.WATER)) {
			return; // only lake/river ice, never ice someone built with
		}
		if (ice.is(ModBlocks.THIN_ICE)) {
			if (random.nextInt(2) == 0) {
				level.setBlockAndUpdate(icePos, Blocks.WATER.defaultBlockState());
			}
		} else if (ice.is(Blocks.ICE) && random.nextInt(3) == 0) {
			level.setBlockAndUpdate(icePos, SeasonsConfig.INSTANCE.thinIce ? ModBlocks.THIN_ICE.defaultBlockState() : Blocks.WATER.defaultBlockState());
		}
	}

	/** Spring meltwater: rivers spill over their low banks. */
	public static void flood(ServerLevel level, SeasonData data, BlockPos water, Holder<Biome> biome, RandomSource random) {
		boolean river = biome.is(BiomeTags.IS_RIVER);
		boolean floodWater = data.flooded.contains(water.asLong());
		if (!river && !floodWater) {
			return;
		}
		if (data.flooded.size() > 6000 || random.nextInt(3) != 0) {
			return;
		}
		// River water rises one block; flood water spreads at its own level.
		int floodY = floodWater ? water.getY() : water.getY() + 1;
		Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(random);
		BlockPos target = new BlockPos(water.getX() + d.getStepX(), floodY, water.getZ() + d.getStepZ());
		BlockState s = level.getBlockState(target);
		boolean open = s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty() && !s.hasBlockEntity());
		if (!open) {
			return;
		}
		BlockPos below = target.below();
		BlockState belowState = level.getBlockState(below);
		if (belowState.getCollisionShape(level, below).isEmpty() && !belowState.is(Blocks.WATER)) {
			return;
		}
		if (!level.canSeeSky(target)) {
			return;
		}
		level.setBlockAndUpdate(target, Blocks.WATER.defaultBlockState());
		data.flooded.add(target.asLong());
	}

	/** As summer comes, the floods drain away. */
	public static void recedeFloods(ServerLevel level, SeasonData data, int budget) {
		while (budget-- > 0 && !data.flooded.isEmpty()) {
			long packed = data.flooded.removeFirstLong();
			BlockPos pos = BlockPos.of(packed);
			if (!level.hasChunkAt(pos)) {
				data.flooded.add(packed); // try again when it is loaded
				return;
			}
			if (isWaterSource(level, pos)) {
				level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
		}
	}

	/** Summer heat: small ponds (not rivers, lakes or oceans) lose water from their edges. */
	public static void evaporate(ServerLevel level, BlockPos water, Holder<Biome> biome, RandomSource random) {
		if (biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_BEACH)) {
			return;
		}
		ClimateZone zone = ClimateZone.of(biome.value());
		if (zone == ClimateZone.TROPICAL || zone == ClimateZone.COASTAL) {
			return; // swamps and rainforests stay wet
		}
		if (random.nextInt(2) != 0) {
			return;
		}
		final int limit = 40;
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayFIFOQueue open = new LongArrayFIFOQueue();
		List<BlockPos> surface = new ArrayList<>();
		open.enqueue(water.asLong());
		seen.add(water.asLong());
		while (!open.isEmpty()) {
			BlockPos p = BlockPos.of(open.dequeueLong());
			if (level.isEmptyBlock(p.above())) {
				surface.add(p);
			}
			for (Direction d : Direction.values()) {
				if (d == Direction.UP) {
					continue;
				}
				BlockPos n = p.relative(d);
				if (seen.add(n.asLong()) && level.getFluidState(n).is(Fluids.WATER)) {
					if (seen.size() > limit || !level.hasChunkAt(n)) {
						return; // too big to be a pond
					}
					open.enqueue(n.asLong());
				}
			}
		}
		// Natural ponds only: water sitting on natural ground.
		if (!Climate.isNaturalGround(level.getBlockState(water.below())) && !level.getFluidState(water.below()).is(Fluids.WATER)) {
			return;
		}
		int removed = 0;
		for (BlockPos p : surface) {
			if (!isWaterSource(level, p)) {
				continue;
			}
			int sourceNeighbours = 0;
			for (Direction d : Direction.Plane.HORIZONTAL) {
				if (isWaterSource(level, p.relative(d))) {
					sourceNeighbours++;
				}
			}
			if (sourceNeighbours <= 1) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				if (++removed >= 2) {
					return;
				}
			}
		}
		if (removed == 0 && surface.size() <= 4 && !surface.isEmpty()) {
			for (BlockPos p : surface) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}
}
