package net.livingseasons.mixin;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Taking honey or honeycomb from a hive counts for an advancement. */
@Mixin(BeehiveBlock.class)
public abstract class BeehiveBlockMixin {
	@Inject(method = "useItemOn", at = @At("RETURN"))
	private void livingseasons$honey(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
		CallbackInfoReturnable<InteractionResult> cir) {
		if (player instanceof ServerPlayer sp && state.getValue(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.MAX_HONEY_LEVELS
			&& level.getBlockState(pos).getBlock() instanceof BeehiveBlock && level.getBlockState(pos).getValue(BeehiveBlock.HONEY_LEVEL) == 0) {
			Deeds.add(sp, "honey", 1);
		}
	}
}
