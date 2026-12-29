package net.livingseasons.client.mixin;

import net.livingseasons.client.backpack.PackClient;
import net.livingseasons.client.dragonarmor.DragonArmorClient;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the pose of a player's dragon wings and the look of their backpack on to whoever draws them. */
@Mixin(AvatarRenderer.class)
public abstract class DragonWingsPoseMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void livingseasons$wings(Avatar avatar, AvatarRenderState state, float partial, CallbackInfo ci) {
		DragonArmorClient.extract(avatar, state, partial);
		PackClient.extract(avatar, state);
	}
}
