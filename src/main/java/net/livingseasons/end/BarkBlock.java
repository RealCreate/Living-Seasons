package net.livingseasons.end;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A log whose bark comes off with an axe. The game keeps its own list of those in one file that mods can only replace. */
public class BarkBlock extends RotatedPillarBlock {
	private final Block stripped;

	public BarkBlock(Block stripped, Properties properties) {
		super(properties);
		this.stripped = stripped;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!stack.is(ItemTags.AXES)) {
			return super.useItemOn(stack, state, level, pos, player, hand, hit);
		}
		level.playSound(player, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1, 1);
		if (!level.isClientSide()) {
			level.setBlockAndUpdate(pos, stripped.withPropertiesOf(state));
			stack.hurtAndBreak(1, player, hand);
		}
		return InteractionResult.SUCCESS;
	}
}
