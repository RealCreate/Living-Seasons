package net.livingseasons.mixin;

import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tree felling takes as long as the whole tree; skill levels mine faster. Runs on client and server so both agree. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateDestroyProgressMixin {
	@Inject(method = "getDestroyProgress", at = @At("RETURN"), cancellable = true)
	private void livingseasons$skills(Player player, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(Skills.modifyDestroyProgress(cir.getReturnValueF(), (BlockState) (Object) this, player, level, pos));
	}
}
