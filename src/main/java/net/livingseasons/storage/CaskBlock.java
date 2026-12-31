package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A cask for sixteen buckets of one fluid. It keeps them when it is taken down. */
public final class CaskBlock extends Block implements EntityBlock {
	CaskBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CaskEntity(pos, state);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (level.getBlockEntity(pos) instanceof CaskEntity cask && FluidStorageUtil.interactWithFluidStorage(cask.tank, player, hand)) {
			return InteractionResult.SUCCESS;
		}
		return super.useItemOn(item, state, level, pos, player, hand, hit);
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction side) {
		return level.getBlockEntity(pos) instanceof CaskEntity cask && cask.tank.amount > 0 ? (int) (1 + 14 * cask.tank.amount / cask.tank.getCapacity()) : 0;
	}
}
