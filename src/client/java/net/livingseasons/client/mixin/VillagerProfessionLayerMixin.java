package net.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.client.people.PeopleClient;
import net.livingseasons.people.Mayors;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Our people wear clothes of their own instead of the robe of their land. What shows their job goes over it as always. */
@Mixin(VillagerProfessionLayer.class)
public abstract class VillagerProfessionLayerMixin {
	@WrapOperation(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/VillagerProfessionLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/Model;Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;II)V"))
	private void livingseasons$ownClothes(Model<?> model, Identifier texture, PoseStack pose, SubmitNodeCollector out, int light, LivingEntityRenderState state, int color, int order, Operation<Void> original) {
		PeopleClient.Shown shown = state.getData(PeopleClient.SHOWN);
		// The first is the land, the others the job. A top hat or a helmet leaves no room for the hat of a job.
		if (shown == null || order > 1 && shown.office() != Mayors.MAYOR && shown.helmet().isEmpty()) {
			original.call(model, texture, pose, out, light, state, color, order);
		}
	}
}
