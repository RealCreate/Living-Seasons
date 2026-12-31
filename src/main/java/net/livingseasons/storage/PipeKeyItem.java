package net.livingseasons.storage;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Shuts one side of a pipe, or opens it, so that pipes can lie beside each other. */
public final class PipeKeyItem extends Item {
	PipeKeyItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		BlockState state = context.getLevel().getBlockState(context.getClickedPos());
		if (!(state.getBlock() instanceof PipeBlock pipe)) {
			return InteractionResult.PASS;
		}
		if (context.getLevel() instanceof ServerLevel level) {
			Direction side = PipeBlock.clicked(new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), false));
			return pipe.turnKey(level, context.getClickedPos(), state, side);
		}
		return InteractionResult.SUCCESS;
	}
}
