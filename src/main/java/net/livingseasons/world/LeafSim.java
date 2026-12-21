package net.livingseasons.world;

import net.livingseasons.block.LeafPileBlock;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** In fall, leaves drop from deciduous trees and the wind piles them up behind walls. */
public final class LeafSim {
	private LeafSim() {
	}

	private static final Heightmap.Types GROUND = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;

	public static void tick(ServerLevel level, int x, int z, RandomSource random) {
		if (!SeasonClock.coolingHalf()) {
			return;
		}
		int groundY = level.getHeight(GROUND, x, z);
		float stage = SeasonClock.leafStage(groundY + 6, level.getSeaLevel(), 0f);
		// Leaves fall while trees are turning (yellow -> red) until they are bare.
		if (stage < 0.25f || stage > 1.15f) {
			return;
		}
		if (random.nextFloat() > 0.35f + stage * 0.4f) {
			return;
		}
		if (!hasDeciduousLeavesAbove(level, x, groundY, z) && !hasDeciduousLeavesAbove(level, x - Wind.dx() * 2, groundY, z - Wind.dz() * 2)) {
			return;
		}

		int tx = x;
		int tz = z;
		int cap = 3;
		if (SeasonClock.windStrength() > 0.3f) {
			if (Wind.isSheltered(level, x, z, groundY, GROUND)) {
				cap = 8;
			} else {
				BlockPos drift = Wind.findDrift(level, x, z, 5, GROUND);
				if (drift != null) {
					tx = drift.getX();
					tz = drift.getZ();
					cap = 8;
				}
			}
		}
		addLeaves(level, new BlockPos(tx, level.getHeight(GROUND, tx, tz), tz), cap);
	}

	private static boolean hasDeciduousLeavesAbove(ServerLevel level, int x, int groundY, int z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, groundY + 1, z);
		for (int i = 0; i < 14; i++) {
			BlockState s = level.getBlockState(p);
			if (s.getBlock() instanceof LeavesBlock && Climate.isDeciduous(s.getBlock()) && !s.getValue(LeavesBlock.PERSISTENT)) {
				return true;
			}
			p.move(0, 1, 0);
		}
		return false;
	}

	private static void addLeaves(ServerLevel level, BlockPos pos, int cap) {
		BlockState state = level.getBlockState(pos);
		if (state.is(ModBlocks.LEAF_PILE)) {
			int layers = state.getValue(LeafPileBlock.LAYERS);
			if (layers < cap) {
				BlockState newState = state.setValue(LeafPileBlock.LAYERS, layers + 1);
				Block.pushEntitiesUp(state, newState, level, pos);
				level.setBlock(pos, newState, Block.UPDATE_ALL);
			}
			return;
		}
		if (!(state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty() && !state.hasBlockEntity()))) {
			return;
		}
		BlockState pile = ModBlocks.LEAF_PILE.defaultBlockState();
		if (pile.canSurvive(level, pos)) {
			level.setBlock(pos, pile, Block.UPDATE_ALL);
		}
	}
}
