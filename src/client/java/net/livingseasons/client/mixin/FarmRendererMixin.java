package net.livingseasons.client.mixin;

import net.livingseasons.client.wild.FarmLooks;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft's own animals are drawn by us, as long as they may be. */
@Mixin(EntityRenderDispatcher.class)
public abstract class FarmRendererMixin {
	@Inject(method = "getRenderer(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
	private void livingseasons$animal(Entity entity, CallbackInfoReturnable<EntityRenderer<?, ?>> cir) {
		EntityRenderer<?, ?> own = FarmLooks.renderer(entity);
		if (own != null) {
			cir.setReturnValue(own);
		}
	}

	@Inject(method = "getRenderer(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
	private void livingseasons$state(EntityRenderState state, CallbackInfoReturnable<EntityRenderer<?, ?>> cir) {
		EntityRenderer<?, ?> own = FarmLooks.renderer(state);
		if (own != null) {
			cir.setReturnValue(own);
		}
	}
}
