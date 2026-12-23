package net.livingseasons.test.mixin;

import net.livingseasons.test.FilmCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private @Nullable Entity entity;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void livingseasons$film(float partial, CallbackInfo ci) {
		if (FilmCamera.on && entity != null) {
			Vec3 look = Vec3.directionFromRotation(FilmCamera.pitch, FilmCamera.yaw);
			setRotation(FilmCamera.yaw, FilmCamera.pitch);
			setPosition(entity.getPosition(partial).add(0, FilmCamera.height, 0).subtract(look.scale(FilmCamera.distance)));
		}
	}
}
