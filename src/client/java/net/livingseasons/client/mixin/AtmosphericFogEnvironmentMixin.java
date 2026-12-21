package net.livingseasons.client.mixin;

import net.livingseasons.client.ClientSeasons;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In a blizzard you can barely see your own house. */
@Mixin(AtmosphericFogEnvironment.class)
public abstract class AtmosphericFogEnvironmentMixin {
	private static final Vector3fc WHITEOUT = new Vector3f(0.80f, 0.82f, 0.86f);

	@Inject(method = "setupFog", at = @At("TAIL"))
	private void livingseasons$blizzardFog(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker, CallbackInfo ci) {
		float b = ClientSeasons.blizzard(deltaTracker.getGameTimeDeltaPartialTick(false));
		if (b > 0.01f) {
			fog.environmentalStart = Mth.lerp(b, fog.environmentalStart, -8f);
			fog.environmentalEnd = Mth.lerp(b, fog.environmentalEnd, 28f);
			fog.skyEnd = Mth.lerp(b, fog.skyEnd, 32f);
			fog.cloudEnd = Mth.lerp(b, fog.cloudEnd, 32f);
		}
	}

	@Inject(method = "getBaseColor", at = @At("RETURN"), cancellable = true)
	private void livingseasons$blizzardColor(ClientLevel level, Camera camera, int renderDistance, float partialTicks, CallbackInfoReturnable<Vector3fc> cir) {
		float b = ClientSeasons.blizzard(partialTicks);
		if (b > 0.01f) {
			cir.setReturnValue(ARGB.srgbLerp(b * 0.85f, cir.getReturnValue(), WHITEOUT));
		}
	}
}
