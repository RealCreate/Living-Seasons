package net.livingseasons.mixin;

import net.livingseasons.dragon.Elder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A brewing stand remembers whether whoever opened it last can brew the potion of elder sight. */
@Mixin(BrewingStandBlock.class)
public abstract class BrewingStandBlockMixin {
	@Inject(method = "useWithoutItem", at = @At("HEAD"))
	private void livingseasons$opened(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand) {
			Elder.openedStand(server, stand);
		}
	}
}
