package net.livingseasons.world;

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

	/** Lakes freeze from the shore inward (vanilla only freezes water next to non-water). New ice starts thin. */
	public static void freeze(ServerLevel level, BlockPos water, Holder<Biome> biome) {
		if (!seasonallyFreezes(biome)) {
			return;
		}
		if (biome.value().shouldFreeze(level, water)) {
			boolean thin = SeasonsConfig.INSTANCE.thinIce;
			level.setBlockAndUpdate(water, thin ? ModBlocks.THIN_ICE.defaultBlockState() : Blocks.ICE.defaultBlockState());
		}
	}

	/** Lakes and rivers freeze in winter; the open sea doesn't (frozen ocean biomes are cold anyway). */
	public static boolean seasonallyFreezes(Holder<Biome> biome) {
		boolean sea = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_BEACH);
		return !sea || biome.value().getBaseTemperature() < 0.2f;
	}

	/** Above freezing: surface ice on water thins and breaks up. */
	public static void thaw(ServerLevel level, BlockPos icePos, BlockState ice, RandomSource random) {
		if (Climate.temperature(level, icePos) < 0.25f) {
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
