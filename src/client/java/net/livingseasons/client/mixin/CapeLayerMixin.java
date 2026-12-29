package net.livingseasons.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.client.backpack.PackClient;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No cape under dragon wings or a backpack, as with the elytra. */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V", at = @At("HEAD"), cancellable = true)
	private void livingseasons$wings(PoseStack stack, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot, CallbackInfo ci) {
		if (DragonGear.of(state.chestEquipment).wings() || PackClient.covers(state)) {
			ci.cancel();
		}
	}
}
