package net.livingseasons.world;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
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
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

/** Freezing and thawing lakes, spring floods along rivers, and small ponds drying up in summer. */
public final class WaterSim {
	private WaterSim() {
	}

	/** How many blocks from the river its floods can still spread. */
	private static final int FLOOD_REACH = 4;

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

	/** Takes land that has not loaded for water. */
	public static boolean touchesShore(ServerLevel level, BlockPos water) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos beside = water.relative(d);
			if (isLoaded(level, beside) && !level.isWaterAt(beside)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether water here can freeze at all in winter. Lakes and ponds do. Salt water only freezes in the
	 * polar seas, and rivers keep flowing unless they run through really cold country. Water in something built stays
	 * open too, or farms would stand still all winter.
	 */
	public static boolean canFreeze(ServerLevel level, BlockPos water) {
		if (inSomethingBuilt(level, water) || feedsStream(level, water)) {
			return false;
		}
		if (level.dimension() != Level.OVERWORLD) {
			return true;
		}
		ClimateZone here = ClimateZone.of(level.getBiome(water).value());
		if (here == ClimateZone.RIVER) {
			return Climate.zone(level, water).riversFreeze() && !nearOpenWater(level, water, false);
		}
		return here == ClimateZone.POLAR || here.lakesFreeze() && !nearOpenWater(level, water, !here.riversFreeze());
	}

	private static boolean inSomethingBuilt(ServerLevel level, BlockPos water) {
		BlockState below = level.getBlockState(water.below());
		return !below.isAir() && below.getFluidState().isEmpty() && !below.is(ModBlocks.THIN_ICE) && !Climate.isNaturalGround(below);
	}

	/** Does water run from here to the side or down? Chunks that have not loaded are not asked. */
	private static boolean feedsStream(ServerLevel level, BlockPos water) {
		if (isFlowing(level, water.below())) {
			return true;
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos beside = water.relative(d);
			if (isLoaded(level, beside) && isFlowing(level, beside)) {
				return true;
			}
		}
		return false;
	}

	/** Unlike hasChunkAt, no for a chunk that is still on its way. Asking such a chunk stops the game until it is there. */
	private static boolean isLoaded(ServerLevel level, BlockPos pos) {
		return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
	}

	private static boolean isFlowing(ServerLevel level, BlockPos pos) {
		FluidState f = level.getFluidState(pos);
		return f.is(Fluids.WATER) && !f.isSource();
	}

	/** Per 8x8 column: is the open sea, or a river that stays open, close by? Biomes never move, so each answer is only worked out once. */
	private static final Long2BooleanOpenHashMap NEAR_OPEN_WATER = new Long2BooleanOpenHashMap();

	static void clearCache() {
		NEAR_OPEN_WATER.clear();
	}

	/** Bays and wide rivers reach into the land biomes beside them, and the water there is still the same water. */
	private static boolean nearOpenWater(ServerLevel level, BlockPos water, boolean riversStayOpen) {
		long key = ((long) (water.getX() >> 3) << 32) | ((water.getZ() >> 3) & 0xFFFFFFFFL);
		if (riversStayOpen) {
			key ^= 1L << 62;
		}
		if (NEAR_OPEN_WATER.containsKey(key)) {
			return NEAR_OPEN_WATER.get(key);
		}
		if (NEAR_OPEN_WATER.size() > 65536) {
			NEAR_OPEN_WATER.clear();
		}
		boolean near = findOpenWater(level, new BlockPos((water.getX() & ~7) + 4, water.getY(), (water.getZ() & ~7) + 4), riversStayOpen);
		NEAR_OPEN_WATER.put(key, near);
		return near;
	}

	private static boolean findOpenWater(ServerLevel level, BlockPos center, boolean riversStayOpen) {
		for (int dist = 12; dist <= 60; dist += 12) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					Holder<Biome> biome = level.getBiome(center.offset(dx * dist, 0, dz * dist));
					if (biome.is(BiomeTags.IS_OCEAN) && ClimateZone.of(biome.value()) != ClimateZone.POLAR) {
						return true;
					}
					if (riversStayOpen && dist <= 24 && ClimateZone.of(biome.value()) == ClimateZone.RIVER) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Ice that was water: thin ice, ice floating on water, and the shallow edges of sea-level water, frozen to the ground. */
	public static boolean isFrozenWater(ServerLevel level, BlockPos pos, BlockState ice) {
		return ice.is(ModBlocks.THIN_ICE) || ice.is(Blocks.ICE) && (level.getFluidState(pos.below()).is(Fluids.WATER)
			|| pos.getY() == level.getSeaLevel() - 1 && Climate.isNaturalGround(level.getBlockState(pos.below())));
	}

	/** Above freezing, or where water never freezes: surface ice on water thins and breaks up. */
	public static void thaw(ServerLevel level, BlockPos icePos, BlockState ice, RandomSource random) {
		if (Climate.temperature(level, icePos) < 0.25f && canFreeze(level, icePos)) {
			return;
		}
		if (!isFrozenWater(level, icePos, ice)) {
			return; // never ice someone built with
		}
		if (ice.is(ModBlocks.THIN_ICE)) {
			if (random.nextInt(2) == 0) {
				level.setBlockAndUpdate(icePos, Blocks.WATER.defaultBlockState());
			}
		} else if (ice.is(Blocks.ICE) && random.nextInt(3) == 0) {
			level.setBlockAndUpdate(icePos, SeasonsConfig.INSTANCE.thinIce ? ModBlocks.THIN_ICE.defaultBlockState() : Blocks.WATER.defaultBlockState());
		}
	}

	/**
	 * Spring meltwater: rivers spill over their low banks. Only onto land: a block of water on top of other water
	 * stands out as a mound, and once it spreads it buries the whole river and the sea behind it.
	 */
	public static void flood(ServerLevel level, SeasonData data, BlockPos water, Holder<Biome> biome, RandomSource random) {
		boolean floodWater = data.flooded.contains(water.asLong());
		if (data.flooded.size() > 6000 || random.nextInt(3) != 0) {
			return;
		}
		if (floodWater ? !nearRiverWater(level, water) : water.getY() != level.getSeaLevel() - 1 || !isRiver(level, water, biome)) {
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
		if (belowState.getCollisionShape(level, below).isEmpty() || !belowState.getFluidState().isEmpty()
			|| belowState.is(ModBlocks.THIN_ICE) || belowState.is(Blocks.ICE)) {
			return; // ice is river too, as soon as it thaws
		}
		if (belowState.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(below.below()))) {
			return; // loose sand over the river drops as soon as the water touches it
		}
		if (!level.canSeeSky(target)) {
			return;
		}
		level.setBlockAndUpdate(target, Blocks.WATER.defaultBlockState());
		data.flooded.add(target.asLong());
		Deeds.near(level, target, 32, "flood");
	}

	/** Rivers lie at sea level. The water along their banks often belongs to the land biome there, so look a little further out. */
	private static boolean isRiver(ServerLevel level, BlockPos water, Holder<Biome> biome) {
		if (biome.is(BiomeTags.IS_RIVER)) {
			return true;
		}
		if (biome.is(BiomeTags.IS_OCEAN)) {
			return false;
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (level.getBiome(water.relative(d, 8)).is(BiomeTags.IS_RIVER) || level.getBiome(water.relative(d, 16)).is(BiomeTags.IS_RIVER)) {
				return true;
			}
		}
		return false;
	}

	/** Floods stay on the banks. On flat land they would otherwise spread without end. */
	private static boolean nearRiverWater(ServerLevel level, BlockPos flood) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			for (int dist = 1; dist <= FLOOD_REACH; dist++) {
				if (level.isWaterAt(flood.offset(d.getStepX() * dist, -1, d.getStepZ() * dist))) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Is there flood water beside this block? Minecraft makes a new water source between two others. Beside flood water
	 * it must not: nobody would know of the new source, so it would stay behind when the flood drains away.
	 */
	public static boolean touchesFlood(ServerLevel level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD) {
			return false;
		}
		SeasonData data = SeasonServer.data(level);
		if (data.flooded.isEmpty()) {
			return false;
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (data.flooded.contains(BlockPos.asLong(pos.getX() + d.getStepX(), pos.getY(), pos.getZ() + d.getStepZ()))) {
				return true;
			}
		}
		return false;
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
