package net.livingseasons.mixin;

import net.livingseasons.dragon.Elder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The potion of elder sight only brews for someone who learned how. */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandBlockEntityMixin {
	@Inject(method = "isBrewable", at = @At("HEAD"), cancellable = true)
	private static void livingseasons$knowsHow(ServerLevel level, BrewingStandBlockEntity stand, CallbackInfoReturnable<Boolean> cir) {
		if (!Elder.mayBrew(stand)) {
			cir.setReturnValue(false);
		}
	}
}
