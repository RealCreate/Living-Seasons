package net.livingseasons.world;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The live simulation only runs near players. So that seasons really happen everywhere, every chunk
 * remembers which part of the year it last saw. When a chunk loads after the season moved on, it is
 * brought up to date in one pass (snow cover, frozen or thawed water), a few chunks per tick.
 */
public final class CatchUp {
	private CatchUp() {
	}

	private static final Map<ServerLevel, LongLinkedOpenHashSet> PENDING = new IdentityHashMap<>();

	/** Raised when the rules change, so chunks saved by an older version are brought up to date once. */
	private static final int STAMP_BASE = 16;

	/** The year is split into 16 steps; a chunk is updated when it last saw a different step. */
	public static int currentStamp() {
		return (int) (SeasonClock.phase() * 16f) + STAMP_BASE;
	}

	public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
		if (!SeasonClock.isActive() || !level.dimensionType().hasSkyLight()) {
			return;
		}
		Integer stamp = chunk.getAttached(SeasonServer.CHUNK_STAMP);
		if (stamp == null || stamp != currentStamp()) {
			PENDING.computeIfAbsent(level, l -> new LongLinkedOpenHashSet()).add(chunk.getPos().pack());
		}
	}

	public static void clear() {
		PENDING.clear();
	}

	public static void tick(ServerLevel level) {
		LongLinkedOpenHashSet pending = PENDING.get(level);
		if (pending == null || pending.isEmpty()) {
			return;
		}
		int budget = SeasonsConfig.INSTANCE.catchUpChunksPerTick;
		while (budget-- > 0 && !pending.isEmpty()) {
			long packed = pending.removeFirstLong();
			ChunkPos cp = ChunkPos.unpack(packed);
			LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x(), cp.z());
			if (chunk != null) {
				update(level, chunk);
			}
		}
	}

	private static void update(ServerLevel level, LevelChunk chunk) {
		int stamp = currentStamp();
		chunk.setAttached(SeasonServer.CHUNK_STAMP, stamp);
		int minX = chunk.getPos().getMinBlockX();
		int minZ = chunk.getPos().getMinBlockZ();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = minX + dx;
				int z = minZ + dz;
				int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, dx, dz) + 1;
				p.set(x, y, z);
				BlockPos top = p.immutable();
				BlockPos below = top.below();
				net.minecraft.core.Holder<Biome> holder = level.getBiome(top);
				Biome biome = holder.value();
				if (!biome.hasPrecipitation()) {
					continue;
				}
				float temp = Climate.temperature(level, top);
				BlockState belowState = chunk.getBlockState(below);
				boolean ice = WaterSim.isFrozenWater(level, below, belowState);
				if (ice && (temp > 0.25f || !WaterSim.canFreeze(level, below))) {
					// The thaw, or sea ice from before the sea stopped freezing. Snow on it goes too.
					if (chunk.getBlockState(top).is(Blocks.SNOW)) {
						level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					}
					level.setBlock(below, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
					continue;
				}
				if (temp < Climate.FREEZING) {
					// Winter while you were away: a blanket of snow, frozen shores.
					if (belowState.is(Blocks.WATER) && chunk.getFluidState(below).isSourceOfType(Fluids.WATER)) {
						boolean deepWinter = temp < -0.05f;
						if (WaterSim.coldEnough(level, below) && (deepWinter || WaterSim.touchesShore(level, below))
							&& level.getBrightness(LightLayer.BLOCK, below) < 10 && WaterSim.canFreeze(level, below)) {
							// Puddles stay thin ice, so the thaw can tell them from ice someone placed.
							boolean deep = chunk.getFluidState(below.below()).is(Fluids.WATER);
							level.setBlock(below, deepWinter && deep ? Blocks.ICE.defaultBlockState() : ModBlocks.THIN_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
						}
						continue;
					}
					SnowColumn col = SnowColumn.at(level, top);
					int target = Math.clamp((int) ((Climate.FREEZING - temp) * 8f) + 1, 1, 4);
					if (col.layers < target && level.getBrightness(LightLayer.BLOCK, top) < 10 && SnowColumn.canHoldSnow(level, top)) {
						SnowColumn.setLayers(level, top, target);
					}
				} else if (temp > 0.25f) {
					// Spring/summer while you were away: snow and lake ice are gone.
					SnowColumn col = SnowColumn.at(level, top);
					if (col.layers > 0) {
						SnowColumn.setLayers(level, top, 0);
					}
					if (top.getY() > level.getMinY()) {
						BlockState atTop = chunk.getBlockState(top);
						if (atTop.is(ModBlocks.LEAF_PILE) && SeasonClock.season() != net.livingseasons.season.Season.FALL) {
							level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
						}
					}
				}
			}
		}
	}
}
