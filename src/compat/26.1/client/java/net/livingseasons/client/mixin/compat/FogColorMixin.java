package net.livingseasons.client.mixin.compat;

import net.livingseasons.client.ClientSeasons;
import net.livingseasons.client.ClientWeather;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blizzards turn the fog white, sandstorms sandy and morning mist grey. */
@Mixin(AtmosphericFogEnvironment.class)
public abstract class FogColorMixin {
	private static final int WHITEOUT = ARGB.colorFromFloat(1f, 0.80f, 0.82f, 0.86f);
	private static final int SAND = ARGB.colorFromFloat(1f, 0.84f, 0.71f, 0.50f);
	private static final int MIST = ARGB.colorFromFloat(1f, 0.76f, 0.79f, 0.82f);

	@Inject(method = "getBaseColor", at = @At("RETURN"), cancellable = true)
	private void livingseasons$weatherColor(ClientLevel level, Camera camera, int renderDistance, float partialTicks, CallbackInfoReturnable<Integer> cir) {
		float b = ClientSeasons.blizzard(partialTicks);
		if (b > 0.01f) {
			cir.setReturnValue(ARGB.srgbLerp(b * 0.85f, cir.getReturnValue(), WHITEOUT));
		}
		float sand = ClientWeather.sandstorm(partialTicks);
		if (sand > 0.01f) {
			cir.setReturnValue(ARGB.srgbLerp(sand * 0.85f, cir.getReturnValue(), SAND));
		}
		float mist = ClientWeather.mist(partialTicks);
		if (mist > 0.01f) {
			cir.setReturnValue(ARGB.srgbLerp(mist * 0.6f, cir.getReturnValue(), MIST));
		}
	}
}
