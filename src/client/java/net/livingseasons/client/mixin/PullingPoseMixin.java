package net.livingseasons.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.client.carts.PullingPose;
import net.livingseasons.client.danger.MarkLayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Animals that pull a cart are its passengers, but they walk. */
@Mixin(LivingEntityRenderer.class)
public abstract class PullingPoseMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void livingseasons$pull(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
		PullingPose.extract(entity, state, partial);
		MarkLayer.extract(entity, state);
	}

	@Inject(method = "setupRotations", at = @At("TAIL"))
	private void livingseasons$lean(LivingEntityRenderState state, PoseStack stack, float bodyRot, float scale, CallbackInfo ci) {
		PullingPose.apply(state, stack);
	}
}
