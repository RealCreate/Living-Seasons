package net.livingseasons.mixin;

import net.livingseasons.dragonfight.PortalGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The last eye of an End portal settles only for a skilled player. */
@Mixin(EnderEyeItem.class)
public abstract class EnderEyeItemMixin {
	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void livingseasons$gate(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		BlockState state = context.getLevel().getBlockState(context.getClickedPos());
		if (context.getPlayer() instanceof ServerPlayer player && state.is(Blocks.END_PORTAL_FRAME) && !state.getValue(EndPortalFrameBlock.HAS_EYE)
			&& !PortalGate.mayPlace(player, context.getClickedPos())) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
