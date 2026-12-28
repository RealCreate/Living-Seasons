package net.livingseasons.client.mixin;

import net.livingseasons.client.dragon.DragonTouch;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clicks on the neck, tail and legs of a dragon reach it. */
@Mixin(Minecraft.class)
public abstract class UseDragonMixin {
	@Shadow
	private int rightClickDelay;

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void livingseasons$touchDragon(CallbackInfo ci) {
		if (DragonTouch.click((Minecraft) (Object) this)) {
			rightClickDelay = 8;
			ci.cancel();
		}
	}
}
