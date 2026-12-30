package net.livingseasons.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.client.danger.MarkLayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.DrownedOuterLayer;
import net.minecraft.client.renderer.entity.layers.SkeletonClothingLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The rags of drowned, strays and bogged would hide the cracks of a dragon's mark. */
@Mixin({DrownedOuterLayer.class, SkeletonClothingLayer.class})
public abstract class MarkedRagsMixin {
	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V", at = @At("HEAD"), cancellable = true)
	private void livingseasons$burntAway(PoseStack stack, SubmitNodeCollector out, int light, EntityRenderState state, float yRot, float xRot, CallbackInfo ci) {
		if (MarkLayer.shows(state)) {
			ci.cancel();
		}
	}
}
