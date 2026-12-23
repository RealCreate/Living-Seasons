package net.livingseasons.worldgen.end;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Something that grows, put together before any of it reaches the world, so that no leaf is left without a branch. */
final class EndPlant {
	private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();

	void log(double x, double y, double z, BlockState state) {
		blocks.put(BlockPos.containing(x, y, z), state);
	}

	void leaf(BlockPos pos, BlockState state) {
		blocks.putIfAbsent(pos, state);
	}

	/** A branch from one place to another. The logs lie along it. */
	void branch(double x0, double y0, double z0, double x1, double y1, double z1, Block log) {
		double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
		double most = Math.max(Math.abs(dy), Math.max(Math.abs(dx), Math.abs(dz)));
		Direction.Axis axis = most == Math.abs(dy) ? Direction.Axis.Y : most == Math.abs(dx) ? Direction.Axis.X : Direction.Axis.Z;
		BlockState state = log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
		int steps = Math.max(1, (int) Math.ceil(most * 1.5));
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			log(x0 + dx * t, y0 + dy * t, z0 + dz * t, state);
		}
	}

	/** Puts it into the world where there is room. Leaves that would fall off are left out. */
	void place(WorldGenLevel level) {
		Map<BlockPos, Integer> far = new HashMap<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		blocks.forEach((pos, state) -> {
			if (state.is(BlockTags.LOGS)) {
				far.put(pos, 0);
				next.add(pos);
			}
		});
		while (!next.isEmpty()) {
			BlockPos pos = next.poll();
			int distance = far.get(pos) + 1;
			if (distance >= LeavesBlock.DECAY_DISTANCE) {
				continue;
			}
			for (Direction side : Direction.values()) {
				BlockPos to = pos.relative(side);
				BlockState state = blocks.get(to);
				if (state != null && state.hasProperty(LeavesBlock.DISTANCE) && !far.containsKey(to)) {
					far.put(to, distance);
					next.add(to);
				}
			}
		}
		blocks.forEach((pos, state) -> {
			BlockState there = level.getBlockState(pos);
			boolean leaf = state.hasProperty(LeavesBlock.DISTANCE);
			if (!there.canBeReplaced() && (leaf || !there.is(BlockTags.LEAVES))) {
				return;
			}
			if (leaf) {
				Integer distance = far.get(pos);
				if (distance == null) {
					return;
				}
				state = state.setValue(LeavesBlock.DISTANCE, distance);
			}
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		});
	}
}
