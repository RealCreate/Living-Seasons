package net.livingseasons.caravans;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.carts.Carts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/** Finds a way for a cart between the houses of a village, over open ground that is wide enough, along the streets where it can. */
public final class VillageWay {
	private static final int NONE = Integer.MIN_VALUE;
	private static final int MOST = 9000;

	private final ServerLevel level;
	private final Long2IntOpenHashMap heights = new Long2IntOpenHashMap();
	private final Long2DoubleOpenHashMap effort = new Long2DoubleOpenHashMap();

	private VillageWay(ServerLevel level) {
		this.level = level;
		effort.defaultReturnValue(-1);
	}

	private record Step(long at, double cost, double guess) {
	}

	/**
	 * @param close how near is near enough
	 * @return places about a block apart, or null if there is no way
	 */
	public static @Nullable List<Vec3> find(ServerLevel level, double fromX, double fromZ, double toX, double toZ, double close) {
		return new VillageWay(level).search(fromX, fromZ, toX, toZ, close);
	}

	private @Nullable List<Vec3> search(double fromX, double fromZ, double toX, double toZ, double close) {
		int sx = Mth.floor(fromX);
		int sz = Mth.floor(fromZ);
		Long2DoubleOpenHashMap costs = new Long2DoubleOpenHashMap();
		costs.defaultReturnValue(Double.MAX_VALUE);
		Long2LongOpenHashMap came = new Long2LongOpenHashMap();
		LongOpenHashSet done = new LongOpenHashSet();
		PriorityQueue<Step> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
		long start = ChunkPos.pack(sx, sz);
		costs.put(start, 0);
		open.add(new Step(start, 0, 0));
		while (!open.isEmpty() && done.size() < MOST) {
			Step step = open.poll();
			if (!done.add(step.at)) {
				continue;
			}
			int x = ChunkPos.getX(step.at);
			int z = ChunkPos.getZ(step.at);
			if (Math.hypot(x + 0.5 - toX, z + 0.5 - toZ) <= close) {
				return way(came, start, step.at);
			}
			int here = height(x, z);
			// The place it starts from may be a tight one.
			boolean leaving = Math.abs(x - sx) <= 3 && Math.abs(z - sz) <= 3;
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long next = ChunkPos.pack(x + dx, z + dz);
					if (dx == 0 && dz == 0 || done.contains(next)) {
						continue;
					}
					int there = height(x + dx, z + dz);
					double extra = there == NONE || here != NONE && Math.abs(there - here) > 1 ? -1 : effort(x + dx, z + dz);
					if (extra < 0) {
						if (!leaving) {
							continue;
						}
						extra = 6;
					}
					double cost = step.cost + (dx != 0 && dz != 0 ? 1.42 : 1) * (1 + extra);
					if (cost < costs.get(next)) {
						costs.put(next, cost);
						came.put(next, step.at);
						open.add(new Step(next, cost, cost + Math.max(0, Math.hypot(x + dx + 0.5 - toX, z + dz + 0.5 - toZ) - close)));
					}
				}
			}
		}
		return null;
	}

	private List<Vec3> way(Long2LongOpenHashMap came, long start, long end) {
		List<Vec3> out = new ArrayList<>();
		for (long at = end; ; at = came.get(at)) {
			int x = ChunkPos.getX(at);
			int z = ChunkPos.getZ(at);
			out.add(new Vec3(x + 0.5, height(x, z), z + 0.5));
			if (at == start) {
				return out.reversed();
			}
		}
	}

	/** How much a cart would rather not go here, or -1 if it does not fit. */
	private double effort(int x, int z) {
		long key = ChunkPos.pack(x, z);
		double known = effort.get(key);
		if (known != -1) {
			return known == -2 ? -1 : known;
		}
		int here = height(x, z);
		double sum = level.getBlockState(new BlockPos(x, here - 1, z)).is(Carts.ROADS) ? 0 : 1.5;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int there = height(x + dx, z + dz);
				boolean tight = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
				if (there == NONE || Math.abs(there - here) > 1) {
					if (tight) {
						effort.put(key, -2);
						return -1;
					}
					sum += 1.2;
				} else if (tight && there != here) {
					sum += 0.4;
				}
			}
		}
		effort.put(key, sum);
		return sum;
	}

	/** Height of the ground in a column, or {@link #NONE} where a cart can't go. */
	private int height(int x, int z) {
		long key = ChunkPos.pack(x, z);
		if (heights.containsKey(key)) {
			return heights.get(key);
		}
		int found = NONE;
		LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk != null) {
			int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos below = new BlockPos(x, y, z);
			BlockState state = chunk.getBlockState(below);
			boolean firm = state.getFluidState().isEmpty() && !(state.getBlock() instanceof FarmlandBlock)
				&& !state.is(BlockTags.FENCES) && !state.is(BlockTags.WALLS) && !state.is(BlockTags.FENCE_GATES) && !state.is(BlockTags.CAMPFIRES) && !state.is(BlockTags.LOGS)
				&& (state.isCollisionShapeFullBlock(level, below) || state.is(Carts.ROADS) || state.is(BlockTags.STAIRS) || state.is(BlockTags.SNOW));
			if (firm) {
				found = y + 1;
			}
		}
		heights.put(key, found);
		return found;
	}
}
