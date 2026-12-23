package net.livingseasons.mixin;

import net.livingseasons.dragon.Dragons;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dragon egg on something warm begins to wake. The game looks at falling blocks whenever they or what is below them change. */
@Mixin(FallingBlock.class)
public abstract class DragonEggMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void livingseasons$wake(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if ((Object) this instanceof DragonEggBlock && Dragons.wake(level, pos, state)) {
			ci.cancel();
		}
	}
}
