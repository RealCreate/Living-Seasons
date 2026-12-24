package net.livingseasons.client.mixin;

import net.livingseasons.carts.Cargo;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zombies and the like stand on a cart or in a cage. Without this they would sit on a chair that is not there. */
@Mixin(HumanoidMobRenderer.class)
public abstract class CarriedPoseMixin {
	@Inject(method = "extractHumanoidRenderState", at = @At("TAIL"))
	private static void livingseasons$stand(LivingEntity entity, HumanoidRenderState state, float partial, ItemModelResolver items, CallbackInfo ci) {
		if (state.isPassenger && Cargo.isCarried(entity)) {
			state.isPassenger = false;
		}
	}
}
