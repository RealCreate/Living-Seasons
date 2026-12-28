package net.livingseasons.client.mixin;

import net.livingseasons.client.dragon.DragonTouch;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The breath of an elder dragon shakes the view a little. The game's setting for distortion effects turns it down or off. */
@Mixin(Camera.class)
public abstract class CameraShakeMixin {
	@Shadow
	private float xRot;
	@Shadow
	private float yRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void livingseasons$shake(float partial, CallbackInfo ci) {
		Minecraft game = Minecraft.getInstance();
		float much = DragonTouch.shake(game) * game.options.screenEffectScale().get().floatValue();
		if (much > 0.01f && game.level != null) {
			float t = game.level.getGameTime() % 10000 + partial;
			setRotation(yRot + much * 0.9f * (Mth.sin(t * 2.9f) + 0.6f * Mth.sin(t * 5.3f + 1)), xRot + much * 0.8f * (Mth.sin(t * 3.7f + 2) + 0.6f * Mth.sin(t * 6.1f)));
		}
	}
}
