package net.livingseasons.world;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.season.SeasonData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Up to version 1.3.0 spring floods could climb on top of rivers and the sea, and most of that water never drained away.
 * This takes it off again, once per chunk. Water that somebody holds in with walls is left alone.
 */
public final class FloodRepair {
	private FloodRepair() {
	}

	private static final Map<ServerLevel, LongLinkedOpenHashSet> PENDING = new IdentityHashMap<>();
	/** Chunks whose water runs on into land that has not loaded. They get another look every now and then. */
	private static final Map<ServerLevel, LongLinkedOpenHashSet> DEFERRED = new IdentityHashMap<>();
	private static final int RETRY_TICKS = 100;

	/** Floods climbed a few blocks at most. */
	private static final int MAX_HEIGHT = 16;
	/** How much water is followed at once. A larger flood goes in parts, from its edge inward. */
	private static final int LARGE = 16384;
	private static final long TIME_PER_TICK = 2_000_000;
	/** See {@link CatchUp}: does not touch the chunks around, which may not have loaded yet. */
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private enum Result {
		CLEAN, REMOVED, UNKNOWN
	}

	public static void onChunkLoad(ServerLevel level, LevelChunk chunk, boolean isNew) {
		if (level.dimension() != Level.OVERWORLD || chunk.getAttached(SeasonServer.FLOOD_CHECKED) != null) {
			return;
		}
		if (isNew) {
			chunk.setAttached(SeasonServer.FLOOD_CHECKED, true);
		} else {
			PENDING.computeIfAbsent(level, l -> new LongLinkedOpenHashSet()).add(chunk.getPos().pack());
		}
	}

	static void clear() {
		PENDING.clear();
		DEFERRED.clear();
	}

	static void tick(ServerLevel level) {
		LongLinkedOpenHashSet pending = PENDING.get(level);
		if (pending == null) {
			return;
		}
		LongLinkedOpenHashSet deferred = DEFERRED.computeIfAbsent(level, l -> new LongLinkedOpenHashSet());
		if (!deferred.isEmpty() && level.getGameTime() % RETRY_TICKS == 0) {
			pending.addAll(deferred);
			deferred.clear();
		}
		long start = System.nanoTime();
		while (!pending.isEmpty() && System.nanoTime() - start < TIME_PER_TICK) {
			long packed = pending.removeFirstLong();
			ChunkPos cp = ChunkPos.unpack(packed);
			LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x(), cp.z());
			if (chunk == null) {
				continue; // looked at again when it loads
			}
			if (check(level, chunk)) {
				chunk.setAttached(SeasonServer.FLOOD_CHECKED, true);
			} else {
				deferred.add(packed);
			}
		}
	}

	/** Returns false if it can't be told yet whether water here is a flood. */
	private static boolean check(ServerLevel level, LevelChunk chunk) {
		int sea = level.getSeaLevel();
		LongOpenHashSet kept = new LongOpenHashSet();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, dx, dz);
				if (top < sea || top >= sea + MAX_HEIGHT) {
					continue;
				}
				p.set(chunk.getPos().getMinBlockX() + dx, sea, chunk.getPos().getMinBlockZ() + dz);
				if (!isSource(chunk.getBlockState(p)) || !isSource(chunk.getBlockState(p.below())) || kept.contains(p.asLong())) {
					continue;
				}
				if (examine(level, p.immutable(), kept) == Result.UNKNOWN) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isSource(BlockState state) {
		return state.is(Blocks.WATER) && state.getFluidState().isSourceOfType(Fluids.WATER);
	}

	/**
	 * Follows the raised water from one block. If it runs down onto open water beside it, nothing holds it and all of it goes.
	 * Ponds and lakes that happen to lie at this height have a shore all around instead.
	 */
	private static Result examine(ServerLevel level, BlockPos from, LongOpenHashSet kept) {
		int sea = level.getSeaLevel();
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayFIFOQueue open = new LongArrayFIFOQueue();
		seen.add(from.asLong());
		open.enqueue(from.asLong());
		boolean spills = false;
		boolean cutOff = false;
		while (!open.isEmpty() && seen.size() < LARGE) {
			BlockPos pos = BlockPos.of(open.dequeueLong());
			for (Direction d : Direction.values()) {
				BlockPos next = pos.relative(d);
				if (next.getY() < sea || next.getY() >= sea + MAX_HEIGHT || seen.contains(next.asLong())) {
					continue;
				}
				LevelChunk chunk = level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4);
				if (chunk == null) {
					cutOff = true;
				} else if (chunk.getBlockState(next).is(Blocks.WATER)) {
					seen.add(next.asLong());
					open.enqueue(next.asLong());
				} else if (next.getY() == sea && d.getAxis().isHorizontal() && chunk.getBlockState(next).isAir()
					&& isSource(chunk.getBlockState(next.below()))) {
					spills = true;
				}
			}
		}
		if (!spills) {
			kept.addAll(seen);
			return cutOff || !open.isEmpty() ? Result.UNKNOWN : Result.CLEAN;
		}
		remove(level, seen);
		return Result.REMOVED;
	}

	private static void remove(ServerLevel level, LongOpenHashSet water) {
		SeasonData data = SeasonServer.data(level);
		for (LongIterator it = water.iterator(); it.hasNext(); ) {
			long packed = it.nextLong();
			level.setBlock(BlockPos.of(packed), Blocks.AIR.defaultBlockState(), QUIET);
			data.flooded.remove(packed);
		}
		// Water that is left at the edge has to notice that it lost its support.
		for (LongIterator it = water.iterator(); it.hasNext(); ) {
			BlockPos pos = BlockPos.of(it.nextLong());
			for (Direction d : Direction.values()) {
				BlockPos beside = pos.relative(d);
				LevelChunk chunk = level.getChunkSource().getChunkNow(beside.getX() >> 4, beside.getZ() >> 4);
				if (chunk != null && beside.getY() >= level.getSeaLevel() && chunk.getBlockState(beside).is(Blocks.WATER)) {
					level.scheduleTick(beside, chunk.getFluidState(beside).getType(), 5);
				}
			}
		}
	}
}
