package net.livingseasons.mixin;

import net.livingseasons.work.Work;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.VillagerPanicTrigger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Those who defend a home village don't run away. */
@Mixin(VillagerPanicTrigger.class)
public abstract class VillagerPanicTriggerMixin {
	@Inject(method = {"hasHostile", "isHurt"}, at = @At("HEAD"), cancellable = true)
	private static void livingseasons$brave(LivingEntity body, CallbackInfoReturnable<Boolean> cir) {
		if (Work.isOnWatch(body)) {
			cir.setReturnValue(false);
		}
	}
}
