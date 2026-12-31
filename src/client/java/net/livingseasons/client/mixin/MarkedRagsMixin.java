package net.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.client.danger.MarkLayer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.DrownedOuterLayer;
import net.minecraft.client.renderer.entity.layers.SkeletonClothingLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Drowned, strays and bogged keep their rags when they have a dragon's mark, and the cracks go through those too. */
@Mixin({DrownedOuterLayer.class, SkeletonClothingLayer.class})
public abstract class MarkedRagsMixin {
	private static final String DRAW = "coloredCutoutModelCopyLayerRender(Lnet/minecraft/client/model/Model;Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;II)V";

	@WrapOperation(method = "submit", at = @At(value = "INVOKE", target = DRAW))
	private <S extends LivingEntityRenderState> void livingseasons$crackRags(Model<? super S> model, Identifier texture, PoseStack stack, SubmitNodeCollector out, int light, S state, int color, int order, Operation<Void> draw) {
		draw.call(model, texture, stack, out, light, state, color, order);
		MarkLayer.overRags(model, stack, out, light, state);
	}
}
